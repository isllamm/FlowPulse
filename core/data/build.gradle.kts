plugins {
    alias(libs.plugins.flowpulse.kmp.library)
    alias(libs.plugins.sqldelight)
}

kotlin {
    explicitApi()
    sourceSets {
        commonMain.dependencies {
            api(projects.core.domain)
            implementation(libs.sqldelight.coroutines)
            implementation(libs.datastore.preferences)
            implementation(project.dependencies.platform(libs.koin.bom))
            implementation(libs.koin.core)
        }
        androidMain.dependencies {
            implementation(libs.sqldelight.android.driver)
            implementation(libs.koin.android)
        }
        iosMain.dependencies {
            implementation(libs.sqldelight.native.driver)
        }
        jvmMain.dependencies {
            implementation(libs.sqldelight.sqlite.driver)
        }
        commonTest.dependencies {
            implementation(projects.core.testing)
        }
    }
}

sqldelight {
    databases {
        create("FlowPulseDatabase") {
            packageName.set("app.flowpulse.core.data.db")
            schemaOutputDirectory.set(file("src/commonMain/sqldelight/databases"))
            verifyMigrations.set(true)
        }
    }
}
