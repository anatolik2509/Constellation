package org.example.constellation.core.api.v2.model.container

import org.example.constellation.core.api.v2.model.Address

class PackageContainer(
    address: Address,
    children: List<Container> = emptyList(),
) : Container(address, children.toList())
