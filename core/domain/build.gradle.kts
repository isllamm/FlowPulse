plugins {
    alias(libs.plugins.flowpulse.kmp.library)
}

kotlin {
    explicitApi()
    sourceSets {
        commonMain.dependencies {
            api(libs.kotlinx.datetime)
        }
        commonTest.dependencies {
            implementation(projects.core.testing)
        }
    }
}
