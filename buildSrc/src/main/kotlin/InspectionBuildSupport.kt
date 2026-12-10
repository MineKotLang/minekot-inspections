import org.gradle.api.DefaultTask
import org.gradle.api.Project
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.Directory
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.Provider
import org.gradle.api.publish.maven.MavenPublication
import org.gradle.api.tasks.Delete
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.kotlin.dsl.register
import java.util.jar.JarFile

abstract class VerifyInspectionPublicationsTask : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val repositoryDirectory: DirectoryProperty

    @get:Input
    abstract val publicationVersion: Property<String>

    @get:Input
    abstract val artifactIds: ListProperty<String>

    @TaskAction
    fun verify() {
        val repository = repositoryDirectory.get().asFile
        val versionDirectoryName = publicationVersion.get()
        artifactIds.get().forEach { artifactId ->
            val versionDirectory = repository.resolve(
                "org/minekot/inspections/${artifactId}/${versionDirectoryName}",
            )
            val publishedFiles = versionDirectory.listFiles()?.filter { file ->
                file.isFile && file.extension !in CHECKSUM_EXTENSIONS
            }.orEmpty()
            REQUIRED_PUBLICATION_SUFFIXES.forEach { suffix ->
                check(publishedFiles.any { file -> file.name.isPublicationArtifact(suffix) }) {
                    "Publication '${artifactId}' is missing its '${suffix}' artifact."
                }
            }
        }

        val ideaDirectory = repository.resolve(
            "org/minekot/inspections/minekot-inspections-idea/${versionDirectoryName}",
        )
        val ideaJar = ideaDirectory.listFiles().orEmpty().single { file ->
            file.name.isPublicationArtifact(".jar")
        }
        JarFile(ideaJar).use { archive ->
            check(archive.getEntry("org/minekot/inspections/idea/MineKotDynamicInspection.class") != null) {
                "IDEA publication does not contain the dynamic inspection adapter."
            }
        }

        val runtimeDirectory = repository.resolve(
            "org/minekot/inspections/minekot-inspections-loader-runtime/${versionDirectoryName}",
        )
        val runtimeJar = runtimeDirectory.listFiles().orEmpty().single { file ->
            file.name.endsWith("-private.jar")
        }
        JarFile(runtimeJar).use { archive ->
            val entries = archive.entries().asSequence().map { entry -> entry.name }.toList()
            check(
                entries.any { entry ->
                    entry.startsWith("org/minekot/inspections/loader/runtime/internal/sigstore/")
                },
            ) {
                "Loader runtime publication does not contain relocated Sigstore classes."
            }
            check(entries.none { entry -> entry.startsWith("dev/sigstore/") }) {
                "Loader runtime publication contains unrelocated Sigstore classes."
            }
            check(entries.none { entry -> entry.startsWith("kotlin/") }) {
                "Loader runtime publication bundles Kotlin classes."
            }
        }
        val thinRuntimeJar = runtimeDirectory.listFiles().orEmpty().single { file ->
            file.name.isPublicationArtifact(".jar")
        }
        check(runtimeJar.length() > thinRuntimeJar.length()) {
            "Loader runtime private artifact is not larger than its thin main artifact."
        }
    }

    private companion object {
        val CHECKSUM_EXTENSIONS = setOf("md5", "sha1", "sha256", "sha512")
        val REQUIRED_PUBLICATION_SUFFIXES = listOf(".pom", ".jar", "-sources.jar", "-javadoc.jar")
        val EXCLUDED_MAIN_JAR_CLASSIFIERS = listOf("sources", "javadoc", "base", "private")

        fun String.isPublicationArtifact(suffix: String): Boolean =
            endsWith(suffix) &&
                (suffix != ".jar" || EXCLUDED_MAIN_JAR_CLASSIFIERS.none { classifier ->
                    contains("-${classifier}.jar")
                })
    }
}

