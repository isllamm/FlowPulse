package app.flowpulse.androidwidgets

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import app.flowpulse.core.domain.model.Debt
import app.flowpulse.core.domain.model.NudgeKind
import app.flowpulse.core.domain.model.PlannedNudge
import app.flowpulse.core.domain.model.StrainKind
import app.flowpulse.core.domain.model.debt
import app.flowpulse.core.domain.port.CalendarEventsPort
import app.flowpulse.core.domain.port.NudgeScheduler
import app.flowpulse.core.domain.port.TimeSource
import app.flowpulse.core.domain.usecase.ObserveAppearanceUseCase
import app.flowpulse.core.domain.usecase.ObserveHydrationPrefsUseCase
import app.flowpulse.core.domain.usecase.ObserveStrainUseCase
import kotlinx.coroutines.flow.first
import kotlinx.datetime.toLocalDateTime
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.minutes

/**
 * Break nudges via WorkManager: inexact, battery friendly, survives reboots,
 * no exact-alarm permission (plan §2). One unique job per kind.
 */
public class WorkManagerNudgeScheduler(private val context: Context) : NudgeScheduler {
    // Android reads the language again when the nudge fires (see NudgeWorker).
    override fun replaceAll(nudges: List<PlannedNudge>, languageTag: String) {
        runCatching {
            val wm = WorkManager.getInstance(context)
            val now = System.currentTimeMillis()
            NudgeKind.entries.filter { k -> nudges.none { it.kind == k } }.forEach { wm.cancelUniqueWork(workName(it)) }
            nudges.forEach { n ->
                val request = OneTimeWorkRequestBuilder<NudgeWorker>()
                    .setInitialDelay((n.atEpochMs - now).coerceAtLeast(0), TimeUnit.MILLISECONDS)
                    .setInputData(workDataOf(KEY_KIND to n.kind.name))
                    .addTag(TAG)
                    .build()
                wm.enqueueUniqueWork(workName(n.kind), ExistingWorkPolicy.REPLACE, request)
            }
        }
    }

    private fun workName(kind: NudgeKind) = "nudge-${kind.name}"

    internal companion object {
        const val TAG = "flowpulse-nudge"
        const val KEY_KIND = "kind"
    }
}

/**
 * Fires a nudge. Checks again first: the plan may be stale if the process was killed
 * (e.g. you took a break on another surface). Shows nothing if the break is no longer due.
 */
public class NudgeWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params), KoinComponent {
    override suspend fun doWork(): Result {
        val kind = inputData.getString(WorkManagerNudgeScheduler.KEY_KIND)
            ?.let { name -> NudgeKind.entries.firstOrNull { it.name == name } } ?: return Result.success()
        if (!stillDue(kind)) return Result.success()
        val language = runCatching { get<ObserveAppearanceUseCase>()().first().language.tag }.getOrDefault("ar")
        NudgeNotifications.show(applicationContext, kind, language)
        return Result.success()
    }

    private suspend fun stillDue(kind: NudgeKind): Boolean = runCatching {
        val app = get<ObserveAppearanceUseCase>()().first()
        if (!app.breakNudges || !app.onboardingDone) return false
        val time = get<TimeSource>()
        val prefs = get<ObserveHydrationPrefsUseCase>()().first()
        val nowInstant = time.clock.now()
        val now = nowInstant.toLocalDateTime(time.zone()).time
        if (now < prefs.workStart || now >= prefs.workEnd) return false
        if (app.calendarShield) {
            val cal = get<CalendarEventsPort>()
            if (cal.hasPermission() && cal.busyMeetings(nowInstant - 1.minutes, nowInstant + 1.minutes).any { it.contains(nowInstant) }) {
                return false
            }
        }
        val strain = get<ObserveStrainUseCase>()().first()
        fun due(k: StrainKind) = strain.debt(k).ratio >= DUE_TOLERANCE
        when (kind) {
            NudgeKind.Eyes -> due(StrainKind.Eyes)
            NudgeKind.Water -> due(StrainKind.Water)
            NudgeKind.Wrists -> due(StrainKind.Wrists)
            NudgeKind.Neck -> due(StrainKind.Neck)
            NudgeKind.GazeAndSip -> due(StrainKind.Eyes) || due(StrainKind.Water)
        }
    }.getOrDefault(false)

    private companion object {
        /** WorkManager may run a little early; accept 90% of due. */
        const val DUE_TOLERANCE = Debt.DUE * 0.9f
    }
}

internal object NudgeNotifications {
    private const val CHANNEL_ID = "break_nudges"

    fun show(appContext: Context, kind: NudgeKind, languageTag: String) {
        if (!canNotify(appContext)) return
        val context = appContext.inLanguage(languageTag)
        ensureChannel(context)
        val (title, text) = when (kind) {
            NudgeKind.Eyes -> R.string.nudge_eyes_title to R.string.nudge_eyes_text
            NudgeKind.Water -> R.string.nudge_water_title to R.string.nudge_water_text
            NudgeKind.Wrists -> R.string.nudge_wrists_title to R.string.nudge_wrists_text
            NudgeKind.Neck -> R.string.nudge_neck_title to R.string.nudge_neck_text
            NudgeKind.GazeAndSip -> R.string.nudge_combo_title to R.string.nudge_combo_text
        }
        val id = notificationId(kind)
        val startBreak = PendingIntent.getActivity(
            context, id, Intent(Intent.ACTION_VIEW, Uri.parse("flowpulse://ritual/${kind.ritual.name}")).setPackage(context.packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_flowpulse)
            .setColor(0xFF0284C7.toInt())
            .setContentTitle(context.getString(title))
            .setContentText(context.getString(text))
            .setStyle(NotificationCompat.BigTextStyle().bigText(context.getString(text)))
            .setContentIntent(startBreak)
            .addAction(0, context.getString(R.string.action_start_break_short), startBreak)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setTimeoutAfter(TimeUnit.MINUTES.toMillis(30)) // stale after 30 min: no pile-up
        if (kind.offersWater) {
            val logWater = PendingIntent.getBroadcast(
                context, id + 100,
                Intent(context, GlanceActionReceiver::class.java).setAction(ACTION_LOG_WATER).putExtra(EXTRA_NOTIFICATION_ID, id),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(
                NotificationCompat.Action.Builder(0, context.getString(R.string.action_log_water), logWater)
                    .setAuthenticationRequired(false).build(),
            )
        }
        runCatching { NotificationManagerCompat.from(context).notify(id, builder.build()) }
    }

    private fun notificationId(kind: NudgeKind) = 5000 + kind.ordinal

    private fun canNotify(context: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = context.getSystemService(NotificationManager::class.java)
        val existing = nm.getNotificationChannel(CHANNEL_ID)
        if (existing != null) {
            existing.name = context.getString(R.string.nudge_channel_name)
            existing.description = context.getString(R.string.nudge_channel_description)
            nm.createNotificationChannel(existing)
            return
        }
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, context.getString(R.string.nudge_channel_name), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = context.getString(R.string.nudge_channel_description)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 40, 80, 40) // two soft taps, "water ripple"
                setShowBadge(false)
            },
        )
    }
}
