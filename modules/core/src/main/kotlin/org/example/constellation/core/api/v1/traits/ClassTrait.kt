package org.example.constellation.core.api.v1.traits

/**
 * A classification attached to a graph node by a provider.
 *
 * Third-party providers can implement this interface and add their own payload.
 * Keep published IDs stable and evolve payloads additively.
 */
interface ClassTrait {
    /** Stable identifier shared by all instances of this trait. */
    val id: TraitId
}
