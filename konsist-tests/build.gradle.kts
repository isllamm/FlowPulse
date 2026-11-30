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
    // The font checks read these files, so re-run when a font, the widget Info.plist or a license changes.
    inputs.files(rootProject.fileTree("core/designsystem/src/commonMain/composeResources/font"))
    inputs.files(rootProject.fileTree("iosApp/FlowPulseWidgets") { include("Fonts/*.ttf", "Info.plist") })
    inputs.files(rootProject.fileTree("docs/licenses"))
    useJUnit()
}
