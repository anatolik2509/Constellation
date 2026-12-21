package org.example.constellation.core.api.v2.model

import org.example.constellation.core.api.v2.model.container.ClassContainer
import org.example.constellation.core.api.v2.model.container.PackageContainer
import org.example.constellation.core.api.v2.model.data.*
import org.example.constellation.core.api.v2.model.node.MethodNode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class CodeGraphTest {
    private val owner = Address("app.Entry")
    private val entry = ReferenceDataType(owner)
    private val read = MethodNode(owner, "read", MethodNode.MethodType.NON_STATIC, emptyList())
    private val overload = MethodNode(
        owner, "read", MethodNode.MethodType.NON_STATIC,
        listOf(PrimitiveDataType(PrimitiveDataType.Primitive.INT), ArrayDataType(entry)), entry,
    )

    @Test
    fun `nested methods retain overloads and directed links to external declarations`() {
        val nested = ClassContainer(Address("app.Entry"), listOf(read, overload))
        val root = PackageContainer(Address(""), listOf(PackageContainer(Address("app"), listOf(nested))))
        val call = Link(read.id, overload.id, Link.Kind.CALL)
        val parent = Link(read.id, read.id.copy(owner = Address("lib.Base")), Link.Kind.OVERRIDE)
        val contract = Link(read.id, read.id.copy(owner = Address("lib.Reader")), Link.Kind.IMPLEMENTATION)
        val graph = CodeGraph(listOf(root), listOf(call, parent, contract))

        assertEquals("(I[Lapp/Entry;)Lapp/Entry;", overload.id.descriptor)
        assertEquals("()V", read.id.descriptor)
        assertEquals(overload, graph.methods[overload.id])
        assertEquals(listOf(call, parent, contract), graph.outgoing(read.id))
        assertEquals(listOf(call), graph.incoming(overload.id))
        assertEquals(listOf(contract), graph.incoming(contract.target))
    }

    @Test
    fun `recursive fields share the declaring type descriptor`() {
        val next = DataObject("next", entry, DataObject.FieldType.NOT_STATIC)
        val head = DataObject("head", entry, DataObject.FieldType.STATIC)
        val container = ClassContainer(owner, fields = listOf(next, head))
        assertEquals(listOf(next, head), container.structure.fields)
        assertEquals(container.structure.descriptor, next.type.descriptor)
    }

    @Test
    fun `invalid ownership duplicates and missing sources are rejected`() {
        assertThrows(IllegalArgumentException::class.java) { ClassContainer(Address("Other"), listOf(read)) }
        val container = ClassContainer(owner, listOf(read))
        assertThrows(IllegalArgumentException::class.java) { CodeGraph(listOf(container, container), emptyList()) }
        assertThrows(IllegalArgumentException::class.java) {
            CodeGraph(listOf(container), listOf(Link(overload.id, read.id, Link.Kind.CALL)))
        }
    }
}
