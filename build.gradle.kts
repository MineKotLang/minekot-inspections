import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar
import kotlinx.kover.gradle.plugin.dsl.KoverProjectExtension
import org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension
import org.minekot.toolchain.MineKotToolchainExtension

plugins {
    alias(libs.plugins.conv)
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.minekot.toolchain)
    alias(libs.plugins.binary.compatibility.validator)
    alias(libs.plugins.kover) apply false
}

group = project.findProperty("group") ?: "org.minekot.inspections"
version = project.findProperty("version") ?: "1.0.0-SNAPSHOT"

val projectJavaVersion = 21
val minimumKoverCoveragePercent = 50
val koverProjects = setOf(":core", ":loader-runtime")
val mavenPublicationProjects = setOf(":core", ":detekt", ":idea", ":loader", ":loader-runtime")
val stagedMavenRepository = layout.buildDirectory.dir("staged-maven")

registerInspectionVerificationTasks(stagedMavenRepository, mavenPublicationProjects)

@Suppress("AvoidApplyPluginMethod", "GradleDslConventions")
allprojects {
    val libs = rootProject.libs

    apply(plugin = "convention")
    apply(plugin = "org.minekot.toolchain")
    apply(plugin = "org.jetbrains.kotlin.jvm")
    if (path in koverProjects) {
        apply(plugin = "org.jetbrains.kotlinx.kover")
        extensions.configure<KoverProjectExtension> {
            reports {
                verify {
                    rule {
                        minBound(minimumKoverCoveragePercent)
                    }
                }
            }
        }
        tasks.named("check") {
            dependsOn("koverVerify", "koverXmlReport", "koverHtmlReport")
        }
    }

    if (path in mavenPublicationProjects) {
        extensions.configure<KotlinJvmProjectExtension> { explicitApi() }
        dependencies {
            add("implementation", "org.jetbrains.kotlin:kotlin-stdlib:${libs.versions.kotlin.get()}")
        }
    }

    pluginManager.withPlugin("org.minekot.toolchain") {
        extensions.configure<MineKotToolchainExtension> {
            toolchainVersion = libs.versions.minekot.toolchain
            build {
                javaVersion = projectJavaVersion
                allWarningsAsErrors = true
            }
            publishing {
                enabled = (path in mavenPublicationProjects)
                minekotRepository = (path in mavenPublicationProjects)
                releasesUrl = "https://maven2.minekot.org/releases"
                snapshotsUrl = "https://maven2.minekot.org/snapshots"
                if (path in mavenPublicationProjects) staticRepositoryDirectory = stagedMavenRepository
            }
            shadow { enabled = false }
            reflection { enabled = false }
            serialization { enabled = false }
            io { enabled = false }
            coroutines { enabled = false }
            atomic { enabled = false }
            adventure { enabled = false }
            testing { enabled = (path != ":idea") }
            lint {
                enabled = true
                configFile = rootProject.layout.projectDirectory.file("config/detekt/minekot.yml")
            }
            if (this@allprojects == rootProject) {
                ciCd {
                    enabled = true
                    publicationProjects = mavenPublicationProjects.sorted()
                }
            }
        }
    }

    tasks.withType<ShadowJar>().configureEach { enabled = project.path == ":loader-runtime" }
}
