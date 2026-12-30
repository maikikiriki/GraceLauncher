package com.galaxyrio.gracelauncher

import com.galaxyrio.gracelauncher.data.AppStackAppearance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppStackAppearanceTest {
    @Test fun defaultsKeepCurrentPillLook() {
        val defaults = AppStackAppearance()
        assertEquals(100, defaults.cornerPercent)
        assertNull(defaults.textFontId)
        assertEquals(100, defaults.textSizePercent)
        assertEquals(400, defaults.textWeight)
        assertNull(defaults.textColor)
        // Old backups without the new keys decode to the same defaults.
        assertEquals(defaults, AppStackAppearance.decode(null))
    }

    @Test fun pillStyleNormalizes() {
        val wild = AppStackAppearance(cornerPercent = 400, textSizePercent = 900,
            textWeight = 1234).normalized()
        assertEquals(100, wild.cornerPercent)
        assertEquals(200, wild.textSizePercent)
        assertEquals(900, wild.textWeight)
        assertEquals(100, AppStackAppearance(textWeight = 40).normalized().textWeight)
        assertEquals(0, AppStackAppearance().verticalOffsetDp)
        assertEquals(0, AppStackAppearance().blockSpacingDp)
        assertEquals(96, AppStackAppearance(verticalOffsetDp = 500).normalized().verticalOffsetDp)
        assertEquals(-96, AppStackAppearance(verticalOffsetDp = -500).normalized().verticalOffsetDp)
        assertEquals(48, AppStackAppearance(blockSpacingDp = 500).normalized().blockSpacingDp)
    }
}
