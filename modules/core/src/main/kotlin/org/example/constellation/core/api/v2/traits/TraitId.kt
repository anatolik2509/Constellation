package org.example.constellation.core.api.v2.traits

/** Stable trait identifier. Use an owner prefix such as `constellation.data-model`. */
@JvmInline
value class TraitId(val value: String) {
    override fun toString(): String = value
}
