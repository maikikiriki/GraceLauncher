package com.galaxyrio.gracelauncher.ui.widgets

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.galaxyrio.gracelauncher.data.WidgetScreenSettings
import com.galaxyrio.gracelauncher.data.WidgetUpdatePolicy
import com.galaxyrio.gracelauncher.platform.placedWidgetIds
import com.galaxyrio.gracelauncher.platform.requestWidgetUpdate
import com.galaxyrio.gracelauncher.ui.LauncherActions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Interval widget refreshes, checked once a minute only while Vista Launcher
 * is in use: no background wakeups, so manual/auto widgets cost nothing and
 * interval widgets refresh when due on next use. Manual means Vista never
 * asks; the provider app may still update itself, which Android does not
 * let a launcher prevent.
 */
@Composable
internal fun WidgetUpdateEngine(settings: WidgetScreenSettings, actions: LauncherActions) {
    val context = LocalContext.current
    val current by rememberUpdatedState(settings)
    val hasInterval = WidgetUpdatePolicy.intervalMinutes(settings.defaultUpdatePolicy) != null ||
        settings.widgetUpdatePolicies.values.any { WidgetUpdatePolicy.intervalMinutes(it) != null }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(hasInterval, lifecycle) {
        if (!hasInterval) return@LaunchedEffect
        // Only while resumed, and sleeping until the next widget is due
        // instead of waking every minute.
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
        while (true) {
            val snapshot = current
            val now = System.currentTimeMillis()
            val placed = withContext(Dispatchers.IO) { placedWidgetIds(context) }
            val due = placed.filter { id ->
                WidgetUpdatePolicy.isDue(snapshot.updatePolicyFor(id),
                    snapshot.widgetLastUpdated[id] ?: 0L, now)
            }
            val nextDueIn = placed.mapNotNull { id ->
                WidgetUpdatePolicy.dueInMillis(snapshot.updatePolicyFor(id),
                    snapshot.widgetLastUpdated[id] ?: 0L, now)
            }.filter { it > 0L }.minOrNull()
            if (due.isNotEmpty()) {
                val asked = due.filter { requestWidgetUpdate(context, it) }
                if (asked.isNotEmpty()) actions.updateSettings { state ->
                    state.copy(widgetScreen = state.widgetScreen.copy(
                        widgetLastUpdated = state.widgetScreen.widgetLastUpdated +
                            asked.associateWith { now }))
                }
            }
            delay((nextDueIn ?: 3_600_000L).coerceIn(60_000L, 3_600_000L))
        }
        }
    }
}
