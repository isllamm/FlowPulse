package app.flowpulse.core.data

import app.flowpulse.core.domain.model.SignalTier
import app.flowpulse.core.domain.model.WorkstationSignal
import app.flowpulse.core.domain.port.FlowSignalSource
import app.flowpulse.core.domain.port.SignalSink
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

/**
 * Signals raised inside the app (break taken, debug "simulate commit").
 * The Git relay and Calendar sources are added later as more FlowSignalSource implementations.
 */
internal class InAppSignalSource : FlowSignalSource, SignalSink {
    private val events = MutableSharedFlow<WorkstationSignal>(extraBufferCapacity = 16)
    override val tier: SignalTier = SignalTier.Manual
    override fun signals(): Flow<WorkstationSignal> = events
    override suspend fun send(signal: WorkstationSignal) { events.emit(signal) }
}
