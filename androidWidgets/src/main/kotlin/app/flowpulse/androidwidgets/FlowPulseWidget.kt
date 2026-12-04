package app.flowpulse.androidwidgets

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.flowpulse.core.domain.model.GlanceFlow
import app.flowpulse.core.domain.model.GlanceSnapshot
import app.flowpulse.core.domain.model.LogSource
import app.flowpulse.core.domain.model.Milliliters
import app.flowpulse.core.domain.model.PaceStatus
import app.flowpulse.core.domain.model.StrainKind
import app.flowpulse.core.domain.usecase.LogWaterFromGlanceUseCase
import app.flowpulse.core.domain.usecase.ObserveGlanceSnapshotUseCase
import app.flowpulse.core.domain.usecase.TogglePauseFromGlanceUseCase
import app.flowpulse.core.domain.usecase.UndoLastWaterFromGlanceUseCase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import java.util.Locale
import kotlin.time.Instant

/** Calm matte Sage & Sand palette for Android Glance widgets (docs/design-guide.md §2). */
private object WidgetColors {
    val surface = ColorProvider(day = Color(0xFFFBFAF6), night = Color(0xFF232725))
    val secondaryButton = ColorProvider(day = Color(0xFFF4F1EA), night = Color(0xFF1B1E1C))
    val textPrimary = ColorProvider(day = Color(0xFF2A2E2B), night = Color(0xFFE6E8E3))
    val textSecondary = ColorProvider(day = Color(0xFF5E645F), night = Color(0xFFA3AAA4))
    val accent = ColorProvider(day = Color(0xFF56735F), night = Color(0xFF93B3A1))
    val onAccent = ColorProvider(day = Color.White, night = Color(0xFF1B1E1C))
    val water = ColorProvider(day = Color(0xFF668893), night = Color(0xFF8FAAB3))
    val due = ColorProvider(day = Color(0xFFB0895A), night = Color(0xFFC9A574))
    val dueText = ColorProvider(day = Color(0xFF7D5F38), night = Color(0xFFC9A574))
    val track = ColorProvider(day = Color(0xFFE3DED3), night = Color(0xFF2E3330))
}

private val KEY_AMOUNT_ML = ActionParameters.Key<Int>("amount_ml")

/** Home Screen widget: water pace, custom vessels, undo, pause/resume, and smart break link. */
public class FlowPulseWidget : GlanceAppWidget(), KoinComponent {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = withTimeoutOrNull(3_000) { get<ObserveGlanceSnapshotUseCase>()().first() }
        val localized = context.inLanguage(snapshot?.languageTag ?: "ar")
        provideContent { WidgetContent(localized, snapshot) }
    }
}

internal fun recommendedBreak(dueKind: StrainKind?, pace: PaceStatus): Pair<String, Int> = when (dueKind) {
    StrainKind.Eyes ->
        if (pace == PaceStatus.Behind) GAZE_AND_SIP_LINK to R.string.action_start_break
        else "flowpulse://ritual/Gaze202020" to R.string.break_eyes_short
    StrainKind.Wrists -> "flowpulse://ritual/CarpalGlide" to R.string.break_wrists_short
    StrainKind.Neck -> "flowpulse://ritual/TechNeckOpener" to R.string.break_neck_short
    StrainKind.Water, null -> GAZE_AND_SIP_LINK to R.string.action_start_break
}

private fun formatCompactVolume(ml: Int, tag: String): String {
    val ar = tag.startsWith("ar")
    return if (ml >= 1_000) {
        val liters = (ml / 100.0).let { kotlin.math.round(it) / 10.0 }
        val formatted = if (liters % 1.0 == 0.0) liters.toInt().toString() else String.format(Locale.ROOT, "%.1f", liters)
        "$formatted ${if (ar) "لتر" else "L"}"
    } else {
        "$ml ${if (ar) "مل" else "ml"}"
    }
}

