package org.example.constellation.core.api.v1

import org.example.constellation.core.api.v1.traits.TraitRegistry

/**
 * Inputs to [ProjectAnalyzer.analyze].
 *
 * @property roots Directories searched in the supplied order.
 * @property registry Providers used to classify analyzed classes. The default registry
 * discovers providers on the classpath in addition to the built-ins.
 */
data class AnalysisRequest(
    val roots: List<ClassRoot>,
    val registry: TraitRegistry = TraitRegistry.discover(),
)
