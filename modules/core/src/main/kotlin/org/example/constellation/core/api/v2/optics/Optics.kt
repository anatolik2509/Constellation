package org.example.constellation.core.api.v2.optics

import org.example.constellation.core.api.v2.model.AnalyzedGraph

/** Projects an analyzed code graph into a view-specific model. */
fun interface Optics<T> {
    fun transform(graph: AnalyzedGraph): T
}
