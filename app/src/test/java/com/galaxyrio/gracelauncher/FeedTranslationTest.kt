package com.galaxyrio.gracelauncher

import com.galaxyrio.gracelauncher.data.FeedScreenSettings
import com.galaxyrio.gracelauncher.data.feedTranslationCacheKey
import com.galaxyrio.gracelauncher.data.feedTranslationSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FeedTranslationTest {
    @Test fun spanishAndUndeterminedNeedNoTranslation() {
        assertNull(feedTranslationSource("es"))
        assertNull(feedTranslationSource("es-ES"))
        assertNull(feedTranslationSource("und"))
        assertNull(feedTranslationSource(""))
        assertNull(feedTranslationSource(null))
        assertNull(feedTranslationSource("not a tag"))
    }

    @Test fun otherLanguagesAreSelectedByPrimaryTag() {
        assertEquals("en", feedTranslationSource("en"))
        assertEquals("en", feedTranslationSource("en-US"))
        assertEquals("pt", feedTranslationSource("pt-BR"))
        assertEquals("ca", feedTranslationSource("ca"))
        assertEquals("fr", feedTranslationSource("FR_fr"))
        assertEquals("zh", feedTranslationSource("zh-CN"))
    }

    @Test fun feedIconsPositionDefaultsAndNormalization() {
        val defaults = FeedScreenSettings()
        assertEquals(false, defaults.iconsAtBottom)
        assertEquals("end", defaults.iconsHorizontal)
        assertEquals(0, defaults.iconsOffsetXDp)
        assertEquals(0, defaults.iconsOffsetYDp)
        assertEquals("start", FeedScreenSettings.normalizedIconsHorizontal("START"))
        assertEquals("end", FeedScreenSettings.normalizedIconsHorizontal("wherever"))
    }

    @Test fun cacheKeyIsStablePerArticleText() {
        assertEquals(feedTranslationCacheKey("Title", "Summary"),
            feedTranslationCacheKey("Title", "Summary"))
        assertNotEquals(feedTranslationCacheKey("Title", "Summary"),
            feedTranslationCacheKey("Title", "Other summary"))
        assertNotEquals(feedTranslationCacheKey("Title", "Summary"),
            feedTranslationCacheKey("Other title", "Summary"))
    }
}
