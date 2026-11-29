package app.flowpulse.core.domain.usecase

import app.flowpulse.core.domain.model.Boundary
import app.flowpulse.core.domain.model.Debt
import app.flowpulse.core.domain.model.LogSource
import app.flowpulse.core.domain.model.Milliliters
import app.flowpulse.core.domain.model.RitualCompletion
import app.flowpulse.core.domain.model.RitualKind
import app.flowpulse.core.domain.model.WorkstationSignal
import app.flowpulse.core.domain.port.IdGenerator
import app.flowpulse.core.domain.port.RitualWriter
import app.flowpulse.core.domain.port.SignalSink
import app.flowpulse.core.domain.port.TimeSource

/** Saves the ritual, logs water for Gaze + Sip, and closes the open boundary. */
public class CompleteRitualUseCase(
    private val writer: RitualWriter,
    private val logWater: LogWaterUseCase,
    private val signals: SignalSink,
    private val ids: IdGenerator,
    private val time: TimeSource,
) {
    public suspend operator fun invoke(kind: RitualKind, trigger: Boundary?, peakDebt: Debt): Result<Unit> {
        val now = time.clock.now()
        val completion = RitualCompletion(ids.newId(), kind, trigger, peakDebt, now)
        return writer.record(completion).mapCatching {
            if (kind.waterLogged > Milliliters.Zero) {
                logWater(kind.waterLogged, LogSource.ComboRitual).getOrThrow()
            }
            signals.send(WorkstationSignal.BreakTaken(now))
        }
    }
}
