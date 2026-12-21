package org.example.constellation.core.api.v1.query

import org.example.constellation.core.api.v1.model.Relation

/** Ready-made edge predicates. */
object EdgePredicates {

    /** Accepts every edge. */
    fun all(): EdgePredicate = EdgePredicate { true }

    /** Rejects every edge. */
    fun none(): EdgePredicate = EdgePredicate { false }

    /** Accepts edges of any supplied relation type. Passing zero relation types matches no edges. */
    fun types(vararg relations: Relation): EdgePredicate = EdgePredicate { it.type in relations }
}
