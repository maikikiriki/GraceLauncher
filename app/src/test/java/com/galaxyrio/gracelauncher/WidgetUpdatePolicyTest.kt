package com.galaxyrio.gracelauncher

import com.galaxyrio.gracelauncher.data.HomeLayout
import com.galaxyrio.gracelauncher.data.PopupItem
import com.galaxyrio.gracelauncher.data.WidgetScreenSettings
import com.galaxyrio.gracelauncher.data.ownWidgetIds
import com.galaxyrio.gracelauncher.data.WidgetUpdatePolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetUpdatePolicyTest {
    @Test fun defaultsKeepCurrentBehaviour() {
        val settings = WidgetScreenSettings()
        assertEquals(WidgetUpdatePolicy.Auto, settings.defaultUpdatePolicy)
        assertEquals(WidgetUpdatePolicy.Auto, settings.updatePolicyFor(42))
        assertFalse(WidgetUpdatePolicy.isDue(WidgetUpdatePolicy.Auto, 0L, Long.MAX_VALUE / 2))
        assertFalse(WidgetUpdatePolicy.isDue(WidgetUpdatePolicy.Manual, 0L, Long.MAX_VALUE / 2))
    }

    @Test fun perWidgetWinsOverGeneral() {
        val settings = WidgetScreenSettings(defaultUpdatePolicy = "60",
            widgetUpdatePolicies = mapOf(7 to WidgetUpdatePolicy.Manual))
        assertEquals(WidgetUpdatePolicy.Manual, settings.updatePolicyFor(7))
        assertEquals("60", settings.updatePolicyFor(8))
        assertEquals(WidgetUpdatePolicy.Auto, WidgetUpdatePolicy.normalized("whenever"))
        assertEquals("15", WidgetUpdatePolicy.normalized(" 15 "))
    }

    @Test fun intervalsAreDueOnlyAfterTheirTime() {
        val now = 10_000_000_000L
        assertTrue(WidgetUpdatePolicy.isDue("15", 0L, now))
        assertFalse(WidgetUpdatePolicy.isDue("15", now - 14 * 60_000L, now))
        assertTrue(WidgetUpdatePolicy.isDue("15", now - 15 * 60_000L, now))
        assertFalse(WidgetUpdatePolicy.isDue("1440", now - 60 * 60_000L, now))
    }

    @Test fun ownWidgetIdsComeFromVistaStorageOnly() {
        val popups = mapOf(
            "screen" to listOf(PopupItem("widget:7", HomeLayout(widgetId = 7)),
                PopupItem("app"), PopupItem("widget:7b", HomeLayout(widgetId = 7))),
            "popup" to listOf(PopupItem("widget:9", HomeLayout(widgetId = 9))),
        )
        assertEquals(listOf(7, 9, 3), ownWidgetIds(popups, homeWidgetId = 3))
        assertEquals(listOf(7, 9), ownWidgetIds(popups, homeWidgetId = -1))
        assertEquals(emptyList<Int>(), ownWidgetIds(emptyMap(), homeWidgetId = -1))
    }

    @Test fun dueInMillisSleepsUntilNextWidget() {
        val now = 10_000_000_000L
        assertNull(WidgetUpdatePolicy.dueInMillis(WidgetUpdatePolicy.Auto, 0L, now))
        assertNull(WidgetUpdatePolicy.dueInMillis(WidgetUpdatePolicy.Manual, 0L, now))
        assertEquals(0L, WidgetUpdatePolicy.dueInMillis("15", 0L, now))
        assertEquals(60_000L, WidgetUpdatePolicy.dueInMillis("15", now - 14 * 60_000L, now))
        assertEquals(0L, WidgetUpdatePolicy.dueInMillis("15", now - 20 * 60_000L, now))
    }
}
