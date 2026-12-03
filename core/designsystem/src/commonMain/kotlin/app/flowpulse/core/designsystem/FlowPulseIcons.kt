package app.flowpulse.core.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * App icons as 24dp stroke vectors (same set as the prototype).
 * Tab bar uses the Phase 6.5 "soft line" set: pulse ring, drop, leaf, bars, laptop.
 * Own icons instead of material-icons-extended: smaller binary, one consistent stroke style.
 */
public object FlowPulseIcons {
    public val Flow: ImageVector by lazy { stroke("Flow", "M12 4a8 8 0 1 1-7.5 5.2", "M7.5 12.5h2.4l1.2-2.3 1.8 4.4 1.2-2.1h2.4") }
    public val Water: ImageVector by lazy { stroke("Water", "M12 3.5c-2.8 3.6-5.5 6.6-5.5 10a5.5 5.5 0 0 0 11 0c0-3.4-2.7-6.4-5.5-10z") }
    public val Eye: ImageVector by lazy { stroke("Eye", "M2 12s3.6-6 10-6 10 6 10 6-3.6 6-10 6S2 12 2 12z", "M12 9a3 3 0 1 0 0 6a3 3 0 1 0 0-6z") }
    public val Insights: ImageVector by lazy { stroke("Insights", "M6 19v-5", "M12 19V7", "M18 19v-9") }
    public val Connect: ImageVector by lazy { stroke("Connect", "M6.5 6h11a1.5 1.5 0 0 1 1.5 1.5v6a1.5 1.5 0 0 1-1.5 1.5h-11A1.5 1.5 0 0 1 5 13.5v-6A1.5 1.5 0 0 1 6.5 6z", "M3 18.5h18") }
    /** Tab bar: Rituals (a leaf, for rest). */
    public val Rituals: ImageVector by lazy { stroke("Rituals", "M5 19c0-8 5-13 14-14-1 9-6 14-14 14z", "M5 19l7-7") }
    public val Droplet: ImageVector by lazy { stroke("Droplet", "M12 3c-2.5 3.5-6 7-6 11a6 6 0 0 0 12 0c0-4-3.5-7.5-6-11z") }
    public val Glass: ImageVector by lazy { stroke("Glass", "M6 4h12l-1.5 16h-9z", "M7 11c3-1 7 1 10 0") }
    public val Bottle: ImageVector by lazy { stroke("Bottle", "M10 2h4v3l2 2v13a2 2 0 0 1-2 2h-4a2 2 0 0 1-2-2V7l2-2z", "M8 12h8") }
    public val Coffee: ImageVector by lazy { stroke("Coffee", "M4 9h12v5a5 5 0 0 1-5 5H9a5 5 0 0 1-5-5z", "M16 11h1.5a2.5 2.5 0 0 1 0 5H16", "M8 3v3", "M12 3v3") }
    public val Wrist: ImageVector by lazy { stroke("Wrist", "M8 21v-5l-3-4V7a1.5 1.5 0 0 1 3 0v4M8 7V4.5a1.5 1.5 0 0 1 3 0V11M11 5a1.5 1.5 0 0 1 3 0v6M14 6.5a1.5 1.5 0 0 1 3 0V14l-2 3v4") }
    public val Neck: ImageVector by lazy { stroke("Neck", "M12 2.5a2.5 2.5 0 1 0 0 5a2.5 2.5 0 1 0 0-5z", "M12 8v5M7 21l1-6h8l1 6M8 11l4 2 4-2") }
    public val Settings: ImageVector by lazy { stroke("Settings", "M12 9a3 3 0 1 0 0 6a3 3 0 1 0 0-6z", "M19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z") }

    private fun stroke(name: String, vararg paths: String): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            paths.forEach { d ->
                addPath(
                    pathData = addPathNodes(d),
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = 1.8f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()
}
