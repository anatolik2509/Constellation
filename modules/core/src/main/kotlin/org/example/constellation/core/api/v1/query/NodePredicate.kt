package org.example.constellation.core.api.v1.query

import org.example.constellation.core.api.v1.model.Node

/** A node filter the consumer composes; core ships factories and combinators. */
fun interface NodePredicate {
    /** Returns true when the predicate accepts [node]. */
    fun test(node: Node): Boolean
}

/** Accepts a node when both predicates accept it. Evaluates [other] only if this predicate accepts. */
infix fun NodePredicate.and(other: NodePredicate): NodePredicate =
    NodePredicate { node -> test(node) && other.test(node) }

/** Accepts a node when either predicate accepts it. Evaluates [other] only if this predicate rejects. */
infix fun NodePredicate.or(other: NodePredicate): NodePredicate =
    NodePredicate { node -> test(node) || other.test(node) }

/** Accepts exactly the nodes rejected by this predicate. */
operator fun NodePredicate.not(): NodePredicate = NodePredicate { node -> !test(node) }
