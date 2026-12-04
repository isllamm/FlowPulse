package app.flowpulse.shared

/** Coarse OS label for voluntary beta feedback emails (no device IDs or personal data). */
internal expect fun platformOsSummary(): String

/** App version string displayed in Settings → About and voluntary feedback emails. */
internal expect fun defaultAppVersion(): String
