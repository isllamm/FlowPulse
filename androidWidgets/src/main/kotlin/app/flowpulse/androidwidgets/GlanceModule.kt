package app.flowpulse.androidwidgets

import app.flowpulse.core.domain.port.GlanceSurface
import app.flowpulse.core.domain.port.NudgeScheduler
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.Module
import org.koin.dsl.bind
import org.koin.dsl.module

/** Android Lock Screen surfaces. Added to Koin by the Android app. */
public val androidGlanceModule: Module = module {
    single { WidgetSurface(androidContext()) } bind GlanceSurface::class
    single { LockScreenNotificationSurface(androidContext()) } bind GlanceSurface::class
    single<NudgeScheduler> { WorkManagerNudgeScheduler(androidContext()) }
}

public const val GAZE_AND_SIP_LINK: String = "flowpulse://ritual/GazeAndSip"
public const val WATER_LINK: String = "flowpulse://water"
