package com.galaxyrio.gracelauncher

import com.galaxyrio.gracelauncher.data.useAdaptiveFeedReader
import com.galaxyrio.gracelauncher.data.FeedScreenSettings
import com.galaxyrio.gracelauncher.data.ListAppearance
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedAdaptiveLayoutTest {
    @Test fun compactWindowsKeepSingleReader() {
        assertFalse(useAdaptiveFeedReader(360f))
        assertFalse(useAdaptiveFeedReader(679.9f))
        assertTrue(useAdaptiveFeedReader(680f))
        assertTrue(useAdaptiveFeedReader(840f))
    }

    @Test fun accessibilityFontScaleRequiresMoreWidth() {
        assertFalse(useAdaptiveFeedReader(700f, 1.25f))
        assertTrue(useAdaptiveFeedReader(850f, 1.25f))
        assertFalse(useAdaptiveFeedReader(1000f, 2f))
        assertFalse(useAdaptiveFeedReader(679f, 0.8f))
    }

    @Test fun invalidDimensionsUseCompactMode() {
        assertFalse(useAdaptiveFeedReader(Float.NaN))
        assertFalse(useAdaptiveFeedReader(Float.POSITIVE_INFINITY))
        assertFalse(useAdaptiveFeedReader(-10f))
        assertFalse(useAdaptiveFeedReader(840f, 0f))
        assertFalse(useAdaptiveFeedReader(840f, Float.NaN))
    }

    @Test fun optionalDesktopEffectsStayDisabledByDefault() {
        assertTrue(FeedScreenSettings().adaptiveReader)
        assertFalse(ListAppearance().showPageIndicator)
        assertFalse(ListAppearance().pageIndicatorHaptics)
    }
}