abstract class VerifyReleaseWorkflowTask : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val workflowFiles: ConfigurableFileCollection

    @get:Input
    abstract val requiredFragments: ListProperty<String>

    @TaskAction
    fun verify() {
        val sortedFiles = workflowFiles.files.sortedBy { file -> file.name }
        val releaseWorkflow = sortedFiles.single { file -> file.name == "release.yml" }.readText()
        val pattern = Regex("uses: [^@\\s]+@([^\\s]+)")
        val actionReferences = sortedFiles.flatMap { file ->
            pattern.findAll(file.readText()).map { match -> match.groupValues[1] }.toList()
        }
        check(actionReferences.isNotEmpty()) {
            "Release workflow does not use any actions."
        }
        check(actionReferences.all { reference -> reference.matches(Regex("[0-9a-f]{40}")) }) {
            "Release workflow actions must use immutable 40-character commit SHAs."
        }
        requiredFragments.get().forEach { fragment ->
            check(fragment in releaseWorkflow) {
                "Release workflow is missing required contract '${fragment}'."
            }
        }
    }
}

fun Project.registerInspectionVerificationTasks(
    stagedMavenRepository: Provider<Directory>,
    publicationProjects: Set<String>,
) {
    val cleanStagedMavenRepository = tasks.register<Delete>("cleanStagedMavenRepository") {
        group = "publishing"
        description = "Removes stale files from the local staged Maven repository."
        delete(stagedMavenRepository)
    }

    tasks.register<Delete>("cleanFinalArtifacts") {
        description = "Cleans the final directory with a backup of the previous state"
        val finalFile = layout.projectDirectory.dir("final").asFile
        val backupFile = layout.projectDirectory.dir("final_bak").asFile
        doFirst {
            if (finalFile.listFiles()?.isEmpty() != false) return@doFirst
            backupFile.deleteRecursively()
            finalFile.copyRecursively(backupFile, overwrite = true)
        }
        delete(finalFile)
    }

    val verifyInspectionPublications = tasks.register<VerifyInspectionPublicationsTask>("verifyInspectionPublications") {
        group = "verification"
        description = "Stages and validates every supported MineKot inspections Maven publication."
        dependsOn("stageMineKotPublication")
        repositoryDirectory.set(stagedMavenRepository)
        publicationVersion.set(version.toString())
        artifactIds.set(publicationProjects.map { path -> "minekot-inspections-${path.removePrefix(":")}" })
    }

    val verifyReleaseWorkflow = tasks.register<VerifyReleaseWorkflowTask>("verifyReleaseWorkflow") {
        group = "verification"
        description = "Verifies protected release context, credentials, and immutable GitHub Action references."
        workflowFiles.from(
            layout.projectDirectory.file(".github/workflows/build.yml"),
            layout.projectDirectory.file(".github/workflows/release.yml"),
        )
        requiredFragments.set(
            listOf(
                "environment: production",
                "MINEKOT_MAVEN_USERNAME",
                "MINEKOT_MAVEN_PASSWORD",
                "git rev-parse origin/master",
                "publishMineKotPublication",
                "cmp \"${'$'}{local_directory}/${'$'}{file}\"",
            ),
        )
    }

    tasks.matching { task -> task.name == "stageMineKotPublication" }.configureEach {
        dependsOn(cleanStagedMavenRepository)
    }
    tasks.named("check") {
        dependsOn(verifyInspectionPublications, verifyReleaseWorkflow)
    }
}

fun MavenPublication.configureInspectionsPom(
    publishedArtifactId: String,
    publicationDescription: String?,
) {
    artifactId = publishedArtifactId
    pom {
        name.set(publishedArtifactId)
        description.set(publicationDescription)
        url.set("https://github.com/MineKotLang/minekot-inspections")
        licenses {
            license {
                name.set("Apache License 2.0")
                url.set("https://www.apache.org/licenses/LICENSE-2.0.txt")
                distribution.set("repo")
            }
        }
        scm {
            connection.set("scm:git:https://github.com/MineKotLang/minekot-inspections.git")
            developerConnection.set("scm:git:ssh://git@github.com/MineKotLang/minekot-inspections.git")
            url.set("https://github.com/MineKotLang/minekot-inspections")
        }
        developers {
            developer {
                id.set("MineKotLang")
                name.set("MineKot")
                url.set("https://github.com/MineKotLang")
            }
        }
    }
}
