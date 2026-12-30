package org.example.constellation.core.api.v2.model

/** How one class relates to another. */
enum class Relation {
    /** Instance method and constructor calls, including supported method references. */
    CALLS,
    /** `invokestatic` dispatch (and method references to static methods). */
    CALLS_STATIC,
    /** Direct superclass or parent interface. Root inheritance from Object is omitted. */
    EXTENDS,
    /** Direct interface implementation by a class. */
    IMPLEMENTS;

    /** Whether the relationship can carry target method records. */
    val isCall: Boolean get() = this == CALLS || this == CALLS_STATIC
}
