package app.flowpulse.core.platform

import app.flowpulse.core.domain.port.ChimePort
import app.flowpulse.core.domain.port.HapticsPort
import org.koin.core.module.Module
import org.koin.dsl.module

/** Haptics per platform. */
public expect fun platformFeedbackModule(): Module

/**
 * TODO(phase 3): real low-latency chimes (AVAudioEngine / SoundPool) and spatial audio later.
 * NoOp keeps callers simple (LSP): they never check "is audio available?".
 */
public object NoOpChime : ChimePort {
    override fun droplet(): Unit = Unit
    override fun boundaryOpen(): Unit = Unit
    override fun ritualDone(): Unit = Unit
}

public val platformModule: Module = module {
    includes(platformFeedbackModule())
    single<ChimePort> { NoOpChime }
}

public object NoOpHaptics : HapticsPort {
    override fun light(): Unit = Unit
    override fun success(): Unit = Unit
}
