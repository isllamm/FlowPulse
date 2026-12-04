package app.flowpulse.shared

import android.os.Build

internal actual fun platformOsSummary(): String =
    "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"

internal actual fun defaultAppVersion(): String = "0.1.0"
