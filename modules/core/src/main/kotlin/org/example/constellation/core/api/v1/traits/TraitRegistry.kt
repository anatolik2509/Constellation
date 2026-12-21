package org.example.constellation.core.api.v1.traits

import org.example.constellation.core.traits.builtin.DataModelProvider
import org.example.constellation.core.traits.builtin.StaticComponentProvider
import org.example.constellation.core.api.v1.traits.spi.ClassContext
import org.example.constellation.core.api.v1.traits.spi.ClassTraitProvider
import java.util.ServiceLoader

/**
 * Mutable registry of class trait providers, keyed by [TraitId].
 *
 * Configure the registry before passing it to an analysis request. Use [defaults]
 * for built-in providers or [discover] to include classpath providers.
 * Register additional providers explicitly with [register].
 */
class TraitRegistry private constructor() {

    private val providers = LinkedHashMap<TraitId, ClassTraitProvider>()

    /** Registers [provider], replacing the previous provider with the same ID. */
    fun register(provider: ClassTraitProvider) {
        providers[provider.id] = provider
    }

    /** Returns a snapshot of the providers in registration order. */
    fun all(): List<ClassTraitProvider> = providers.values.toList()

    /** Runs all providers for [ctx] and returns matching traits sorted by ID. */
    fun detectAll(ctx: ClassContext): List<ClassTrait> =
        providers.values
            .mapNotNull { it.traitFor(ctx) }
            .sortedBy { it.id.value }

    companion object {
        /** Creates a registry with the built-in [DataModel] and [StaticComponent] providers. */
        fun defaults(): TraitRegistry = TraitRegistry().apply {
            register(DataModelProvider())
            register(StaticComponentProvider())
        }

        /**
         * Registers built-in providers, then loads [ClassTraitProvider] implementations
         * via [ServiceLoader]. For classpath discovery, list implementation class names
         * in `META-INF/services/org.example.constellation.core.api.v1.traits.spi.ClassTraitProvider`.
         */
        fun discover(): TraitRegistry = defaults().apply {
            runCatching { ServiceLoader.load(ClassTraitProvider::class.java) }
                .getOrNull()
                ?.forEach { register(it) }
        }
    }
}
