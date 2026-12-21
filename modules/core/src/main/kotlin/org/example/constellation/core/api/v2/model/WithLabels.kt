package org.example.constellation.core.api.v2.model

interface WithLabels {
    fun getLabels(): List<Label>
    fun addLabel(label: Label)
}

internal class Labels : WithLabels {
    private val values = mutableListOf<Label>()

    override fun getLabels(): List<Label> = values.toList()

    override fun addLabel(label: Label) {
        values.add(label)
    }
}
