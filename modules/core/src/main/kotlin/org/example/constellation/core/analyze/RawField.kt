package org.example.constellation.core.analyze

internal class RawField(val name: String, val descriptor: String)

internal data class RawFieldDeclaration(val name: String, val descriptor: String, val isStatic: Boolean)
