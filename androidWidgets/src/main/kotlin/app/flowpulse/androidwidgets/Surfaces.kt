package app.flowpulse.androidwidgets

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.glance.appwidget.updateAll
import app.flowpulse.core.domain.model.GlanceFlow
import app.flowpulse.core.domain.model.GlanceSnapshot
import app.flowpulse.core.domain.model.LogSource
import app.flowpulse.core.domain.model.Milliliters
import app.flowpulse.core.domain.port.GlanceSurface
import app.flowpulse.core.domain.usecase.LogWaterFromGlanceUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.get

private val surfaceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

/** Re-renders the Home Screen widget whenever the snapshot changes. */
public class WidgetSurface(private val context: Context) : GlanceSurface {
    override fun publish(snapshot: GlanceSnapshot) {
        surfaceScope.launch { runCatching { FlowPulseWidget().updateAll(context) } }
    }
}

/**
 * Silent ongoing notification during work hours: water + flow state, "+250 ml" and "Start break".
 * Not a foreground service (plan §2). Shown only with notification permission.
 */
public class LockScreenNotificationSurface(private val context: Context) : GlanceSurface {
    @Volatile private var last: GlanceSnapshot? = null

    override fun publish(snapshot: GlanceSnapshot) {
        last = snapshot
        val manager = NotificationManagerCompat.from(context)
        if (!snapshot.showOnLockScreen || !canNotify()) {
            manager.cancel(NOTIFICATION_ID)
            return
        }
        val localized = context.inLanguage(snapshot.languageTag)
        ensureChannel(localized)
        runCatching { manager.notify(NOTIFICATION_ID, build(snapshot, localized)) }
    }

    /** Call after the user grants notification permission. */
    public fun refresh() { last?.let(::publish) }

    private fun canNotify(): Boolean =
        (Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()

    private fun ensureChannel(localized: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = context.getSystemService(NotificationManager::class.java)
        val existing = nm.getNotificationChannel(CHANNEL_ID)
        if (existing != null) {
            existing.name = localized.getString(R.string.channel_name)
            existing.description = localized.getString(R.string.channel_description)
            nm.createNotificationChannel(existing)
            return
        }
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, localized.getString(R.string.channel_name), NotificationManager.IMPORTANCE_LOW).apply {
                description = localized.getString(R.string.channel_description)
                setShowBadge(false)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            },
        )
    }

    private fun build(s: GlanceSnapshot, l: Context): android.app.Notification {
        val title = l.getString(
            when (s.flow) { GlanceFlow.BreakOpen -> R.string.flow_break; GlanceFlow.Meeting -> R.string.flow_meeting; GlanceFlow.Focus -> R.string.flow_focus },
        )
        var text = l.getString(R.string.water_of_goal, liters(s.waterMl, s.languageTag), liters(s.goalMl, s.languageTag))
        s.dueKind?.let { text += " · " + l.getString(R.string.due_suffix, l.getString(strainName(it))) }

        val logWater = PendingIntent.getBroadcast(
            context, 1, Intent(context, GlanceActionReceiver::class.java).setAction(ACTION_LOG_WATER),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val startBreak = PendingIntent.getActivity(
            context, 2, Intent(Intent.ACTION_VIEW, Uri.parse(GAZE_AND_SIP_LINK)).setPackage(context.packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val open = PendingIntent.getActivity(
            context, 3, Intent(Intent.ACTION_VIEW, Uri.parse(WATER_LINK)).setPackage(context.packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_flowpulse)
            .setColor(0xFF0284C7.toInt())
            .setContentTitle(title)
            .setContentText(text)
            .setProgress(s.goalMl.coerceAtLeast(1), s.waterMl.coerceAtMost(s.goalMl), false)
            .setContentIntent(open)
            .addAction(NotificationCompat.Action.Builder(0, l.getString(R.string.action_log_water), logWater).setAuthenticationRequired(false).build())
            .addAction(NotificationCompat.Action.Builder(0, l.getString(R.string.action_start_break), startBreak).build())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setTimeoutAfter((s.workEndEpochMs - System.currentTimeMillis()).coerceAtLeast(60_000))
            .build()
    }

    private companion object {
        const val CHANNEL_ID = "lock_screen_glance"
        const val NOTIFICATION_ID = 4201
    }
}

internal const val ACTION_LOG_WATER = "app.flowpulse.action.LOG_WATER"
internal const val EXTRA_NOTIFICATION_ID = "notification_id"

/** "+250 ml" from the notification. Works on the Lock Screen without unlocking. */
public class GlanceActionReceiver : BroadcastReceiver(), KoinComponent {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_LOG_WATER) return
        // From a break nudge: close that notification too.
        intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1).takeIf { it >= 0 }?.let { NotificationManagerCompat.from(context).cancel(it) }
        val pending = goAsync()
        surfaceScope.launch {
            try { get<LogWaterFromGlanceUseCase>()(Milliliters(250), LogSource.LockScreen) } finally { pending.finish() }
        }
    }
}

internal fun strainName(kind: app.flowpulse.core.domain.model.StrainKind): Int = when (kind) {
    app.flowpulse.core.domain.model.StrainKind.Eyes -> R.string.strain_eyes
    app.flowpulse.core.domain.model.StrainKind.Water -> R.string.strain_water
    app.flowpulse.core.domain.model.StrainKind.Wrists -> R.string.strain_wrists
    app.flowpulse.core.domain.model.StrainKind.Neck -> R.string.strain_neck
}
