package app.flowpulse.konsist

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Build flavors. prod is the real app (app.flowpulse, "FlowPulse"). dev installs next to it
 * (app.flowpulse.dev, "FlowPulse Dev"). ProGuard (R8) is for the prod release only.
 *
 * These checks read the build files, so a flavor cannot lose its app ID, name, App Group or ProGuard setting
 * without a test failing. See README.md, section "Flavors".
 */
class FlavorConfigTest {
    private val root: File = generateSequence(File("").absoluteFile) { it.parentFile }
        .first { File(it, "settings.gradle.kts").exists() }

    private fun text(path: String): String {
        val file = File(root, path)
        assertTrue(file.isFile, "missing $path")
        return file.readText()
    }

    // ------------------------------------------------------------------------------------------------ Android

    private val androidBuild: String get() = text("androidApp/build.gradle.kts")

    @Test fun `android has a prod flavor with the real app ID and a dev flavor with the dev suffix`() {
        val build = androidBuild
        assertTrue(Regex("""applicationId\s*=\s*"app\.flowpulse"""").containsMatchIn(build), "the base app ID must stay app.flowpulse")
        val prod = build.substringAfter("create(\"prod\")", "").substringBefore("}")
        val dev = build.substringAfter("create(\"dev\")", "").substringBefore("}")
        assertTrue(prod.isNotBlank(), "androidApp needs a prod flavor")
        assertTrue(dev.isNotBlank(), "androidApp needs a dev flavor")
        assertFalse(prod.contains("applicationIdSuffix"), "prod must keep the real app ID")
        assertTrue(Regex("""applicationIdSuffix\s*=\s*"\.dev"""").containsMatchIn(dev), "dev must add the .dev suffix")
    }

    @Test fun `dev and prod show different app names on Android`() {
        fun appName(path: String) = Regex("""<string name="app_name">([^<]*)</string>""").find(text(path))?.groupValues?.get(1)
        assertEquals("FlowPulse", appName("androidApp/src/main/res/values/strings.xml"))
        assertEquals("FlowPulse Dev", appName("androidApp/src/dev/res/values/strings.xml"))
    }

    @Test fun `ProGuard is on for release builds and has a rules file`() {
        val build = androidBuild
        assertTrue(build.contains("isMinifyEnabled = true"), "release builds must use ProGuard (R8)")
        assertTrue(build.contains("isShrinkResources = true"), "release builds must shrink resources")
        assertTrue(build.contains("\"proguard-rules.pro\""), "release builds must use androidApp/proguard-rules.pro")
        assertTrue(File(root, "androidApp/proguard-rules.pro").isFile, "missing androidApp/proguard-rules.pro")
    }

    @Test fun `ProGuard is switched off for the dev release only`() {
        val build = androidBuild
        val selector = Regex("""beforeVariants\((.*?)\)\s*\{""").find(build)?.groupValues?.get(1)
        assertNotNull(selector, "androidApp must switch ProGuard off for dev in androidComponents.beforeVariants")
        assertTrue(selector.contains("\"release\"") && selector.contains("\"dev\""), "the switch must target the dev release: $selector")
        assertFalse(selector.contains("\"prod\""), "prod must keep ProGuard: $selector")
        val body = build.substringAfter("beforeVariants(").take(400)
        assertTrue(body.contains("isMinifyEnabled = false"), "the dev release must not shrink code")
        assertTrue(body.contains("shrinkResources = false"), "the dev release must not shrink resources")
    }

    // ------------------------------------------------------------------------------------------------ iOS

    private val pbxproj: String get() = text("iosApp/iosApp.xcodeproj/project.pbxproj")

    /** One Xcode build configuration: its name and its one-line build settings. */
    private class XcConfig(val name: String, val settings: Map<String, String>)

    private val configBlock = Regex(
        """\t\t([0-9A-F]{24}) /\*[^*]*\*/ = \{\n\t\t\tisa = XCBuildConfiguration;\n\t\t\tbuildSettings = \{\n(.*?)\t\t\t\};\n\t\t\tname = "?([^";]+)"?;""",
        RegexOption.DOT_MATCHES_ALL,
    )
    private val settingLine = Regex("""^\t\t\t\t([A-Za-z0-9_]+) = (.+);$""", RegexOption.MULTILINE)

    private fun configsById(): Map<String, XcConfig> = configBlock.findAll(pbxproj).associate { block ->
        val settings = settingLine.findAll(block.groupValues[2]).associate { it.groupValues[1] to it.groupValues[2].trim('"') }
        block.groupValues[1] to XcConfig(block.groupValues[3], settings)
    }

    /** The IDs of the configurations in one Xcode configuration list, e.g. `PBXNativeTarget "iosApp"`. */
    private fun configIdsOf(listLabel: String): List<String> {
        val list = Regex("""/\* Build configuration list for ${Regex.escape(listLabel)} \*/ = \{.*?buildConfigurations = \((.*?)\);""", RegexOption.DOT_MATCHES_ALL)
            .find(pbxproj)
        assertNotNull(list, "no configuration list for $listLabel")
        return Regex("[0-9A-F]{24}").findAll(list.groupValues[1]).map { it.value }.toList()
    }

    /** What Xcode uses for [targetLabel] in [configuration]: project settings, then the target's own, with $(NAME) filled in. */
    private fun resolved(targetLabel: String, configuration: String): Map<String, String> {
        val all = configsById()
        fun settingsOf(label: String): Map<String, String> {
            val id = configIdsOf(label).firstOrNull { all[it]?.name == configuration }
            assertNotNull(id, "$label has no \"$configuration\" configuration")
            return all.getValue(id).settings
        }
        val merged = settingsOf("PBXProject \"iosApp\"") + settingsOf(targetLabel)
        fun fill(value: String): String =
            Regex("""\$\(([A-Z0-9_]+)\)""").replace(value) { match -> merged[match.groupValues[1]]?.let { fill(it) } ?: match.value }
        return merged.mapValues { fill(it.value) }
    }

    private class Flavor(val appId: String, val name: String, val group: String)

    private val flavors = mapOf(
        "Debug" to Flavor("app.flowpulse", "FlowPulse", "group.app.flowpulse"),
        "Release" to Flavor("app.flowpulse", "FlowPulse", "group.app.flowpulse"),
        "Debug-Dev" to Flavor("app.flowpulse.dev", "FlowPulse Dev", "group.app.flowpulse.dev"),
        "Release-Dev" to Flavor("app.flowpulse.dev", "FlowPulse Dev", "group.app.flowpulse.dev"),
    )

    @Test fun `every iOS configuration gives the app the ID, name and App Group of its flavor`() {
        flavors.forEach { (configuration, flavor) ->
            val app = resolved("PBXNativeTarget \"iosApp\"", configuration)
            assertEquals(flavor.appId, app["PRODUCT_BUNDLE_IDENTIFIER"], "$configuration: app ID")
            assertEquals(flavor.name, app["INFOPLIST_KEY_CFBundleDisplayName"], "$configuration: app name")
            assertEquals(flavor.group, app["APP_GROUP_IDENTIFIER"], "$configuration: App Group")
        }
    }

    @Test fun `the widget has the app ID plus widgets, and the same name and App Group, in every flavor`() {
        flavors.forEach { (configuration, flavor) ->
            val widget = resolved("PBXNativeTarget \"FlowPulseWidgets\"", configuration)
            assertEquals("${flavor.appId}.widgets", widget["PRODUCT_BUNDLE_IDENTIFIER"], "$configuration: widget ID")
            assertEquals(flavor.name, widget["INFOPLIST_KEY_CFBundleDisplayName"], "$configuration: widget name")
            assertEquals(flavor.group, widget["APP_GROUP_IDENTIFIER"], "$configuration: widget App Group")
        }
    }

    @Test fun `the dev configurations build the Kotlin framework in the matching mode`() {
        val app = "PBXNativeTarget \"iosApp\""
        assertEquals("debug", resolved(app, "Debug-Dev")["KOTLIN_FRAMEWORK_BUILD_TYPE"])
        assertEquals("release", resolved(app, "Release-Dev")["KOTLIN_FRAMEWORK_BUILD_TYPE"])
    }

    @Test fun `the App Group comes from one setting in the entitlements, the Info plists and the Swift code`() {
        listOf("iosApp/Entitlements/iosApp.entitlements", "iosApp/Entitlements/FlowPulseWidgets.entitlements").forEach { path ->
            val entitlements = text(path)
            assertTrue(entitlements.contains("<string>\$(APP_GROUP_IDENTIFIER)</string>"), "$path must use \$(APP_GROUP_IDENTIFIER)")
            assertFalse(entitlements.contains("group.app.flowpulse"), "$path must not hard-code an App Group")
        }
        val infoKey = Regex("""<key>FlowPulseAppGroup</key>\s*<string>\$\(APP_GROUP_IDENTIFIER\)</string>""")
        listOf("iosApp/iosApp/Info.plist", "iosApp/FlowPulseWidgets/Info.plist").forEach { path ->
            assertTrue(infoKey.containsMatchIn(text(path)), "$path must carry FlowPulseAppGroup = \$(APP_GROUP_IDENTIFIER)")
        }
        assertTrue(
            text("iosApp/Glance/GlanceData.swift").contains("forInfoDictionaryKey: \"FlowPulseAppGroup\""),
            "GlanceConfig must read the App Group from Info.plist",
        )
    }

    @Test fun `the dev scheme runs and archives the dev configurations`() {
        val scheme = text("iosApp/iosApp.xcodeproj/xcshareddata/xcschemes/iosApp-Dev.xcscheme")
        assertTrue(scheme.contains("buildConfiguration = \"Debug-Dev\""), "the dev scheme must run Debug-Dev")
        assertTrue(scheme.contains("buildConfiguration = \"Release-Dev\""), "the dev scheme must archive Release-Dev")
        assertFalse(scheme.contains("buildConfiguration = \"Debug\""), "the dev scheme must not use the prod Debug configuration")
        assertFalse(scheme.contains("buildConfiguration = \"Release\""), "the dev scheme must not use the prod Release configuration")
    }
}
