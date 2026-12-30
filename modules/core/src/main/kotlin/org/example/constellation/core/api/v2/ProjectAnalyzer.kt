package org.example.constellation.core.api.v2

import org.example.constellation.core.analyze.BytecodeGraphBuilder
import org.example.constellation.core.analyze.ClassFileProvider
import org.example.constellation.core.analyze.ClassScanner
import org.example.constellation.core.analyze.MethodGraphBuilder
import org.example.constellation.core.analyze.RawClassInfo
import org.example.constellation.core.analyze.buildExecutionIndex
import org.example.constellation.core.api.v2.model.AnalyzedGraph
import org.example.constellation.core.api.v2.model.ScanError
import org.example.constellation.core.api.v2.traits.TraitRegistry

/** Reads compiled directories in order. The first readable definition of each class wins. */
class ProjectAnalyzer {
    fun analyze(roots: List<ClassRoot>, registry: TraitRegistry = TraitRegistry.discover()): AnalyzedGraph {
        val scanner = ClassScanner()
        val classes = linkedMapOf<String, RawClassInfo>()
        val origins = mutableMapOf<String, ClassRoot>()
        val errors = mutableListOf<ScanError>()
        val duplicates = mutableMapOf<String, Int>()
        for (entry in ClassFileProvider(roots).entries()) {
            val info = try {
                scanner.scan(entry.bytes)
            } catch (e: RuntimeException) {
                errors.add(ScanError(entry.origin, e.message ?: e.javaClass.simpleName))
                continue
            }
            if (classes.putIfAbsent(info.name, info) == null) origins[info.name] = entry.root
            else duplicates.merge(info.name, 1, Int::plus)
        }
        val execution = buildExecutionIndex(classes.values)
        val (root, links) = MethodGraphBuilder(classes).build(execution)
        val view = BytecodeGraphBuilder().build(
            classes.values, origins, links, registry, roots, errors, duplicates,
        )
        return AnalyzedGraph(listOf(root), links, view, execution)
    }
}
