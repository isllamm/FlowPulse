package app.flowpulse.shared

internal actual fun platformOsSummary(): String =
    "Desktop (${System.getProperty("os.name") ?: "JVM"})"

internal actual fun defaultAppVersion(): String = "0.1.0"
