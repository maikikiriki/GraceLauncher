package com.galaxyrio.gracelauncher.ui.home

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import com.galaxyrio.gracelauncher.data.*
import kotlin.math.roundToInt

internal enum class WidgetResizeEdge { Left, Top, Right, Bottom }
internal data class WidgetResizeLimits(
    val minColumns: Int, val maxColumns: Int, val minRows: Int, val maxRows: Int,
    val horizontal: Boolean, val vertical: Boolean,
)

/** The pointer lives on the stationary viewport, never on a translating item. */
@Stable
internal class WidgetGridState(
    private val commit: (List<WidgetGridCell>, String?) -> Unit,
    private val onEditing: (Boolean) -> Unit,
) {
    var cells by mutableStateOf(emptyList<WidgetGridCell>()); private set
    var draggingKey by mutableStateOf<String?>(null); private set
    var selectedKey by mutableStateOf<String?>(null); private set
    var resizing by mutableStateOf(false); private set
    var scroll by mutableFloatStateOf(0f); private set
    var maxScroll by mutableFloatStateOf(0f); private set
    var dragPosition by mutableStateOf(Offset.Zero); private set
    private var columns = 4
    private var cellWidth = 1f
    private var cellHeight = 1f
    private var origin = Offset.Zero
    private var scrollableTop = 0f
    private var viewport = 0f
    private var bottomInset = 0f
    private var widgetKeys = emptySet<String>()
    private var pointerInCell = Offset.Zero
    private var before = emptyList<WidgetGridCell>()
    private var resizeDelta = Offset.Zero
    private var resizeEdge: WidgetResizeEdge? = null
    private var resizeLimits: WidgetResizeLimits? = null
    private var resizePointerY = 0f
    val busy get() = draggingKey != null || resizing
    private val pointerViewport get() = dragPosition + pointerInCell + origin - Offset(0f, scroll)
    val scrolling = ScrollableState { delta ->
        val previous = scroll
        if (!busy) scroll = (scroll - delta).coerceIn(0f, maxScroll)
        previous - scroll
    }

    fun configure(columns: Int, width: Float, height: Float, origin: Offset, viewport: Float,
        bottom: Float, widgetKeys: Set<String>, scrollableTop: Float = 0f) {
        this.columns = columns; cellWidth = width; cellHeight = height; this.origin = origin
        this.scrollableTop = scrollableTop
        this.viewport = viewport; bottomInset = bottom; this.widgetKeys = widgetKeys
        updateScrollRange()
    }

    fun synchronize(value: List<WidgetGridCell>) {
        if (busy) return
        cells = value
        if (selectedKey != null && cells.none { it.key == selectedKey }) deselect()
        updateScrollRange()
    }

    fun cellAt(pointer: Offset): WidgetGridCell? {
        val local = pointer - origin + Offset(0f, scroll)
        return cells.firstOrNull {
            local.x >= it.column * cellWidth && local.x < (it.column + it.size.columns) * cellWidth &&
                local.y >= it.row * cellHeight && local.y < (it.row + it.size.rows) * cellHeight
        }
    }

    fun viewportPosition(cell: WidgetGridCell) = origin + Offset(cell.column * cellWidth, cell.row * cellHeight - scroll)

    fun startDrag(key: String, pointer: Offset) {
        if (busy) return
        val cell = cells.firstOrNull { it.key == key } ?: return
        before = cells; selectedKey = null
        pointerInCell = pointer - viewportPosition(cell)
        dragPosition = Offset(cell.column * cellWidth, cell.row * cellHeight)
        draggingKey = key
        onEditing(true)
        updateScrollRange()
    }

    fun drag(delta: Offset) {
        val key = draggingKey ?: return
        dragPosition += delta
        val original = before.firstOrNull { it.key == key } ?: return
        val next = original.copy(
            column = (dragPosition.x / cellWidth).roundToInt().coerceIn(0, columns - original.size.columns),
            row = (dragPosition.y / cellHeight).roundToInt().coerceAtLeast(0),
        )
        if (cells.firstOrNull { it.key == key } != next) cells = moveWidgetGrid(before, next, columns)
        updateScrollRange()
    }

    /** Leave space below the current viewport while held, so dragging can grow the canvas indefinitely. */
    fun autoScroll(edge: Float, maxStep: Float, viewportTranslation: Float = 0f) {
        if (resizing) return autoScrollResize(edge, maxStep, viewportTranslation)
        if (draggingKey == null) return
        val y = pointerViewport.y
        // The adjustable gap moves the cells, never the viewport's drag threshold.
        val topEdge = origin.y - scrollableTop + edge
        val factor = when {
            y < topEdge -> -((topEdge - y) / edge).coerceIn(0f, 1f)
            y > viewport - viewportTranslation - bottomInset - edge ->
                ((y - viewport + viewportTranslation + bottomInset + edge) / edge).coerceIn(0f, 1f)
            else -> 0f
        }
        val previous = scroll
        scroll = (scroll + factor * maxStep).coerceIn(0f, maxScroll)
        if (scroll != previous) drag(Offset(0f, scroll - previous))
    }

    /**
     * While stretching a widget past the visible edge, scroll the canvas and
     * feed the scrolled distance into the resize, so a handle can keep
     * growing the widget far past the screen without lifting the finger.
     * Both directions scroll for both vertical handles: shrinking a tall
     * widget with its bottom handle must scroll back up just as growing
     * scrolled down, or the finger reaches the top edge and the widget
     * stays stuck tall with its handle off screen.
     */
    private fun autoScrollResize(edge: Float, maxStep: Float, viewportTranslation: Float) {
        val resizeEdge = resizeEdge ?: return
        if (resizeEdge != WidgetResizeEdge.Top && resizeEdge != WidgetResizeEdge.Bottom) return
        val limits = resizeLimits ?: return
        val y = resizePointerY
        val topEdge = origin.y - scrollableTop + edge
        val factor = when {
            y < topEdge -> -((topEdge - y) / edge).coerceIn(0f, 1f)
            y > viewport - viewportTranslation - bottomInset - edge ->
                ((y - viewport + viewportTranslation + bottomInset + edge) / edge).coerceIn(0f, 1f)
            else -> 0f
        }
        if (factor == 0f) return
        updateScrollRange()
        val previous = scroll
        scroll = (scroll + factor * maxStep).coerceIn(0f, maxScroll)
        val scrolled = scroll - previous
        if (scrolled == 0f) return
        // The finger stays put while the canvas moves under it. In content
        // coordinates the held edge moves by exactly the scrolled distance,
        // whichever vertical handle it is: bottom grows by +scrolled, and
        // the top edge's own displacement is also +scrolled (its height is
        // original - dy, so scrolling up, scrolled < 0, grows it).
        resizeDelta += Offset(0f, scrolled)
        applyResize(resizeEdge, limits)
    }

    fun finishDrag(cancelled: Boolean) {
        val key = draggingKey ?: return
        draggingKey = null
        cells = if (cancelled) before else compactWidgetRows(cells)
        selectedKey = key.takeIf { !cancelled && it in widgetKeys }
        if (!cancelled) commit(cells, null)
        updateScrollRange()
        revealSelection()
        onEditing(selectedKey != null)
    }

    fun selectWidget(key: String) {
        if (key in widgetKeys) { selectedKey = key; onEditing(true) }
    }

    fun startResize(key: String) {
        if (busy || selectedKey != key) return
        before = cells; resizeDelta = Offset.Zero; resizeEdge = null; resizeLimits = null; resizing = true
        updateScrollRange()
    }

    fun resize(edge: WidgetResizeEdge, delta: Offset, limits: WidgetResizeLimits, pointerY: Float = 0f) {
        if (!resizing) return
        resizeDelta += delta
        resizeEdge = edge; resizeLimits = limits; resizePointerY = pointerY
        applyResize(edge, limits)
    }

    private fun applyResize(edge: WidgetResizeEdge, limits: WidgetResizeLimits) {
        val original = before.firstOrNull { it.key == selectedKey } ?: return
        var left = original.column; var top = original.row
        var width = original.size.columns; var height = original.size.rows
        // A saved span outside the provider's current limits must shrink or
        // grow back smoothly, never snap: the original span widens the
        // effective bounds, so it can move towards the limits but not
        // further out. The accumulated finger delta is clamped to the same
        // bounds: auto-scroll past a limit used to pile up invisible excess
        // delta that had to be unwound before reversing responded, which
        // felt like the widget was stuck at its biggest size.
        when (edge) {
            WidgetResizeEdge.Left -> {
                val right = original.column + original.size.columns
                val min = minOf(limits.minColumns, width).coerceAtMost(right)
                val max = maxOf(limits.maxColumns, width).coerceAtMost(right).coerceAtLeast(min)
                resizeDelta = resizeDelta.copy(x = resizeDelta.x.coerceIn(
                    (width - max) * cellWidth, (width - min) * cellWidth))
                width = (width - (resizeDelta.x / cellWidth).roundToInt()).coerceIn(min, max)
                left = right - width
            }
            WidgetResizeEdge.Right -> {
                val min = minOf(limits.minColumns, width).coerceAtMost(columns - left)
                val max = maxOf(limits.maxColumns, width).coerceAtMost(columns - left).coerceAtLeast(min)
                resizeDelta = resizeDelta.copy(x = resizeDelta.x.coerceIn(
                    (min - width) * cellWidth, (max - width) * cellWidth))
                width = (width + (resizeDelta.x / cellWidth).roundToInt()).coerceIn(min, max)
            }
            WidgetResizeEdge.Top -> {
                val bottom = original.row + original.size.rows
                val min = minOf(limits.minRows, height).coerceAtMost(bottom)
                val max = maxOf(limits.maxRows, height).coerceAtMost(bottom).coerceAtLeast(min)
                resizeDelta = resizeDelta.copy(y = resizeDelta.y.coerceIn(
                    (height - max) * cellHeight, (height - min) * cellHeight))
                height = (height - (resizeDelta.y / cellHeight).roundToInt()).coerceIn(min, max)
                top = bottom - height
            }
            WidgetResizeEdge.Bottom -> {
                val min = minOf(limits.minRows, height)
                val max = maxOf(limits.maxRows, height).coerceAtLeast(min)
                resizeDelta = resizeDelta.copy(y = resizeDelta.y.coerceIn(
                    (min - height) * cellHeight, (max - height) * cellHeight))
                height = (height + (resizeDelta.y / cellHeight).roundToInt()).coerceIn(min, max)
            }
        }
        val next = original.copy(column = left, row = top, size = WidgetGridSize(width, height))
        cells = moveWidgetGrid(before, next, columns)
        updateScrollRange()
    }

    /**
     * One-cell step from the floating controls, for when a handle is off
     * screen (a widget taller than the viewport). Same effective bounds as
     * dragging: towards the provider limits, never further out.
     */
    fun resizeStep(deltaColumns: Int, deltaRows: Int, limits: WidgetResizeLimits) {
        if (busy) return
        val cell = cells.firstOrNull { it.key == selectedKey } ?: return
        val width = (cell.size.columns + deltaColumns).coerceIn(
            minOf(limits.minColumns, cell.size.columns),
            maxOf(limits.maxColumns, cell.size.columns).coerceAtMost(columns - cell.column)
                .coerceAtLeast(minOf(limits.minColumns, cell.size.columns)))
        val height = (cell.size.rows + deltaRows).coerceIn(
            minOf(limits.minRows, cell.size.rows), maxOf(limits.maxRows, cell.size.rows))
        if (width == cell.size.columns && height == cell.size.rows) return
        cells = compactWidgetRows(moveWidgetGrid(cells,
            cell.copy(size = WidgetGridSize(width, height)), columns))
        commit(cells, null)
        updateScrollRange()
    }

    fun finishResize(cancelled: Boolean) {
        if (!resizing) return
        resizing = false; resizeEdge = null; resizeLimits = null
        cells = if (cancelled) before else compactWidgetRows(cells)
        if (!cancelled) commit(cells, null)
        updateScrollRange()
    }

    fun deselect() { selectedKey = null; onEditing(false) }

    fun cancelInteraction() {
        if (busy) cells = before
        draggingKey = null; resizing = false; resizeEdge = null; resizeLimits = null
        deselect(); updateScrollRange()
    }

    fun remove(key: String) {
        if (busy) return
        cells = compactWidgetRows(cells.filterNot { it.key == key })
        if (selectedKey == key) deselect()
        commit(cells, key); updateScrollRange()
    }

    fun moveBy(key: String, rows: Int) {
        if (busy) return
        val cell = cells.firstOrNull { it.key == key } ?: return
        cells = compactWidgetRows(moveWidgetGrid(cells, cell.copy(row = (cell.row + rows).coerceAtLeast(0)), columns))
        commit(cells, null); updateScrollRange()
    }

    private fun updateScrollRange() {
        val rows = cells.maxOfOrNull { it.row + it.size.rows } ?: 0
        val end = origin.y + rows * cellHeight + bottomInset + cellHeight * .3f
        // Even one row can scroll up to the original grid inset.
        maxScroll = if (rows == 0) 0f else (end - viewport).coerceAtLeast(scrollableTop)
        if (draggingKey != null || resizing) maxScroll = maxOf(maxScroll, scroll + cellHeight * 2f)
        scroll = scroll.coerceIn(0f, maxScroll)
    }

    private fun revealSelection() {
        val cell = cells.firstOrNull { it.key == selectedKey } ?: return
        val bottom = origin.y + (cell.row + cell.size.rows) * cellHeight - scroll
        if (bottom > viewport - bottomInset) scroll = (scroll + bottom - viewport + bottomInset).coerceIn(0f, maxScroll)
    }
}
