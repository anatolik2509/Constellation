package org.example.constellation.core.api.v2.query

import org.example.constellation.core.api.v2.model.ClassKind
import org.example.constellation.core.api.v2.model.ClassOrigin
import org.example.constellation.core.api.v2.model.Node
import org.example.constellation.core.api.v2.traits.TraitId
import org.example.constellation.core.query.PackageMatcher

/**
 * Ready-made node predicates. Combine them with `and`, `or`, and `not`.
 *
 * For example, `NodePredicates.module("app") and NodePredicates.sourceSet("main")`
 * selects the production classes of one module.
 */
object NodePredicates {

    /** Accepts every node. */
    fun all(): NodePredicate = NodePredicate { true }

    /** Rejects every node. */
    fun none(): NodePredicate = NodePredicate { false }

    /** Accepts any supplied structural kind. Passing zero kinds matches no nodes. */
    fun kind(vararg kinds: ClassKind): NodePredicate = NodePredicate { it.kind in kinds }

    /** Accepts nodes whose type definitions are external to the analyzed graph. */
    fun external(): NodePredicate = NodePredicate { it.isExternal }

    /** Accepts project nodes whose source set label equals [name]. */
    fun sourceSet(name: String): NodePredicate = NodePredicate {
        val origin = it.origin
        origin is ClassOrigin.Project && origin.sourceSet == name
    }

    /** Accepts project nodes with any of the supplied module labels. */
    fun module(vararg names: String): NodePredicate = NodePredicate {
        val origin = it.origin
        origin is ClassOrigin.Project && origin.module in names
    }

    /** Accepts nodes carrying the trait with the given [id]. */
    fun hasTrait(id: TraitId): NodePredicate = NodePredicate { node ->
        node.traits.any { it.id == id }
    }

    /** Accepts nodes carrying at least one of [ids]. An empty collection matches none. */
    fun hasAnyTrait(ids: Collection<TraitId>): NodePredicate = NodePredicate { node ->
        ids.any { id -> node.traits.any { it.id == id } }
    }

    /**
     * Accepts nodes in any matching package or its subpackages.
     * `com.example` and `com.example.*` both match `com.example.service`.
     * A wildcard inside a segment matches characters up to a dot. An empty
     * pattern matches the default package. Passing zero patterns matches no nodes.
     */
    fun inPackage(vararg patterns: String): NodePredicate = NodePredicate { node ->
        patterns.any { PackageMatcher.matches(it, node.pkg) }
    }

    /** Accepts nodes outside every package pattern in [patterns]. See [inPackage]. */
    fun notInPackage(vararg patterns: String): NodePredicate = NodePredicate { node ->
        patterns.none { PackageMatcher.matches(it, node.pkg) }
    }
}
