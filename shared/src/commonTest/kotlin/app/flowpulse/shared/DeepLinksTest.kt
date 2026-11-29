package app.flowpulse.shared

import app.flowpulse.core.domain.model.RitualKind
import io.kotest.matchers.shouldBe
import kotlin.test.Test

class DeepLinksTest {
    @Test fun `parses lock screen links`() {
        DeepLinks.parse("flowpulse://ritual/GazeAndSip") shouldBe DeepLink.OpenRitual(RitualKind.GazeAndSip)
        DeepLinks.parse("flowpulse://water") shouldBe DeepLink.OpenWater
    }

    @Test fun `ignores unknown links`() {
        DeepLinks.parse("flowpulse://ritual/Nope") shouldBe null
        DeepLinks.parse("https://example.com") shouldBe null
        DeepLinks.parse(null) shouldBe null
    }
}
