import org.gradle.api.Task
import org.gradle.api.component.AdhocComponentWithVariants
import org.gradle.api.publish.PublishingExtension
import org.gradle.api.publish.maven.MavenPublication
import org.gradle.api.tasks.testing.Test
import org.gradle.jvm.tasks.Jar

val publicationDescriptions = mapOf(
    ":core" to "Host-neutral MineKot inspection SPI and guarded correction model.",
    ":detekt" to "Detekt adapter for dynamically loaded MineKot inspections.",
    ":idea" to "IntelliJ Platform adapter for dynamically loaded MineKot inspections.",
    ":loader" to "PSI-free contracts for resolving and activating MineKot rule releases.",
    ":loader-runtime" to "Verified release transport, cache, and Sigstore runtime for MineKot rules.",
)

if (project != rootProject) {
    group = rootProject.group
    version = rootProject.version

    tasks.matching { it.name == "writeMineKotCodestyle" || it.name == "writeMineKotProjectFiles" }
        .configureEach { enabled = false }
}

repositories {
    mavenCentral()
}

pluginManager.withPlugin("com.gradleup.shadow") {
    components.withType<AdhocComponentWithVariants>().configureEach {
        configurations.findByName("shadowRuntimeElements")?.let { shadowElements ->
            withVariantsFromConfiguration(shadowElements) { skip() }
        }
    }
}

pluginManager.withPlugin("org.jetbrains.kotlin.jvm") {
    if (path in publicationDescriptions) {
        extensions.configure<BasePluginExtension> {
            archivesName.set("minekot-inspections-${project.name}")
        }
    }

    tasks.withType<Test>().configureEach {
        jvmArgs("-Xshare:off")
        systemProperty("minekot.rootDir", rootProject.projectDir.absolutePath)
    }

    tasks.withType<Jar>().configureEach {
        isPreserveFileTimestamps = false
        isReproducibleFileOrder = true
        if (name == "jar" || name == "sourcesJar") {
            mustRunAfter(":cleanFinalArtifacts")
            destinationDirectory.set(rootProject.layout.projectDirectory.dir("final"))
            val suffix = if (name == "sourcesJar") "-sources.jar" else ".jar"
            archiveFileName.set("minekot-inspections-${project.name}-${project.version}${suffix}")
        }
    }
}

pluginManager.withPlugin("maven-publish") {
    afterEvaluate {
        extensions.findByType<PublishingExtension>()?.publications
            ?.withType<MavenPublication>()
            ?.configureEach {
                configureInspectionsPom("minekot-inspections-${project.name}", publicationDescriptions[path])
            }
    }
}

pluginManager.withPlugin("org.minekot.toolchain") {
    afterEvaluate {
        configurations.findByName("implementation")?.dependencies?.removeAll { dependency ->
            dependency.group == "org.minekot"
        }
    }
}

tasks.withType<Task>().configureEach {
    if (name == "apiCheck") mustRunAfter("apiDump")
    if (name == "build") dependsOn(":cleanFinalArtifacts")
    if (name == "publishMavenJavaPublicationToStaticRepository") mustRunAfter(":cleanStagedMavenRepository")
}
