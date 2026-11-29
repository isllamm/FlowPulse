package app.flowpulse.core.platform

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.CalendarContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import app.flowpulse.core.domain.model.CalendarMeeting
import app.flowpulse.core.domain.port.CalendarEventsPort
import app.flowpulse.core.domain.port.HapticsPort
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.Module
import org.koin.dsl.module
import kotlin.time.Instant

public actual fun platformFeedbackModule(): Module = module {
    single<HapticsPort> { AndroidHaptics(androidContext()) }
    single<CalendarEventsPort> { AndroidCalendarEvents(androidContext()) }
}

internal class AndroidHaptics(context: Context) : HapticsPort {
    private val vibrator: Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }

    override fun light() = vibrate(VibrationEffect.EFFECT_TICK, 12)
    override fun success() = vibrate(VibrationEffect.EFFECT_DOUBLE_CLICK, 30)

    private fun vibrate(predefined: Int, fallbackMs: Long) {
        val v = vibrator ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) v.vibrate(VibrationEffect.createPredefined(predefined))
            else v.vibrate(VibrationEffect.createOneShot(fallbackMs, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }
}

internal class AndroidCalendarEvents(private val context: Context) : CalendarEventsPort {
    override fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    override suspend fun requestPermission(): Boolean {
        if (hasPermission()) return true
        return AndroidActivityLauncher.launch(
            ActivityResultContracts.RequestPermission(),
            Manifest.permission.READ_CALENDAR,
        ) == true
    }

    override suspend fun busyMeetings(from: Instant, to: Instant): List<CalendarMeeting> = withContext(Dispatchers.IO) {
        if (!hasPermission() || to <= from) return@withContext emptyList()
        runCatching {
            val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
            ContentUris.appendId(builder, from.toEpochMilliseconds())
            ContentUris.appendId(builder, to.toEpochMilliseconds())
            val projection = arrayOf(
                CalendarContract.Instances.EVENT_ID,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END,
                CalendarContract.Instances.ALL_DAY,
                CalendarContract.Instances.STATUS,
                CalendarContract.Instances.AVAILABILITY,
                CalendarContract.Instances.SELF_ATTENDEE_STATUS,
            )
            val meetings = mutableListOf<CalendarMeeting>()
            context.contentResolver.query(
                builder.build(),
                projection,
                null,
                null,
                "${CalendarContract.Instances.BEGIN} ASC",
            )?.use { c ->
                while (c.moveToNext()) {
                    val eventId = c.getLong(0)
                    val beginMs = c.getLong(1)
                    val endMs = c.getLong(2)
                    val allDay = c.getInt(3) != 0
                    val status = if (c.isNull(4)) CalendarContract.Events.STATUS_CONFIRMED else c.getInt(4)
                    val availability = if (c.isNull(5)) CalendarContract.Events.AVAILABILITY_BUSY else c.getInt(5)
                    val selfStatus = if (c.isNull(6)) CalendarContract.Attendees.ATTENDEE_STATUS_ACCEPTED else c.getInt(6)

                    if (allDay || endMs <= beginMs) continue
                    if (status == CalendarContract.Events.STATUS_CANCELED) continue
                    if (availability == CalendarContract.Events.AVAILABILITY_FREE) continue
                    if (selfStatus == CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED) continue

                    meetings += CalendarMeeting(
                        id = "$eventId-$beginMs",
                        start = Instant.fromEpochMilliseconds(beginMs),
                        end = Instant.fromEpochMilliseconds(endMs),
                    )
                }
            }
            meetings
        }.getOrDefault(emptyList())
    }
}
