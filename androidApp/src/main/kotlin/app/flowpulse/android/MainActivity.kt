package app.flowpulse.android

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import app.flowpulse.androidwidgets.LockScreenNotificationSurface
import app.flowpulse.core.domain.usecase.ObserveAppearanceUseCase
import app.flowpulse.shared.App
import app.flowpulse.shared.DeepLinks
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.android.ext.android.get

class MainActivity : ComponentActivity() {

    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) get<LockScreenNotificationSurface>().refresh()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        handleLink(intent)
        setContent {
            App(
                soundOnSilentAvailable = true,
                isDevFlavor = BuildConfig.FLAVOR == "dev",
                appVersion = BuildConfig.VERSION_NAME,
            )
        }
        maybeAskForNotifications()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleLink(intent)
    }

    private fun handleLink(intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_VIEW -> DeepLinks.handle(intent.dataString)
            ACTION_SHOW_PERMISSIONS_RATIONALE,
            ACTION_VIEW_PERMISSION_USAGE,
            -> DeepLinks.openHealthRationale()
        }
    }

    /**
     * Ask once, in context: after onboarding, only if the Lock Screen glance or nudges are on (plan §2:
     * "ask at the moment of use, not at launch").
     */
    private fun maybeAskForNotifications() {
        if (Build.VERSION.SDK_INT < 33) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        val prefs = getSharedPreferences("permissions", MODE_PRIVATE)
        if (prefs.getBoolean(KEY_ASKED, false)) return
        lifecycleScope.launch {
            val appearance = get<ObserveAppearanceUseCase>()().first { it.onboardingDone }
            if (!appearance.lockScreenGlance && !appearance.breakNudges) return@launch
            // Let AppShell render its first frame cleanly before GrantPermissionsActivity steals focus.
            kotlinx.coroutines.delay(800)
            prefs.edit().putBoolean(KEY_ASKED, true).apply()
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private companion object {
        const val KEY_ASKED = "notifications_asked"
        const val ACTION_SHOW_PERMISSIONS_RATIONALE = "androidx.health.ACTION_SHOW_PERMISSIONS_RATIONALE"
        const val ACTION_VIEW_PERMISSION_USAGE = "android.intent.action.VIEW_PERMISSION_USAGE"
    }
}
