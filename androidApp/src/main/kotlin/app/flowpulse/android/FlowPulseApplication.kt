package app.flowpulse.android

import android.app.Application
import app.flowpulse.androidwidgets.androidGlanceModule
import app.flowpulse.core.platform.AndroidActivityLauncher
import app.flowpulse.shared.initKoin
import app.flowpulse.shared.startAppSync
import org.koin.android.ext.koin.androidContext

class FlowPulseApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AndroidActivityLauncher.install(this)
        initKoin {
            androidContext(this@FlowPulseApplication)
            modules(androidGlanceModule)
        }
        // Widget, Lock Screen notification and break nudges follow the database from now on.
        startAppSync()
    }
}
