package org.example.constellation.core.api.v2.traits

/** A class classified as a singleton, static nested class, or static member holder. */
data class StaticComponent(
    /** Classification assigned by the provider. */
    val carrier: CarrierKind,
) : ClassTrait {
    /** Classification inferred from the class file. */
    enum class CarrierKind {
        /** A class with a static INSTANCE field of its own type. */
        OBJECT,

        /** A class declared static in its JVM nested-class metadata. */
        STATIC_NESTED,

        /** A class whose relevant members are static apart from constructors. */
        STATIC_HOLDER,
    }

    override val id: TraitId get() = ID

    companion object {
        /** Stable ID for the StaticComponent trait. */
        val ID = TraitId("constellation.static-component")
    }
}
