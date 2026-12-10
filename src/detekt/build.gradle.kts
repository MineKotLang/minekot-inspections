plugins {
    alias(libs.plugins.kotlin.jvm)
}

dependencies {

    implementation(projects.core)
    compileOnly(libs.detekt.api)
    compileOnly(libs.kotlin.compiler)

    testImplementation(libs.kotlin.test)
    testImplementation(libs.detekt.api)
    testImplementation(libs.kotlin.compiler)
}
