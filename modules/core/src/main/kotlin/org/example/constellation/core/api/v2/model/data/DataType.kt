package org.example.constellation.core.api.v2.model.data

import org.example.constellation.core.api.v2.model.Address

abstract class DataType(val name: String) {
    abstract val descriptor: String
}

/** Resolves by binary class name, even for recursive or external types. */
class ReferenceDataType(val address: Address) : DataType(address.classPath) {
    override val descriptor = "L${name.replace('.', '/')};"
}

class StructureDataType(val address: Address, fields: List<DataObject>) : DataType(address.classPath) {
    val fields = fields.toList()
    override val descriptor = ReferenceDataType(address).descriptor
}

class ArrayDataType(val element: DataType) : DataType("${element.name}[]") {
    override val descriptor = "[${element.descriptor}"
}
