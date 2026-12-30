package org.example.constellation.cli

import com.fasterxml.jackson.databind.ObjectMapper
import org.example.constellation.core.api.v2.ClassRoot
import org.w3c.dom.Element
import java.nio.file.Files
import java.nio.file.Path
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

/** Resolves project compilation outputs without applying a Constellation plugin. */
internal object ProjectClassRoots {
    fun discover(project: Path, buildTool: String?, includeTests: Boolean, build: Boolean): List<ClassRoot> {
        require(Files.isDirectory(project)) { "Project directory does not exist: $project" }
        val tool = buildTool ?: detect(project)
        val temp = Files.createTempDirectory("constellation-class-roots-")
        try {
            val roots = when (tool) {
                "gradle" -> gradleRoots(project, temp, includeTests, build)
                "maven" -> mavenRoots(project, temp, includeTests, build)
                else -> error("Unknown build tool '$tool'. Use gradle or maven.")
            }
            return roots.filter {
                val selected = it.sourceSet == "main" || (includeTests && it.sourceSet == "test")
                selected && Files.isDirectory(it.dir)
            }
                .distinct()
                .also { check(it.isNotEmpty()) { "No compiled class directories found in $project. Build the project first." } }
        } finally {
            temp.toFile().deleteRecursively()
        }
    }

    private fun detect(project: Path): String {
        val gradle = listOf("settings.gradle", "settings.gradle.kts", "build.gradle", "build.gradle.kts")
            .any { Files.isRegularFile(project.resolve(it)) }
        val maven = Files.isRegularFile(project.resolve("pom.xml"))
        return when {
            gradle && maven -> error("Both Gradle and Maven were detected. Pass --build-tool=gradle or --build-tool=maven.")
            gradle -> "gradle"
            maven -> "maven"
            else -> error("No Gradle build or Maven pom.xml found in $project.")
        }
    }

    private fun gradleRoots(project: Path, temp: Path, includeTests: Boolean, build: Boolean): List<ClassRoot> {
        val script = temp.resolve("class-roots.gradle")
        checkNotNull(javaClass.getResourceAsStream("/cli/gradle-class-roots.gradle")).use {
            Files.copy(it, script)
        }
        val output = temp.resolve("roots.json")
        runBuild(
            project, "gradlew", "gradle", "--quiet", "--no-configuration-cache", "--no-configure-on-demand",
            "--init-script", script.toString(), "-Dconstellation.classRootsFile=$output",
            "-Dconstellation.compile=$build", "-Dconstellation.includeTests=$includeTests",
            ":constellationExportClassRoots",
        )
        return ObjectMapper().readTree(output.toFile()).map { entry ->
            ClassRoot(
                Path.of(entry.required("directory").asText()),
                entry.required("module").asText(),
                entry.required("sourceSet").asText(),
            )
        }
    }

    private fun mavenRoots(project: Path, temp: Path, includeTests: Boolean, build: Boolean): List<ClassRoot> {
        val output = temp.resolve("effective-pom.xml")
        val goals = buildList {
            if (build) add(if (includeTests) "test-compile" else "compile")
            add("help:effective-pom")
        }
        runBuild(project, "mvnw", "mvn", "--batch-mode", "--quiet", *goals.toTypedArray(), "-Doutput=$output")
        return readEffectivePom(output)
    }

    fun readEffectivePom(output: Path): List<ClassRoot> {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
            setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "")
            setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "")
        }
        val root = factory.newDocumentBuilder().parse(output.toFile()).documentElement
        val projects = if (root.localName == "project") listOf(root) else root.children("project")
        return projects.flatMap { model ->
            if (model.value("packaging") == "pom") return@flatMap emptyList()
            val build = model.children("build").singleOrNull() ?: return@flatMap emptyList()
            val module = listOfNotNull(model.value("groupId"), model.value("artifactId")).joinToString(":")
            listOf("outputDirectory" to "main", "testOutputDirectory" to "test").mapNotNull { (tag, sourceSet) ->
                build.value(tag)?.let { path -> ClassRoot(Path.of(path), module, sourceSet) }
            }
        }
    }

    private fun Element.children(name: String): List<Element> =
        (0 until childNodes.length).mapNotNull { childNodes.item(it) as? Element }
            .filter { it.localName == name }

    private fun Element.value(name: String): String? =
        children(name).singleOrNull()?.textContent?.trim()?.takeIf { it.isNotEmpty() }

    private fun runBuild(project: Path, wrapper: String, executable: String, vararg args: String) {
        val wrapperPath = project.resolve(wrapper)
        val launcher = if (Files.isRegularFile(wrapperPath)) listOf("sh", wrapperPath.toString()) else listOf(executable)
        val process = ProcessBuilder(launcher + args).directory(project.toFile()).inheritIO().start()
        val status = process.waitFor()
        check(status == 0) { "$executable failed while preparing compilation outputs (exit $status)." }
    }
}
