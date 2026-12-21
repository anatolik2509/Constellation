package org.example.constellation.core.api.v2.model.data

class DataObject(
    val name: String,
    val type: DataType,
    val fieldType: FieldType
) {
    enum class FieldType {
        STATIC, NOT_STATIC
    }
}