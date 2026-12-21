package org.example.constellation.core.api.v1.model

/** Method graph from the original analysis, shared by filtered class views. */
data class ExecutionIndex(val types: Map<String, ExecutionType> = emptyMap()) {
    /** Declared methods indexed by their owner and full signature. */
    val declarations: Map<MethodId, MethodBody> by lazy {
        types.flatMap { (owner, type) ->
            type.methods.map { (signature, body) -> MethodId(owner, signature) to body }
        }.toMap()
    }

    /** Invocations retain their symbolic bytecode target, including external targets. */
    val calls: List<MethodCall> by lazy {
        declarations.flatMap { (caller, body) ->
            body.operations.filterIsInstance<ExecutionOperation.Call>()
                .filterNot { it.isReference }
                .map { MethodCall(caller, it.target, it.dispatch) }
        }.distinct()
    }

    /** Declared methods and symbolic targets of calls. */
    val vertices: Set<MethodId> by lazy { declarations.keys + calls.map { it.target } }

    /** Edges from overriding declarations to overridden ancestor declarations. */
    val overrides: List<MethodOverride> by lazy { methodOverrides(this) }
}

data class MethodCall(val caller: MethodId, val target: MethodId, val dispatch: Dispatch)

data class MethodOverride(val overriding: MethodId, val overridden: MethodId)

data class ExecutionType(
    val parent: String?,
    val interfaces: List<String>,
    val isInterface: Boolean,
    val isAbstract: Boolean,
    val staticFields: Set<StaticField>,
    val methods: Map<MethodSignature, MethodBody>,
    val fields: List<FieldDeclaration> = emptyList(),
    val hasKotlinMetadata: Boolean = false,
)

data class FieldDeclaration(val name: String, val type: TypeRef, val isStatic: Boolean)

data class StaticField(val name: String, val type: TypeRef)

data class MethodId(val owner: String, val signature: MethodSignature) {
    fun render(): String = "$owner.${signature.renderFull()}"
}

data class MethodBody(
    val isAbstract: Boolean,
    val isStatic: Boolean,
    val isPrivate: Boolean,
    val isEntryPoint: Boolean,
    val operations: List<ExecutionOperation>,
    val isFinal: Boolean = false,
    val isPackagePrivate: Boolean = false,
)

enum class Dispatch {
    STATIC, SPECIAL, VIRTUAL, INTERFACE;

    val isStatic: Boolean get() = this == STATIC
}

sealed interface ExecutionOperation {
    data class Call(
        val target: MethodId,
        val dispatch: Dispatch,
        /** A method reference records a possible target without invoking it. */
        val isReference: Boolean = false,
    ) : ExecutionOperation
    data class Allocate(val type: String) : ExecutionOperation
    data class StaticAccess(
        val owner: String,
        val field: StaticField,
        val isWrite: Boolean = false,
    ) : ExecutionOperation
}
