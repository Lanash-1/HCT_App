package com.codigitech.belay.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.codigitech.belay.theme.LocalBelayColors
import com.codigitech.belay.theme.belaySpring

/**
 * The design's selection dot: an outlined ring that fills from the centre when picked.
 *
 * Drawn rather than using a Material radio button so it matches the design's weight, and animated
 * on a spring so the fill lands with the tap.
 */
@Composable
fun SelectionRing(selected: Boolean, modifier: Modifier = Modifier, size: Dp = 22.dp) {
  val colors = LocalBelayColors.current
  val fillScale by animateFloatAsState(if (selected) 1f else 0f, belaySpring(dampingRatio = 0.55f), label = "ringFill")
  Canvas(modifier = modifier.size(size).clearAndSetSemantics {}) {
    val stroke = 2.dp.toPx()
    val radius = this.size.minDimension / 2f
    drawCircle(
      color = if (selected) colors.brandInk else colors.dim,
      radius = radius - stroke / 2f,
      style = Stroke(width = stroke),
    )
    if (fillScale > 0f) {
      drawCircle(color = colors.brandInk, radius = (radius - stroke * 2.2f) * fillScale)
    }
  }
}
