import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

/**
 * MVI feature module.
 * Allowed: :core:domain + :core:designsystem. Not allowed: :core:data (checked by Konsist).
 */
class KmpFeatureConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("flowpulse.kmp.compose")

        extensions.configure<KotlinMultiplatformExtension> {
            sourceSets.getByName("commonMain").dependencies {
                implementation(project(":core:domain"))
                implementation(project(":core:designsystem"))
                implementation(project.dependencies.platform(libs.lib("koin-bom")))
                implementation(libs.lib("koin-core"))
                implementation(libs.lib("koin-compose-viewmodel"))
                implementation(libs.lib("lifecycle-viewmodel-compose"))
                implementation(libs.lib("lifecycle-runtime-compose"))
                implementation(libs.lib("kotlinx-collections-immutable"))
                implementation(libs.lib("kotlinx-datetime"))
            }
            sourceSets.getByName("jvmMain").dependencies {
                // Main dispatcher for JVM tests and desktop preview
                implementation(libs.lib("kotlinx-coroutines-swing"))
            }
        }
    }
}
