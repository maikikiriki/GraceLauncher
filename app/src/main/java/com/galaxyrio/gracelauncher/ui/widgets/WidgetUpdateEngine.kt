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
import com.galaxyrio.gracelauncher.platform.requestWidgetUpdate
import com.galaxyrio.gracelauncher.ui.LauncherActions
import kotlinx.coroutines.delay

/**
 * Interval widget refreshes, checked only while Vista Launcher is resumed:
 * no background wakeups, so manual/auto widgets cost nothing and interval
 * widgets refresh when due on next use. Manual means Vista never asks;
 * the provider app may still update itself, which Android does not let a
 * launcher prevent. Only Vista's own placed widget IDs are considered;
 * installed providers are never enumerated.
 */
@Composable
internal fun WidgetUpdateEngine(
    settings: WidgetScreenSettings, widgetIds: List<Int>, actions: LauncherActions,
) {
    val context = LocalContext.current
    val current by rememberUpdatedState(settings)
    val currentIds by rememberUpdatedState(widgetIds)
    val hasInterval = WidgetUpdatePolicy.intervalMinutes(settings.defaultUpdatePolicy) != null ||
        settings.widgetUpdatePolicies.values.any { WidgetUpdatePolicy.intervalMinutes(it) != null }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(hasInterval, lifecycle, settings.defaultUpdatePolicy,
        settings.widgetUpdatePolicies, widgetIds) {
        if (!hasInterval) return@LaunchedEffect
        // Only while resumed, and sleeping until the next widget is due
        // instead of waking every minute.
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                val snapshot = current
                val placed = currentIds
                val now = System.currentTimeMillis()
                val due = placed.filter { id ->
                    WidgetUpdatePolicy.isDue(snapshot.updatePolicyFor(id),
                        snapshot.widgetLastUpdated[id] ?: 0L, now)
                }
                val asked = if (due.isEmpty()) emptyList()
                    else due.filter { requestWidgetUpdate(context, it) }
                if (asked.isNotEmpty()) actions.updateSettings { state ->
                    state.copy(widgetScreen = state.widgetScreen.copy(
                        widgetLastUpdated = state.widgetScreen.widgetLastUpdated +
                            asked.associateWith { now }))
                }
                // Sleep until the next due widget, computed after asking:
                // widgets just refreshed count from now, so an all-due
                // round sleeps one interval, not an arbitrary hour.
                val nextDueIn = placed.mapNotNull { id ->
                    val last = if (id in asked) now else snapshot.widgetLastUpdated[id] ?: 0L
                    WidgetUpdatePolicy.dueInMillis(snapshot.updatePolicyFor(id), last, now)
                }.filter { it > 0L }.minOrNull()
                delay((nextDueIn ?: 3_600_000L).coerceIn(60_000L, 3_600_000L))
            }
        }
    }
}
