package com.galaxyrio.gracelauncher.data

/**
 * How often Vista Launcher asks a widget to refresh.
 * "auto" = current behaviour (the widget/system decides, Vista asks nothing),
 * "manual" = Vista only asks when the user taps refresh, otherwise minutes.
 * Honest limit: Android lets the provider app update itself whenever it
 * wants; no launcher can stop that. Manual means zero requests from Vista.
 */
internal object WidgetUpdatePolicy {
    const val Auto = "auto"
    const val Manual = "manual"
    val Options = listOf(Auto, Manual, "15", "30", "60", "180", "360", "720", "1440")

    fun normalized(value: String?): String =
        value?.trim()?.lowercase()?.takeIf { it in Options } ?: Auto

    fun intervalMinutes(policy: String): Int? =
        normalized(policy).toIntOrNull()?.takeIf { it >= 15 }

    /** Per-widget choice wins; empty means follow the general setting. */
    fun effective(perWidget: String?, general: String): String =
        perWidget?.takeIf { it.isNotBlank() }?.let { normalized(it) } ?: normalized(general)

    /** Milliseconds until this widget is next due; null = never on a timer. */
    fun dueInMillis(policy: String, lastUpdated: Long, now: Long): Long? {
        val minutes = intervalMinutes(policy) ?: return null
        if (lastUpdated <= 0L) return 0L
        return (lastUpdated + minutes * 60_000L - now).coerceAtLeast(0L)
    }

    fun isDue(policy: String, lastUpdated: Long, now: Long): Boolean {
        val minutes = intervalMinutes(policy) ?: return false
        return lastUpdated <= 0L || now - lastUpdated >= minutes * 60_000L
    }
}
