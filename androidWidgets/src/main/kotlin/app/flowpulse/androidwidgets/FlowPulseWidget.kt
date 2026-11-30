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
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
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
import app.flowpulse.core.domain.usecase.LogWaterFromGlanceUseCase
import app.flowpulse.core.domain.usecase.ObserveGlanceSnapshotUseCase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.core.component.KoinComponent
import org.koin.core.component.get

/** Liquid Glass palette for Glance (no blur in widgets: translucent fill + rounded corners). */
private object WidgetColors {
    val surface = ColorProvider(day = Color(0xEBF7FCFD), night = Color(0xE00A2331))
    val textPrimary = ColorProvider(day = Color(0xFF0B2533), night = Color(0xFFE6F6FC))
    val textSecondary = ColorProvider(day = Color(0xFF3B5868), night = Color(0xFF9CC3D3))
    val accent = ColorProvider(day = Color(0xFF075985), night = Color(0xFF38BDF8))
    val onAccent = ColorProvider(day = Color.White, night = Color(0xFF031520))
    val water = ColorProvider(day = Color(0xFF0EA5E9), night = Color(0xFF38BDF8))
    val boundary = ColorProvider(day = Color(0xFF115E59), night = Color(0xFF2DD4BF))
    val track = ColorProvider(day = Color(0x1A0B2533), night = Color(0x1FE6F6FC))
}

/** Home Screen widget: today's water, flow state, +250 ml. Reads the same database as the app. */
public class FlowPulseWidget : GlanceAppWidget(), KoinComponent {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = withTimeoutOrNull(3_000) { get<ObserveGlanceSnapshotUseCase>()().first() }
        val localized = context.inLanguage(snapshot?.languageTag ?: "ar")
        provideContent { WidgetContent(localized, snapshot) }
    }
}

@Composable
private fun WidgetContent(context: Context, s: GlanceSnapshot?) {
    val water = s?.waterMl ?: 0
    val goal = s?.goalMl ?: 2000
    val tag = s?.languageTag ?: "ar"
    val open = Intent(Intent.ACTION_VIEW, Uri.parse(WATER_LINK)).setPackage(context.packageName)
    Column(
        GlanceModifier.fillMaxSize().cornerRadius(24.dp).background(WidgetColors.surface).padding(14.dp)
            .clickable(actionStartActivity(open)),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(GlanceModifier.size(8.dp).cornerRadius(4.dp).background(if (s?.flow == GlanceFlow.BreakOpen) WidgetColors.boundary else WidgetColors.accent)) {}
            Spacer(GlanceModifier.width(6.dp))
            Text(
                context.getString(
                    when (s?.flow) { GlanceFlow.BreakOpen -> R.string.flow_break; GlanceFlow.Meeting -> R.string.flow_meeting; else -> R.string.flow_focus },
                ).substringBefore(" ·"),
                style = TextStyle(color = WidgetColors.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium),
                maxLines = 1,
            )
        }
        Spacer(GlanceModifier.height(4.dp))
        Text(liters(water, tag), style = TextStyle(color = WidgetColors.textPrimary, fontSize = 28.sp, fontWeight = FontWeight.Bold))
        Text(context.getString(R.string.of_goal, liters(goal, tag)), style = TextStyle(color = WidgetColors.textSecondary, fontSize = 12.sp))
        Spacer(GlanceModifier.height(8.dp))
        LinearProgressIndicator(
            progress = if (goal > 0) (water.toFloat() / goal).coerceIn(0f, 1f) else 0f,
            modifier = GlanceModifier.fillMaxWidth().height(6.dp),
            color = WidgetColors.water,
            backgroundColor = WidgetColors.track,
        )
        Spacer(GlanceModifier.defaultWeight())
        Box(
            GlanceModifier.fillMaxWidth().height(40.dp).cornerRadius(20.dp).background(WidgetColors.accent)
                .clickable(actionRunCallback<LogWaterCallback>()),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                context.getString(R.string.action_log_water),
                style = TextStyle(color = WidgetColors.onAccent, fontSize = 14.sp, fontWeight = FontWeight.Bold),
            )
        }
    }
}

/** "+250 ml" from the widget. */
public class LogWaterCallback : ActionCallback, KoinComponent {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        get<LogWaterFromGlanceUseCase>()(Milliliters(250), LogSource.Widget)
    }
}

public class FlowPulseWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = FlowPulseWidget()
}
