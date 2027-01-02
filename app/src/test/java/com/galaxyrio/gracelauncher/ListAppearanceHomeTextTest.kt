package com.galaxyrio.gracelauncher

import com.galaxyrio.gracelauncher.data.ListAppearance
import org.junit.Assert.assertEquals
import org.junit.Test

class ListAppearanceHomeTextTest {
    @Test fun homeInheritsSharedValuesUntilOverridden() {
        val legacy = ListAppearance(fontSize = 18, sidePadding = 52)
        assertEquals(18, legacy.effectiveHomeFontSize)
        assertEquals(52, legacy.effectiveHomeSidePadding)
        assertEquals(18, legacy.forHome().fontSize)
        assertEquals(52, legacy.forHome().sidePadding)
    }

    @Test fun homeOverridesDoNotChangeListValues() {
        val split = ListAppearance(fontSize = 16, sidePadding = 44, homeFontSize = 20, homeSidePadding = 24)
        assertEquals(16, split.fontSize)
        assertEquals(44, split.sidePadding)
        assertEquals(20, split.forHome().fontSize)
        assertEquals(24, split.forHome().sidePadding)
    }

    @Test fun homeMarginMovesEverythingByDefault() {
        val legacy = ListAppearance()
        assertEquals(true, legacy.homeMarginMovesClock)
        assertEquals(true, legacy.homeMarginMovesWidgets)
        assertEquals(true, legacy.homeMarginMovesApps)
        val selective = legacy.copy(homeMarginMovesClock = false, homeMarginMovesApps = false)
        assertEquals(false, selective.homeMarginMovesClock)
        assertEquals(true, selective.homeMarginMovesWidgets)
        assertEquals(false, selective.homeMarginMovesApps)
    }

    @Test fun homeOverridesAreClamped() {
        val clamped = ListAppearance(homeFontSize = 99, homeSidePadding = 1).normalized()
        assertEquals(32, clamped.homeFontSize)
        assertEquals(ListAppearance.SidePaddingRange.first, clamped.homeSidePadding)
    }
}
