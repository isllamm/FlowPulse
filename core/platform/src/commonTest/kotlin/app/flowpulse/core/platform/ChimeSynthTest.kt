package app.flowpulse.core.platform

import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import kotlin.math.abs
import kotlin.test.Test

class ChimeSynthTest {
    @Test fun `synthesizes soft non-empty PCM waveforms with clean zero-crossings`() {
        listOf(ChimeSynth.droplet, ChimeSynth.boundaryOpen, ChimeSynth.ritualDone).forEach { pcm ->
            pcm.size shouldBeGreaterThan 4_000
            pcm.first() shouldBe 0.toShort()
            pcm.last() shouldBe 0.toShort()
            pcm.any { abs(it.toInt()) > 1_000 } shouldBe true
            pcm.all { abs(it.toInt()) < 16_000 } shouldBe true
        }
    }
}
