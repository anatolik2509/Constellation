package org.example.constellation.core.api.v1.traits.spi

/**
 * A declared JVM method exposed to trait providers.
 *
 * @property name JVM method name, including `<init>` and `<clinit>`.
 * @property descriptor JVM descriptor, for example `(Ljava/lang/String;)V`.
 * @property isStatic Whether the method has the static flag.
 * @property isSynthetic Whether the analyzer found the synthetic or bridge flag.
 */
class MethodDecl(
    val name: String,
    val descriptor: String,
    val isStatic: Boolean,
    val isSynthetic: Boolean,
)
