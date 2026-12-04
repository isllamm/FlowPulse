package app.flowpulse.core.domain

import app.flowpulse.core.domain.model.Boundary
import app.flowpulse.core.domain.model.SignalTier
import app.flowpulse.core.domain.model.WeeklyFocusStats
import app.flowpulse.core.domain.model.WorkstationSignal
import app.flowpulse.core.domain.port.WorkSessionWriter
import app.flowpulse.core.domain.usecase.ObserveActiveSignalTierUseCase
import app.flowpulse.core.domain.usecase.ObserveFlowStateUseCase
import app.flowpulse.core.domain.usecase.TrackWorkSessionUseCase
import app.flowpulse.core.testing.FakeHydrationPrefs
import app.flowpulse.core.testing.FakeSignalSource
import app.flowpulse.core.testing.FakeTimeSource
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class SessionTrackingTest {
    private class RecordingSessionWriter : WorkSessionWriter {
        val ensuredTiers = mutableListOf<SignalTier>()
        val progress = mutableListOf<Triple<SignalTier, Long, Int>>()

        override suspend fun ensureSession(day: LocalDate, startedAt: Instant, activeTier: SignalTier): Result<Unit> {
            ensuredTiers += activeTier
            return Result.success(Unit)
        }

        override suspend fun recordProgress(
            day: LocalDate,
            endedAt: Instant,
            activeTier: SignalTier,
            addFocusSeconds: Long,
            addBoundariesHit: Int,
        ): Result<Unit> {
            progress += Triple(activeTier, addFocusSeconds, addBoundariesHit)
            return Result.success(Unit)
        }
    }

    @Test fun `credits preceding focus window when entering meeting and preserves real signal tier`() = runTest {
        val time = FakeTimeSource(LocalDateTime(2026, 12, 1, 10, 0))
        val gitRelay = FakeSignalSource(SignalTier.GitRelay)
        val manual = FakeSignalSource(SignalTier.Manual)
        val sources = setOf(gitRelay, manual)
        val observeFlow = ObserveFlowStateUseCase(sources)
        val observeTier = ObserveActiveSignalTierUseCase(sources)
        val prefs = FakeHydrationPrefs()
        val writer = RecordingSessionWriter()

        val track = TrackWorkSessionUseCase(
            observeFlow = observeFlow,
            prefsReader = prefs,
            writer = writer,
            time = time,
            tick = 60.seconds,
            observeTier = observeTier,
        )

        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            track().collect { }
        }
        try {
            // Initial emission at 10:00 in Focus: no elapsed time yet.
            writer.progress shouldBe emptyList()

            // Advance 50s while in Focus, then enter a Meeting via GitRelay.
            // The 50s BEFORE the meeting were spent in Focus -> credited!
            time.advance(50.seconds)
            gitRelay.send(WorkstationSignal.MeetingStarted(time.now))
            writer.progress.last() shouldBe Triple(SignalTier.GitRelay, 50L, 0)

            // Advance 40s while in Meeting, then exit Meeting into BoundaryOpen.
            // The 40s during Meeting must NOT be credited as focus, but boundary is counted!
            time.advance(40.seconds)
            gitRelay.send(WorkstationSignal.MeetingEnded(time.now))
            writer.progress.last() shouldBe Triple(SignalTier.GitRelay, 0L, 1)

            // Manual BreakTaken returns to Focus; active tier stays GitRelay (not downgraded to Manual).
            time.advance(10.seconds)
            manual.send(WorkstationSignal.BreakTaken(time.now))
            writer.ensuredTiers.last() shouldBe SignalTier.GitRelay
        } finally {
            job.cancel()
        }
    }
}
