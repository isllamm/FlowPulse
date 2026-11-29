package app.flowpulse.android

import android.app.Application
import app.flowpulse.shared.initKoin
import org.koin.android.ext.koin.androidContext

class FlowPulseApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        initKoin { androidContext(this@FlowPulseApplication) }
    }
}
