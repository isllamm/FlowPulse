package app.flowpulse.konsist

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * The iOS widget and Live Activity carry their own copies of the app fonts (a widget cannot read the app's
 * Compose resources). The two sets must stay identical and registered. See docs/licenses/README.md.
 */
class FontFilesTest {
    private val root: File = generateSequence(File("").absoluteFile) { it.parentFile }
        .first { File(it, "settings.gradle.kts").exists() }
    private val appFonts = File(root, "core/designsystem/src/commonMain/composeResources/font")
    private val widgetFonts = File(root, "iosApp/FlowPulseWidgets/Fonts")

    /** App file name to widget file name. */
    private val pairs: List<Pair<String, String>> =
        listOf("light" to "Light", "regular" to "Regular", "medium" to "Medium", "semi_bold" to "SemiBold").flatMap { (app, widget) ->
            listOf(
                "ibm_plex_sans_arabic_$app.ttf" to "IBMPlexSansArabic-$widget.ttf",
                "space_grotesk_$app.ttf" to "SpaceGrotesk-$widget.ttf",
            )
        }

    @Test fun `all eight font files exist in the app and in the iOS widget`() {
        pairs.forEach { (app, widget) ->
            assertTrue(File(appFonts, app).isFile, "missing app font $app")
            assertTrue(File(widgetFonts, widget).isFile, "missing widget font $widget")
        }
    }

    @Test fun `the iOS widget fonts are identical copies of the app fonts`() {
        pairs.forEach { (app, widget) ->
            val same = File(appFonts, app).readBytes().contentEquals(File(widgetFonts, widget).readBytes())
            assertTrue(same, "$widget is not the same file as $app: copy the app font into iosApp/FlowPulseWidgets/Fonts")
        }
    }

    @Test fun `the widget Info plist registers every widget font`() {
        val plist = File(root, "iosApp/FlowPulseWidgets/Info.plist").readText()
        pairs.forEach { (_, widget) ->
            assertTrue(plist.contains("<string>$widget</string>"), "$widget is missing from UIAppFonts in the widget Info.plist")
        }
    }

    @Test fun `every bundled font family has its license text`() {
        listOf("IBMPlexSansArabic-OFL.txt", "SpaceGrotesk-OFL.txt").forEach { license ->
            assertTrue(File(root, "docs/licenses/$license").isFile, "missing license docs/licenses/$license")
        }
    }
}
