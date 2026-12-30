package org.example.constellation.core.api.v2.model

/**
 * Classes and interfaces, their declared methods, and direct relationships.
 *
 * Call edges describe bytecode targets aggregated by source class, target class,
 * and dispatch. Their method records include signatures and constructor traits.
 * Analyzer output is sorted for deterministic traversal and serialization.
 * Treat the graph and its supplied collections as a read-only snapshot.
 *
 * @property nodes Classes, interfaces, annotations, and referenced external types.
 * @property edges Directed relationships whose endpoints are identified by [Node.id].
 * @property stats Diagnostics for the original analysis, including after filtering.
 */
data class ClassGraph(
    val nodes: List<Node>,
    val edges: List<Edge>,
    val stats: GraphStats,
) {
    private val nodesById by lazy { nodes.associateBy { it.id } }
    private val outgoingById by lazy { edges.groupBy { it.from } }
    private val incomingById by lazy { edges.groupBy { it.to } }

    /** Returns the node with the given [Node.id], or null if the graph has no such node. */
    fun node(id: String): Node? = nodesById[id]

    /** Returns edges starting at [id] in graph order, or an empty list. */
    fun outgoing(id: String): List<Edge> = outgoingById[id].orEmpty()

    /** Returns edges ending at [id] in graph order, or an empty list. */
    fun incoming(id: String): List<Edge> = incomingById[id].orEmpty()
}
