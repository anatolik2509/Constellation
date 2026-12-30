package org.example.constellation.core.api.v2.model

/** Primitive JVM signature types, including [PrimitiveKind.VOID] for a method with no return value. */
enum class PrimitiveKind(val descriptor: String) {
    BOOLEAN("Z"), BYTE("B"), CHAR("C"), SHORT("S"), INT("I"), LONG("J"), FLOAT("F"), DOUBLE("D"), VOID("V")
}
