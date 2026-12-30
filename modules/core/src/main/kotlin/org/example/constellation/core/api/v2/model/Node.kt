package org.example.constellation.core.api.v2.model

import org.example.constellation.core.api.v2.traits.ClassTrait

/**
 * A class, interface, annotation, or referenced external type in the code graph.
 */
data class Node(
    /** Dot-separated name, e.g. `com.foo.Bar` (nested classes keep `$`). */
    val id: String,
    /** Structural classification. External placeholders use [ClassKind.CLASS]. */
    val kind: ClassKind,
    /** Where the analyzed definition came from. */
    val origin: ClassOrigin,
    /** Package part of [id]; empty string for the default package. */
    val pkg: String,
    /** Last `$`- or `.`-segment of [id]. */
    val simpleName: String,
    /** Source file name if known; null for external classes. */
    val sourceFile: String? = null,
    /** Declared methods with their traits, sorted by signature. External nodes have none. */
    val declaredMethods: List<MethodInfo> = emptyList(),
    /** Provider-assigned traits (e.g. DataModel), sorted by id. */
    val traits: List<ClassTrait> = emptyList(),
) {
    /** Whether this node represents a referenced type without an analyzed definition. */
    val isExternal: Boolean get() = origin == ClassOrigin.External
}
