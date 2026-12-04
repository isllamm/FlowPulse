package app.flowpulse.shared

import app.flowpulse.core.domain.model.NudgeFeedbackCounts
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import kotlin.test.Test

class FeedbackTest {
    @Test fun `feedback mailto excludes nudge counts unless opted in`() {
        val uri = buildFeedbackMailtoUri(
            appVersion = "0.1.0",
            osSummary = "Android 15 (API 35)",
            includeCounts = false,
            counts = NudgeFeedbackCounts(shown = 12, actedOn = 7),
        )
        uri.startsWith("mailto:$FEEDBACK_EMAIL?subject=") shouldBe true
        uri shouldContain "FlowPulse%200.1.0"
        uri shouldContain "Android%2015%20%28API%2035%29"
        uri shouldNotContain "shown%3D12"
    }

    @Test fun `feedback mailto includes only anonymous nudge counts when opted in`() {
        val uri = buildFeedbackMailtoUri(
            appVersion = "0.1.0",
            osSummary = "iOS 18.5",
            includeCounts = true,
            counts = NudgeFeedbackCounts(shown = 12, actedOn = 7),
        )
        uri shouldContain "shown%3D12"
        uri shouldContain "acted%3D7"
    }

    @Test fun `font licenses include both SIL OFL 1_1 attributions`() {
        FontLicenses.notices.map { it.first } shouldBe listOf("IBM Plex Sans Arabic", "Space Grotesk")
        FontLicenses.SIL_OFL_1_1 shouldContain "SIL OPEN FONT LICENSE Version 1.1"
    }
}
