package app.flowpulse.shared

import androidx.compose.ui.window.ComposeUIViewController
import app.flowpulse.core.domain.model.LogSource
import app.flowpulse.core.domain.model.Milliliters
import app.flowpulse.core.domain.port.GlanceSurface
import app.flowpulse.core.domain.port.NudgeScheduler
import app.flowpulse.core.domain.usecase.IngestRelayPushUseCase
import app.flowpulse.core.domain.usecase.LogWaterFromGlanceUseCase
import org.koin.dsl.module
import org.koin.mp.KoinPlatform
import platform.UIKit.UIViewController

/**
 * Swift entry points (iosApp). Call [start] once from the SwiftUI App init — it also runs
 * when iOS launches the app in the background for a Live Activity / widget button.
 */
public object FlowPulseIos {
    private var started = false

    public fun start(glanceSurface: GlanceSurface, nudgeScheduler: NudgeScheduler) {
        if (started) return
        started = true
        initKoin {
            modules(module {
                single<GlanceSurface> { glanceSurface }
                single<NudgeScheduler> { nudgeScheduler }
            })
        }
        startAppSync()
    }

    /** "+250 ml" from the Lock Screen, Live Activity or widget (LiveActivityIntent → app process). */
    @Throws(Throwable::class)
    public suspend fun logWaterFromLockScreen(milliliters: Int) {
        check(started) { "FlowPulseIos.start() must be called first" }
        KoinPlatform.getKoin().get<LogWaterFromGlanceUseCase>()(Milliliters(milliliters), LogSource.LockScreen).getOrThrow()
    }

    public fun handleDeepLink(url: String): Boolean = DeepLinks.handle(url)

    /** Decrypts an APNs relay push event (`{id, nonce, ciphertext}`) into the shared Flow state. */
    @Throws(Throwable::class)
    public suspend fun handleRelayPush(id: String, nonce: String, ciphertext: String): Boolean {
        check(started) { "FlowPulseIos.start() must be called first" }
        return KoinPlatform.getKoin().get<IngestRelayPushUseCase>()(id, nonce, ciphertext).getOrThrow()
    }
}

/** Called from SwiftUI (iosApp/ContentView.swift). */
public fun MainViewController(): UIViewController {
    check(KoinPlatform.getKoinOrNull() != null) { "Call FlowPulseIos.start() before showing the UI" }
    return ComposeUIViewController { App() }
}
