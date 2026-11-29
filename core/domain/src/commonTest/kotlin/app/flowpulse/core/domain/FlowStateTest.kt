package app.flowpulse.core.domain

import app.cash.turbine.test
import app.flowpulse.core.domain.model.Boundary
import app.flowpulse.core.domain.model.FlowState
import app.flowpulse.core.domain.model.WorkstationSignal
import app.flowpulse.core.domain.usecase.ObserveFlowStateUseCase
import app.flowpulse.core.testing.FakeSignalSource
import app.flowpulse.core.testing.FakeTimeSource
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

class FlowStateTest {
    private val time = FakeTimeSource()
    private val git = FakeSignalSource()
    private val calendar = FakeSignalSource()
    private val observe = ObserveFlowStateUseCase(setOf(git, calendar))

    @Test fun `commit opens a boundary and a break closes it`() = runTest {
        observe().test {
            awaitItem() shouldBe FlowState.Focus
            git.send(WorkstationSignal.BoundaryOpened(Boundary.Commit, time.now))
            awaitItem() shouldBe FlowState.BoundaryOpen(Boundary.Commit, time.now)
            git.send(WorkstationSignal.BreakTaken(time.now))
            awaitItem() shouldBe FlowState.Focus
        }
    }

    @Test fun `commits during a meeting do not interrupt it`() = runTest {
        observe().test {
            awaitItem()
            calendar.send(WorkstationSignal.MeetingStarted(time.now))
            awaitItem() shouldBe FlowState.Meeting
            git.send(WorkstationSignal.BoundaryOpened(Boundary.Commit, time.now))
            expectNoEvents()
            calendar.send(WorkstationSignal.MeetingEnded(time.now))
            awaitItem() shouldBe FlowState.BoundaryOpen(Boundary.MeetingEnd, time.now)
        }
    }
}
