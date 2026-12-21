package org.example.constellation.core.api.v2.model.data

class PrimitiveDataType(
    name: String,
    val type: Primitive
) : DataType(name) {
    constructor(type: Primitive) : this(type.name.lowercase(), type)

    override val descriptor = type.descriptor

    enum class Primitive(val descriptor: String) {
        BYTE("B"), SHORT("S"), INT("I"), LONG("J"),
        FLOAT("F"), DOUBLE("D"), BOOLEAN("Z"), CHAR("C")
    }
}
