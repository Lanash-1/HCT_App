package com.codigitech.belay.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp

/**
 * The corner scale. The design rounds generously and consistently — nothing in it is square — and
 * the radius is what signals scale: a chip is 12, a row is 18, a hero panel is 28.
 */
@Immutable
data class BelayShapes(
  /** A dot, a tiny badge. */
  val xs: RoundedCornerShape = RoundedCornerShape(8.dp),
  /** A chip, a duration pill, a small glyph tile. */
  val sm: RoundedCornerShape = RoundedCornerShape(12.dp),
  /** A button, a toast, an inline field. */
  val md: RoundedCornerShape = RoundedCornerShape(16.dp),
  /** A list row, a habit card. */
  val lg: RoundedCornerShape = RoundedCornerShape(18.dp),
  /** A grouped card, a role card. */
  val xl: RoundedCornerShape = RoundedCornerShape(22.dp),
  /** A hero panel: the recap card, a dialog. */
  val xxl: RoundedCornerShape = RoundedCornerShape(28.dp),
  /** Fully rounded — the witness pill, a segmented control, a tab pill. */
  val pill: RoundedCornerShape = RoundedCornerShape(percent = 50),
)

val BelayShape = BelayShapes()

val LocalBelayShapes = staticCompositionLocalOf { BelayShape }

internal fun BelayShapes.toMaterialShapes(): Shapes =
  Shapes(
    extraSmall = xs,
    small = sm,
    medium = md,
    large = xl,
    extraLarge = xxl,
  )
