package app.flowpulse.core.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import app.flowpulse.core.domain.model.AppLanguage
import app.flowpulse.core.domain.model.AppearancePrefs
import app.flowpulse.core.domain.model.HydrationPrefs
import app.flowpulse.core.domain.model.Milliliters
import app.flowpulse.core.domain.model.ThemeMode
import app.flowpulse.core.domain.port.AppearanceReader
import app.flowpulse.core.domain.port.AppearanceWriter
import app.flowpulse.core.domain.port.HydrationPrefsReader
import app.flowpulse.core.domain.port.HydrationPrefsWriter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalTime

internal class DataStorePrefs(private val store: DataStore<Preferences>) :
    HydrationPrefsReader, HydrationPrefsWriter {

    // ---- Hydration ----
    override fun observe(): Flow<HydrationPrefs> =
        store.data.map { it.toHydration() }.distinctUntilChanged()

    override suspend fun update(transform: (HydrationPrefs) -> HydrationPrefs): Result<Unit> = runCatching {
        store.edit { p ->
            val next = transform(p.toHydration())
            p[GOAL] = next.dailyGoal.value
            p[BUNDLE] = next.bundleWithEyeBreaks
            p[WIND_DOWN] = next.eveningWindDown
            p[WORK_START] = next.workStart.toString()
            p[WORK_END] = next.workEnd.toString()
            p[BEDTIME] = next.bedtime.toString()
        }
    }

    // ---- Appearance (separate interfaces, same file) ----
    val appearance: AppearanceReader = object : AppearanceReader {
        override fun observe(): Flow<AppearancePrefs> =
            store.data.map { it.toAppearance() }.distinctUntilChanged()
    }

    val appearanceWriter: AppearanceWriter = object : AppearanceWriter {
        override suspend fun update(transform: (AppearancePrefs) -> AppearancePrefs): Result<Unit> = runCatching {
            store.edit { p ->
                val next = transform(p.toAppearance())
                p[THEME] = next.themeMode.name
                p[REDUCE_TRANSPARENCY] = next.reduceTransparency
                p[REDUCE_MOTION] = next.reduceMotion
                p[ONBOARDING_DONE] = next.onboardingDone
                p[LOCK_SCREEN_GLANCE] = next.lockScreenGlance
                p[BREAK_NUDGES] = next.breakNudges
                p[SOUND_ON_SILENT] = next.soundOnSilent
                p[CALENDAR_SHIELD] = next.calendarShield
                p[HEALTH_SYNC] = next.healthSync
                p[LANGUAGE] = next.language.name
            }
        }
    }

    private fun Preferences.toHydration(): HydrationPrefs {
        val d = HydrationPrefs()
        return HydrationPrefs(
            dailyGoal = Milliliters(this[GOAL] ?: d.dailyGoal.value),
            bundleWithEyeBreaks = this[BUNDLE] ?: d.bundleWithEyeBreaks,
            eveningWindDown = this[WIND_DOWN] ?: d.eveningWindDown,
            workStart = this[WORK_START]?.let(LocalTime::parse) ?: d.workStart,
            workEnd = this[WORK_END]?.let(LocalTime::parse) ?: d.workEnd,
            bedtime = this[BEDTIME]?.let(LocalTime::parse) ?: d.bedtime,
        )
    }

    private fun Preferences.toAppearance() = AppearancePrefs(
        themeMode = enumValueOrDefault(this[THEME] ?: "", ThemeMode.System),
        reduceTransparency = this[REDUCE_TRANSPARENCY] ?: false,
        reduceMotion = this[REDUCE_MOTION] ?: false,
        onboardingDone = this[ONBOARDING_DONE] ?: false,
        lockScreenGlance = this[LOCK_SCREEN_GLANCE] ?: true,
        breakNudges = this[BREAK_NUDGES] ?: true,
        soundOnSilent = this[SOUND_ON_SILENT] ?: false,
        calendarShield = this[CALENDAR_SHIELD] ?: false,
        healthSync = this[HEALTH_SYNC] ?: false,
        language = enumValueOrDefault(this[LANGUAGE] ?: "", AppLanguage.Arabic),
    )

    private companion object {
        val GOAL = intPreferencesKey("hydration.goal_ml")
        val BUNDLE = booleanPreferencesKey("hydration.bundle")
        val WIND_DOWN = booleanPreferencesKey("hydration.wind_down")
        val WORK_START = stringPreferencesKey("hydration.work_start")
        val WORK_END = stringPreferencesKey("hydration.work_end")
        val BEDTIME = stringPreferencesKey("hydration.bedtime")
        val THEME = stringPreferencesKey("appearance.theme")
        val REDUCE_TRANSPARENCY = booleanPreferencesKey("appearance.reduce_transparency")
        val REDUCE_MOTION = booleanPreferencesKey("appearance.reduce_motion")
        val ONBOARDING_DONE = booleanPreferencesKey("app.onboarding_done")
        val LOCK_SCREEN_GLANCE = booleanPreferencesKey("app.lock_screen_glance")
        val BREAK_NUDGES = booleanPreferencesKey("app.break_nudges")
        val SOUND_ON_SILENT = booleanPreferencesKey("app.sound_on_silent")
        val CALENDAR_SHIELD = booleanPreferencesKey("app.calendar_shield")
        val HEALTH_SYNC = booleanPreferencesKey("app.health_sync")
        val LANGUAGE = stringPreferencesKey("app.language")
    }
}
