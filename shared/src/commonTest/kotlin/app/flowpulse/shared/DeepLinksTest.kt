package app.flowpulse.shared

import app.flowpulse.core.domain.model.RitualKind
import io.kotest.matchers.shouldBe
import kotlin.test.Test

class DeepLinksTest {
    @Test fun `parses lock screen links`() {
        DeepLinks.parse("flowpulse://ritual/GazeAndSip") shouldBe DeepLink.OpenRitual(RitualKind.GazeAndSip)
        DeepLinks.parse("flowpulse://water") shouldBe DeepLink.OpenWater
        DeepLinks.parse("flowpulse://health-rationale") shouldBe DeepLink.HealthRationale
    }

    @Test fun `openHealthRationale emits HealthRationale link`() {
        DeepLinks.openHealthRationale()
        DeepLinks.pending.value shouldBe DeepLink.HealthRationale
        DeepLinks.consume()
        DeepLinks.pending.value shouldBe null
    }

    @Test fun `ignores unknown links`() {
        DeepLinks.parse("flowpulse://ritual/Nope") shouldBe null
        DeepLinks.parse("https://example.com") shouldBe null
        DeepLinks.parse(null) shouldBe null
    }
}
