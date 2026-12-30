package org.example.constellation.core.api.v2.model.node

import org.example.constellation.core.analyze.internal.DescriptorParser
import org.example.constellation.core.api.v2.model.Address
import org.example.constellation.core.api.v2.model.MethodSignature
import org.example.constellation.core.api.v2.model.data.DataType

class MethodNode(
    address: Address,
    val methodName: String,
    val methodType: MethodType,
    args: List<DataType>,
    /** null represents JVM void. */
    // COMMENT пусть будет отдельный DataType для void
    val returnType: DataType? = null,
) : Node(address) {
    val args = args.toList()
    val id = MethodId(
        address,
        methodName,
        this.args.joinToString("", "(", ")") { it.descriptor } + (returnType?.descriptor ?: "V"),
    )

    enum class MethodType {
        STATIC, NON_STATIC
    }
}

data class MethodId(val owner: Address, val name: String, val descriptor: String) {
    internal constructor(owner: String, signature: MethodSignature) :
        this(Address(owner), signature.name, signature.descriptor)

    val signature: MethodSignature by lazy { DescriptorParser.parseMethod(name, descriptor) }
    fun render(): String = "${owner.classPath}.${signature.renderFull()}"
}
