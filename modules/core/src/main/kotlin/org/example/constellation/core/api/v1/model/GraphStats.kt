package org.example.constellation.core.api.v1.model

/**
 * Diagnostics for the original analysis.
 *
 * @property analyzedClasses Number of distinct included class definitions.
 * @property skippedSynthetic Number of classes excluded by the synthetic flag or
 * the analyzer's generated class naming rule.
 * @property duplicatesSkipped Number of included definitions skipped because an earlier
 * root already supplied the class.
 * @property parseErrors Class files that could be read but failed during scanning.
 * @property sources Requested root paths in input order, including skipped roots.
 */
data class GraphStats(
    val analyzedClasses: Int,
    val skippedSynthetic: Int,
    val duplicatesSkipped: Int,
    val parseErrors: List<ParseError>,
    val sources: List<String>,
)
