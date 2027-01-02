package com.galaxyrio.gracelauncher.ui.overlays

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.util.lerp
import com.galaxyrio.gracelauncher.data.PopupAnimationStyle

internal data class PopupMorphFrame(val bounds: Rect, val radius: Float)

internal fun popupMorphFrame(source: Rect, target: Rect, progress: Float, targetRadius: Float): PopupMorphFrame {
    val diameter = minOf(source.width, source.height).coerceAtLeast(1f)
    val radius = diameter / 2f
    val circle = Rect(source.center.x - radius, source.center.y - radius, source.center.x + radius, source.center.y + radius)
    // Keep the expressive spring's small overshoot; only guard negative sizes on
    // the closing spring. Clamping at 1 would turn its settling motion into a snap.
    val fraction = progress.coerceAtLeast(0f)
    val bounds = Rect(
        lerp(circle.left, target.left, fraction), lerp(circle.top, target.top, fraction),
        lerp(circle.right, target.right, fraction), lerp(circle.bottom, target.bottom, fraction),
    )
    return PopupMorphFrame(bounds, lerp(radius, targetRadius, fraction).coerceIn(0f, minOf(bounds.width, bounds.height) / 2f))
}

/** Frame for the chosen opening style; Elastic/Smooth morph from the anchor circle. */
internal fun popupFrame(style: PopupAnimationStyle, source: Rect, target: Rect, progress: Float,
    targetRadius: Float, slideDistance: Float): PopupMorphFrame = when (style) {
    PopupAnimationStyle.Elastic, PopupAnimationStyle.Smooth ->
        popupMorphFrame(source, target, progress, targetRadius)
    PopupAnimationStyle.Zoom -> {
        val fraction = progress.coerceIn(0f, 1f)
        val scale = lerp(0.55f, 1f, fraction)
        val centerX = lerp(source.center.x, target.center.x, fraction)
        val centerY = lerp(source.center.y, target.center.y, fraction)
        val halfWidth = target.width * scale / 2f
        val halfHeight = target.height * scale / 2f
        PopupMorphFrame(Rect(centerX - halfWidth, centerY - halfHeight,
            centerX + halfWidth, centerY + halfHeight), targetRadius)
    }
    PopupAnimationStyle.Slide -> {
        val fraction = progress.coerceIn(0f, 1f)
        val offset = (1f - fraction) * slideDistance
        PopupMorphFrame(target.translate(0f, offset), targetRadius)
    }
}
