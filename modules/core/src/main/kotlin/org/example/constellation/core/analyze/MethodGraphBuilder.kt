package org.example.constellation.core.analyze

import org.example.constellation.core.api.v2.model.Address
import org.example.constellation.core.api.v2.model.ExecutionIndex
import org.example.constellation.core.api.v2.model.ExecutionOperation
import org.example.constellation.core.api.v2.model.Link
import org.example.constellation.core.api.v2.model.StaticCall
import org.example.constellation.core.api.v2.model.container.ClassContainer
import org.example.constellation.core.api.v2.model.container.PackageContainer
import org.example.constellation.core.api.v2.model.data.ArrayDataType
import org.example.constellation.core.api.v2.model.data.DataObject
import org.example.constellation.core.api.v2.model.data.DataType
import org.example.constellation.core.api.v2.model.data.PrimitiveDataType
import org.example.constellation.core.api.v2.model.data.ReferenceDataType
import org.example.constellation.core.api.v2.model.node.MethodNode
import org.objectweb.asm.Opcodes
import org.objectweb.asm.Type

internal class MethodGraphBuilder(private val classes: Map<String, RawClassInfo>) {
    private val nested = classes.values.groupBy { info ->
        (info.innerOuterName ?: info.enclosingMethod?.owner)?.takeIf { it in classes }
    }

    fun build(execution: ExecutionIndex): Pair<PackageContainer, List<Link>> {
        val links = linkedSetOf<Link>()
        for ((caller, body) in execution.declarations) {
            for (operation in body.operations) {
                if (operation !is ExecutionOperation.Call) continue
                val link = Link(caller, operation.target, Link.Kind.CALL)
                if (operation.dispatch.isStatic) link.addLabel(StaticCall)
                links.add(link)
            }
        }
        // JVM overrides require an exact descriptor. Covariant returns are
        // represented by the bridge method emitted by the compiler.
        for ((child, parent) in execution.overrides) {
            if (child.descriptor != parent.descriptor) continue
            val contract = execution.types.getValue(parent.owner.classPath).isInterface
            links.add(Link(child, parent, if (contract) Link.Kind.IMPLEMENTATION else Link.Kind.OVERRIDE))
        }
        val root = Package("")
        for (info in nested[null].orEmpty()) {
            var pkg = root
            for (part in info.name.split('/').dropLast(1)) pkg = pkg.child(part)
            pkg.members.add(container(info))
        }
        return root.freeze() to links.toList()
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
        val methods = info.methods.map { method ->
            val signature = Type.getMethodType(method.descriptor)
            MethodNode(
                owner, method.name,
                if (method.access and Opcodes.ACC_STATIC != 0) MethodNode.MethodType.STATIC
                else MethodNode.MethodType.NON_STATIC,
                signature.argumentTypes.map(::dataType),
                signature.returnType.takeUnless { it.sort == Type.VOID }?.let(::dataType),
            )
        }
        val fields = info.executionFields.map {
            DataObject(
                it.name, dataType(Type.getType(it.descriptor)),
                if (it.isStatic) DataObject.FieldType.STATIC else DataObject.FieldType.NOT_STATIC,
            )
        }
        return ClassContainer(owner, methods, nested[info.name].orEmpty().map(::container), fields)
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
