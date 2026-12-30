package org.example.constellation.core.api.v2.query

import org.example.constellation.core.api.v2.model.ClassGraph
import org.example.constellation.core.api.v2.model.Edge
import org.example.constellation.core.api.v2.model.MethodInfo
import org.example.constellation.core.api.v2.model.Node

/**
 * Returns a graph containing nodes accepted by [nodes] and edges accepted by
 * [edges] whose endpoints both survive. External nodes without surviving
 * edges are removed. Relative ordering and the original analysis statistics are preserved.
 */
fun ClassGraph.filter(
    nodes: NodePredicate = NodePredicates.all(),
    edges: EdgePredicate = EdgePredicates.all(),
): ClassGraph {
    val keptNodes = this.nodes.filter(nodes::test)
    val keptIds = keptNodes.asSequence().map { it.id }.toHashSet()
    val keptEdges = this.edges.filter { edge ->
        edges.test(edge) && edge.from in keptIds && edge.to in keptIds
    }
    return pruneOrphanExternals(keptNodes, keptEdges)
}

/**
 * Returns a graph with call records accepted by [keep]. Call edges emptied by
 * the filter and external nodes left without edges are removed. Structural edges
 * and analysis statistics are preserved.
 *
 * Use `filterCalls { !it.isConstructor }` to hide constructor calls.
 */
fun ClassGraph.filterCalls(keep: (MethodInfo) -> Boolean): ClassGraph {
    val trimmed = edges.map { edge ->
        if (!edge.type.isCall) edge else edge.copy(methods = edge.methods.filter(keep))
    }
    return pruneOrphanExternals(nodes, trimmed.filter { !it.type.isCall || it.methods.isNotEmpty() })
}

private fun ClassGraph.pruneOrphanExternals(nodes: List<Node>, edges: List<Edge>): ClassGraph {
    val withDegree = edges.asSequence().flatMap { sequenceOf(it.from, it.to) }.toHashSet()
    val finalNodes = nodes.filter { !it.isExternal || it.id in withDegree }
    return copy(nodes = finalNodes, edges = edges)
}
