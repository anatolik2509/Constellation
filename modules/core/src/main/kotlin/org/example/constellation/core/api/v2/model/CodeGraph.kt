package org.example.constellation.core.api.v2.model

import org.example.constellation.core.api.v2.model.container.Container
import org.example.constellation.core.api.v2.model.node.MethodId
import org.example.constellation.core.api.v2.model.node.MethodNode

data class ScanError(val path: String, val message: String)

open class CodeGraph(
    roots: List<Container>,
    links: List<Link>,
    errors: List<ScanError> = emptyList(),
) {
    val errors = errors.toList()
    val roots = roots.toList()
    val links = links.toList()
    val methods = buildMap<MethodId, MethodNode> {
        for (root in roots) for (method in root.allMethods()) {
            require(put(method.id, method) == null) { "Duplicate method ${method.id}" }
        }
    }

    init {
        // Targets may belong to libraries outside the analyzed roots.
        for (link in this.links) require(link.source in methods) { "Unknown source ${link.source}" }
    }

    private val outgoing = this.links.groupBy { it.source }
    private val incoming = this.links.groupBy { it.target }

    fun outgoing(id: MethodId): List<Link> = outgoing[id].orEmpty()
    fun incoming(id: MethodId): List<Link> = incoming[id].orEmpty()
}

/** Method graph plus the class projection and execution details from the same scan. */
class AnalyzedGraph(
    roots: List<Container>,
    links: List<Link>,
    val classGraph: ClassGraph,
    val execution: ExecutionIndex,
) : CodeGraph(roots, links, classGraph.stats.parseErrors)
