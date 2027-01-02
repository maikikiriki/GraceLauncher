package com.galaxyrio.gracelauncher

import com.galaxyrio.gracelauncher.data.*
import org.junit.Assert.*
import org.junit.Test

class FeedAdvancedTest {
    private fun article(id: Long, title: String, source: String = "Noticias tecnología",
        link: String = "https://example.com/$id", summary: String = "") =
        FeedArticle(id, source, title, summary, id, link, false, false,
            sourceUrl = "https://example.com/feed")

    @Test fun evidenceIsSourceLabelledAndDoesNotInventAnswers() {
        val a = article(1, "Pantalla", summary = "La batería dura ocho horas. La pantalla mide siete pulgadas.")
        val b = article(2, "Audio", summary = "El altavoz reproduce sonido estéreo.")
        val items = listOf(a, b)
        assertEquals(listOf(a, b), compareFeedSnippets(items).map { it.article })
        val evidence = questionFeedSnippets(items, "¿Qué batería?")
        assertEquals(listOf(a), evidence.map { it.article })
        assertTrue(a.summary.contains(evidence.single().excerpt))
        assertTrue(questionFeedSnippets(items, "¿Qué temperatura?").isEmpty())
    }

    @Test fun episodeUrlSurvivesSavedSnapshot() {
        val episode = article(3, "Podcast", link = "").copy(audioUrl = "https://example.com/ep.mp3")
        val library = FeedLibraryState().withState(episode) { it.copy(starred = true) }
        assertEquals(episode.audioUrl, library.saved.getValue(episode.libraryKey()).toArticle().audioUrl)
    }

    @Test fun advancedSearchSupportsPhrasesExclusionsAndAccentInsensitiveFields() {
        val a = article(1, "Innovación Android", summary = "Nueva pantalla")
        val b = article(2, "Innovación Android", summary = "Rumor de pantalla")
        val lib = FeedLibraryState().withState(a) { it.copy(starred = true, tags = listOf("Tecnología")) }
        val candidates = listOf(a, b)
        assertEquals(listOf(a), advancedFeedSearch(candidates,
            """title:"innovacion android" source:"noticias tecnologia" -rumor tag:tecnologia is:starred""", lib))
        assertEquals(listOf(b), advancedFeedSearch(candidates, "-is:starred", lib))
        assertEquals(candidates, advancedFeedSearch(candidates, "  ", lib))
    }

    @Test fun relatedNewsIsConservativeAndDoesNotMutateInput() {
        val a = article(1, "Samsung presenta nueva pantalla plegable")
        val b = article(2, "Samsung presenta pantalla plegable mejorada", "Otro medio")
        val c = article(3, "Resultado partido futbol", "Deportes")
        val sameSource = article(4, "Samsung presenta nueva pantalla plegable")
        val items = listOf(a, b, c, sameSource)
        assertEquals(listOf(b), relatedFeedArticles(a, items))
        assertEquals(4, items.size)
    }

    @Test fun linklessSavedIdentitySurvivesReconstruction() {
        val a = article(99, "Sin enlace", link = "")
        val lib = FeedLibraryState().withState(a) { it.copy(starred = true) }
        val restored = lib.saved.getValue(a.libraryKey()).toArticle()
        assertEquals(a.libraryKey(), restored.libraryKey())
        assertEquals(a.sourceUrl, restored.sourceUrl)
        assertTrue(lib.stateOf(restored).starred)
    }

    @Test fun ordinaryHistoryDoesNotEvictProtectedArticles() {
        val a = article(1, "Important", link = "")
        val lib = FeedLibraryState().withState(a) { it.copy(savedPage = true,
            annotations = listOf(FeedAnnotation(note = "Keep"))) }
        val history = (2L..1100L).map { article(it, "History $it") }
        val next = lib.withStates(history) { it.copy(read = true, readAt = 1L) }
        assertTrue(next.stateOf(a).savedPage)
        assertTrue(next.saved.containsKey(a.libraryKey()))
        assertEquals("Keep", next.stateOf(a).annotations.single().note)
        assertTrue(next.states.size <= FeedLibraryState.MaxStates)
        assertTrue(next.saved.size <= FeedLibraryState.MaxSaved)
    }

    @Test fun webLinkValidationAndSharePreserveMeaningfulEncodedParameters() {
        assertNull(safeFeedWebLink("javascript:alert(1)"))
        assertNull(safeFeedWebLink("https://user:password@example.com/"))
        assertNull(safeFeedWebLink("file:///data/secret"))
        assertEquals("https://example.com/a%2Fb?id=1%262#section",
            feedShareLink("https://example.com/a%2Fb?id=1%262&utm_source=x&fbclid=2#section"))
        assertEquals("https://example.com/?id=12", feedShareLink("https://example.com/?id=12"))
    }

    @Test fun markdownExportIncludesNotesAndDoesNotEmitRawHtmlImages() {
        val a = article(1, "Noticia / prueba")
        val md = feedMarkdown(a, "Texto <img src=x> ![[secret]]",
            FeedArticleState(tags = listOf("IA"), annotations = listOf(FeedAnnotation("Cita", "Nota"))))
        assertTrue(md.contains("# Noticia / prueba"))
        assertTrue(md.contains("Nota"))
        assertTrue(md.contains("IA"))
        assertFalse(md.contains("<img"))
        assertFalse(md.contains("![[secret]]"))
        assertEquals("Noticia _ prueba.md", feedMarkdownFilename(a))
    }
}
