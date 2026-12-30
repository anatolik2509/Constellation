package org.example.constellation.core.api.v2.model

import org.example.constellation.core.api.v2.model.node.MethodId

/** Caller to callee, overriding method to superclass, or implementation to interface. */
data class Link(val source: MethodId, val target: MethodId, val kind: Kind) : WithLabels by Labels() {
    enum class Kind {
        CALL, OVERRIDE, IMPLEMENTATION
    }
}

/** invokestatic or a reference to a static method, including external targets. */
object StaticCall : Label("STATIC")
