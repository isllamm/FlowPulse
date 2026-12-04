package app.flowpulse.konsist

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Beta privacy & platform compliance guardrails (plan §14 Phase 11):
 * - iOS PrivacyInfo.xcprivacy manifests for app + widget extension (Data Not Collected + App Group UserDefaults).
 * - Android Auto Backup exclusions for KeyStore-sealed vault and permission flags.
 * - Android 14+ Health Connect VIEW_PERMISSION_USAGE rationale protected by START_VIEW_PERMISSION_USAGE.
 */
class BetaReadinessTest {
    private val root: File = generateSequence(File("").absoluteFile) { it.parentFile }
        .first { File(it, "settings.gradle.kts").exists() }

    private fun text(path: String): String {
        val file = File(root, path)
        assertTrue(file.isFile, "missing $path")
        return file.readText()
    }

    @Test fun `iOS app and widget extension ship PrivacyInfo manifests declaring Data Not Collected`() {
        listOf(
            "iosApp/iosApp/PrivacyInfo.xcprivacy",
            "iosApp/FlowPulseWidgets/PrivacyInfo.xcprivacy",
        ).forEach { path ->
            val manifest = text(path)
            assertTrue(manifest.contains("<key>NSPrivacyTracking</key>"), "$path missing NSPrivacyTracking")
            assertTrue(manifest.contains("<false/>"), "$path must declare NSPrivacyTracking = false")
            assertTrue(manifest.contains("NSPrivacyAccessedAPICategoryUserDefaults"), "$path missing UserDefaults reason")
            assertTrue(manifest.contains("<string>1C8F.1</string>"), "$path missing App Group UserDefaults reason 1C8F.1")
        }
    }

    @Test fun `Android Auto Backup excludes KeyStore-sealed secrets and one-time permission flags`() {
        val manifest = text("androidApp/src/main/AndroidManifest.xml")
        assertTrue(manifest.contains("android:fullBackupContent=\"@xml/backup_rules\""), "Manifest must reference backup_rules.xml")
        assertTrue(manifest.contains("android:dataExtractionRules=\"@xml/data_extraction_rules\""), "Manifest must reference data_extraction_rules.xml")
        listOf(
            "androidApp/src/main/res/xml/backup_rules.xml",
            "androidApp/src/main/res/xml/data_extraction_rules.xml",
        ).forEach { path ->
            val xml = text(path)
            assertTrue(xml.contains("flowpulse.vault.xml"), "$path must exclude flowpulse.vault.xml")
            assertTrue(xml.contains("permissions.xml"), "$path must exclude permissions.xml")
        }
    }

    @Test fun `Android 14+ Health Connect permission rationale uses protected activity-alias`() {
        val manifest = text("androidApp/src/main/AndroidManifest.xml")
        assertTrue(manifest.contains("<activity-alias"), "Manifest must declare activity-alias for VIEW_PERMISSION_USAGE")
        assertTrue(
            manifest.contains("android:permission=\"android.permission.START_VIEW_PERMISSION_USAGE\""),
            "VIEW_PERMISSION_USAGE activity-alias must require START_VIEW_PERMISSION_USAGE",
        )
        assertTrue(manifest.contains("androidx.health.ACTION_SHOW_PERMISSIONS_RATIONALE"), "Manifest must keep Android 13 rationale filter")
    }

    @Test fun `widgets and native surfaces use calm Sage and Sand palette instead of legacy cyan`() {
        val legacyHex = listOf("38BDF8", "0284C7", "0EA5E9", "2DD4BF", "FBBF24", "075985", "F7FCFD", "0A2331")
        val files = listOf("androidWidgets/src", "iosApp/Glance", "iosApp/FlowPulseWidgets")
            .flatMap { rel ->
                File(root, rel).walkTopDown()
                    .filter { it.isFile && (it.extension == "kt" || it.extension == "swift") }
                    .toList()
            }
        assertTrue(files.isNotEmpty(), "expected widget source files")
        val hits = files.flatMap { f ->
            val src = f.readText()
            legacyHex.filter { src.contains(it, ignoreCase = true) }
                .map { "${f.relativeTo(root)} still references legacy color $it" }
        }
        assertTrue(hits.isEmpty(), hits.joinToString("\n"))
    }
}
