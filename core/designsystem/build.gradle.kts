plugins {
    alias(libs.plugins.flowpulse.kmp.compose)
}

kotlin {
    explicitApi()
    sourceSets {
        commonMain.dependencies {
            api(libs.haze)
            api(libs.haze.blur)
            implementation(libs.lifecycle.runtime.compose)
        }
    }
}
