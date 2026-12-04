package app.flowpulse.core.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import app.flowpulse.core.domain.model.AppLanguage
import app.flowpulse.core.domain.model.AppearancePrefs
import app.flowpulse.core.domain.model.DayHours
import app.flowpulse.core.domain.model.HydrationPrefs
import app.flowpulse.core.domain.model.Milliliters
import app.flowpulse.core.domain.model.QuietWindow
import app.flowpulse.core.domain.model.StrainPreset
import app.flowpulse.core.domain.model.ThemeMode
import app.flowpulse.core.domain.model.WorkSchedule
import app.flowpulse.core.domain.port.AppearanceReader
import app.flowpulse.core.domain.port.AppearanceWriter
import app.flowpulse.core.domain.port.HydrationPrefsReader
import app.flowpulse.core.domain.port.HydrationPrefsWriter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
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
            p[WORK_DAYS] = next.workDays.joinToString(",") { it.name }
            p[DAY_OVERRIDES] = encodeDayOverrides(next.dayHoursOverrides)
            p[STRAIN_PRESET] = next.strainPreset.name
            val q = next.quietWindow
            if (q != null) {
                p[QUIET_START] = q.start.toString()
                p[QUIET_END] = q.end.toString()
            } else {
                p.remove(QUIET_START)
                p.remove(QUIET_END)
            }
            val paused = next.pausedUntilEpochMs
            if (paused != null) p[PAUSED_UNTIL_MS] = paused else p.remove(PAUSED_UNTIL_MS)
            val dayOff = next.dayOffUntil
            if (dayOff != null) p[DAY_OFF_UNTIL] = dayOff.toString() else p.remove(DAY_OFF_UNTIL)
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
        val lang = enumValueOrDefault(this[LANGUAGE] ?: "", AppLanguage.Arabic)
        val rawDays = this[WORK_DAYS]
        val parsedDays = when {
            rawDays == null -> WorkSchedule.defaultDaysFor(lang)
            rawDays.isBlank() -> emptySet()
            else -> rawDays.split(",").mapNotNull { name -> DayOfWeek.entries.firstOrNull { it.name == name.trim() } }.toSet()
        }
        val quietStart = this[QUIET_START]?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
        val quietEnd = this[QUIET_END]?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
        val quietWindow = if (quietStart != null && quietEnd != null && quietEnd > quietStart) {
            QuietWindow(quietStart, quietEnd)
        } else null
        return HydrationPrefs(
            dailyGoal = Milliliters(this[GOAL] ?: d.dailyGoal.value),
            bundleWithEyeBreaks = this[BUNDLE] ?: d.bundleWithEyeBreaks,
            eveningWindDown = this[WIND_DOWN] ?: d.eveningWindDown,
            workStart = this[WORK_START]?.let(LocalTime::parse) ?: d.workStart,
            workEnd = this[WORK_END]?.let(LocalTime::parse) ?: d.workEnd,
            bedtime = this[BEDTIME]?.let(LocalTime::parse) ?: d.bedtime,
            workDays = parsedDays,
            dayHoursOverrides = decodeDayOverrides(this[DAY_OVERRIDES]),
            strainPreset = enumValueOrDefault(this[STRAIN_PRESET] ?: "", StrainPreset.Default),
            quietWindow = quietWindow,
            pausedUntilEpochMs = this[PAUSED_UNTIL_MS],
            dayOffUntil = this[DAY_OFF_UNTIL]?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
        )
    }

    private fun encodeDayOverrides(overrides: Map<DayOfWeek, DayHours>): String =
        overrides.entries.joinToString(";") { (day, h) -> "${day.name}=${h.start}-${h.end}" }

    private fun decodeDayOverrides(raw: String?): Map<DayOfWeek, DayHours> {
        if (raw.isNullOrBlank()) return emptyMap()
        return raw.split(";").mapNotNull { entry ->
            val parts = entry.split("=")
            if (parts.size != 2) return@mapNotNull null
            val day = DayOfWeek.entries.firstOrNull { it.name == parts[0].trim() } ?: return@mapNotNull null
            val times = parts[1].split("-")
            if (times.size != 2) return@mapNotNull null
            val start = runCatching { LocalTime.parse(times[0].trim()) }.getOrNull() ?: return@mapNotNull null
            val end = runCatching { LocalTime.parse(times[1].trim()) }.getOrNull() ?: return@mapNotNull null
            day to DayHours(start, end)
        }.toMap()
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
        val WORK_DAYS = stringPreferencesKey("hydration.work_days")
        val DAY_OVERRIDES = stringPreferencesKey("hydration.day_hours_overrides")
        val STRAIN_PRESET = stringPreferencesKey("hydration.strain_preset")
        val QUIET_START = stringPreferencesKey("hydration.quiet_start")
        val QUIET_END = stringPreferencesKey("hydration.quiet_end")
        val PAUSED_UNTIL_MS = longPreferencesKey("hydration.paused_until_ms")
        val DAY_OFF_UNTIL = stringPreferencesKey("hydration.day_off_until")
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
