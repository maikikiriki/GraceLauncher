package com.galaxyrio.gracelauncher

import com.galaxyrio.gracelauncher.data.FeedArticle
import com.galaxyrio.gracelauncher.data.FeedLibraryState
import com.galaxyrio.gracelauncher.data.FeedRule
import com.galaxyrio.gracelauncher.data.FeedRuleAction
import com.galaxyrio.gracelauncher.data.applyRules
import com.galaxyrio.gracelauncher.data.dedupeArticles
import com.galaxyrio.gracelauncher.data.extractArticleText
import com.galaxyrio.gracelauncher.data.extractiveSummary
import com.galaxyrio.gracelauncher.data.focusRanges
import com.galaxyrio.gracelauncher.data.libraryKey
import com.galaxyrio.gracelauncher.data.passesFilters
import com.galaxyrio.gracelauncher.data.searchArticles
import com.galaxyrio.gracelauncher.data.sortArticles
import com.galaxyrio.gracelauncher.data.splitSentences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedLibraryTest {
    private fun article(id: Long, title: String, source: String = "Fuente",
        summary: String = "", published: Long = id, link: String = "https://example.com/$id") =
        FeedArticle(id, source, title, summary, published, link, icon = false, image = false)

    @Test fun stateKeepsSnapshotOnlyWhileItMatters() {
        val item = article(1, "Titular")
        var library = FeedLibraryState().withState(item) { it.copy(readLater = true, tags = listOf("IA")) }
        assertTrue(library.saved.containsKey(item.libraryKey()))
        assertEquals(listOf("IA"), library.stateOf(item).tags)
        library = library.withState(item) { it.copy(readLater = false, tags = emptyList()) }
        assertTrue(library.states.isEmpty())
        assertTrue(library.saved.isEmpty())
    }

    @Test fun rulesTagHideStarReadAndNotify() {
        val item = article(1, "Nuevo chip de IA", summary = "Presentado hoy")
        val other = article(2, "Fútbol sala", source = "Deporte")
        val library = FeedLibraryState(rules = listOf(
            FeedRule("1", pattern = "chip", action = FeedRuleAction.Tag, tag = "Hardware"),
            FeedRule("2", pattern = "chip", action = FeedRuleAction.Star),
            FeedRule("3", sourcePattern = "deporte", action = FeedRuleAction.MarkRead),
            FeedRule("4", pattern = "chip", action = FeedRuleAction.Notify),
            FeedRule("5", pattern = "chip", action = FeedRuleAction.Hide, enabled = false),
        )).applyRules(listOf(item, other))
        val state = library.stateOf(item)
        assertEquals(listOf("Hardware"), state.tags)
        assertTrue(state.starred)
        assertFalse(state.hidden)
        assertTrue(library.stateOf(other).read)
        assertEquals(1, library.notices.size)
        // Re-applying does not duplicate the notice.
        assertEquals(1, library.applyRules(listOf(item)).notices.size)
    }

    @Test fun dedupeByLinkAndTitle() {
        val a = article(1, "La misma noticia larga de hoy", link = "https://a.com/x?utm=1")
        val b = article(2, "La misma noticia larga de hoy", source = "Otra", link = "https://b.com/y")
        val c = article(3, "Otra cosa distinta", link = "https://a.com/x")
        val d = article(4, "Titular único diferente", link = "https://d.com/z")
        assertEquals(listOf(a, d), dedupeArticles(listOf(a, b, c, d)))
    }

    @Test fun allowAndBlockFilters() {
        val item = article(1, "Receta sin gluten", summary = "Pan casero")
        assertTrue(FeedLibraryState().passesFilters(item))
        assertTrue(FeedLibraryState(allowWords = listOf("gluten")).passesFilters(item))
        assertFalse(FeedLibraryState(allowWords = listOf("fútbol")).passesFilters(item))
        assertFalse(FeedLibraryState(blockWords = listOf("pan")).passesFilters(item))
        val hidden = FeedLibraryState().withState(item) { it.copy(hidden = true) }
        assertFalse(hidden.passesFilters(item))
    }

    @Test fun searchSortAndFocus() {
        val a = article(1, "Android 17 llega", summary = "Novedades", published = 10)
        val b = article(2, "Android en el Fold", summary = "Pantalla", published = 20)
        assertEquals(listOf(b), searchArticles(listOf(a, b), "android fold"))
        assertEquals(listOf(b, a), sortArticles(listOf(a, b), oldestFirst = false))
        assertEquals(listOf(a, b), sortArticles(listOf(a, b), oldestFirst = true))
        assertEquals(listOf(0..6, 11..17), focusRanges("Android es android", listOf("android")))
        assertTrue(focusRanges("nada", listOf("android")).isEmpty())
    }

    @Test fun extractiveSummaryPicksCentralSentences() {
        val text = "El Fold nuevo tiene una pantalla más grande y brillante. " +
            "La pantalla del Fold mejora el brillo exterior. " +
            "El precio se anunciará la semana que viene en Madrid. " +
            "La batería del Fold dura dos días con la pantalla a 120 Hz. " +
            "También incluye un lápiz nuevo para dibujar notas."
        val summary = extractiveSummary(text, maxSentences = 2)
        assertTrue(summary.contains("pantalla"))
        assertEquals(2, splitSentences(summary).size)
        assertEquals("Solo una frase corta aquí.", extractiveSummary("Solo una frase corta aquí."))
    }

    @Test fun extractsArticleTextDroppingChrome() {
        val html = """
            <html><head><style>p{}</style><script>track()</script></head><body>
            <nav><p>Menú principal con enlaces de navegación del sitio entero aquí</p></nav>
            <article>
            <p>Primer párrafo del artículo con contenido suficiente para contar como texto real.</p>
            <p>Segundo párrafo con m&aacute;s detalle y una entidad &ntilde; para comprobar.</p>
            </article>
            <footer><p>Pie legal con enlaces y avisos de la empresa editora del medio digital</p></footer>
            </body></html>
        """.trimIndent()
        val text = extractArticleText(html)
        assertTrue(text.contains("Primer párrafo"))
        assertTrue(text.contains("más detalle"))
        assertTrue(text.contains("ñ"))
        assertFalse(text.contains("Menú principal"))
        assertFalse(text.contains("Pie legal"))
        assertFalse(text.contains("track()"))
    }
}
