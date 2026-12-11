package org.example.constellation.core.api.traits

/** Stable trait identifier. Use an owner prefix such as `constellation.data-model`. */
@JvmInline
value class TraitId(val value: String) {
    override fun toString(): String = value
}
