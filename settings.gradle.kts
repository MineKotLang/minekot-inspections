// -------===={ Project Configuration }====-------

rootProject.name = "minekot-inspections"

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")
enableFeaturePreview("STABLE_CONFIGURATION_CACHE")
enableFeaturePreview("GROOVY_COMPILATION_AVOIDANCE")
enableFeaturePreview("NO_IMPLICIT_LOOKUP_IN_PARENT_PROJECTS")

// -------===={ Subprojects }====-------

include(":core")
include(":detekt")
include(":idea")
include(":loader")
include(":loader-runtime")

rootProject.children.forEach {
    it.projectDir = file("src/${it.name}")
}

// -------===={ Plugin Management }====-------

pluginManagement {
    repositories {
        maven("https://maven2.minekot.org/releases/")
        maven("https://maven2.minekot.org/snapshots/")
        gradlePluginPortal()
        mavenLocal()
        mavenCentral()
    }
}

// -------===={ Plugins }====-------

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
    id("org.jetbrains.intellij.platform.settings") version "2.20.1"
    id("com.gradle.develocity") version "4.6.2"
}

// -------===={ Plugin Configuration }====-------

develocity {
    buildScan {
        termsOfUseUrl = "https://gradle.com/help/legal-terms-of-use"
        termsOfUseAgree = "yes"
        publishing.onlyIf { true }
    }
}
