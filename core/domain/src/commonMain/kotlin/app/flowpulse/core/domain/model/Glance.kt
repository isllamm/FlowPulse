package app.flowpulse.core.domain.model

public enum class GlanceFlow { Focus, BreakOpen, Meeting }

/**
 * What the Lock Screen, Dynamic Island, widgets and the Android notification show.
 * Plain types only, so it maps 1:1 to Swift (Live Activity ContentState) and Glance.
 */
public data class GlanceSnapshot(
    val waterMl: Int,
    val goalMl: Int,
    val flow: GlanceFlow,
    /** Highest strain, 0..100, rounded to 5 so the Lock Screen is not updated every tick. */
    val strainPercent: Int,
    val dueKind: StrainKind?,
    /** Live Activity / ongoing notification visible? (setting on + onboarded + inside work hours) */
    val showOnLockScreen: Boolean,
    /** End of today's work hours; Live Activity stale date. */
    val workEndEpochMs: Long,
    /** "ar" or "en": native surfaces render in the app's language, not the phone's. */
    val languageTag: String = "ar",
    /** Non-null when nudges are temporarily paused (Lock Screen shows "Paused until HH:mm"). */
    val pausedUntilEpochMs: Long? = null,
    val pace: PaceStatus = PaceStatus.OnTrack,
    val isDayOff: Boolean = false,
    val sipMl: Int = 100,
    val glassMl: Int = 250,
    val bottleMl: Int = 500,
    val lastWaterLogId: String? = null,
    val lastWaterLogMl: Int? = null,
)
