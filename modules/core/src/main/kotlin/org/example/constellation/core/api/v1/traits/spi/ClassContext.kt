package org.example.constellation.core.api.v1.traits.spi

import org.example.constellation.core.analyze.RawClassInfo

/**
 * Class-file facts supplied to [ClassTraitProvider] by the analyzer.
 *
 * Class names use JVM internal form, such as `java/lang/String`. Method and field
 * declarations expose JVM descriptors for provider heuristics.
 */
class ClassContext internal constructor(raw: RawClassInfo) {
    /** JVM internal name of the class. */
    val name: String = raw.name
    /** Whether the interface flag is set, including annotation types. */
    val isInterface: Boolean = raw.access and 0x0200 != 0
    /** Whether this type is an annotation type. */
    val isAnnotation: Boolean = raw.access and 0x2000 != 0
    /** Whether the enum access flag is set. */
    val isEnum: Boolean = raw.access and 0x4000 != 0
    /** Whether the class has the JVM synthetic flag. */
    val isSynthetic: Boolean = raw.access and 0x1000 != 0

    /** Records identify themselves by their superclass. */
    val isRecord: Boolean = raw.superName == "java/lang/Record"
    /** Internal name of the direct JVM superclass, if present. */
    val superName: String? = raw.superName
    /** Internal names of directly implemented or extended interfaces. */
    val interfaces: List<String> = raw.interfaces
    /** Names of declared non-synthetic instance fields. */
    val instanceFields: List<String> = raw.instanceFields
    /** Declared non-synthetic static fields. */
    val staticFields: List<StaticFieldDecl> =
        raw.staticFields.map { StaticFieldDecl(it.name, it.descriptor) }

    /** Whether the class’s own nested-class metadata marks it static. */
    val isStaticNested: Boolean = raw.innerSelfAccess and 0x0008 != 0
    /** Declared record component names in class-file order. */
    val recordComponents: List<String> = raw.recordComponents
    /** Declared methods, including synthetic and bridge methods. */
    val methods: List<MethodDecl> = raw.methods.map {
        MethodDecl(
            name = it.name,
            descriptor = it.descriptor,
            isStatic = it.access and 0x0008 != 0,
            isSynthetic = it.access and (0x1000 or 0x0040) != 0, // ACC_SYNTHETIC | ACC_BRIDGE
        )
    }
}
