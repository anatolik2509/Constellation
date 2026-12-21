package org.example.constellation.core.api.v2

import org.example.constellation.core.analyze.ClassFileProvider
import org.example.constellation.core.analyze.ClassScanner
import org.example.constellation.core.analyze.MethodGraphBuilder
import org.example.constellation.core.analyze.RawClassInfo
import org.example.constellation.core.api.v2.model.CodeGraph
import org.example.constellation.core.api.v2.model.ScanError

typealias ClassRoot = org.example.constellation.core.api.v1.ClassRoot

/** Reads compiled directories in order. The first readable definition of each class wins. */
class ProjectAnalyzer {
    fun analyze(roots: List<ClassRoot>): CodeGraph {
        val scanner = ClassScanner()
        val classes = linkedMapOf<String, RawClassInfo>()
        val errors = mutableListOf<ScanError>()
        for (entry in ClassFileProvider(roots).entries()) {
            val info = try {
                scanner.scan(entry.bytes)
            } catch (e: RuntimeException) {
                errors.add(ScanError(entry.origin, e.message ?: e.javaClass.simpleName))
                continue
            }
            classes.putIfAbsent(info.name, info)
        }
        return MethodGraphBuilder(classes).build(errors)
    }
}
