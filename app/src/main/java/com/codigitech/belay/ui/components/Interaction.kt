package com.codigitech.belay.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.codigitech.belay.theme.BelayMotion
import com.codigitech.belay.theme.LocalBelayColors
import com.codigitech.belay.theme.belaySpring
import com.codigitech.belay.theme.belayTween

/**
 * The smallest a tappable thing is allowed to be.
 *
 * WCAG 2.5.8 Target Size (Minimum) asks for 24x24; Android's own guidance is 48dp, and a habit
 * check-off is the action this app exists for, so it uses the larger number. Applied as a minimum
 * rather than a fixed size, so a control still grows with the user's font scale.
 */
val MinTouchTarget = 48.dp

fun Modifier.minTouchTarget(size: Dp = MinTouchTarget): Modifier = sizeIn(minWidth = size, minHeight = size)

/**
 * Press and keyboard-focus feedback for anything clickable, applied as one decoration so the two
 * can't drift apart between components.
 *
 * Pass the same [interactionSource] to whichever gesture modifier follows — `clickable`,
 * `toggleable`, `selectable` — so this reacts to it:
 *
 * ```
 * val interactions = remember { MutableInteractionSource() }
 * Modifier
 *   .belayInteraction(interactions, shape)
 *   .clickable(interactionSource = interactions, indication = ripple()) { ... }
 * ```
 *
 * The focus ring matters more than it looks: Compose gives a `clickable` no visible focus state of
 * its own, so without this a keyboard or switch-access user moving through a screen has no idea
 * where they are (WCAG 2.4.7 Focus Visible). It's drawn as a 2.5dp perimeter inside the component's
 * own shape, in a colour held to 3:1 against both the page and the card it sits on — see
 * `BelayContrastTest`.
 *
 * The press scale is the design's `transform:scale(.98)`, on a spring so a fast tap doesn't
 * look like a stutter. Both animations collapse to nothing when the user has animations off.
 */
@Composable
fun Modifier.belayInteraction(
  interactionSource: InteractionSource,
  shape: Shape,
  pressScale: Float = 0.98f,
  focusColor: Color = LocalBelayColors.current.focus,
  focusWidth: Dp = 2.5.dp,
): Modifier {
  val pressed by interactionSource.collectIsPressedAsState()
  val focused by interactionSource.collectIsFocusedAsState()
  val scale by animateFloatAsState(if (pressed) pressScale else 1f, belaySpring(), label = "pressScale")
  val focusAlpha by
    animateFloatAsState(if (focused) 1f else 0f, belayTween(BelayMotion.Quick), label = "focusRing")

  return this.graphicsLayer {
      scaleX = scale
      scaleY = scale
    }
    .drawWithContent {
      drawContent()
      if (focusAlpha > 0f) {
        val strokeWidth = focusWidth.toPx()
        inset(strokeWidth / 2f) {
          drawOutline(
            outline = shape.createOutline(size, layoutDirection, this),
            color = focusColor,
            alpha = focusAlpha,
            style = Stroke(width = strokeWidth),
          )
        }
      }
    }
}
