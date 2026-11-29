package app.flowpulse.core.domain

import app.flowpulse.core.domain.model.Debt
import app.flowpulse.core.domain.model.ReliefHistory
import app.flowpulse.core.domain.model.StrainKind
import app.flowpulse.core.domain.strain.defaultStrainStrategies
import app.flowpulse.core.domain.usecase.CalculateStrainUseCase
import app.flowpulse.core.testing.FakeTimeSource
import io.kotest.matchers.floats.plusOrMinus
import io.kotest.matchers.shouldBe
import kotlin.test.Test
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

class StrainTest {
    private val time = FakeTimeSource()
    private val calculate = CalculateStrainUseCase(defaultStrainStrategies())

    @Test fun `debt grows from session start when nothing was relieved`() {
        val start = time.now
        time.advance(10.minutes)
        val strain = calculate(time.now, ReliefHistory(sessionStart = start))
        strain.getValue(StrainKind.Eyes).ratio shouldBe (0.5f plusOrMinus 0.001f)  // 10 of 20 min
        strain.getValue(StrainKind.Neck).ratio shouldBe (0.25f plusOrMinus 0.001f) // 10 of 40 min
    }

    @Test fun `relief resets debt`() {
        val start = time.now
        time.advance(1.hours)
        val history = ReliefHistory(sessionStart = start, lastEyeRelief = time.now - 5.minutes)
        calculate(time.now, history).getValue(StrainKind.Eyes).ratio shouldBe (0.25f plusOrMinus 0.001f)
    }

    @Test fun `debt is capped`() {
        val start = time.now
        time.advance(8.hours)
        calculate(time.now, ReliefHistory(sessionStart = start)).values.forEach { it.ratio shouldBe Debt.MAX }
    }

    @Test fun `relief before session start is ignored`() {
        val start = time.now
        time.advance(10.minutes)
        val history = ReliefHistory(sessionStart = start, lastEyeRelief = start - 3.hours)
        calculate(time.now, history).getValue(StrainKind.Eyes).ratio shouldBe (0.5f plusOrMinus 0.001f)
    }
}
