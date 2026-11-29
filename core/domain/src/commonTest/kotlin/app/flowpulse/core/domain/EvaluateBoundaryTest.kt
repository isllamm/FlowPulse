package app.flowpulse.core.domain

import app.flowpulse.core.domain.model.Boundary
import app.flowpulse.core.domain.model.Debt
import app.flowpulse.core.domain.model.FlowState
import app.flowpulse.core.domain.model.HydrationPrefs
import app.flowpulse.core.domain.model.RitualKind
import app.flowpulse.core.domain.model.RitualSuggestion
import app.flowpulse.core.domain.model.StrainKind
import app.flowpulse.core.domain.usecase.EvaluateBoundaryUseCase
import app.flowpulse.core.testing.FakeTimeSource
import io.kotest.matchers.shouldBe
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlin.test.Test

class EvaluateBoundaryTest {
    private val evaluate = EvaluateBoundaryUseCase()
    private val time = FakeTimeSource()
    private val boundary = FlowState.BoundaryOpen(Boundary.Commit, time.now)
    private fun strain(eyes: Float = 0f, water: Float = 0f, wrists: Float = 0f, neck: Float = 0f) = mapOf(
        StrainKind.Eyes to Debt.of(eyes), StrainKind.Water to Debt.of(water),
        StrainKind.Wrists to Debt.of(wrists), StrainKind.Neck to Debt.of(neck),
    )
    private fun run(state: FlowState, s: Map<StrainKind, Debt>, prefs: HydrationPrefs = HydrationPrefs(), t: FakeTimeSource = time) =
        evaluate(state, s, prefs, t.now, TimeZone.UTC)

    @Test fun `quiet during focus and meetings`() {
        run(FlowState.Focus, strain(eyes = 1.4f)) shouldBe RitualSuggestion.None
        run(FlowState.Meeting, strain(eyes = 1.4f)) shouldBe RitualSuggestion.None
    }

    @Test fun `combo when eyes and water both high at a boundary`() {
        run(boundary, strain(eyes = 0.9f, water = 0.86f)) shouldBe RitualSuggestion.GazeAndSipCombo
    }

    @Test fun `no combo when bundling is off`() {
        run(boundary, strain(eyes = 1.1f, water = 0.9f), HydrationPrefs(bundleWithEyeBreaks = false)) shouldBe
            RitualSuggestion.Single(RitualKind.Gaze202020, StrainKind.Eyes)
    }

    @Test fun `single ritual for the highest due debt`() {
        run(boundary, strain(eyes = 0.3f, wrists = 1.2f, neck = 1.05f)) shouldBe
            RitualSuggestion.Single(RitualKind.CarpalGlide, StrainKind.Wrists)
    }

    @Test fun `nothing due means nothing suggested`() {
        run(boundary, strain(eyes = 0.8f, water = 0.5f)) shouldBe RitualSuggestion.None
    }

    @Test fun `wind-down skips water before bed`() {
        val late = FakeTimeSource(LocalDateTime(2026, 12, 1, 22, 0)) // bedtime 23:00
        val lateBoundary = FlowState.BoundaryOpen(Boundary.Commit, late.now)
        run(lateBoundary, strain(eyes = 0.9f, water = 1.3f), t = late) shouldBe RitualSuggestion.None
        run(lateBoundary, strain(eyes = 1.1f, water = 1.3f), t = late) shouldBe
            RitualSuggestion.Single(RitualKind.Gaze202020, StrainKind.Eyes)
    }
}
