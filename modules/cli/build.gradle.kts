plugins {
    kotlin("jvm")
    application
}

repositories {
    mavenCentral()
}

dependencies {
    testImplementation(platform("org.junit:junit-bom:6.0.0"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")

    implementation(project(":core"))
    implementation(project(":webui"))
    implementation("com.fasterxml.jackson.core:jackson-databind:2.22.3")
}

kotlin {
    jvmToolchain(21)
}

application {
    applicationName = "constellation"
    mainClass = "org.example.constellation.cli.MainKt"
}

val runtimeClasspath = configurations.runtimeClasspath
val standaloneJar = tasks.register<Jar>("standaloneJar") {
    archiveFileName = "constellation.jar"
    manifest.attributes("Main-Class" to application.mainClass.get(), "Multi-Release" to "true")
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    from(sourceSets.main.get().output)
    dependsOn(runtimeClasspath)
    from({ runtimeClasspath.get().map { zipTree(it) } })
    exclude("module-info.class", "META-INF/versions/*/module-info.class")
    exclude("META-INF/*.SF", "META-INF/*.RSA", "META-INF/*.DSA")
}

tasks.test {
    useJUnitPlatform()
    val jar = standaloneJar.flatMap { it.archiveFile }
    inputs.file(jar)
    systemProperty("cli.jar", jar.get().asFile.absolutePath)
    systemProperty("cli.root", rootProject.projectDir.absolutePath)
    if (gradle.startParameter.isOffline) environment("MAVEN_ARGS", "-o")
    testLogging { events("failed", "skipped") }
}
