package org.example.constellation.core.api.v1

import org.example.constellation.core.analyze.BytecodeGraphBuilder
import org.example.constellation.core.api.v1.model.CodeGraph

/**
 * Builds a [CodeGraph] from directories of compiled JVM classes.
 *
 * The graph contains direct inheritance, declared methods, and bytecode call targets.
 * A virtual or interface call points to the owner recorded in the bytecode.
 * Referenced types outside the analysis roots appear as external nodes.
 *
 * ```kotlin
 * val graph = ProjectAnalyzer().analyze(
 *     AnalysisRequest(listOf(ClassRoot(classesDir, "app", "main"))),
 * )
 * val calls = graph.outgoing("com.example.Service").filter { it.type.isCall }
 * val constructors = calls.flatMap { it.methods }.filter { it.isConstructor }
 * ```
 */
class ProjectAnalyzer {
    /**
     * Scans [request]'s roots recursively and computes traits for included classes.
     * Missing or non-directory roots are skipped. The first included definition
     * of a class wins when multiple roots contain the same JVM class name.
     * Scan failures for individual classes are recorded in the graph's statistics.
     *
     * @throws java.io.IOException if the analyzer cannot traverse a root or read a class file
     * @throws java.io.UncheckedIOException if traversal fails during directory iteration
     */
    fun analyze(request: AnalysisRequest): CodeGraph = BytecodeGraphBuilder().analyze(request)

    companion object {
        /** Tests the legacy exclusion rule for a slash-separated JVM class name. */
        @Deprecated("Class-name exclusions are an implementation detail of bytecode analysis.")
        fun isExcludedClassName(internal: String): Boolean =
            BytecodeGraphBuilder.isExcludedClassName(internal)
    }
}
