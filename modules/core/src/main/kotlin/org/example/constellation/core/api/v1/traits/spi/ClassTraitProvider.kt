package org.example.constellation.core.api.v1.traits.spi

import org.example.constellation.core.api.v1.traits.ClassTrait
import org.example.constellation.core.api.v1.traits.TraitId

/**
 * Detects a trait from the bytecode facts exposed by [ClassContext].
 *
 * Implementations must base their result on the supplied context. Register a provider
 * explicitly or expose it through the service loader for discovery.
 */
interface ClassTraitProvider {
    /** Stable ID used both for registration and for the returned trait. */
    val id: TraitId

    /** Human-readable name shown by UIs as-is. */
    val displayName: String

    /** Returns a trait with this provider's [id], or null when [ctx] does not match. */
    fun traitFor(ctx: ClassContext): ClassTrait?
}
