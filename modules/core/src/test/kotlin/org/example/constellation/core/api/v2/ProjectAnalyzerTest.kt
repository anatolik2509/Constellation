package org.example.constellation.core.api.v2

import org.example.constellation.core.api.v2.model.Address
import org.example.constellation.core.api.v2.model.Link
import org.example.constellation.core.api.v2.model.StaticCall
import org.example.constellation.core.api.v2.model.Relation
import org.example.constellation.core.api.v2.model.container.ClassContainer
import org.example.constellation.core.api.v2.model.data.DataObject
import org.example.constellation.core.api.v2.model.node.MethodId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import javax.tools.ToolProvider

class ProjectAnalyzerTest {
    @Test
    fun `builds method graph from compiled classes`(@TempDir dir: Path) {
        val source = Files.writeString(dir.resolve("Service.java"), """
            package sample.app;
            interface Contract { int run(int x); }
            abstract class Base implements Contract {
                public abstract int run(int x);
                private void hidden() {}
                static void utility() {}
            }
            abstract class Middle extends Base {}
            class Service extends Middle {
                static Service current;
                int[][] matrix;
                static class Nested {}
                private void hidden() {}
                static void utility() {}
                public int run(int x) { return run() + Math.abs(x) + run(); }
                int run() { return 1; }
            }
        """.trimIndent())
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "-d", dir.toString(), source.toString()))
        val bad = Files.write(dir.resolve("Broken.class"), byteArrayOf(1))
        val root = ClassRoot(dir, "sample", "main")
        val graph = ProjectAnalyzer().analyze(listOf(root, root.copy(dir = dir.resolve("sample"))))
        assertEquals(listOf(bad.toString()), graph.errors.map { it.path })

        val owner = Address("sample.app.Service")
        val run = MethodId(owner, "run", "(I)I")
        assertEquals(
            setOf(
                Link(run, run.copy(descriptor = "()I"), Link.Kind.CALL),
                Link(run, MethodId(Address("java.lang.Math"), "abs", "(I)I"), Link.Kind.CALL),
                Link(run, run.copy(owner = Address("sample.app.Base")), Link.Kind.OVERRIDE),
                Link(run, run.copy(owner = Address("sample.app.Contract")), Link.Kind.IMPLEMENTATION),
            ),
            graph.outgoing(run).toSet(),
        )
        assertEquals(4, graph.outgoing(run).size)
        assertEquals(graph.methods.keys, graph.execution.declarations.keys)
        assertEquals(graph.errors, graph.classGraph.stats.parseErrors)
        val abs = graph.outgoing(run).single { it.target.name == "abs" }
        assertTrue(StaticCall in abs.getLabels())
        assertTrue(graph.classGraph.outgoing(owner.classPath).any {
            it.to == abs.target.owner.classPath && it.type == Relation.CALLS_STATIC &&
                it.methods.single().signature == abs.target.signature
        })
        assertTrue(graph.links.filter { it.kind != Link.Kind.CALL }.all { it.source.name == "run" })
        val app = graph.roots.single().children.single().children.single()
        assertEquals(Address("sample.app"), app.address)
        val service = app.children.single { it.address == owner } as ClassContainer
        assertEquals(Address("sample.app.Service\$Nested"), service.children.single().address)
        assertEquals(listOf("Lsample/app/Service;", "[[I"), service.structure.fields.map { it.type.descriptor })
        assertEquals(listOf(DataObject.FieldType.STATIC, DataObject.FieldType.NOT_STATIC),
            service.structure.fields.map { it.fieldType })
    }

    @Test
    fun `analyzes Kotlin bytecode of core itself`() {
        val dir = Path.of(ProjectAnalyzer::class.java.protectionDomain.codeSource.location.toURI())
        val graph = ProjectAnalyzer().analyze(listOf(ClassRoot(dir, "core", "main")))
        assertTrue(graph.errors.isEmpty(), graph.errors.toString())
        val analyze = graph.methods.keys.single {
            it.owner == Address(ProjectAnalyzer::class.java.name) && it.name == "analyze"
        }
        assertTrue(graph.outgoing(analyze).any {
            it.kind == Link.Kind.CALL && it.target.owner.classPath.endsWith(".MethodGraphBuilder") &&
                it.target.name == "build" && it.target in graph.methods
        })
    }
}
