package com.galaxyrio.gracelauncher.platform

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent

/**
 * Ask a widget's provider to refresh now. This is a request: the provider
 * decides what to redraw, and it may also update on its own schedule.
 * Collection views are notified only when the hosted widget actually has
 * one (recorded by the host view), with its real view IDs.
 */
internal fun requestWidgetUpdate(context: Context, appWidgetId: Int): Boolean = runCatching {
    val manager = AppWidgetManager.getInstance(context)
    val info = manager.getAppWidgetInfo(appWidgetId) ?: return false
    HomeWidgetHost.collectionViews[appWidgetId]?.forEach { viewId ->
        runCatching { manager.notifyAppWidgetViewDataChanged(appWidgetId, viewId) }
    }
    context.sendBroadcast(Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE).apply {
        component = info.provider
        putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, intArrayOf(appWidgetId))
    })
    true
}.getOrDefault(false)
