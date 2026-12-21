package org.example.constellation.core.analyze

import org.example.constellation.core.analyze.internal.DescriptorParser
import org.example.constellation.core.analyze.internal.MethodTraits
import org.example.constellation.core.api.v1.model.*
import org.example.constellation.core.util.Names
import org.objectweb.asm.Opcodes.*

internal fun buildExecutionIndex(classes: Collection<RawClassInfo>): ExecutionIndex =
    ExecutionIndex(classes.associate { type ->
        Names.toDotName(type.name) to ExecutionType(
            parent = type.superName?.let(Names::toDotName),
            interfaces = type.interfaces.map(Names::toDotName),
            isInterface = type.access and ACC_INTERFACE != 0,
            isAbstract = type.access and ACC_ABSTRACT != 0,
            staticFields = type.executionFields.filter { it.isStatic }.map { staticField(it.name, it.descriptor) }.toSet(),
            hasKotlinMetadata = type.hasKotlinMetadata,
            fields = type.executionFields.map {
                FieldDeclaration(it.name, fieldType(it.descriptor), it.isStatic)
            },
            methods = type.methods.associate { method ->
                DescriptorParser.parseMethod(method.name, method.descriptor) to MethodBody(
                    isAbstract = method.access and ACC_ABSTRACT != 0,
                    isStatic = method.access and ACC_STATIC != 0,
                    isPrivate = method.access and ACC_PRIVATE != 0,
                    isEntryPoint = MethodTraits.isEntryPoint(method.name, method.descriptor, method.access),
                    isFinal = method.access and ACC_FINAL != 0,
                    isPackagePrivate = method.access and (ACC_PUBLIC or ACC_PROTECTED or ACC_PRIVATE) == 0,
                    operations = method.operations.map { operation ->
                        when (operation) {
                            is RawOperation.Allocate -> ExecutionOperation.Allocate(Names.toDotName(operation.type))
                            is RawOperation.StaticAccess -> ExecutionOperation.StaticAccess(
                                Names.toDotName(operation.owner), staticField(operation.name, operation.descriptor), operation.isWrite,
                            )
                            is RawOperation.Call -> ExecutionOperation.Call(
                                MethodId(Names.toDotName(operation.owner), DescriptorParser.parseMethod(
                                    operation.name, operation.descriptor,
                                )),
                                when (operation.opcode) {
                                    INVOKESTATIC -> Dispatch.STATIC
                                    INVOKESPECIAL -> Dispatch.SPECIAL
                                    INVOKEINTERFACE -> Dispatch.INTERFACE
                                    else -> Dispatch.VIRTUAL
                                },
                                isReference = operation.reference,
                            )
                        }
                    },
                )
            },
        )
    })

private fun staticField(name: String, descriptor: String): StaticField =
    StaticField(name, fieldType(descriptor))

private fun fieldType(descriptor: String): TypeRef =
    DescriptorParser.parseMethod("", "()$descriptor").returnType
