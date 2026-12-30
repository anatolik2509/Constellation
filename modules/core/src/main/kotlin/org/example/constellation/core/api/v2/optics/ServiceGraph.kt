package org.example.constellation.core.api.v2.optics

import org.example.constellation.core.api.v2.model.node.MethodId
import org.example.constellation.core.api.v2.model.MethodCall

data class ServiceGraph(
    val entries: List<MethodId>,
    val classes: List<ServiceClass>,
    val edges: List<ServiceInteraction>,
    val allocations: List<ServiceAllocation>,
) {
    /** Filters services, their interactions, and the remaining allocation evidence. */
    fun filterClasses(keep: (ServiceClass) -> Boolean): ServiceGraph {
        val selected = classes.filter(keep)
        val names = selected.mapTo(hashSetOf()) { it.name }
        return copy(
            classes = selected,
            edges = edges.filter { it.from in names && it.to in names },
            allocations = allocations.filter { it.createdClass in names },
        )
    }
}

data class ServiceClass(val name: String, val external: Boolean) {
    /** Identifies Java and Kotlin standard-library classes by their package. */
    val standardLibrary: Boolean
        get() = standardLibraryPackages.any { name.startsWith(it) }

    private companion object {
        val standardLibraryPackages = listOf("java.", "javax.", "jdk.", "sun.", "com.sun.", "kotlin.")
    }
}

/** A shortest known chain ending in the method containing the allocation. */
data class ServiceAllocation(val entry: MethodId, val createdClass: String, val chain: List<MethodId>)

/** One directed link per pair of service classes, with the method calls that connect them. */
data class ServiceInteraction(val from: String, val to: String, val calls: List<MethodCall>)
