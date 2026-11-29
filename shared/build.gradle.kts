plugins {
    alias(libs.plugins.flowpulse.kmp.compose)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    // One umbrella framework for iOS (plan §3.1): several KMP frameworks would duplicate the Kotlin runtime.
    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "Shared"
            isStatic = true
            // Live Activity / widget code in Swift will call domain use cases directly.
            export(projects.core.domain)
        }
    }

    sourceSets {
        commonMain.dependencies {
            api(projects.core.domain)
            implementation(projects.core.data)
            implementation(projects.core.designsystem)
            implementation(projects.core.platform)
            implementation(projects.core.health)
            implementation(projects.feature.flowSession)
            implementation(projects.feature.hydration)
            implementation(projects.feature.rituals)
            implementation(projects.feature.insights)
            implementation(projects.feature.connector)

            implementation(project.dependencies.platform(libs.koin.bom))
            implementation(libs.koin.core)
            implementation(libs.koin.compose)
            implementation(libs.koin.compose.viewmodel)
            implementation(libs.lifecycle.viewmodel.compose)
            implementation(libs.lifecycle.runtime.compose)
            implementation(libs.navigation.compose)
            implementation(libs.kotlinx.serialization.json)
        }
        commonTest.dependencies {
            implementation(libs.koin.test)
        }
    }
}
