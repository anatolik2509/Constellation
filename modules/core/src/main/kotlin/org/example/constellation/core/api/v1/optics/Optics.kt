package org.example.constellation.core.api.v1.optics

import org.example.constellation.core.api.v1.model.CodeGraph

/** Projects an analyzed code graph into a view-specific model. */
fun interface Optics<T> {
    fun transform(graph: CodeGraph): T
}
