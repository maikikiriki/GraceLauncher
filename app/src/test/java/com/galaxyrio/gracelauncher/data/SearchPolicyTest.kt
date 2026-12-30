package com.galaxyrio.gracelauncher.data

import java.time.Instant
import org.junit.Assert.*
import org.junit.Test

class SearchPolicyTest {

    @Test fun suggestionsRequireAnExplicitWebFilterOrConfirmedLocalMiss() {
        val all = SearchCategory.All
        assertFalse(allowSuggestions("grace", all, false, false))
        assertFalse(allowSuggestions("grace", all, true, true))
        assertTrue(allowSuggestions("安卓", all, true, false))
        assertTrue(allowSuggestions("grace", SearchCategory.Web, false, true))
        for (filter in SearchCategory.entries - all - SearchCategory.Web)
            assertFalse(allowSuggestions("grace", filter, true, false))
        for (text in listOf("12345678", "+86 130-1234", "hey@example.org", "Documents/a", "a.pdf", "https://example.com")) {
            assertFalse(text, allowSuggestions(text, all, true, false))
        }
    }

    @Test fun searchesOnlyTheSnapshotAndPreservesRecurringOccurrences() {
        val first = ScheduleEvent(1, "Project briefing", Instant.EPOCH, Instant.EPOCH.plusSeconds(600),
            false, "Room 109", null)
        val next = first.copy(startsAt = first.startsAt.plusSeconds(86400))
        val index = EventSearchIndex(listOf(next, first, first))
        assertEquals(listOf(first, next), index.matches(SearchQuery("109", false)))
        assertEquals(listOf(first, next), index.matches(SearchQuery("brief", false)))
        assertTrue(index.matches(SearchQuery("missing", false)).isEmpty())
    }
}
