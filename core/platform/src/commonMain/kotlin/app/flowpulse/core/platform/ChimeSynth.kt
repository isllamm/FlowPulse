package app.flowpulse.core.platform

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Pure PCM synthesizer for the three Water-Glass acoustic cues (plan §1.1, §4):
 * - [droplet]: 110 ms upward water-droplet chirp (580 -> 1160 Hz)
 * - [boundaryOpen]: 280 ms gentle rising fifth (528 Hz -> 792 Hz)
 * - [ritualDone]: 440 ms eyes-free C-major triad bloom (528 + 660 + 792 Hz)
 *
 * Peak gain stays <= 0.28 so cues are soft and never startling.
 */
internal object ChimeSynth {
    const val SAMPLE_RATE: Int = 44_100

    val droplet: ShortArray by lazy { renderDroplet() }
    val boundaryOpen: ShortArray by lazy { renderBoundaryOpen() }
    val ritualDone: ShortArray by lazy { renderRitualDone() }

    private fun renderDroplet(): ShortArray {
        val dur = 0.11
        val n = (SAMPLE_RATE * dur).toInt()
        val out = ShortArray(n)
        var phase = 0.0
        for (i in 0 until n) {
            val t = i.toDouble() / SAMPLE_RATE
            val progress = t / dur
            val freq = 580.0 * (1.0 + progress * progress * 1.0)
            phase += 2.0 * PI * freq / SAMPLE_RATE
            val env = attack(t, 0.005) * exp(-t * 28.0) * fadeOut(progress)
            val sample = (sin(phase) + 0.25 * sin(phase * 2.0)) * 0.22 * env
            out[i] = toPcm16(sample)
        }
        return out
    }

    private fun renderBoundaryOpen(): ShortArray {
        val dur = 0.28
        val n = (SAMPLE_RATE * dur).toInt()
        val out = ShortArray(n)
        for (i in 0 until n) {
            val t = i.toDouble() / SAMPLE_RATE
            val progress = t / dur
            val note1 = tone(t, 0.0, 528.0, decay = 11.0)
            val note2 = tone(t, 0.10, 792.0, decay = 10.0)
            val sample = (note1 + note2) * 0.16 * fadeOut(progress)
            out[i] = toPcm16(sample)
        }
        return out
    }

    private fun renderRitualDone(): ShortArray {
        val dur = 0.44
        val n = (SAMPLE_RATE * dur).toInt()
        val out = ShortArray(n)
        for (i in 0 until n) {
            val t = i.toDouble() / SAMPLE_RATE
            val progress = t / dur
            val c5 = tone(t, 0.00, 528.0, decay = 6.5)
            val e5 = tone(t, 0.07, 660.0, decay = 6.5)
            val g5 = tone(t, 0.14, 792.0, decay = 6.0)
            val sample = (c5 + e5 + g5) * 0.12 * fadeOut(progress)
            out[i] = toPcm16(sample)
        }
        return out
    }

    private fun tone(t: Double, onset: Double, freq: Double, decay: Double): Double {
        val dt = t - onset
        if (dt <= 0.0) return 0.0
        val env = attack(dt, 0.008) * exp(-dt * decay)
        return (sin(2.0 * PI * freq * dt) + 0.18 * sin(4.0 * PI * freq * dt)) * env
    }

    private fun attack(t: Double, rampSec: Double): Double =
        (t / rampSec).coerceIn(0.0, 1.0)

    private fun fadeOut(progress: Double): Double =
        if (progress < 0.85) 1.0 else ((1.0 - progress) / 0.15).coerceIn(0.0, 1.0)

    private fun toPcm16(v: Double): Short =
        (v.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
}
