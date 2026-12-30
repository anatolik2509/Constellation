package org.example.constellation.core.analyze

import org.example.constellation.core.api.v2.ClassRoot
import org.example.constellation.core.analyze.internal.DescriptorParser
import org.example.constellation.core.analyze.internal.MethodTraits
import org.example.constellation.core.api.v2.model.ClassKind
import org.example.constellation.core.api.v2.model.ClassOrigin
import org.example.constellation.core.api.v2.model.ClassGraph
import org.example.constellation.core.api.v2.model.Edge
import org.example.constellation.core.api.v2.model.Link
import org.example.constellation.core.api.v2.model.StaticCall
import org.example.constellation.core.api.v2.model.GraphStats
import org.example.constellation.core.api.v2.model.MethodInfo
import org.example.constellation.core.api.v2.model.Node
import org.example.constellation.core.api.v2.model.ScanError
import org.example.constellation.core.api.v2.model.Relation
import org.example.constellation.core.api.v2.traits.spi.ClassContext
import org.example.constellation.core.api.v2.traits.TraitRegistry
import org.example.constellation.core.util.Names

/** Translates JVM class files into the code graph model. */
internal class BytecodeGraphBuilder {

    fun build(
        classes: Collection<RawClassInfo>,
        origins: Map<String, ClassRoot>,
        links: Collection<Link>,
        registry: TraitRegistry,
        roots: List<ClassRoot>,
        parseErrors: List<ScanError>,
        duplicates: Map<String, Int>,
    ): ClassGraph {
        val analyzed = linkedMapOf<String, RawClassInfo>()
        val excluded = linkedMapOf<String, RawClassInfo>()
        for (info in classes) {
            if (isExcludedClassName(info.name)) excluded[info.name] = info
            else if (info.access and SYNTHETIC == 0) analyzed[info.name] = info
        }

        val nodes = analyzed.values.map { toNode(it, origins.getValue(it.name), registry) }
        val (edges, externals) = collectEdges(analyzed, excluded, links)
        return ClassGraph(
            nodes = (nodes + externals.map(::toExternalNode)).sortedBy { it.id },
            edges = edges,
            stats = GraphStats(
                analyzedClasses = analyzed.size,
                skippedSynthetic = classes.size - analyzed.size + duplicates.filterKeys { it !in analyzed }.values.sum(),
                duplicatesSkipped = analyzed.keys.sumOf { duplicates[it] ?: 0 },
                parseErrors = parseErrors,
                sources = roots.map { it.dir.toString() },
            ),
        )
    }

    private fun toNode(info: RawClassInfo, root: ClassRoot, registry: TraitRegistry): Node {
        val dotName = Names.toDotName(info.name)
        return Node(
            id = dotName,
            kind = kindOf(info),
            origin = ClassOrigin.Project(module = root.module, sourceSet = root.sourceSet),
            pkg = Names.pkgOf(dotName),
            simpleName = Names.simpleNameOf(dotName),
            sourceFile = info.sourceFile,
            declaredMethods = info.methods.asSequence()
                .filter {
                    it.access and (SYNTHETIC or BRIDGE) == 0 ||
                        MethodTraits.isEntryPoint(it.name, it.descriptor, it.access)
                }
                .map {
                    MethodInfo(
                        signature = DescriptorParser.parseMethod(it.name, it.descriptor),
                        traits = MethodTraits.ofDeclared(it.name, it.descriptor, it.access),
                    )
                }
                .distinct()
                .sortedWith(compareBy({ it.signature.name }, { it.signature.renderFull() }))
                .toList(),
            traits = registry.detectAll(ClassContext(info)),
        )
    }

    private fun toExternalNode(internalName: String): Node {
        val dotName = Names.toDotName(internalName)
        return Node(
            id = dotName,
            // The class was not analyzed, so its structural kind is unknown; CLASS is the
            // neutral approximation — consumers distinguish externals via origin anyway.
            kind = ClassKind.CLASS,
            origin = ClassOrigin.External,
            pkg = Names.pkgOf(dotName),
            simpleName = Names.simpleNameOf(dotName),
            sourceFile = null,
            declaredMethods = emptyList(),
            traits = emptyList(),
        )
    }

    private fun kindOf(info: RawClassInfo): ClassKind = when {
        info.access and ANNOTATION != 0 -> ClassKind.ANNOTATION
        info.access and INTERFACE != 0 -> ClassKind.INTERFACE
        info.access and ENUM != 0 -> ClassKind.ENUM
        else -> ClassKind.CLASS
    }

    // ---------- edges ----------

    /** Finalized edges (dot names, sorted) plus the referenced-but-missing classes. */
    private fun collectEdges(
        analyzed: Map<String, RawClassInfo>,
        excluded: Map<String, RawClassInfo>,
        links: Collection<Link>,
    ): Pair<List<Edge>, Set<String>> {
        val collector = EdgeCollector(analyzed.keys)

        for (info in analyzed.values) {
            info.superName?.let { collector.addSupertypeEdge(info.name, it) }
            collector.addTypeDeclarationEdges(info)
        }
        // Digit-excluded bodies (Kotlin/Java lambdas-as-classes, anonymous objects) emit no
        // nodes, but their call edges belong to the enclosing class and must not be lost.
        val owners = resolveOwners(analyzed.keys, excluded)
        for (link in links) {
            if (link.kind != Link.Kind.CALL) continue
            val source = link.source.owner.classPath.replace('.', '/')
            val caller = if (source in analyzed) source else owners[source] ?: continue
            collector.addCall(caller, link)
        }
        return collector.build() to collector.referencedExternals
    }

