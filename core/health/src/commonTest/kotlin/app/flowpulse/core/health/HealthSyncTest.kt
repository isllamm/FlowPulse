package app.flowpulse.core.health

import app.flowpulse.core.domain.model.AppearancePrefs
import app.flowpulse.core.domain.model.BeverageType
import app.flowpulse.core.domain.model.HydrationLog
import app.flowpulse.core.domain.model.LogId
import app.flowpulse.core.domain.model.LogSource
import app.flowpulse.core.domain.model.ml
import app.flowpulse.core.domain.usecase.LogCoffeeUseCase
import app.flowpulse.core.domain.usecase.LogWaterUseCase
import app.flowpulse.core.domain.usecase.SetHealthSyncUseCase
import app.flowpulse.core.domain.usecase.UndoWaterLogUseCase
import app.flowpulse.core.testing.FakeAppearance
import app.flowpulse.core.testing.FakeHealthGateway
import app.flowpulse.core.testing.FakeHealthPermissions
import app.flowpulse.core.testing.FakeHydrationRepository
import app.flowpulse.core.testing.FakeTimeSource
import app.flowpulse.core.testing.SequentialIds
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test

class HealthSyncTest {
    private val time = FakeTimeSource()
    private val repo = FakeHydrationRepository()
    private val delegate = FakeHealthGateway()
    private val appearance = FakeAppearance(AppearancePrefs(healthSync = false))
    private val gated = PreferenceGatedHealthSyncGateway(delegate, appearance)
    private val ids = SequentialIds()
    private val logWater = LogWaterUseCase(repo, ids, time, gated)

    @Test fun `does not write to health while setting is off`() = runTest {
        logWater(250.ml, LogSource.WaterTab)
        delegate.written shouldBe emptyList()
    }

    @Test fun `syncs water only, deduplicates retries by log id, and deletes on undo`() = runTest {
        appearance.state.value = AppearancePrefs(healthSync = true)

        val water = logWater(250.ml, LogSource.WaterTab).getOrThrow()
        delegate.written.map { it.id } shouldBe listOf(water.id)

        // Simulate airplane-mode retry with the exact same HydrationLog.id: no duplicate record
        gated.writeWater(water).isSuccess shouldBe true
        delegate.written.size shouldBe 1

        // Coffee is skipped in MVP (water only)
        val coffee = LogCoffeeUseCase(repo, ids, time)(LogSource.WaterTab).getOrThrow()
        gated.writeWater(coffee)
        delegate.written.size shouldBe 1

        // Records coming from HealthSync are never echoed back
        gated.writeWater(
            HydrationLog(
                id = LogId("ext-1"),
                amount = 300.ml,
                beverage = BeverageType.Water,
                goalOffset = 0.ml,
                caffeineMg = 0,
                source = LogSource.HealthSync,
                loggedAt = time.now,
                localDay = LocalDate(2026, 12, 1),
            ),
        )
        delegate.written.size shouldBe 1

        // Undo deletes from Health too
        UndoWaterLogUseCase(repo, gated)(water.id)
        delegate.deleted shouldBe listOf(water.id)
        delegate.written shouldBe emptyList()
    }

    @Test fun `enable health sync checks availability and requests permission on demand`() = runTest {
        val perms = FakeHealthPermissions(available = false)
        val setSync = SetHealthSyncUseCase(perms, appearance)

        setSync(true).getOrThrow() shouldBe false
        perms.requestCalls shouldBe 0
        appearance.state.value.healthSync shouldBe false

        perms.available = true
        perms.grantOnRequest = false
        setSync(true).getOrThrow() shouldBe false
        perms.requestCalls shouldBe 1
        appearance.state.value.healthSync shouldBe false

        perms.grantOnRequest = true
        setSync(true).getOrThrow() shouldBe true
        perms.requestCalls shouldBe 2
        appearance.state.value.healthSync shouldBe true
    }
}
