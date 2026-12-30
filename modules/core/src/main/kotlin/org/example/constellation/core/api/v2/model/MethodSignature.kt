package org.example.constellation.core.api.v2.model

/**
 * JVM method signature expressed with readable types.
 *
 * @property name Method name as stored in the class file, including `<init>` for constructors.
 * @property params Parameter types in declaration order.
 * @property returnType Return type, including [PrimitiveKind.VOID] for constructors and void methods.
 */
data class MethodSignature(
    val name: String,
    val params: List<TypeRef>,
    val returnType: TypeRef,
) {
    /** Renders a short signature such as `zip(String, int[]): int`. */
    fun render(): String =
        "$name(${params.joinToString(", ") { it.render() }}): ${returnType.render()}"

    /** Identity rendering (fully-qualified types) — distinguishes same-name overloads. */
    fun renderFull(): String =
        "$name(${params.joinToString(",") { it.renderFull() }}):${returnType.renderFull()}"

    internal val descriptor: String
        get() = params.joinToString("", "(", ")") { it.descriptor } + returnType.descriptor

    private val TypeRef.descriptor: String
        get() = when (this) {
            is TypeRef.Array -> "[${element.descriptor}"
            is TypeRef.Class -> "L${fqn.replace('.', '/')};"
            is TypeRef.Primitive -> kind.descriptor
        }
}
