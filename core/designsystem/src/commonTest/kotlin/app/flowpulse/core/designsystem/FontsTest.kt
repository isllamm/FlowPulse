package app.flowpulse.core.designsystem

import androidx.compose.ui.text.font.FontFamily
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

/** The app font plumbing that does not need a screen. */
class FontsTest {
    private val family = FontFamily.Monospace

    @Test
    fun every_standard_text_style_gets_the_family() {
        val t = liquidGlassTypography(family)
        val styles = listOf(
            t.displayLarge, t.displayMedium, t.displaySmall,
            t.headlineLarge, t.headlineMedium, t.headlineSmall,
            t.titleLarge, t.titleMedium, t.titleSmall,
            t.bodyLarge, t.bodyMedium, t.bodySmall,
            t.labelLarge, t.labelMedium, t.labelSmall,
        )
        assertEquals(15, styles.size)
        styles.forEachIndexed { i, style -> assertEquals(family, style.fontFamily, "style #$i has no app font") }
    }

    @Test
    fun the_font_does_not_change_sizes_or_line_heights() {
        val plain = liquidGlassTypography(FontFamily.Default)
        val custom = liquidGlassTypography(family)
        assertEquals(plain.displayLarge.fontSize, custom.displayLarge.fontSize)
        assertEquals(plain.titleLarge.lineHeight, custom.titleLarge.lineHeight)
        assertEquals(plain.labelMedium.fontSize, custom.labelMedium.fontSize)
    }

    @Test
    fun arabic_language_tags_pick_the_arabic_family() {
        val fonts = AppFonts(arabic = FontFamily.Serif, english = FontFamily.SansSerif)
        assertSame(fonts.arabic, fonts.forLanguage("ar"))
        assertSame(fonts.arabic, fonts.forLanguage("ar-EG"))
        assertSame(fonts.arabic, fonts.forLanguage("AR"))
    }

    @Test
    fun every_other_language_tag_picks_the_english_family() {
        val fonts = AppFonts(arabic = FontFamily.Serif, english = FontFamily.SansSerif)
        assertSame(fonts.english, fonts.forLanguage("en"))
        assertSame(fonts.english, fonts.forLanguage("en-US"))
        assertSame(fonts.english, fonts.forLanguage(""))
    }
}
