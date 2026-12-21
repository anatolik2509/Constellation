package org.example.constellation.core.api.v1.model

/**
 * A directed relationship between two types.
 *
 * @property from [Node.id] of the calling, extending, or implementing type.
 * @property to [Node.id] of the called type, supertype, or implemented interface.
 * @property type Relationship between the endpoints.
 * @property methods Distinct target method signatures with traits on call edges.
 * Structural edges have an empty list.
 */
data class Edge(
    val from: String,
    val to: String,
    val type: Relation,
    val methods: List<MethodInfo> = emptyList(),
)
