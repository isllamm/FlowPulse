package app.flowpulse.shared

import app.flowpulse.core.domain.model.RitualKind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

public sealed interface DeepLink {
    public data class OpenRitual(val kind: RitualKind) : DeepLink
    public data object OpenWater : DeepLink
}

/**
 * Links from the Lock Screen, Live Activity, widgets and notification.
 * Pending until the app shell consumes it, so cold starts work too.
 *   flowpulse://ritual/GazeAndSip   flowpulse://water
 */
public object DeepLinks {
    private val _pending = MutableStateFlow<DeepLink?>(null)
    public val pending: StateFlow<DeepLink?> = _pending.asStateFlow()

    public fun handle(url: String?): Boolean {
        val link = parse(url) ?: return false
        _pending.value = link
        return true
    }

    public fun consume() { _pending.value = null }

    public fun parse(url: String?): DeepLink? {
        if (url == null || !url.startsWith("$SCHEME://")) return null
        val parts = url.removePrefix("$SCHEME://").trim('/').split('/')
        return when (parts.firstOrNull()) {
            "ritual" -> RitualKind.entries.firstOrNull { it.name == parts.getOrNull(1) }?.let(DeepLink::OpenRitual)
            "water" -> DeepLink.OpenWater
            else -> null
        }
    }

    public const val SCHEME: String = "flowpulse"
}
