package org.example.constellation.core.analyze

import org.example.constellation.core.api.v2.ClassRoot
import org.example.constellation.core.api.v2.ProjectAnalyzer
import org.example.constellation.core.api.v2.query.filterCalls

import org.example.constellation.core.api.v2.model.ClassKind
import org.example.constellation.core.api.v2.model.ClassOrigin
import org.example.constellation.core.api.v2.model.ClassGraph
import org.example.constellation.core.api.v2.model.Edge
import org.example.constellation.core.api.v2.model.MethodTrait
import org.example.constellation.core.api.v2.model.Node
import org.example.constellation.core.api.v2.model.Relation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class ProjectAnalyzerTest {

    @TempDir
    lateinit var tmp: Path

    private val demoDir: Path by lazy {
        FixtureCompiler.compile(tmp, RICH_FIXTURE).outDir.resolve("demo")
    }

    private fun analyze(vararg roots: ClassRoot = arrayOf(ClassRoot(demoDir, "fixture", "main"))): ClassGraph =
        ProjectAnalyzer().analyze(roots.toList()).classGraph

    private fun node(graph: ClassGraph, id: String): Node? = graph.node(id)

    private fun edge(graph: ClassGraph, from: String, to: String, type: Relation): Edge? =
        graph.outgoing(from).firstOrNull { it.to == to && it.type == type }

    @Test
    fun `kinds - class, interface, annotation, and enum`() {
        val g = analyze()
        assertEquals(ClassKind.CLASS, node(g, "demo.model.Point")?.kind)
        assertEquals(ClassKind.INTERFACE, node(g, "demo.model.Shape")?.kind)
        assertEquals(ClassKind.ANNOTATION, node(g, "demo.anno.Label")?.kind)
        assertEquals(ClassKind.ENUM, node(g, "demo.model.Color")?.kind)
        assertEquals(ClassKind.CLASS, node(g, "demo.model.Money")?.kind) // record folds into CLASS
    }

    @Test
    fun `origin carries module and source set labels from the root`() {
        val g = analyze(ClassRoot(demoDir, module = "mymod", sourceSet = "test"))
        val origin = node(g, "demo.model.Point")?.origin
        assertEquals(ClassOrigin.Project("mymod", "test"), origin)
    }

    @Test
    fun `extends is direct only`() {
        val g = analyze()
        assertNotNull(edge(g, "demo.chain.A", "demo.chain.B", Relation.EXTENDS))
        assertNotNull(edge(g, "demo.chain.B", "demo.chain.C", Relation.EXTENDS))
        assertNull(edge(g, "demo.chain.A", "demo.chain.C", Relation.EXTENDS))
        assertTrue(g.incoming("java.lang.Object").all { it.type.isCall })
    }

    @Test
    fun `implements - two interfaces, and interface extending interface is extends`() {
        val g = analyze()
        assertNotNull(edge(g, "demo.model.Circle", "demo.model.Shape", Relation.IMPLEMENTS))
        assertNotNull(edge(g, "demo.model.Circle", "demo.model.Resizable", Relation.IMPLEMENTS))
        assertNotNull(edge(g, "demo.iface.IB", "demo.iface.IA", Relation.EXTENDS))
        assertNull(edge(g, "demo.iface.IB", "demo.iface.IA", Relation.IMPLEMENTS))
    }

    @Test
    fun `call edges aggregate per pair with readable method signatures`() {
        val g = analyze()
        val e = edge(g, "demo.animal.DogService", "demo.animal.Dog", Relation.CALLS)
        assertNotNull(e)
        // new Dog() -> <init>; bark deduped; eat once; sorted by name
        assertEquals(listOf("<init>", "bark", "eat"), e!!.methods.map { it.signature.name })
        assertEquals("<init>(): void", e.methods.first().render())
        assertEquals("eat(): void", e.methods.last().render())
    }

    @Test
    fun `overloads differing only by parameter package stay distinct`() {
        // Both pick() overloads render identically ("pick(Mark): String") — the model
        // must still keep them apart (identity by fully-qualified types).
        val g = analyze()
        val e = edge(g, "demo.pick.PickerUser", "demo.pick.Picker", Relation.CALLS)
        assertNotNull(e)
        val picks = e!!.methods.filter { it.signature.name == "pick" }
        assertEquals(2, picks.size, "overloads collapsed: ${e.methods}")
    }

    @Test
    fun `constructor call via new is a call`() {
        val g = analyze()
        assertTrue(
            edge(g, "demo.animal.DogService", "demo.animal.Dog", Relation.CALLS)
                ?.methods?.any { it.signature.name == "<init>" } == true,
        )
        assertNotNull(edge(g, "demo.animal.DogService", "demo.animal.Animal", Relation.CALLS))
    }

    @Test
    fun `super, new, and constructor references to a parent are marked separately from inheritance`() {
        val g = analyze()
        val dog = "demo.animal.Dog"
        val animal = "demo.animal.Animal"
        val calls = edge(g, dog, animal, Relation.CALLS)!!
        assertEquals(
            setOf("<init>(): void", "<init>(int): void", "<init>(String): void"),
            calls.methods.map { it.render() }.toSet(),
        )
        assertTrue(calls.methods.all { it.isConstructor })
        assertTrue(calls in g.incoming(animal))
        assertNotNull(edge(g, dog, animal, Relation.EXTENDS))

        val filtered = g.filterCalls { !it.isConstructor }
        assertNull(edge(filtered, dog, animal, Relation.CALLS))
        assertNotNull(edge(filtered, dog, animal, Relation.EXTENDS))
    }

    @Test
    fun `self edges are never emitted`() {
        val g = analyze()
        assertTrue(g.edges.none { it.from == it.to })
        assertNull(edge(g, "demo.animal.DogService", "demo.animal.DogService", Relation.CALLS))
    }

    @Test
    fun `static calls become CALLS_STATIC edges`() {
        val g = analyze()
        assertNotNull(edge(g, "demo.stat.StatCaller", "demo.stat.FileUtils", Relation.CALLS_STATIC))
        assertNull(edge(g, "demo.stat.StatCaller", "demo.stat.FileUtils", Relation.CALLS))
        assertNotNull(edge(g, "demo.stat.StatCaller", "demo.stat.Counter", Relation.CALLS_STATIC))
    }

    @Test
    fun `method reference to a static method is CALLS_STATIC`() {
        val g = analyze()
        val e = edge(g, "demo.stat.StatCaller", "demo.stat.FileUtils", Relation.CALLS_STATIC)
        assertNotNull(e)
        // direct call FileUtils.ext(...) and the FileUtils::ext reference aggregate into one edge
        assertTrue(e!!.methods.any { it.render() == "ext(String): String" })
    }

    @Test
    fun `interface dispatch stays CALLS`() {
        val g = analyze()
        assertNotNull(edge(g, "demo.stat.StatCaller", "java.util.function.Function", Relation.CALLS))
    }

    @Test
    fun `external static call is CALLS_STATIC`() {
        val g = analyze()
        assertNotNull(edge(g, "demo.animal.DogService", "java.lang.String", Relation.CALLS_STATIC))
    }

    @Test
    fun `a pair can carry both CALLS and CALLS_STATIC`() {
        val g = analyze()
        assertTrue(
            edge(g, "demo.stat.StatCaller", "demo.app.AppException", Relation.CALLS_STATIC)
                ?.methods?.any { it.signature.name == "wrap" } == true,
        )
        assertTrue(
            edge(g, "demo.stat.StatCaller", "demo.app.AppException", Relation.CALLS)
                ?.methods?.any { it.signature.name == "<init>" } == true,
        )
    }

    @Test
    fun `no clinit call edges`() {
        val g = analyze()
        assertTrue(g.edges.flatMap { it.methods }.none { it.signature.name == "<clinit>" })
    }

    @Test
    fun `method graph preserves calls within a class and links actual overrides`() {
        val output = FixtureCompiler.compile(tmp, mapOf("demo/Base.java" to """
            package demo;
            interface Job { Object run(); }
            public class Base {
                public Object run() { return null; }
                public static void helper() { }
                private void hidden() { }
            }
            class Child extends Base implements Job {
                int count;
                @Override public String run() { helper(); step(); return ""; }
                void step() { step(); }
                private void hidden() { }
                public static void helper() { }
            }
        """.trimIndent())).outDir
        val methods = ProjectAnalyzer().analyze(listOf(ClassRoot(output, "fixture", "main"))).execution
        val child = "demo.Child"
        assertTrue(methods.calls.any {
            it.caller.owner.classPath == child && it.caller.signature.name == "run" &&
                it.target.owner.classPath == child && it.target.signature.name == "helper" && it.dispatch.isStatic
        })
        assertTrue(methods.calls.any { it.caller == it.target && it.caller.signature.name == "step" && !it.dispatch.isStatic })
        assertEquals(
            setOf("demo.Base", "demo.Job"),
            methods.overrides.filter {
                it.overriding.owner.classPath == child && it.overriding.signature.render() == "run(): String"
            }.map { it.overridden.owner.classPath }.toSet(),
        )
        assertTrue(methods.overrides.none { it.overriding.signature.name in setOf("helper", "hidden") })
        assertEquals("count", methods.types.getValue(child).fields.single().name)
    }

    @Test
    fun `Service optics tracks allocations through dispatch and initialization for each root`() {
        val output = FixtureCompiler.compile(tmp, mapOf(
            "deps/Library.java" to "package deps; public class Library {}",
            "demo/Launch.java" to """
            package demo;
            public class Launch {
                static Object root = new RootInit();
                public static void main(String[] args) {
                    helper(new Worker());
                    new Direct();
                    new java.util.ArrayList<>();
                    new deps.Library();
                }
                static void helper(Task task) {
                    task.run();
                    if (System.nanoTime() == 0) helper(task);
                    Object ignored = Holder.value;
                }
                static void unreachable() { new Unreachable(); }
            }
            class Other { public static void main(String[] args) { new OtherOnly(); } }
            interface Task { void run(); }
            abstract class Parent { Parent() { new FromConstructor(); } }
            class Worker extends Parent implements Task {
                public void run() { new FromWorker(); }
                void later(Direct direct) { direct.ping(); Direct.staticPing(); }
            }
            class Alternative implements Task { public void run() { new FromAlternative(); } }
            class Holder { static Object value = new FromInitializer(); }
            class FromConstructor {}
            class FromWorker {}
            class FromAlternative {}
            class FromInitializer {}
            class RootInit {}
            class Direct {
                void ping() {}
                static void staticPing() {}
                void dispatch(Task task) { task.run(); }
            }
            class Unreachable {}
            class OtherOnly {}
        """.trimIndent())).outDir
        val graph = ProjectAnalyzer().analyze(listOf(ClassRoot(output.resolve("demo"), "fixture", "main")))
        val service = org.example.constellation.core.api.v2.optics.ServiceOptics().transform(graph)
        val byRoot = service.allocations.groupBy { it.entry.owner.classPath }
        assertEquals(setOf("demo.Launch", "demo.Other"), byRoot.keys)
        assertEquals(
            setOf("Worker", "Direct", "FromConstructor", "FromWorker", "FromAlternative", "FromInitializer", "RootInit", "ArrayList", "Library"),
            byRoot.getValue("demo.Launch").map { it.createdClass.substringAfterLast('.') }.toSet(),
        )
        assertEquals(listOf("demo.OtherOnly"), byRoot.getValue("demo.Other").map { it.createdClass })
        val path = byRoot.getValue("demo.Launch").single { it.createdClass == "demo.FromWorker" }
        assertEquals(listOf("main", "helper", "run"), path.chain.map { it.signature.name })

        val withoutStdlib = org.example.constellation.core.api.v2.optics.ServiceOptics(excludeStandardLibrary = true)
            .transform(graph)
        assertTrue(withoutStdlib.classes.any { it.name == "deps.Library" })
        assertTrue(withoutStdlib.allocations.none { it.createdClass == "java.util.ArrayList" })

        val internalOnly = org.example.constellation.core.api.v2.optics.ServiceOptics(excludeExternal = true)
            .transform(graph)
        assertEquals(service.entries, internalOnly.entries)
        assertTrue(path in internalOnly.allocations)
        assertTrue(internalOnly.classes.none { it.external })
        assertTrue(internalOnly.allocations.none { it.createdClass == "deps.Library" })
        val workerToDirect = service.edges.single { it.from == "demo.Worker" && it.to == "demo.Direct" }
        assertEquals(
            mapOf("ping" to false, "staticPing" to true),
            workerToDirect.calls.associate { it.target.signature.name to it.dispatch.isStatic },
        )
        assertTrue(workerToDirect.calls.all { it.caller.signature.name == "later" })
        val directToWorker = service.edges.single { it.from == "demo.Direct" && it.to == "demo.Worker" }
        assertEquals("run", directToWorker.calls.single().target.signature.name)
        assertTrue(service.edges.none { it.to == "demo.Alternative" || it.from == "demo.Launch" })
        assertTrue(service.filterClasses { it.name != "demo.Direct" }.edges.isEmpty())
    }

    @Test
    fun `Service optics traverses Kotlin singletons without listing their bootstrap allocations`() {
        val root = Files.createDirectory(tmp.resolve("singleton-classes"))
        val fixtures = listOf(
            "ServiceLauncherFixture", "ServiceObjectFixture", "ServiceCompanionFixture",
            "ServiceCompanionFixture\$Factory", "ServiceProductFixture", "ServiceStaticProductFixture",
        )
        for (fixture in fixtures) {
            val file = "$fixture.class"
            checkNotNull(javaClass.getResourceAsStream(file)).use { Files.copy(it, root.resolve(file)) }
        }

        val graph = ProjectAnalyzer().analyze(listOf(ClassRoot(root, "fixture", "main")))
        val service = org.example.constellation.core.api.v2.optics.ServiceOptics().transform(graph)
        assertEquals(
            setOf("ServiceProductFixture", "ServiceStaticProductFixture"),
            service.classes.map { it.name.substringAfterLast('.') }.toSet(),
        )
        assertTrue(service.allocations.any { edge -> edge.chain.any { it.signature.name == "create" } })
    }

    @Test
    fun `only the launcher overload carries the entry point trait in the graph`() {
        val methods = node(analyze(), "demo.launch.Launcher")!!.declaredMethods
        val entries = methods.filter { MethodTrait.ENTRY_POINT in it.traits }

        assertEquals(listOf("main(String[]): void"), entries.map { it.render() })
    }

    @Test
    fun `Kotlin generated launcher exposes the no-argument main entry point`() {
        val root = Files.createDirectory(tmp.resolve("kotlin-classes"))
        val classFile = "ProjectAnalyzerTestKt.class"
        checkNotNull(javaClass.getResourceAsStream(classFile)).use { bytes ->
            Files.copy(bytes, root.resolve(classFile))
        }
        val graph = analyze(ClassRoot(root, "fixture", "main"))
        val methods = node(graph, "org.example.constellation.core.analyze.ProjectAnalyzerTestKt")!!.declaredMethods

        assertEquals(
            listOf("main(String[]): void"),
            methods.filter { MethodTrait.ENTRY_POINT in it.traits }.map { it.render() },
        )
    }

    @Test
    fun `declared methods carry traits`() {
        val g = analyze()
        val point = node(g, "demo.model.Point")!!
        assertEquals(setOf(MethodTrait.GETTER), point.declaredMethods.first { it.signature.name == "getX" }.traits)
        assertEquals(setOf(MethodTrait.SETTER), point.declaredMethods.first { it.signature.name == "setX" }.traits)
        assertEquals(setOf(MethodTrait.CONSTRUCTOR), point.declaredMethods.first { it.signature.name == "<init>" }.traits)
        val ext = node(g, "demo.stat.FileUtils")!!.declaredMethods.first { it.signature.name == "ext" }
        assertTrue(MethodTrait.STATIC in ext.traits, "static declaration must carry STATIC: ${ext.traits}")
    }

    @Test
    fun `call records carry traits but never STATIC`() {
        val g = analyze()
        val dogInit = edge(g, "demo.animal.DogService", "demo.animal.Dog", Relation.CALLS)!!
            .methods.first { it.signature.name == "<init>" }
        assertEquals(setOf(MethodTrait.CONSTRUCTOR), dogInit.traits)

        val calls = edge(g, "demo.call.CallUser", "demo.call.CallTarget", Relation.CALLS)!!
        assertEquals(setOf(MethodTrait.GETTER), calls.methods.first { it.signature.name == "getX" }.traits)
        assertEquals(setOf(MethodTrait.SETTER), calls.methods.first { it.signature.name == "setX" }.traits)
        assertEquals(setOf(MethodTrait.GETTER), calls.methods.first { it.signature.name == "isReady" }.traits)
        assertEquals(emptySet<MethodTrait>(), calls.methods.first { it.signature.name == "getAt" }.traits)
        assertEquals(emptySet<MethodTrait>(), calls.methods.first { it.signature.name == "setTag" }.traits)

        val staticRecord = edge(g, "demo.call.CallUser", "demo.call.CallTarget", Relation.CALLS_STATIC)!!
            .methods.first { it.signature.name == "stat" }
        assertEquals(emptySet<MethodTrait>(), staticRecord.traits)
    }

    @Test
    fun `referenced classes outside roots become external`() {
        val g = analyze()
        val ext = node(g, "extlib.Util")
        assertNotNull(ext)
        assertEquals(ClassOrigin.External, ext?.origin)
        assertTrue(ext?.isExternal == true)
        assertEquals("extlib", ext?.pkg)
        assertNull(ext?.sourceFile)
        assertNull(ext?.origin?.let { it as? ClassOrigin.Project })
    }

    @Test
    fun `external nodes carry no traits and no methods`() {
        val g = analyze()
        val ext = node(g, "java.lang.String")!!
        assertTrue(ext.traits.isEmpty())
        assertTrue(ext.declaredMethods.isEmpty())
    }

    @Test
    fun `declared methods have readable signatures`() {
        val g = analyze()
        val methods = node(g, "demo.model.Point")!!.declaredMethods
        assertTrue(methods.any { it.render() == "getX(): int" })
        assertTrue(methods.any { it.render() == "setX(int): void" })
        assertTrue(methods.any { it.render() == "toString(): String" })
    }

    @Test
    fun `anonymous classes are excluded`() {
        val g = analyze()
        assertNull(node(g, "demo.animal.DogService\$1"))
        assertTrue(g.nodes.none { it.id.substringAfterLast('\$').firstOrNull()?.isDigit() == true })
    }

    @Test
    fun `java anonymous class calls are attributed to enclosing class`() {
        val g = analyze()
        val e = edge(g, "demo.animal.DogService", "extlib.Side", Relation.CALLS)
        assertNotNull(e)
        assertTrue(e!!.methods.any { it.signature.name == "ping" })
    }

    @Test
    fun `named nested classes are kept`() {
        val g = analyze()
        val inner = node(g, "demo.nested.Outer\$Inner")
        assertNotNull(inner)
        assertEquals(ClassKind.CLASS, inner?.kind)
        assertNotNull(edge(g, "demo.nested.Outer", "demo.nested.Outer\$Inner", Relation.CALLS))
    }

    @Test
    fun `method references through invokedynamic are captured`() {
        val g = analyze()
        val e = edge(g, "demo.ref.Ref", "demo.helper.Helper", Relation.CALLS)
        assertNotNull(e)
        assertTrue(e!!.methods.any { it.render() == "name(): String" })
    }

    @Test
    fun `duplicate roots - first wins and counted`() {
        val single = analyze()
        val root = ClassRoot(demoDir, "fixture", "main")
        val doubled = ProjectAnalyzer().analyze(listOf(root, root)).classGraph
        assertEquals(single.nodes.map { it.id }, doubled.nodes.map { it.id })
        assertEquals(single.edges, doubled.edges)
        assertEquals(single.stats.analyzedClasses, doubled.stats.duplicatesSkipped)
    }

    @Test
    fun `directories are walked recursively`() {
        val g = analyze()
        assertNotNull(node(g, "demo.model.Point"))
        assertNotNull(node(g, "demo.animal.Dog"))
        assertNotNull(node(g, "demo.ref.Ref"))
    }

    @Test
    fun `analysis is deterministic`() {
        assertEquals(analyze(), analyze())
    }

    @Test
    fun `module-info and package-info class files are ignored`() {
        // Junk bytes prove the file is never even scanned.
        Files.write(demoDir.resolve("module-info.class"), byteArrayOf(1, 2, 3))
        Files.write(demoDir.resolve("package-info.class"), byteArrayOf(4, 5, 6))
        val g = analyze()
        assertTrue(g.nodes.none { it.simpleName.startsWith("module-info") || it.simpleName.startsWith("package-info") })
        assertTrue(g.stats.parseErrors.isEmpty(), "junk special files must not surface as parse errors")
    }

    @Test
    fun `model carries no jvm descriptors`() {
        val g = analyze()
        val descriptors = buildString {
            g.nodes.flatMap { it.declaredMethods }.forEach { append(it.render()) }
            g.edges.flatMap { it.methods }.forEach { append(it.render()) }
        }
        // no "L...;" encoding, no "()" followed by a single capital return code like ")V" with L-forms
        assertTrue(';' !in descriptors)
    }
}

// Compiled by Kotlin into the no-argument main and its JVM launcher bridge.
fun main() = Unit

private object ServiceLauncherFixture {
    @JvmStatic
    fun main(args: Array<String>) {
        ServiceObjectFixture.create()
        ServiceCompanionFixture.create()
    }
}

private object ServiceObjectFixture {
    val product = ServiceStaticProductFixture()
    fun create() = ServiceProductFixture()
}

private class ServiceCompanionFixture {
    companion object Factory {
        fun create() = ServiceProductFixture()
    }
}

private class ServiceProductFixture
private class ServiceStaticProductFixture
