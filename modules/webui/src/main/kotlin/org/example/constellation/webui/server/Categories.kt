package org.example.constellation.webui.server

import org.example.constellation.core.api.v2.model.ClassKind
import org.example.constellation.core.api.v2.model.Node
import org.example.constellation.core.api.v2.traits.DataModel
import org.example.constellation.core.api.v2.query.NodePredicate
import org.example.constellation.core.api.v2.query.NodePredicates
import org.example.constellation.core.api.v2.query.and
import org.example.constellation.core.api.v2.query.not

/**
 * The UI's category palette: display categories mapped to core predicates.
 * [of] checks origin first, then Enum, Data, and the remaining kinds.
 * New providers surface
 * generically through `traits` on nodes and the meta trait catalog.
 */
object Categories {

    data class Entry(val id: String, val predicate: () -> NodePredicate)

    val entries: List<Entry> = listOf(
        Entry("EXTERNAL") { NodePredicates.external() },
        Entry("TEST") { NodePredicates.sourceSet("test") },
        Entry("ENUM") { NodePredicates.kind(ClassKind.ENUM) },
        Entry("DATA") { NodePredicates.hasTrait(DataModel.ID) },
        Entry("CLASS") { NodePredicates.kind(ClassKind.CLASS) and !NodePredicates.hasTrait(DataModel.ID) },
        Entry("INTERFACE") { NodePredicates.kind(ClassKind.INTERFACE) },
        Entry("ANNOTATION") { NodePredicates.kind(ClassKind.ANNOTATION) },
    )

    fun of(node: Node): String =
        entries.firstOrNull { it.predicate().test(node) }?.id ?: "CLASS"

    /** Categories are mutually exclusive labels: a node matches iff [of] returns one of [ids]. */
    fun predicateFor(ids: Collection<String>): NodePredicate? =
        if (ids.isEmpty()) null else NodePredicate { node -> of(node) in ids }
}
