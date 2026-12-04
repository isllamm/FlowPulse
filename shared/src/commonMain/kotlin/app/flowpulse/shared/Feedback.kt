package app.flowpulse.shared

import app.flowpulse.core.domain.model.NudgeFeedbackCounts

public const val FEEDBACK_EMAIL: String = "feedback@flowpulse.app"

/**
 * Builds a `mailto:` URI for voluntary beta feedback (plan §14 Phase 11).
 * Contains only the app version, coarse OS version, and — only when opted in —
 * anonymous 7-day nudge counts. Never includes personal data, water totals, or identifiers.
 */
public fun buildFeedbackMailtoUri(
    appVersion: String,
    osSummary: String,
    includeCounts: Boolean,
    counts: NudgeFeedbackCounts,
): String {
    val subject = "FlowPulse Beta Feedback (v$appVersion)"
    val body = buildString {
        append("App: FlowPulse ").append(appVersion).append('\n')
        append("OS: ").append(osSummary).append('\n')
        if (includeCounts) {
            append("Nudges (7d): shown=")
                .append(counts.shown)
                .append(", acted=")
                .append(counts.actedOn)
                .append('\n')
        }
        append("\nNotes:\n")
    }
    return "mailto:$FEEDBACK_EMAIL?subject=${percentEncode(subject)}&body=${percentEncode(body)}"
}

private fun percentEncode(value: String): String {
    val hex = "0123456789ABCDEF"
    val bytes = value.encodeToByteArray()
    return buildString(bytes.size * 2) {
        for (raw in bytes) {
            val b = raw.toInt() and 0xFF
            val isUnreserved =
                (b in 'A'.code..'Z'.code) ||
                    (b in 'a'.code..'z'.code) ||
                    (b in '0'.code..'9'.code) ||
                    b == '-'.code || b == '_'.code || b == '.'.code || b == '~'.code
            if (isUnreserved) {
                append(b.toChar())
            } else {
                append('%')
                append(hex[b ushr 4])
                append(hex[b and 0x0F])
            }
        }
    }
}
