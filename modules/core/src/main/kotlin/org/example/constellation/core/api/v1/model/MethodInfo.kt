package org.example.constellation.core.api.v1.model

/**
 * A declared method or an aggregated call target.
 *
 * @property signature Name, parameter types, and return type.
 * @property traits Classifications computed from the method's shape and declaration flags.
 */
data class MethodInfo(
    val signature: MethodSignature,
    val traits: Set<MethodTrait> = emptySet(),
) {
    /** Whether [traits] includes [MethodTrait.CONSTRUCTOR]. */
    val isConstructor: Boolean get() = MethodTrait.CONSTRUCTOR in traits

    /** Returns the signature in short display form. */
    fun render(): String = signature.render()
}
