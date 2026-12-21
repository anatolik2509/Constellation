package org.example.constellation.core.api.v1.query

import org.example.constellation.core.api.v1.model.Edge

/** An edge filter the consumer composes. */
fun interface EdgePredicate {
    /** Returns true when the predicate accepts [edge]. */
    fun test(edge: Edge): Boolean
}

/** Accepts an edge when both predicates accept it. Evaluates [other] only if this predicate accepts. */
infix fun EdgePredicate.and(other: EdgePredicate): EdgePredicate =
    EdgePredicate { edge -> test(edge) && other.test(edge) }

/** Accepts an edge when either predicate accepts it. Evaluates [other] only if this predicate rejects. */
infix fun EdgePredicate.or(other: EdgePredicate): EdgePredicate =
    EdgePredicate { edge -> test(edge) || other.test(edge) }

/** Accepts exactly the edges rejected by this predicate. */
operator fun EdgePredicate.not(): EdgePredicate = EdgePredicate { edge -> !test(edge) }
