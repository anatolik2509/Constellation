package org.example.constellation.cli

import com.fasterxml.jackson.databind.ObjectMapper
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration
import java.util.concurrent.TimeUnit

/** Exercise the packaged CLI against real builds without applying a plugin. */
class CliIntegrationTest {
    @TempDir
    lateinit var project: Path

    private fun write(path: String, text: String) {
        val file = project.resolve(path)
        Files.createDirectories(file.parent)
        Files.writeString(file, text.trimIndent())
    }

    @Test
    fun gradle() {
        val root = Path.of(System.getProperty("cli.root"))
        for (file in listOf("gradlew", "gradle/wrapper/gradle-wrapper.jar", "gradle/wrapper/gradle-wrapper.properties")) {
            val dest = project.resolve(file)
            Files.createDirectories(dest.parent)
            Files.copy(root.resolve(file), dest)
        }
        write("settings.gradle", "rootProject.name = 'demo'\ninclude 'app', 'lib'")
        write("build.gradle", """
            subprojects { apply plugin: 'java' }
            project(':app') { dependencies { implementation project(':lib') } }
        """)
        exercise(":app", ":lib")
    }

    @Test
    fun maven() {
        assumeTrue(System.getenv("PATH").split(':').any { Files.isExecutable(Path.of(it, "mvn")) }, "mvn missing")
        val coords = "<groupId>demo</groupId><artifactId>parent</artifactId><version>1</version>"
        write("pom.xml", """
            <project><modelVersion>4.0.0</modelVersion>$coords<packaging>pom</packaging>
              <modules><module>lib</module><module>app</module></modules>
              <properties><maven.compiler.release>21</maven.compiler.release></properties>
              <build><plugins>
                <plugin><artifactId>maven-resources-plugin</artifactId><version>3.3.1</version></plugin>
                <plugin><artifactId>maven-compiler-plugin</artifactId><version>3.13.0</version></plugin>
                <plugin><artifactId>maven-help-plugin</artifactId><version>3.6.0</version></plugin>
              </plugins></build>
            </project>
        """)
        val dependency = """
            <dependencies><dependency><groupId>demo</groupId><artifactId>lib</artifactId>
            <version>1</version></dependency></dependencies>
        """
        for (module in listOf("app", "lib")) {
            write("$module/pom.xml", """
                <project><modelVersion>4.0.0</modelVersion><parent>$coords</parent>
                  <artifactId>$module</artifactId>
                  ${if (module == "app") dependency else ""}
                </project>
            """)
        }
        exercise("demo:app", "demo:lib")
    }

    private fun exercise(app: String, lib: String) {
        write("lib/src/main/java/demo/Worker.java", "package demo; public class Worker { public void run() {} }")
        write("app/src/main/java/demo/Main.java", """
            package demo;
            public class Main { public static void main(String[] args) { new Worker().run(); } }
        """)
        write("app/src/test/java/demo/MainTest.java", "package demo; public class MainTest {}")
        serve("--include-tests") { fetch ->
            assertTrue(fetch("/").contains("<html"))
            val mapper = ObjectMapper()
            val meta = mapper.readTree(fetch("/api/meta"))
            assertEquals(3, meta["analyzedClasses"].asInt(), meta.toString())
            assertTrue(meta["parseErrors"].isEmpty)
            val graph = mapper.readTree(fetch("/api/graph"))
            val nodes = graph["nodes"].associateBy { it["id"].asText() }
            assertEquals(app, nodes.getValue("demo.Main")["origin"]["module"].asText())
            assertEquals(lib, nodes.getValue("demo.Worker")["origin"]["module"].asText())
            assertEquals("test", nodes.getValue("demo.MainTest")["origin"]["sourceSet"].asText())
            assertTrue(graph["edges"].any {
                it["from"].asText() == "demo.Main" && it["to"].asText() == "demo.Worker" &&
                    it["methods"].any { method -> method["name"].asText() == "run" }
            })
            val methods = mapper.readTree(fetch("/api/methods"))
            assertTrue(methods["links"].any {
                it["kind"].asText() == "CALL" && it["source"]["owner"].asText() == "demo.Main" &&
                    it["source"]["name"].asText() == "main" && it["target"]["owner"].asText() == "demo.Worker" &&
                    it["target"]["name"].asText() == "run" && it["target"]["descriptor"].asText() == "()V"
            })
            val service = mapper.readTree(fetch("/api/optics/service"))
            assertEquals("demo.Main", service["entries"].single()["owner"].asText())
            assertTrue(service["classes"].any { it["name"].asText() == "demo.Worker" })
        }
        write("app/src/main/java/demo/Main.java", "invalid source to detect accidental recompilation")
        serve("--no-build") { fetch ->
            assertEquals(2, ObjectMapper().readTree(fetch("/api/meta"))["analyzedClasses"].asInt())
        }
    }

    private fun serve(option: String, checkApi: ((String) -> String) -> Unit) {
        val log = project.resolve("cli.log")
        val java = Path.of(System.getProperty("java.home"), "bin", "java")
        val process = ProcessBuilder(
            java.toString(), "-jar", System.getProperty("cli.jar"),
            "--project=$project", "--port=0", "--no-browser", option,
        ).redirectErrorStream(true).redirectOutput(log.toFile()).start()
        try {
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(120)
            val pattern = Regex("Constellation running at (http://127[.]0[.]0[.]1:[0-9]+/)")
            var match = pattern.find(Files.readString(log))
            while (match == null && process.isAlive && System.nanoTime() < deadline) {
                Thread.sleep(100)
                match = pattern.find(Files.readString(log))
            }
            val base = URI.create(checkNotNull(match) { Files.readString(log) }.groupValues[1])
            HttpClient.newHttpClient().use { client ->
                checkApi { path ->
                    val request = HttpRequest.newBuilder(base.resolve(path)).timeout(Duration.ofSeconds(10)).build()
                    val response = client.send(request, HttpResponse.BodyHandlers.ofString())
                    assertEquals(200, response.statusCode(), response.body())
                    response.body()
                }
            }
        } finally {
            process.destroy()
            if (!process.waitFor(5, TimeUnit.SECONDS)) process.destroyForcibly().waitFor()
        }
    }
}
