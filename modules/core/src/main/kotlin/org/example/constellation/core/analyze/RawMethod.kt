package org.example.constellation.core.analyze

internal class RawMethod(val name: String, val descriptor: String, val access: Int) {
    val operations = mutableListOf<RawOperation>()
}

internal sealed interface RawOperation {
    data class Call(val owner: String, val name: String, val descriptor: String, val opcode: Int, val reference: Boolean = false) : RawOperation
    data class Allocate(val type: String) : RawOperation
    data class StaticAccess(val owner: String, val name: String, val descriptor: String, val isWrite: Boolean) : RawOperation
}
