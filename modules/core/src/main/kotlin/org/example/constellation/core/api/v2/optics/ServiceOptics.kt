package org.example.constellation.core.api.v2.optics

import org.example.constellation.core.api.v2.model.node.MethodId
import org.example.constellation.core.api.v2.model.*

/** Projects potential object allocations reachable from each JVM entry point. */
class ServiceOptics(
    private val excludeExternal: Boolean = false,
    private val excludeStandardLibrary: Boolean = false,
) : Optics<ServiceGraph> {
    override fun transform(graph: AnalyzedGraph): ServiceGraph {
        val service = Traversal(graph.execution.types).project()
        if (!excludeExternal && !excludeStandardLibrary) return service
        return service.filterClasses {
            !(excludeExternal && it.external) && !(excludeStandardLibrary && it.standardLibrary)
        }
    }

    private class Traversal(private val types: Map<String, ExecutionType>) {
        private val initializer = MethodSignature("<clinit>", emptyList(), TypeRef.Primitive(PrimitiveKind.VOID))
        private val targets = mutableMapOf<ExecutionOperation.Call, List<MethodId>>()
        private val subtypes = mutableMapOf<String, List<String>>()
        private val initializers = mutableMapOf<String, List<MethodId>>()

        fun project(): ServiceGraph {
            val entries = types.flatMap { (owner, type) ->
                type.methods.filterValues { it.isEntryPoint }.keys.map { MethodId(owner, it) }
            }.sortedBy(MethodId::render)
            val allocations = entries.flatMap(::allocations)
            val names = allocations.mapTo(sortedSetOf()) { it.createdClass }
            val classes = names.map { ServiceClass(it, it !in types) }
            return ServiceGraph(entries, classes, interactions(names), allocations)
        }

        private fun interactions(services: Set<String>): List<ServiceInteraction> {
            val callsByPair = linkedMapOf<Pair<String, String>, MutableSet<MethodCall>>()
            for (owner in services) {
                for ((signature, body) in types[owner]?.methods.orEmpty()) {
                    val caller = MethodId(owner, signature)
                    for (call in body.operations.filterIsInstance<ExecutionOperation.Call>()) {
                        if (call.isReference || call.target.signature.name == "<init>") continue
                        val resolved = targets.getOrPut(call) { resolve(call) }
                        for (target in resolved.ifEmpty { listOf(call.target) }) {
                            if (target.owner.classPath == owner || target.owner.classPath !in services) continue
                            callsByPair.getOrPut(owner to target.owner.classPath) { linkedSetOf() }
                                .add(MethodCall(caller, target, call.dispatch))
                        }
                    }
                }
            }
            return callsByPair.map { (pair, calls) ->
                ServiceInteraction(pair.first, pair.second, calls.sortedWith(
                    compareBy({ it.caller.render() }, { it.target.render() }, { it.dispatch }),
                ))
            }.sortedWith(compareBy({ it.from }, { it.to }))
        }

        private fun allocations(entry: MethodId): List<ServiceAllocation> {
            val previous = mutableMapOf<MethodId, MethodId?>()
            val queue = ArrayDeque<MethodId>()
            val allocations = sortedMapOf<String, MethodId>()
            fun enqueue(id: MethodId, from: MethodId?) {
                if (id in previous) return
                previous[id] = from
                queue.addLast(id)
            }

            enqueue(entry, null)
            initialization(entry.owner.classPath).forEach { enqueue(it, entry) }
            while (queue.isNotEmpty()) {
                val method = queue.removeFirst()
                val operations = types[method.owner.classPath]?.methods?.get(method.signature)?.operations.orEmpty()
                val singletonTypes = singletonBootstrapTypes(method, operations)
                for (operation in operations) {
                    when (operation) {
                        is ExecutionOperation.Allocate -> {
                            if (operation.type !in singletonTypes) allocations.putIfAbsent(operation.type, method)
                            initialization(operation.type).forEach { enqueue(it, method) }
                        }
                        is ExecutionOperation.StaticAccess -> {
                            val owner = fieldOwner(operation.owner, operation.field, hashSetOf())
                            if (owner != null) initialization(owner).forEach { enqueue(it, method) }
                        }
                        is ExecutionOperation.Call -> for (target in targets.getOrPut(operation) { resolve(operation) }) {
                            if (operation.dispatch == Dispatch.STATIC) {
                                initialization(target.owner.classPath).forEach { enqueue(it, method) }
                            }
                            enqueue(target, method)
                        }
                    }
                }
            }
            return allocations.map { (type, method) ->
                ServiceAllocation(entry, type, generateSequence(method) { previous[it] }.toList().asReversed())
            }
        }

        private fun singletonBootstrapTypes(method: MethodId, operations: List<ExecutionOperation>): Set<String> {
            if (method.signature != initializer || types[method.owner.classPath]?.hasKotlinMetadata != true) return emptySet()
            return operations.filterIsInstance<ExecutionOperation.StaticAccess>().mapNotNull { access ->
                if (!access.isWrite || access.owner != method.owner.classPath) return@mapNotNull null
                val fieldType = (access.field.type as? TypeRef.Class)?.fqn ?: return@mapNotNull null
                val objectInstance = access.field.name == "INSTANCE" && fieldType == method.owner.classPath
                val companionInstance = fieldType == "${method.owner.classPath}\$${access.field.name}" &&
                    types[fieldType]?.let { nested ->
                        nested.hasKotlinMetadata && nested.methods.any { (signature, body) ->
                            signature.name == "<init>" && body.isPrivate
                        }
                    } == true
                fieldType.takeIf { objectInstance || companionInstance }
            }.toSet()
        }

        private fun resolve(call: ExecutionOperation.Call): List<MethodId> {
            if (call.isReference) return emptyList()
            val owner = call.target.owner.classPath
            val signature = call.target.signature
            if (signature.name == "<init>") {
                return listOfNotNull(call.target.takeIf { types[owner]?.methods?.containsKey(signature) == true })
            }
            val declared = methodOwner(owner, signature)
            val resolvedType = types[declared]
            val virtual = call.dispatch == Dispatch.VIRTUAL || call.dispatch == Dispatch.INTERFACE
            if (virtual && (types[owner]?.isAbstract == true || resolvedType?.isAbstract == true || call.dispatch == Dispatch.INTERFACE)) {
                return subtypes.getOrPut(owner) {
                    types.keys.filter { types[it]?.isInterface == false && inherits(it, owner, hashSetOf()) }.sorted()
                }.mapNotNull { receiver ->
                    methodOwner(receiver, signature, virtualOnly = true)?.let { MethodId(it, signature) }
                }.filter { types[it.owner.classPath]?.methods?.get(signature)?.isAbstract == false }.distinct()
            }
            return listOfNotNull(declared?.let { MethodId(it, signature) })
        }

        private fun inherits(type: String, ancestor: String, seen: MutableSet<String>): Boolean {
            if (type == ancestor) return true
            if (!seen.add(type)) return false
            val definition = types[type] ?: return false
            return definition.parent?.let { inherits(it, ancestor, seen) } == true ||
                definition.interfaces.any { inherits(it, ancestor, seen) }
        }

        private fun methodOwner(owner: String, signature: MethodSignature, virtualOnly: Boolean = false): String? {
            val hierarchy = generateSequence(owner) { types[it]?.parent }.take(types.size + 1).toList()
            for (type in hierarchy) {
                val method = types[type]?.methods?.get(signature) ?: continue
                if (!virtualOnly || (!method.isPrivate && !method.isStatic)) return type
            }
            val candidates = linkedSetOf<String>()
            val seen = hashSetOf<String>()
            fun visit(type: String) {
                if (!seen.add(type)) return
                val definition = types[type] ?: return
                val method = definition.methods[signature]
                if (method != null && !method.isPrivate && !method.isStatic) candidates += type
                definition.interfaces.forEach(::visit)
            }
            hierarchy.forEach { types[it]?.interfaces?.forEach(::visit) }
            val mostSpecific = candidates.filter { candidate ->
                candidates.none { it != candidate && inherits(it, candidate, hashSetOf()) }
            }
            return mostSpecific.firstOrNull { types[it]?.methods?.get(signature)?.isAbstract == false }
                ?: mostSpecific.firstOrNull()
        }

        private fun fieldOwner(owner: String, field: StaticField, seen: MutableSet<String>): String? {
            if (!seen.add(owner)) return null
            val type = types[owner] ?: return null
            if (field in type.staticFields) return owner
            return type.interfaces.firstNotNullOfOrNull { fieldOwner(it, field, seen) }
                ?: type.parent?.let { fieldOwner(it, field, seen) }
        }

        private fun initialization(owner: String): List<MethodId> = initializers.getOrPut(owner) {
            val seen = hashSetOf<String>()
            buildList {
                fun visit(name: String, required: Boolean) {
                    val type = types[name] ?: return
                    val hasDefault = type.isInterface && type.methods.any { (signature, method) ->
                        !signature.name.startsWith("<") && !method.isStatic && !method.isPrivate && !method.isAbstract
                    }
                    if (!required && !hasDefault) {
                        if (seen.add(name)) type.interfaces.forEach { visit(it, false) }
                        return
                    }
                    if (!seen.add(name)) return
                    if (!type.isInterface || !required) {
                        if (!type.isInterface) type.parent?.let { visit(it, true) }
                        type.interfaces.forEach { visit(it, false) }
                    }
                    if (initializer in type.methods) add(MethodId(name, initializer))
                }
                visit(owner, true)
            }
        }
    }
}
