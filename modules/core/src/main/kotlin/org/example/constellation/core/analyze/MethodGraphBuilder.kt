package org.example.constellation.core.analyze

import org.example.constellation.core.api.v2.model.Address
import org.example.constellation.core.api.v2.model.CodeGraph
import org.example.constellation.core.api.v2.model.Link
import org.example.constellation.core.api.v2.model.ScanError
import org.example.constellation.core.api.v2.model.container.ClassContainer
import org.example.constellation.core.api.v2.model.container.PackageContainer
import org.example.constellation.core.api.v2.model.data.ArrayDataType
import org.example.constellation.core.api.v2.model.data.DataObject
import org.example.constellation.core.api.v2.model.data.DataType
import org.example.constellation.core.api.v2.model.data.PrimitiveDataType
import org.example.constellation.core.api.v2.model.data.ReferenceDataType
import org.example.constellation.core.api.v2.model.node.MethodId
import org.example.constellation.core.api.v2.model.node.MethodNode
import org.objectweb.asm.Opcodes
import org.objectweb.asm.Type

internal class MethodGraphBuilder(private val classes: Map<String, RawClassInfo>) {
    private val links = linkedSetOf<Link>()
    private val nested = classes.values.groupBy { info ->
        (info.innerOuterName ?: info.enclosingMethod?.owner)?.takeIf { it in classes }
    }

    fun build(errors: List<ScanError>): CodeGraph {
        val root = Package("")
        for (info in nested[null].orEmpty()) {
            var pkg = root
            for (part in info.name.split('/').dropLast(1)) pkg = pkg.child(part)
            pkg.members.add(container(info))
        }
        return CodeGraph(listOf(root.freeze()), links.toList(), errors)
    }

    private class Package(val name: String) {
        val members = mutableListOf<ClassContainer>()
        private val children = linkedMapOf<String, Package>()

        fun child(part: String) = children.getOrPut(part) {
            Package(if (name.isEmpty()) part else "$name.$part")
        }

        fun freeze(): PackageContainer =
            PackageContainer(Address(name), children.values.map { it.freeze() } + members)
    }

    private fun container(info: RawClassInfo): ClassContainer {
        val owner = address(info.name)
        val ancestors = ancestorsOf(info)
        val methods = info.methods.map { method ->
            val signature = Type.getMethodType(method.descriptor)
            val node = MethodNode(
                owner, method.name,
                if (method.access and Opcodes.ACC_STATIC != 0) MethodNode.MethodType.STATIC
                else MethodNode.MethodType.NON_STATIC,
                signature.argumentTypes.map(::dataType),
                signature.returnType.takeUnless { it.sort == Type.VOID }?.let(::dataType),
            )
            for (op in method.operations) {
                if (op is RawOperation.Call) {
                    val target = MethodId(address(op.owner), op.name, op.descriptor)
                    links.add(Link(node.id, target, Link.Kind.CALL))
                }
            }
            if (method.isVirtual()) {
                for (parent in ancestors) {
                    val declaration = declarations[parent.name]?.get(method.name to method.descriptor) ?: continue
                    if (declaration.access and (Opcodes.ACC_PUBLIC or Opcodes.ACC_PROTECTED) == 0 &&
                        parent.name.substringBeforeLast('/', "") != info.name.substringBeforeLast('/', "")
                    ) continue
                    val kind = if (parent.access and Opcodes.ACC_INTERFACE != 0) Link.Kind.IMPLEMENTATION
                        else Link.Kind.OVERRIDE
                    links.add(Link(node.id, node.id.copy(owner = address(parent.name)), kind))
                }
            }
            node
        }
        val fields = info.executionFields.map {
            DataObject(
                it.name, dataType(Type.getType(it.descriptor)),
                if (it.isStatic) DataObject.FieldType.STATIC else DataObject.FieldType.NOT_STATIC,
            )
        }
        return ClassContainer(owner, methods, nested[info.name].orEmpty().map(::container), fields)
    }

    private fun RawMethod.isVirtual() =
        !name.startsWith('<') && access and (Opcodes.ACC_PRIVATE or Opcodes.ACC_STATIC) == 0

    private val declarations = classes.mapValues { (_, info) ->
        info.methods.filter { it.isVirtual() }.associateBy { it.name to it.descriptor }
    }

    private fun ancestorsOf(info: RawClassInfo): List<RawClassInfo> {
        val visited = mutableSetOf(info.name)
        val result = mutableListOf<RawClassInfo>()
        fun visit(name: String) {
            val parent = classes[name] ?: return
            if (!visited.add(name)) return
            result.add(parent)
            parent.superName?.let(::visit)
            parent.interfaces.forEach(::visit)
        }
        info.superName?.let(::visit)
        info.interfaces.forEach(::visit)
        return result
    }

    private fun address(internalName: String) = Address(internalName.replace('/', '.'))

    private fun dataType(type: Type): DataType = when (type.sort) {
        Type.OBJECT -> ReferenceDataType(address(type.internalName))
        Type.ARRAY -> {
            var result = dataType(type.elementType)
            repeat(type.dimensions) { result = ArrayDataType(result) }
            result
        }
        else -> PrimitiveDataType(PrimitiveDataType.Primitive.entries.single { it.descriptor == type.descriptor })
    }
}
