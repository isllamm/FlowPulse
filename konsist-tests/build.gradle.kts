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
    // The flavor checks read the Android and iOS build files, so re-run when one of them changes.
    inputs.files(rootProject.fileTree("androidApp") { include("build.gradle.kts", "proguard-rules.pro", "src/*/res/values/strings.xml") })
    inputs.files(
        rootProject.fileTree("iosApp") {
            include(
                "iosApp.xcodeproj/project.pbxproj",
                "iosApp.xcodeproj/xcshareddata/xcschemes/*.xcscheme",
                "Entitlements/*.entitlements",
                "iosApp/Info.plist",
                "Glance/GlanceData.swift",
            )
        },
    )
    useJUnit()
}
