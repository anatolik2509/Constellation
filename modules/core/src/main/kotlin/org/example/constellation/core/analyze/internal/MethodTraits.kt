package org.example.constellation.core.analyze.internal

import org.example.constellation.core.api.v2.model.MethodSignature
import org.example.constellation.core.api.v2.model.MethodTrait
import org.example.constellation.core.api.v2.model.PrimitiveKind
import org.example.constellation.core.api.v2.model.TypeRef
import org.objectweb.asm.Opcodes.ACC_PUBLIC
import org.objectweb.asm.Opcodes.ACC_STATIC

/**
 * Syntactic method classification, computed next to [DescriptorParser] from
 * name, descriptor and declaration access flags. Accessor detection is shape-based: `getX()`/`isX()` with zero params and a non-void return is a
 * getter, `setX(v)` with one param and void return is a setter — regardless
 * of whether a matching field exists (that stricter semantics belongs to
 * the DataModel provider).
 */
internal object MethodTraits {

    fun ofDeclared(name: String, descriptor: String, access: Int): Set<MethodTrait> {
        val traits = sortedSetOf<MethodTrait>()
        traits += shape(name, descriptor)
        if (access and ACC_STATIC != 0) traits += MethodTrait.STATIC
        if (isEntryPoint(name, descriptor, access)) traits += MethodTrait.ENTRY_POINT
        return traits
    }

    fun isEntryPoint(name: String, descriptor: String, access: Int): Boolean =
        name == "main" && descriptor == "([Ljava/lang/String;)V" &&
            access and (ACC_PUBLIC or ACC_STATIC) == (ACC_PUBLIC or ACC_STATIC)

    /** Call records carry the shape traits shared with declarations. */
    fun ofCall(name: String, descriptor: String): Set<MethodTrait> = shape(name, descriptor)

    private fun shape(name: String, descriptor: String): Set<MethodTrait> =
        ofCall(DescriptorParser.parseMethod(name, descriptor))

    fun ofCall(sig: MethodSignature): Set<MethodTrait> {
        val name = sig.name
        val traits = sortedSetOf<MethodTrait>()
        if (name == "<init>") {
            traits += MethodTrait.CONSTRUCTOR
            return traits
        }
        val voidReturn = sig.returnType == TypeRef.Primitive(PrimitiveKind.VOID)
        val boolReturn = sig.returnType == TypeRef.Primitive(PrimitiveKind.BOOLEAN)
        val isGetter = (
            (upperTail(name, "is") != null && boolReturn) ||
                (upperTail(name, "get") != null && !voidReturn)
            ) && sig.params.isEmpty()
        val isSetter = upperTail(name, "set") != null && sig.params.size == 1 && voidReturn
        if (isGetter) traits += MethodTrait.GETTER
        if (isSetter) traits += MethodTrait.SETTER
        return traits
    }

    /** The name minus a JavaBeans prefix; null unless the tail starts uppercase. */
    private fun upperTail(name: String, prefix: String): String? {
        if (!name.startsWith(prefix)) return null
        val tail = name.removePrefix(prefix)
        return tail.takeIf { it.isNotEmpty() && it[0].isUpperCase() }
    }
}
