package org.example.constellation.core.api.v1.traits.spi

/**
 * A declared static field exposed to trait providers.
 *
 * @property name Field name as stored in the class file.
 * @property descriptor JVM field descriptor, for example `Ljava/lang/String;`.
 */
class StaticFieldDecl(val name: String, val descriptor: String)
