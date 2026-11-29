plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin { jvmToolchain(21) }

dependencies {
    testImplementation(libs.konsist)
    testImplementation(kotlin("test"))
    testImplementation(libs.junit)
}

tasks.test {
    // Konsist reads source files, so re-run when any source changes.
    inputs.files(rootProject.fileTree(".") { include("**/src/**/*.kt"); exclude("**/build/**") })
    useJUnit()
}
