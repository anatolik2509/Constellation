package org.example.constellation.core.api.v1.model

/** Structural kind of a graph node. */
enum class ClassKind {
    /** Ordinary class, including records. Also used for unresolved external types. */
    CLASS,

    /** JVM interface. */
    INTERFACE,

    /** JVM annotation type. */
    ANNOTATION,

    /** JVM enum class. */
    ENUM,
}
