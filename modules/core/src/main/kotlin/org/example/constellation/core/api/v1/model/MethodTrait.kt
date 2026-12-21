package org.example.constellation.core.api.v1.model

/**
 * Syntactic traits of a method, computed by the analyzer from name, descriptor
 * and access flags. Declared methods may carry any of these; call records
 * carry shape-based traits. Static dispatch is represented by [Relation.CALLS_STATIC].
 */
enum class MethodTrait {
    /** A static method declaration. */
    STATIC,

    /** A constructor declaration or call target, including constructor references. */
    CONSTRUCTOR,

    /** A parameterless non-void `getX` method or a parameterless boolean `isX` method. */
    GETTER,

    /** A `setX` method with one parameter and a void return. */
    SETTER,

    /** A public static JVM launcher method with signature `void main(String[])`. */
    ENTRY_POINT,
}
