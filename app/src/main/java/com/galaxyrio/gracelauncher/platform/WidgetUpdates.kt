package com.galaxyrio.gracelauncher.platform

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent

/** Placed widget ids bound to this host, as Android reports them. */
internal fun placedWidgetIds(context: Context): List<Int> = runCatching {
    val manager = AppWidgetManager.getInstance(context)
    manager.installedProviders.flatMap { info ->
        runCatching { manager.getAppWidgetIds(info.provider).toList() }.getOrDefault(emptyList())
    }.distinct().filter { it > 0 }
}.getOrDefault(emptyList())

/**
 * Ask a widget's provider to refresh now. This is a request: the provider
 * decides what to redraw, and it may also update on its own schedule.
 */
internal fun requestWidgetUpdate(context: Context, appWidgetId: Int): Boolean = runCatching {
    val manager = AppWidgetManager.getInstance(context)
    val info = manager.getAppWidgetInfo(appWidgetId) ?: return false
    manager.notifyAppWidgetViewDataChanged(appWidgetId, android.R.id.list)
    context.sendBroadcast(Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE).apply {
        component = info.provider
        putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, intArrayOf(appWidgetId))
    })
    true
}.getOrDefault(false)
