package org.example.constellation.core.api.v2.traits

/** A class classified as a value carrier by the built-in provider. */
data class DataModel(
    /** Classification assigned by the provider. */
    val carrier: CarrierKind,
    /** Fields / record components the carrier is built from. */
    val components: List<String>,
) : ClassTrait {
    /** Classification inferred from the class file. */
    enum class CarrierKind {
        /** A class with fields and bean-shaped accessors. */
        JAVA_BEAN,

        /** A class with the expected Kotlin data class member shapes. */
        KOTLIN_DATA_CLASS,

        /** A JVM record with record components. */
        JAVA_RECORD,

        /** A JVM enum class. */
        ENUM,
    }

    override val id: TraitId get() = ID

    companion object {
        /** Stable ID for the DataModel trait. */
        val ID = TraitId("constellation.data-model")
    }
}
