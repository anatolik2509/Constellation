package org.example.constellation.core.api.v2.model.node

import org.example.constellation.core.api.v2.model.Address
import org.example.constellation.core.api.v2.model.Labels
import org.example.constellation.core.api.v2.model.WithLabels

abstract class Node(
    val address: Address
) : WithLabels by Labels()