@Composable
private fun WidgetContent(context: Context, s: GlanceSnapshot?) {
    val size = LocalSize.current
    val isMediumOrLarger = size.width >= 220.dp
    val isLarge = isMediumOrLarger && size.height >= 190.dp

    val water = s?.waterMl ?: 0
    val goal = s?.goalMl ?: 2_000
    val tag = s?.languageTag ?: "ar"
    val pace = s?.pace ?: PaceStatus.OnTrack
    val isDayOff = s?.isDayOff ?: false
    val sipMl = s?.sipMl ?: 100
    val glassMl = s?.glassMl ?: 250
    val bottleMl = s?.bottleMl ?: 500
    val lastLogId = s?.lastWaterLogId
    val lastLogMl = s?.lastWaterLogMl

    val nowMs = System.currentTimeMillis()
    val pausedUntil = s?.pausedUntilEpochMs?.takeIf { it > nowMs }
    val isPaused = pausedUntil != null
    val dueKind = if (isPaused || isDayOff) null else s?.dueKind
    val isBreakOrDue = !isPaused && !isDayOff && (s?.flow == GlanceFlow.BreakOpen || dueKind != null)

    val statusText = when {
        isPaused -> {
            val t = Instant.fromEpochMilliseconds(pausedUntil!!).toLocalDateTime(TimeZone.currentSystemDefault()).time
            val hm = "${t.hour.toString().padStart(2, '0')}:${t.minute.toString().padStart(2, '0')}"
            context.getString(R.string.flow_paused_until, hm)
        }
        isDayOff -> context.getString(R.string.flow_day_off)
        s?.flow == GlanceFlow.BreakOpen -> context.getString(R.string.flow_break).substringBefore(" ·")
        s?.flow == GlanceFlow.Meeting -> context.getString(R.string.flow_meeting).substringBefore(" ·")
        else -> context.getString(R.string.flow_focus).substringBefore(" ·")
    }
    val dotColor = when {
        isPaused || isDayOff || s?.flow == GlanceFlow.Meeting -> WidgetColors.textSecondary
        isBreakOrDue -> WidgetColors.due
        else -> WidgetColors.accent
    }

    val remainingMl = (goal - water).coerceAtLeast(0)
    val paceLabel = when {
        remainingMl == 0 -> context.getString(R.string.pace_goal_reached)
        isDayOff -> context.getString(R.string.water_remaining, formatCompactVolume(remainingMl, tag))
        pace == PaceStatus.Behind ->
            "${context.getString(R.string.pace_behind)} · ${context.getString(R.string.water_remaining, formatCompactVolume(remainingMl, tag))}"
        else -> context.getString(R.string.water_remaining, formatCompactVolume(remainingMl, tag))
    }
    val compactSubLabel = when {
        remainingMl == 0 -> context.getString(R.string.pace_goal_reached)
        else -> context.getString(R.string.water_remaining, formatCompactVolume(remainingMl, tag))
    }
    val paceColor = when {
        remainingMl == 0 -> WidgetColors.accent
        !isDayOff && pace == PaceStatus.Behind -> WidgetColors.dueText
        else -> WidgetColors.textSecondary
    }

    val (breakUri, breakLabelRes) = recommendedBreak(dueKind, pace)
    val openWater = Intent(Intent.ACTION_VIEW, Uri.parse(WATER_LINK)).setPackage(context.packageName)
    val startBreak = Intent(Intent.ACTION_VIEW, Uri.parse(breakUri)).setPackage(context.packageName)

    Column(
        GlanceModifier.fillMaxSize().cornerRadius(20.dp).background(WidgetColors.surface).padding(14.dp)
            .clickable(actionStartActivity(openWater)),
    ) {
        // Header row: status dot + status + optional due pill + Pause/Resume pill
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(GlanceModifier.size(8.dp).cornerRadius(4.dp).background(dotColor)) {}
            Spacer(GlanceModifier.width(6.dp))
            Text(
                statusText,
                style = TextStyle(color = WidgetColors.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium),
                maxLines = 1,
                modifier = GlanceModifier.defaultWeight(),
            )
            if (isMediumOrLarger && dueKind != null) {
                Text(
                    context.getString(R.string.due_suffix, context.getString(strainName(dueKind))),
                    style = TextStyle(color = WidgetColors.dueText, fontSize = 11.sp, fontWeight = FontWeight.Medium),
                    maxLines = 1,
                )
                Spacer(GlanceModifier.width(6.dp))
            }
            if (!isDayOff) {
                Box(
                    GlanceModifier.cornerRadius(12.dp).background(WidgetColors.secondaryButton)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .clickable(actionRunCallback<TogglePauseCallback>()),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        context.getString(if (isPaused) R.string.action_resume else R.string.action_pause_1h),
                        style = TextStyle(color = WidgetColors.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium),
                        maxLines = 1,
                    )
                }
            }
        }

        Spacer(GlanceModifier.height(6.dp))

        if (!isMediumOrLarger) {
            // Compact (2x2): hero metric, remaining/goal caption, bar, +glass & Undo
            Text(
                liters(water, tag),
                style = TextStyle(color = WidgetColors.textPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
            )
            Text(
                compactSubLabel,
                style = TextStyle(color = paceColor, fontSize = 12.sp, fontWeight = FontWeight.Medium),
                maxLines = 1,
            )
            Spacer(GlanceModifier.height(8.dp))
            LinearProgressIndicator(
                progress = if (goal > 0) (water.toFloat() / goal).coerceIn(0f, 1f) else 0f,
                modifier = GlanceModifier.fillMaxWidth().height(6.dp),
                color = WidgetColors.water,
                backgroundColor = WidgetColors.track,
            )
            Spacer(GlanceModifier.defaultWeight())
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    GlanceModifier.defaultWeight().height(40.dp).cornerRadius(14.dp).background(WidgetColors.accent)
                        .clickable(actionRunCallback<LogWaterCallback>(actionParametersOf(KEY_AMOUNT_ML to glassMl))),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        context.getString(R.string.action_add_ml, glassMl),
                        style = TextStyle(color = WidgetColors.onAccent, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                        maxLines = 1,
                    )
                }
                if (lastLogId != null) {
                    Spacer(GlanceModifier.width(6.dp))
                    Box(
                        GlanceModifier.height(40.dp).cornerRadius(14.dp).background(WidgetColors.secondaryButton)
                            .padding(horizontal = 10.dp)
                            .clickable(actionRunCallback<UndoLastWaterCallback>()),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            context.getString(R.string.action_undo),
                            style = TextStyle(color = WidgetColors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium),
                            maxLines = 1,
                        )
                    }
                }
            }
        } else {
            // Medium (4x2 default) & Large (4x3): full metric row + bar
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Text(
                    liters(water, tag),
                    style = TextStyle(color = WidgetColors.textPrimary, fontSize = 26.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                )
                Spacer(GlanceModifier.width(6.dp))
                Text(
                    context.getString(R.string.of_goal, liters(goal, tag)),
                    style = TextStyle(color = WidgetColors.textSecondary, fontSize = 12.sp),
                    maxLines = 1,
                    modifier = GlanceModifier.defaultWeight(),
                )
                Text(
                    paceLabel,
                    style = TextStyle(color = paceColor, fontSize = 11.sp, fontWeight = FontWeight.Medium),
                    maxLines = 1,
                )
            }
            Spacer(GlanceModifier.height(6.dp))
            LinearProgressIndicator(
                progress = if (goal > 0) (water.toFloat() / goal).coerceIn(0f, 1f) else 0f,
                modifier = GlanceModifier.fillMaxWidth().height(6.dp),
                color = WidgetColors.water,
                backgroundColor = WidgetColors.track,
            )

            if (isLarge) {
                Spacer(GlanceModifier.height(12.dp))
                // 3-vessel custom preset row (Sip, Glass [primary], Bottle)
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    VesselTile(
                        title = context.getString(R.string.vessel_sip),
                        amountText = context.getString(R.string.action_add_ml, sipMl),
                        primary = false,
                        modifier = GlanceModifier.defaultWeight(),
                        amountMl = sipMl,
                    )
                    Spacer(GlanceModifier.width(8.dp))
                    VesselTile(
                        title = context.getString(R.string.vessel_glass),
                        amountText = context.getString(R.string.action_add_ml, glassMl),
                        primary = true,
                        modifier = GlanceModifier.defaultWeight(),
                        amountMl = glassMl,
                    )
                    Spacer(GlanceModifier.width(8.dp))
                    VesselTile(
                        title = context.getString(R.string.vessel_bottle),
                        amountText = context.getString(R.string.action_add_ml, bottleMl),
                        primary = false,
                        modifier = GlanceModifier.defaultWeight(),
                        amountMl = bottleMl,
                    )
                }
                Spacer(GlanceModifier.defaultWeight())
                // Bottom row: smart break + detailed Undo
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        GlanceModifier.defaultWeight().height(40.dp).cornerRadius(14.dp)
                            .background(WidgetColors.secondaryButton)
                            .clickable(actionStartActivity(startBreak)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            context.getString(breakLabelRes),
                            style = TextStyle(color = WidgetColors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium),
                            maxLines = 1,
                        )
                    }
                    if (lastLogId != null && lastLogMl != null) {
                        Spacer(GlanceModifier.width(8.dp))
                        Box(
                            GlanceModifier.height(40.dp).cornerRadius(14.dp)
                                .background(WidgetColors.secondaryButton)
                                .padding(horizontal = 12.dp)
                                .clickable(actionRunCallback<UndoLastWaterCallback>()),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                context.getString(R.string.action_undo_amount, lastLogMl),
                                style = TextStyle(color = WidgetColors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium),
                                maxLines = 1,
                            )
                        }
                    }
                }
            } else {
                Spacer(GlanceModifier.defaultWeight())
                // Medium (4x2) action bar: +Glass (primary), +Bottle, Smart Break, optional Undo
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        GlanceModifier.defaultWeight().height(40.dp).cornerRadius(14.dp)
                            .background(WidgetColors.accent)
                            .clickable(actionRunCallback<LogWaterCallback>(actionParametersOf(KEY_AMOUNT_ML to glassMl))),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            context.getString(R.string.action_add_ml, glassMl),
                            style = TextStyle(color = WidgetColors.onAccent, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                            maxLines = 1,
                        )
                    }
                    Spacer(GlanceModifier.width(6.dp))
                    Box(
                        GlanceModifier.height(40.dp).cornerRadius(14.dp)
                            .background(WidgetColors.secondaryButton)
                            .padding(horizontal = 10.dp)
                            .clickable(actionRunCallback<LogWaterCallback>(actionParametersOf(KEY_AMOUNT_ML to bottleMl))),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            context.getString(R.string.action_add_ml, bottleMl),
                            style = TextStyle(color = WidgetColors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium),
                            maxLines = 1,
                        )
                    }
                    Spacer(GlanceModifier.width(6.dp))
                    Box(
                        GlanceModifier.defaultWeight().height(40.dp).cornerRadius(14.dp)
                            .background(WidgetColors.secondaryButton)
                            .padding(horizontal = 8.dp)
                            .clickable(actionStartActivity(startBreak)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            context.getString(breakLabelRes),
                            style = TextStyle(color = WidgetColors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium),
                            maxLines = 1,
                        )
                    }
                    if (lastLogId != null) {
                        Spacer(GlanceModifier.width(6.dp))
                        Box(
                            GlanceModifier.height(40.dp).cornerRadius(14.dp)
                                .background(WidgetColors.secondaryButton)
                                .padding(horizontal = 10.dp)
                                .clickable(actionRunCallback<UndoLastWaterCallback>()),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                context.getString(R.string.action_undo),
                                style = TextStyle(color = WidgetColors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VesselTile(
    title: String,
    amountText: String,
    primary: Boolean,
    modifier: GlanceModifier = GlanceModifier,
    amountMl: Int,
) {
    val bg = if (primary) WidgetColors.accent else WidgetColors.secondaryButton
    val fg = if (primary) WidgetColors.onAccent else WidgetColors.textPrimary
    val subFg = if (primary) WidgetColors.onAccent else WidgetColors.textSecondary
    Column(
        modifier.height(56.dp).cornerRadius(14.dp).background(bg).padding(horizontal = 8.dp, vertical = 6.dp)
            .clickable(actionRunCallback<LogWaterCallback>(actionParametersOf(KEY_AMOUNT_ML to amountMl))),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = TextStyle(color = subFg, fontSize = 11.sp, fontWeight = FontWeight.Medium), maxLines = 1)
        Text(amountText, style = TextStyle(color = fg, fontSize = 13.sp, fontWeight = FontWeight.Bold), maxLines = 1)
    }
}

/** Logs the requested vessel volume from the widget (defaults to 250 ml). */
public class LogWaterCallback : ActionCallback, KoinComponent {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val ml = (parameters[KEY_AMOUNT_ML] ?: 250).coerceIn(25, 2_000)
        get<LogWaterFromGlanceUseCase>()(Milliliters(ml), LogSource.Widget)
    }
}

/** Undoes today's latest water log directly from the widget. */
public class UndoLastWaterCallback : ActionCallback, KoinComponent {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        get<UndoLastWaterFromGlanceUseCase>()()
    }
}

/** Toggles 1-hour nudge pause vs resume from the widget header. */
public class TogglePauseCallback : ActionCallback, KoinComponent {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        get<TogglePauseFromGlanceUseCase>()()
    }
}

public class FlowPulseWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = FlowPulseWidget()
}
