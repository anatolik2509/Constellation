package org.example.constellation.core.api.v2.model

/**
 * Whether a type definition came from an analysis root or was inferred from a reference.
 */
sealed interface ClassOrigin {
    /**
     * Definition supplied by an analysis root.
     *
     * @property module Module label supplied by the caller.
     * @property sourceSet Source set label supplied by the caller.
     */
    data class Project(val module: String, val sourceSet: String) : ClassOrigin
    /** Referenced type without an included definition. */
    data object External : ClassOrigin
}
