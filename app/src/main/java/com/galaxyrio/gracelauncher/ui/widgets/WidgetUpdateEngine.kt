package com.galaxyrio.gracelauncher.ui.widgets

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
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
    LaunchedEffect(hasInterval) {
        if (!hasInterval) return@LaunchedEffect
        while (true) {
            val snapshot = current
            val now = System.currentTimeMillis()
            val due = withContext(Dispatchers.IO) {
                placedWidgetIds(context).filter { id ->
                    WidgetUpdatePolicy.isDue(snapshot.updatePolicyFor(id),
                        snapshot.widgetLastUpdated[id] ?: 0L, now)
                }
            }
            if (due.isNotEmpty()) {
                val asked = due.filter { requestWidgetUpdate(context, it) }
                if (asked.isNotEmpty()) actions.updateSettings { state ->
                    state.copy(widgetScreen = state.widgetScreen.copy(
                        widgetLastUpdated = state.widgetScreen.widgetLastUpdated +
                            asked.associateWith { now }))
                }
            }
            delay(60_000)
        }
    }
}
