package org.example.constellation.core.api.v2.model

import org.example.constellation.core.api.v2.model.node.MethodId

/** Override relationships are computed only between analyzed declarations. */
internal fun methodOverrides(graph: ExecutionIndex): List<MethodOverride> {
    val ancestorsByType = mutableMapOf<String, Set<String>>()
    fun ancestors(owner: String): Set<String> = ancestorsByType.getOrPut(owner) {
        val visited = linkedSetOf(owner)
        val pending = ArrayDeque(listOf(owner))
        while (pending.isNotEmpty()) {
            val type = graph.types[pending.removeFirst()] ?: continue
            for (parent in listOfNotNull(type.parent) + type.interfaces) {
                if (visited.add(parent)) pending.addLast(parent)
            }
        }
        visited - owner
    }

    fun compatibleReturn(child: TypeRef, parent: TypeRef): Boolean {
        if (child == parent) return true
        return when {
            parent is TypeRef.Class && child !is TypeRef.Primitive && parent.fqn == "java.lang.Object" -> true
            parent is TypeRef.Class && child is TypeRef.Class -> parent.fqn in ancestors(child.fqn)
            parent is TypeRef.Class && child is TypeRef.Array ->
                parent.fqn == "java.lang.Cloneable" || parent.fqn == "java.io.Serializable"
            parent is TypeRef.Array && child is TypeRef.Array -> compatibleReturn(child.element, parent.element)
            else -> false
        }
    }

    val bySignature = graph.types.mapValues { (_, type) ->
        type.methods.entries.groupBy { (signature, _) -> signature.name to signature.params }
    }
    return buildList {
        for ((method, body) in graph.declarations) {
            val signature = method.signature
            if (body.isStatic || body.isPrivate || signature.name.startsWith("<")) continue
            for (ancestor in ancestors(method.owner.classPath)) {
                val candidates = bySignature[ancestor]?.get(signature.name to signature.params) ?: continue
                for ((parent, declaration) in candidates) {
                    if (declaration.isStatic || declaration.isPrivate || declaration.isFinal) continue
                    if (declaration.isPackagePrivate &&
                        ancestor.substringBeforeLast('.', "") != method.owner.classPath.substringBeforeLast('.', "")
                    ) continue
                    if (compatibleReturn(signature.returnType, parent.returnType)) {
                        add(MethodOverride(method, MethodId(ancestor, parent)))
                    }
                }
            }
        }
    }.sortedWith(compareBy({ it.overriding.render() }, { it.overridden.render() }))
}
