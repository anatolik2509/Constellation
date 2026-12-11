package org.example.constellation.core.api.optics

import org.example.constellation.core.api.model.CodeGraph

/** Projects an analyzed code graph into a view-specific model. */
fun interface Optics<T> {
    fun transform(graph: CodeGraph): T
}