    /** Accumulates structural edges, aggregated calls, and referenced external classes. */
    private class EdgeCollector(private val analyzedNames: Set<String>) {

        private val structuralEdges = mutableListOf<Edge>()
        private val callMethods = mutableMapOf<CallKey, MutableSet<MethodInfo>>()
        val referencedExternals = sortedSetOf<String>()

        /** Direct inheritance: never from java/lang/Object, never to self. */
        fun addSupertypeEdge(owner: String, superName: String) {
            if (superName == OBJECT || superName == owner) return
            structuralEdges += Edge(owner, superName, Relation.EXTENDS)
            externalCandidate(superName)
        }

        /**
         * Interface edges from the class-file `interfaces[]` list.
         * Annotation types implicitly implement java/lang/annotation/Annotation — skipped.
         * For interfaces, `interfaces[]` holds *extended* interfaces (bytecode keeps
         * superName = java/lang/Object there); for classes these are implementations.
         */
        fun addTypeDeclarationEdges(info: RawClassInfo) {
            if (info.access and ANNOTATION != 0) return
            val relation =
                if (info.access and INTERFACE != 0) Relation.EXTENDS
                else Relation.IMPLEMENTS
            for (iface in info.interfaces) {
                if (iface == info.name) continue
                structuralEdges += Edge(info.name, iface, relation)
                externalCandidate(iface)
            }
        }

        /** Aggregates method calls of [caller] per target class and dispatch, self-edges excluded. */
        fun addCall(caller: String, link: Link) {
            val target = link.target.owner.classPath.replace('.', '/')
            if (target == caller || isExcludedClassName(target)) return
            val relation = if (StaticCall in link.getLabels()) Relation.CALLS_STATIC else Relation.CALLS
            val signature = link.target.signature
            callMethods.getOrPut(CallKey(caller, target, relation)) { methodSet() } +=
                MethodInfo(signature, MethodTraits.ofCall(signature))
            externalCandidate(target)
        }

        fun build(): List<Edge> =
            (structuralEdges + callEdges()).asSequence()
                .filter { it.from != it.to }
                .map { it.copy(from = Names.toDotName(it.from), to = Names.toDotName(it.to)) }
                .distinct()
                .sortedWith(compareBy({ it.from }, { it.to }, { it.type }))
                .toList()

        private fun callEdges(): List<Edge> =
            callMethods.map { (key, methods) -> Edge(key.from, key.to, key.relation, methods.toList()) }

        private fun externalCandidate(internal: String) {
            if (internal !in analyzedNames && !isExcludedClassName(internal)) referencedExternals += internal
        }

        private fun methodSet(): MutableSet<MethodInfo> =
            sortedSetOf(compareBy({ it.signature.name }, { it.signature.renderFull() }))
    }

    private data class CallKey(val from: String, val to: String, val relation: Relation)

    companion object {
        private const val OBJECT = "java/lang/Object"
        private const val SYNTHETIC = 0x1000
        private const val BRIDGE = 0x0040
        private const val INTERFACE = 0x0200
        private const val ANNOTATION = 0x2000
        private const val ENUM = 0x4000

        /**
         * Anonymous/local/synthetic bodies: the segment after the last `$` starts with a digit
         * (`Foo$1`, `MainKt$main$1`). Also applied when materializing external nodes.
         * Such classes emit no nodes, but their call edges are attributed to the enclosing
         * class — see [resolveOwners].
         */
        fun isExcludedClassName(internal: String): Boolean {
            val last = internal.substringAfterLast('$')
            return last.isNotEmpty() && last[0].isDigit()
        }

        /**
         * Maps each excluded class to the analyzed class that owns its call edges.
         * EnclosingMethod is the primary source; InnerClasses/NestHost serve as fallbacks.
         * Chained anonymous bodies (`Foo$1$1` inside `Foo$1`) resolve transitively;
         * anything that never reaches an analyzed class is dropped (edge source must be a node).
         */
        private fun resolveOwners(
            analyzedNames: Set<String>,
            excluded: Map<String, RawClassInfo>,
        ): Map<String, String> {
            val resolved = HashMap<String, String?>()
            fun resolve(name: String, visiting: MutableSet<String>): String? {
                if (resolved.containsKey(name)) return resolved[name]
                if (!visiting.add(name)) return null // defensive: enclosing chains are trees
                var owner: String? = null
                for (candidate in ownerCandidates(excluded.getValue(name))) {
                    owner = when {
                        candidate in analyzedNames -> candidate
                        candidate in excluded -> resolve(candidate, visiting)
                        else -> null
                    }
                    if (owner != null) break
                }
                resolved[name] = owner
                return owner
            }
            return excluded.keys.mapNotNull { name ->
                resolve(name, mutableSetOf())?.let { name to it }
            }.toMap()
        }

        private fun ownerCandidates(info: RawClassInfo): List<String> = listOfNotNull(
            info.enclosingMethod?.owner,
            info.innerOuterName,
            info.nestHost,
        ).distinct()
    }
}
