package com.codigitech.belay.ui.icons

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.codigitech.belay.theme.BelayShape
import com.codigitech.belay.theme.LocalBelayColors

/**
 * The Belay mark — "The Watched Day" from the identity set: the progress ring you tap every
 * morning, open at the top because the day isn't closed yet, with the witness sitting in the
 * middle of it.
 *
 * Traced from the handoff's SVG (`r=50`, `stroke-width=13`, `stroke-dasharray="235 79"`,
 * `rotate(-100)` in a 132-unit box) so the proportions match the launcher icon. A dash of 235 out
 * of a 314-unit circumference is a 269 degree sweep, which is where the arc numbers come from.
 *
 * Decorative wherever it appears — the wordmark next to it is the accessible name — so its
 * semantics are cleared rather than described.
 */
@Composable
fun BelayMark(
  size: Dp,
  modifier: Modifier = Modifier,
  ringColor: Color = LocalBelayColors.current.brandInk,
  dotColor: Color = LocalBelayColors.current.accent,
) {
  Canvas(modifier = modifier.size(size).clearAndSetSemantics {}) {
    val box = this.size.minDimension
    val strokeWidth = box * (13f / 132f)
    val ringDiameter = box * (100f / 132f)
    val topLeft = Offset((box - ringDiameter) / 2f, (box - ringDiameter) / 2f)

    drawArc(
      color = ringColor,
      startAngle = -100f,
      sweepAngle = 269.3f,
      useCenter = false,
      topLeft = topLeft,
      size = Size(ringDiameter, ringDiameter),
      style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
    )
    drawCircle(color = dotColor, radius = box * (19f / 132f), center = center)
  }
}

/** The mark on a rounded brand tile, as it appears in the launcher icon and on the auth screen. */
@Composable
fun BelayMarkTile(size: Dp, modifier: Modifier = Modifier) {
  val colors = LocalBelayColors.current
  Box(
    modifier = modifier.size(size).background(colors.brand, BelayShape.xl),
    contentAlignment = Alignment.Center,
  ) {
    BelayMark(size = size * 0.62f, ringColor = colors.onBrand, dotColor = colors.accent)
  }
}
