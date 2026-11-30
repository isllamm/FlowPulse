package app.flowpulse.core.designsystem

import kotlin.math.ceil
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The glass numbers that feed the bending shader. Pure math, so it runs on the JVM. */
class LensSpecTest {
    private val look = MaterialLook(blurDp = 10f, bandDp = 14f, amountDp = 20f, saturation = 1.35f)

    private fun spec(
        look: MaterialLook = this.look,
        width: Float = 800f,
        height: Float = 200f,
        corner: Float = 100f,
        density: Float = 2f,
        bend: Boolean = true,
    ) = lensSpecFor(width, height, corner, density, look, bend)

    @Test
    fun dp_values_scale_with_density() {
        val s = spec()
        assertEquals(28f, s.band)
        assertEquals(40f, s.amount)
        assertEquals(20f, s.blur)
        assertEquals(1.35f, s.saturation)
    }

    @Test
    fun margin_covers_the_bend_and_the_blur() {
        val s = spec()
        assertTrue(s.margin >= s.amount + 2f * s.blur, "margin ${s.margin} too small")
    }

    @Test
    fun corner_radius_never_exceeds_half_the_short_side() {
        assertEquals(100f, spec(corner = 500f).radius)
    }

    @Test
    fun band_fits_inside_a_small_element() {
        val s = spec(width = 40f, height = 40f, corner = 20f)
        assertTrue(s.band <= 19f, "band ${s.band} would cross the middle")
        assertTrue(s.band >= 1f)
    }

    @Test
    fun the_bend_is_capped_by_the_band() {
        val s = spec(look = look.copy(amountDp = 500f))
        assertEquals(s.band * 1.8f, s.amount)
    }

    @Test
    fun blur_only_keeps_no_bend_and_a_smaller_margin() {
        val s = spec(bend = false)
        assertEquals(0f, s.amount)
        assertEquals(ceil(2f * s.blur + 2f), s.margin)
    }

    @Test
    fun a_zero_blur_material_has_no_blur_margin() {
        val s = spec(look = look.copy(blurDp = 0f), width = 300f, height = 100f, corner = 30f, density = 1f, bend = false)
        assertEquals(0f, s.blur)
        assertEquals(2f, s.margin)
    }
}
