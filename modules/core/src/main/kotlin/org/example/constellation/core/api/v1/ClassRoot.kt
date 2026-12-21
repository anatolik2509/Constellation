package org.example.constellation.core.api.v1

import java.nio.file.Path

/**
 * A directory containing compiled JVM classes and its caller-assigned labels.
 *
 * @property dir Directory searched recursively for `.class` files.
 * @property module Module label recorded on analyzed nodes.
 * @property sourceSet Source set label recorded on analyzed nodes, for example `main` or `test`.
 */
data class ClassRoot(val dir: Path, val module: String, val sourceSet: String)
