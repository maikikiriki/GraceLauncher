package com.galaxyrio.gracelauncher

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.geometry.Offset
import com.galaxyrio.gracelauncher.data.WidgetGridCell
import com.galaxyrio.gracelauncher.data.WidgetGridSize
import com.galaxyrio.gracelauncher.ui.home.WidgetGridState
import com.galaxyrio.gracelauncher.ui.home.WidgetResizeEdge
import com.galaxyrio.gracelauncher.ui.home.WidgetResizeLimits
import org.junit.Assert.assertEquals
import kotlinx.coroutines.runBlocking
import org.junit.Test

/** Resize must reverse immediately at a limit, never unwind invisible excess. */
class WidgetGridResizeTest {
    private fun grid(rows: Int = 2, columns: Int = 2, viewport: Float = 800f): WidgetGridState {
        val state = WidgetGridState({ _, _ -> }, {})
        state.configure(4, 100f, 100f, Offset(0f, 0f), viewport, 0f, setOf("w"))
        state.synchronize(listOf(WidgetGridCell("w", 0, 0, WidgetGridSize(columns, rows))))
        state.selectWidget("w")
        return state
    }

    private val limits = WidgetResizeLimits(1, 4, 1, 6, true, true)

    @Test fun growingPastTheLimitDoesNotStickWhenShrinkingBack() {
        val state = grid()
        state.startResize("w")
        // Far more travel than the 4 extra rows allowed, as auto-scroll piles up.
        state.resize(WidgetResizeEdge.Bottom, Offset(0f, 100_000f), limits, 700f)
        assertEquals(6, state.cells.single().size.rows)
        // One cell back must shrink at once, not after unwinding the excess.
        state.resize(WidgetResizeEdge.Bottom, Offset(0f, -100f), limits, 600f)
        assertEquals(5, state.cells.single().size.rows)
        state.resize(WidgetResizeEdge.Bottom, Offset(0f, -100_000f), limits, 0f)
        assertEquals(1, state.cells.single().size.rows)
        state.resize(WidgetResizeEdge.Bottom, Offset(0f, 100f), limits, 100f)
        assertEquals(2, state.cells.single().size.rows)
        state.finishResize(false)
    }

    @Test fun topHandleAutoScrollGrowsAndShrinks() {
        val state = grid(rows = 2, viewport = 400f)
        // Scroll down first so there is room to scroll back up.
        state.synchronize(listOf(WidgetGridCell("w", 0, 5, WidgetGridSize(2, 2))))
        runBlocking { state.scrolling.scrollBy(-200f) }
        state.selectWidget("w")
        state.startResize("w")
        state.resize(WidgetResizeEdge.Top, Offset(0f, -100f), limits, 10f)
        assertEquals(3, state.cells.single().size.rows)
        // Finger held at the top edge: auto-scroll up keeps growing it.
        state.autoScroll(72f, 100f)
        assertEquals(4, state.cells.single().size.rows)
        state.finishResize(false)
    }

    @Test fun savedSpanOutsideLimitsShrinksSmoothlyAndStepsWork() {
        val state = grid(rows = 10)
        state.startResize("w")
        state.resize(WidgetResizeEdge.Bottom, Offset(0f, -100f), limits, 0f)
        // No snap to the provider maximum of 6: one cell at a time.
        assertEquals(9, state.cells.single().size.rows)
        state.finishResize(false)
        state.resizeStep(0, -1, limits)
        assertEquals(8, state.cells.single().size.rows)
        state.resizeStep(1, 0, limits)
        assertEquals(3, state.cells.single().size.columns)
    }
}
