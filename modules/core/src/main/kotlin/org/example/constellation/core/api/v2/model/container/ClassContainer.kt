package org.example.constellation.core.api.v2.model.container

import org.example.constellation.core.api.v2.model.Address
import org.example.constellation.core.api.v2.model.data.DataObject
import org.example.constellation.core.api.v2.model.data.StructureDataType
import org.example.constellation.core.api.v2.model.node.MethodNode

class ClassContainer(
    address: Address,
    methods: List<MethodNode> = emptyList(),
    children: List<ClassContainer> = emptyList(),
    fields: List<DataObject> = emptyList(),
) : Container(address, children.toList(), methods.toList()) {
    val structure = StructureDataType(address, fields)

    init {
        require(this.methods.all { it.address == address }) { "Wrong method owner in $address" }
    }
}
