plugins {
    alias(libs.plugins.flowpulse.kmp.library)
}

kotlin {
    explicitApi()
    sourceSets {
        commonMain.dependencies {
            api(projects.core.domain)
            implementation(project.dependencies.platform(libs.koin.bom))
            implementation(libs.koin.core)
        }
        androidMain.dependencies {
            implementation(libs.koin.android)
            implementation(libs.androidx.activity.compose)
            implementation(libs.androidx.core.ktx)
        }
    }
}
