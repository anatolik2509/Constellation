package org.example.constellation.cli

import org.example.constellation.core.api.v2.ClassRoot
import org.example.constellation.core.api.v2.ProjectAnalyzer
import org.example.constellation.webui.server.ConstellationServer
import java.awt.Desktop
import java.nio.file.Files
import java.nio.file.Path
import kotlin.system.exitProcess

private val usage = """
    Usage: constellation [<classes-dir>... | --project=<dir>]
      --project=<dir>           Gradle or Maven project (default: current directory)
      --build-tool=gradle|maven Select the build tool explicitly
      --include-tests           Also compile and analyze test classes
      --no-build                Use existing compiled classes
      --port=<number>           HTTP port (default: 8080)
      --no-browser              Print the URL without opening the browser
      -h, --help                Show this help
""".trimIndent()

fun main(args: Array<String>) {
    if ("--help" in args || "-h" in args) {
        println(usage)
        return
    }

    val port: Int
    val roots = try {
        val options = args.filter { it.startsWith("-") }
        val allowed = setOf("--project", "--build-tool", "--port", "--include-tests", "--no-build", "--no-browser")
        val values = options.associate { it.substringBefore('=') to it.substringAfter('=', "") }
        for (option in options) {
            val name = option.substringBefore('=')
            require(name in allowed) { "Unknown option: $option. See --help." }
            val takesValue = name in setOf("--project", "--build-tool", "--port")
            require(if (takesValue) values.getValue(name).isNotBlank() else '=' !in option) {
                "Invalid option: $option. See --help."
            }
        }
        require(options.size == values.size) { "Options may be specified only once." }
        port = values["--port"]?.let {
            requireNotNull(it.toIntOrNull()?.takeIf { number -> number in 0..65535 }) {
                "Invalid port '$it'. Use a number from 0 to 65535."
            }
        } ?: 8080

        val explicitDirs = args.filterNot { it.startsWith("-") }
        if (explicitDirs.isEmpty()) {
            ProjectClassRoots.discover(
                Path.of(values["--project"] ?: ".").toAbsolutePath().normalize(),
                values["--build-tool"],
                "--include-tests" in values,
                build = "--no-build" !in values,
            )
        } else {
            require("--project" !in values && "--build-tool" !in values) {
                "Use project options or explicit class directories."
            }
            explicitDirs.map {
                val dir = Path.of(it).toAbsolutePath().normalize()
                require(Files.isDirectory(dir)) { "Class directory does not exist: $dir" }
                rootOf(dir) ?: ClassRoot(dir, module = dir.toString(), sourceSet = "main")
            }.distinct()
        }
    } catch (e: Exception) {
        System.err.println("Constellation: ${e.message}")
        exitProcess(2)
    }

    val graph = ProjectAnalyzer().analyze(roots)
    with(graph.classGraph.stats) {
        println("Analyzed $analyzedClasses classes — ${graph.classGraph.edges.size} relations, ${parseErrors.size} parse errors")
        println("Method graph: ${graph.methods.size} methods, ${graph.links.size} links")
        parseErrors.forEach { println("  parse error: $it") }
    }

    val uri = ConstellationServer(graph, port).start()
    println("Constellation running at $uri")

    if ("--no-browser" !in args) {
        try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(uri)
            }
        } catch (_: Exception) {
            // Best effort only; the URL is printed above.
        }
    }
    Thread.currentThread().join()
}

/** `…/<module>/build/classes/<lang>/<source-set>` → labeled [ClassRoot]. */
private fun rootOf(dir: Path): ClassRoot? {
    val sourceSet = dir.fileName?.toString() ?: return null
    val classesDir = dir.parent?.parent ?: return null // <source-set> → <lang> → classes
    if (classesDir.fileName?.toString() != "classes") return null
    val moduleDir = classesDir.parent?.parent ?: return null // skip `build`, land on the module dir
    return ClassRoot(
        dir,
        module = moduleDir.fileName?.toString() ?: return null,
        sourceSet = sourceSet,
    )
}
