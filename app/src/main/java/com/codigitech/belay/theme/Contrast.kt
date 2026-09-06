package com.codigitech.belay.theme

import androidx.compose.ui.graphics.Color
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * WCAG 2.2 relative luminance, per the definition in the spec: linearise each sRGB channel, then
 * weight them 0.2126 / 0.7152 / 0.0722.
 *
 * Written out rather than using [androidx.compose.ui.graphics.luminance] so [BelayContrastTest]
 * is asserting the numbers a WCAG checker would report, not whatever Compose's colour-space
 * conversion happens to produce for a non-sRGB colour.
 */
internal fun relativeLuminance(color: Color): Double {
  fun channel(component: Float): Double {
    val c = component.toDouble()
    return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
  }
  val srgb = color.convert(androidx.compose.ui.graphics.colorspace.ColorSpaces.Srgb)
  return 0.2126 * channel(srgb.red) + 0.7152 * channel(srgb.green) + 0.0722 * channel(srgb.blue)
}

/**
 * The WCAG contrast ratio between two opaque colours: 1.0 for identical colours, 21.0 for black
 * on white. Order doesn't matter.
 *
 * Both colours must be opaque — a translucent foreground has no single ratio, which is why the
 * palette has no alpha in it.
 */
internal fun contrastRatio(foreground: Color, background: Color): Double {
  val a = relativeLuminance(foreground)
  val b = relativeLuminance(background)
  return (max(a, b) + 0.05) / (min(a, b) + 0.05)
}

/**
 * Whichever of [options] stands out most against [background].
 *
 * Used where the same mark is drawn on backgrounds of opposite lightness — a habit's state dot
 * appears on the cream page, on an amber card and on a dark green one, and a tone that clears 3:1
 * on the first is invisible on the last. Picking by measured contrast rather than by hand-mapping
 * every surface means adding a new card colour can't quietly make a state indicator disappear
 * (WCAG 1.4.11).
 */
internal fun highestContrast(background: Color, options: List<Color>): Color =
  options.maxByOrNull { contrastRatio(it, background) } ?: background
