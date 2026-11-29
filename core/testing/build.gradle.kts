plugins {
    alias(libs.plugins.flowpulse.kmp.library)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(projects.core.domain)
            api(libs.kotlinx.coroutines.test)
        }
    }
}
