package com.galaxyrio.gracelauncher.data

import org.json.JSONObject

enum class AppStackAlignment { Left, Right, Center, Justify }
enum class AppStackShade { Dark, Light, System, Wallpaper, Theme, Custom }

data class AppStackAppearance(
    val inheritIconSize: Boolean = true,
    val iconSize: Int = 100,
    val alignment: AppStackAlignment = AppStackAlignment.Left,
    val shade: AppStackShade = AppStackShade.Wallpaper,
    val customColor: Int = 0xFF000000.toInt(),
    val shadeOpacity: Int = NotificationIndicatorStyle.DefaultShadeOpacity,
    val blurBackground: Boolean = false,
    val blurRadius: Int = NotificationIndicatorStyle.DefaultShadeBlurRadius,
    val showDot: Boolean = false,
    val showCount: Boolean = false,
    val showFullWidth: Boolean = true,
    /** Vista Launcher pill shape: 100 = fully rounded (current), 0 = square. */
    val cornerPercent: Int = 100,
    /** Vista Launcher pill text (badge count and symbols); nulls keep current look. */
    val textFontId: String? = null,
    val textSizePercent: Int = 100,
    val textWeight: Int = 400,
    val textColor: IconColor? = null,
    /** Vista Launcher home pill block position; 0 keeps the current place. */
    val verticalOffsetDp: Int = 0,
    /** Extra space around the home pill block and between its expanded rows. */
    val blockSpacingDp: Int = 0,
) {
    fun iconPercent(listSize: Int) = (if (inheritIconSize) listSize else iconSize).coerceIn(IconDesign.IconSizeRange)
    fun normalized() = copy(iconSize = iconSize.coerceIn(IconDesign.IconSizeRange), shadeOpacity = shadeOpacity.coerceIn(0, 100),
        blurRadius = blurRadius.coerceIn(NotificationIndicatorStyle.ShadeBlurRange),
        cornerPercent = cornerPercent.coerceIn(0, 100),
        textSizePercent = textSizePercent.coerceIn(50, 200),
        textWeight = (textWeight.coerceIn(100, 900) / 100) * 100,
        verticalOffsetDp = verticalOffsetDp.coerceIn(-96, 96),
        blockSpacingDp = blockSpacingDp.coerceIn(0, 48))

    internal fun json() = JSONObject().apply {
        put("inheritIconSize", inheritIconSize)
        put("iconSize", iconSize)
        put("alignment", alignment.name)
        put("showFullWidth", showFullWidth)
        put("shade", shade.name)
        put("customColor", customColor)
        put("shadeOpacity", shadeOpacity)
        put("blurBackground", blurBackground)
        put("blurRadius", blurRadius)
        put("showDot", showDot)
        put("showCount", showCount)
        put("cornerPercent", cornerPercent)
        put("textFontId", textFontId ?: JSONObject.NULL)
        put("textSizePercent", textSizePercent)
        put("textWeight", textWeight)
        put("textColor", textColor?.json())
        put("verticalOffsetDp", verticalOffsetDp)
        put("blockSpacingDp", blockSpacingDp)
    }

    companion object {
        internal fun decode(value: JSONObject?): AppStackAppearance {
            val defaults = AppStackAppearance()
            if (value == null) return defaults
            return AppStackAppearance(
                inheritIconSize = value.optBoolean("inheritIconSize", defaults.inheritIconSize),
                iconSize = value.optInt("iconSize", defaults.iconSize),
                alignment = AppStackAlignment.entries.find { it.name == value.optString("alignment") } ?: defaults.alignment,
                showFullWidth = value.optBoolean("showFullWidth", defaults.showFullWidth),
                shade = AppStackShade.entries.find { it.name == value.optString("shade") } ?: defaults.shade,
                customColor = value.optInt("customColor", defaults.customColor),
                shadeOpacity = value.optInt("shadeOpacity", defaults.shadeOpacity),
                blurBackground = value.optBoolean("blurBackground", defaults.blurBackground),
                blurRadius = value.optInt("blurRadius", defaults.blurRadius),
                showDot = value.optBoolean("showDot", defaults.showDot),
                showCount = value.optBoolean("showCount", defaults.showCount),
                cornerPercent = value.optInt("cornerPercent", defaults.cornerPercent),
                textFontId = if (value.isNull("textFontId")) null
                    else value.optString("textFontId").takeIf { it.isNotBlank() },
                textSizePercent = value.optInt("textSizePercent", defaults.textSizePercent),
                textWeight = value.optInt("textWeight", defaults.textWeight),
                textColor = IconColor.decode(value.optJSONObject("textColor")),
                verticalOffsetDp = value.optInt("verticalOffsetDp", defaults.verticalOffsetDp),
                blockSpacingDp = value.optInt("blockSpacingDp", defaults.blockSpacingDp),
            ).normalized()
        }
    }
}

internal const val AppStackInset = 8f
private const val AppStackColumnGap = 12f
internal const val AppStackRowGap = 8f

/** Shared by the inline surface and widget-grid footprint, in density-independent units. */
internal fun appStackColumns(width: Float, iconSize: Float): Int =
    ((width - AppStackInset * 2 + AppStackColumnGap) / (iconSize + AppStackColumnGap)).toInt().coerceAtLeast(1)

/** The full row defines the minimum pitch for every shorter row, including its expand button. */
internal fun appStackSlotX(width: Float, iconSize: Float, columns: Int, occupied: Int, slot: Int,
    alignment: AppStackAlignment, toggle: Boolean = false): Float {
    val span = (width - 2 * AppStackInset - iconSize).coerceAtLeast(0f)
    val pitch = if (columns > 1) span / (columns - 1) else 0f
    val spare = span - (occupied - 1) * pitch
    return AppStackInset + when (alignment) {
        AppStackAlignment.Left -> if (toggle) span else slot * pitch
        AppStackAlignment.Right -> spare + slot * pitch
        AppStackAlignment.Center -> spare / 2 + slot * pitch
        AppStackAlignment.Justify -> if (occupied > 1) span * slot / (occupied - 1) else 0f
    }
}

internal fun appStackHeight(rows: Int, iconSize: Float, rowGap: Float = AppStackRowGap): Float =
    AppStackInset * 2 + iconSize + (rows.coerceAtLeast(1) - 1) * (iconSize + rowGap)

/** Reserve the last slot for the toggle only when a stack overflows one row. */
internal fun appStackRows(count: Int, columns: Int, expanded: Boolean): Int {
    val width = columns.coerceAtLeast(1)
    return if (!expanded || count <= width) 1 else (count + width) / width
}

/** Full-width stacks insert temporary rows; never persist these expansion-only coordinates. */
internal fun expandWidgetStacks(cells: List<WidgetGridCell>, rows: Map<String, Int>): List<WidgetGridCell> = cells.map { cell ->
    val shift = cells.filter { it.row < cell.row }.sumOf { ((rows[it.key] ?: 1) - 1).coerceAtLeast(0) }
    cell.copy(row = cell.row + shift, size = rows[cell.key]?.let { cell.size.copy(rows = it.coerceAtLeast(1)) } ?: cell.size)
}

internal fun collapseWidgetStacks(cells: List<WidgetGridCell>, stackKeys: Set<String>): List<WidgetGridCell> = cells.map { cell ->
    val shift = cells.filter { it.key in stackKeys && it.row < cell.row }.sumOf { (it.size.rows - 1).coerceAtLeast(0) }
    cell.copy(row = (cell.row - shift).coerceAtLeast(0),
        size = if (cell.key in stackKeys) cell.size.copy(rows = 1) else cell.size)
}
