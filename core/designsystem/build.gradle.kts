plugins {
    alias(libs.plugins.flowpulse.kmp.compose)
}

kotlin {
    explicitApi()
    sourceSets {
        commonMain.dependencies {
            implementation(libs.lifecycle.runtime.compose)
        }
    }
}
