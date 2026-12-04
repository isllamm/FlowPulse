import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

val releaseKeystoreProps = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.isFile) file.inputStream().use(::load)
}

fun signingProp(propName: String, envName: String): String? =
    releaseKeystoreProps.getProperty(propName)?.takeIf { it.isNotBlank() }
        ?: System.getenv(envName)?.takeIf { it.isNotBlank() }

val releaseStoreFile = signingProp("storeFile", "FLOWPULSE_KEYSTORE_FILE")
    ?.let { path -> file(path).takeIf { it.isFile } ?: rootProject.file(path).takeIf { it.isFile } }
val releaseStorePassword = signingProp("storePassword", "FLOWPULSE_KEYSTORE_PASSWORD")
val releaseKeyAlias = signingProp("keyAlias", "FLOWPULSE_KEY_ALIAS")
val releaseKeyPassword = signingProp("keyPassword", "FLOWPULSE_KEY_PASSWORD")
val hasReleaseSigning = releaseStoreFile != null &&
    releaseStorePassword != null &&
    releaseKeyAlias != null &&
    releaseKeyPassword != null

android {
    namespace = "app.flowpulse.android"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "app.flowpulse"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 1
        versionName = "0.1.0"
    }

    if (hasReleaseSigning) {
        signingConfigs {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    // Two flavors. prod is the real app (app.flowpulse, "FlowPulse"). dev installs next to it
    // (app.flowpulse.dev, "FlowPulse Dev"; the name is set in src/dev/res/values/strings.xml).
    flavorDimensions += "environment"
    productFlavors {
        create("prod") { dimension = "environment" }
        create("dev") {
            dimension = "environment"
            applicationIdSuffix = ".dev"
        }
    }

    buildTypes {
        release {
            // ProGuard (R8) shrinks and obfuscates release builds. It is switched off for dev below.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

androidComponents {
    // ProGuard is for the prod release only. The dev release is not shrunk: it builds faster and its crash logs stay readable.
    beforeVariants(selector().withBuildType("release").withFlavor("environment" to "dev")) { builder ->
        builder.isMinifyEnabled = false
        builder.shrinkResources = false
    }
}

// With flavors there is no plain "installDebug" any more. Keep the old command working: it installs the prod debug build.
tasks.register("installDebug") {
    group = "install"
    description = "Installs the prod debug build (same as installProdDebug)."
    dependsOn("installProdDebug")
}

dependencies {
    implementation(projects.shared)
    implementation(projects.androidWidgets)
    implementation(projects.core.domain)
    implementation(projects.core.platform)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.koin.bom))
    implementation(libs.koin.android)
}
