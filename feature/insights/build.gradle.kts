plugins {
    alias(libs.plugins.flowpulse.kmp.feature)
}

kotlin {
    sourceSets {
        commonTest.dependencies {
            implementation(projects.core.testing)
        }
    }
}
