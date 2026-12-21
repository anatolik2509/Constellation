package org.example.constellation.core.api.v2.model.container

import org.example.constellation.core.api.v2.model.Address
import org.example.constellation.core.api.v2.model.Labels
import org.example.constellation.core.api.v2.model.WithLabels
import org.example.constellation.core.api.v2.model.node.MethodNode

abstract class Container(
    val address: Address,
    val children: List<Container> = emptyList(),
    // COMMENT просто Node
    val methods: List<MethodNode> = emptyList(),
) : WithLabels by Labels() {
    fun allMethods(): Sequence<MethodNode> = sequence {
        yieldAll(methods)
        for (child in children) yieldAll(child.allMethods())
    }
}
