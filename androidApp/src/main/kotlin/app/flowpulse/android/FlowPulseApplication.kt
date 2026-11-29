package app.flowpulse.android

import android.app.Application
import app.flowpulse.androidwidgets.androidGlanceModule
import app.flowpulse.shared.initKoin
import app.flowpulse.shared.startGlanceSync
import org.koin.android.ext.koin.androidContext

class FlowPulseApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        initKoin {
            androidContext(this@FlowPulseApplication)
            modules(androidGlanceModule)
        }
        // Widget + Lock Screen notification follow the database from now on.
        startGlanceSync()
    }
}
