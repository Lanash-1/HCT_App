package com.codigitech.belay.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.codigitech.belay.theme.BelayShape
import com.codigitech.belay.theme.LocalBelayColors
import com.codigitech.belay.theme.LocalBelayType
import com.codigitech.belay.theme.belayTween

/** How much weight a button carries on its screen. */
enum class BelayButtonTone {
  /** One per screen: the thing you came here to do. Filled brand green. */
  Primary,
  /** The alternative to the primary action — "Nudge" next to "Cheer". Outlined. */
  Secondary,
  /** A quiet action inside a card. Filled with the soft brand tint. */
  Tonal,
}

/**
 * The app's button.
 *
 * Height is a *minimum* (`defaultMinSize`) rather than a fixed value, so a label that wraps at
 * 200% font scale grows the button instead of being clipped (WCAG 1.4.4, 1.4.10). Every tone keeps
 * its label at 4.5:1 against its own fill, and the outlined tone's border at 3:1 (1.4.11).
 *
 * [loading] swaps the label for a spinner but keeps the button's accessible name and marks it
 * busy, so a reader isn't handed an unlabelled control mid-request.
 */
@Composable
fun BelayButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  tone: BelayButtonTone = BelayButtonTone.Primary,
  enabled: Boolean = true,
  loading: Boolean = false,
  minHeight: Dp = 56.dp,
  shape: Shape = BelayShape.md,
  leadingIcon: ImageVector? = null,
  loadingDescription: String? = null,
) {
  val colors = LocalBelayColors.current
  val interactions = remember { MutableInteractionSource() }

  val container =
    when (tone) {
      BelayButtonTone.Primary -> colors.brand
      BelayButtonTone.Secondary -> Color.Transparent
      BelayButtonTone.Tonal -> colors.brandSoft
    }
  val content =
    when (tone) {
      BelayButtonTone.Primary -> colors.onBrand
      BelayButtonTone.Secondary -> colors.brandInk
      BelayButtonTone.Tonal -> colors.brandInk
    }
  // "Working" and "unavailable" are different states and shouldn't look the same. A loading
  // button keeps its full fill so the spinner reads against it; only a genuinely disabled one
  // fades. 38% is the Material figure for disabled — still discernible, clearly not actionable.
  val dimmed = !enabled && !loading
  val containerColor by
    animateColorAsState(
      if (dimmed) container.copy(alpha = container.alpha * 0.38f) else container,
      belayTween(),
      label = "buttonContainer",
    )
  // Material fades a disabled label to 38%, which on top of an already-faded fill leaves it
  // barely readable. WCAG exempts inactive controls from 1.4.3, but "you can't press this yet" is
  // still information — so the fill carries the disabled signal and the label stays legible.
  val contentColor = if (dimmed) colors.ink3 else content
  val focusColor = if (tone == BelayButtonTone.Primary) colors.focusOnBrand else colors.focus

  Box(
    modifier =
      modifier
        .defaultMinSize(minHeight = minHeight)
        .belayInteraction(interactions, shape, focusColor = focusColor)
        .background(containerColor, shape)
        .then(
          if (tone == BelayButtonTone.Secondary) {
            Modifier.border(1.5.dp, if (dimmed) colors.outline.copy(alpha = 0.38f) else colors.outline, shape)
          } else {
            Modifier
          }
        )
        .clickable(
          enabled = enabled && !loading,
          role = Role.Button,
          interactionSource = interactions,
          indication = ripple(color = contentColor),
          onClick = onClick,
        )
        .semantics {
          if (loading) stateDescription = loadingDescription ?: text
        }
        .padding(horizontal = 20.dp, vertical = 14.dp),
    contentAlignment = Alignment.Center,
  ) {
    if (loading) {
      CircularProgressIndicator(modifier = Modifier.size(22.dp), color = contentColor, strokeWidth = 2.5.dp)
    } else {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        if (leadingIcon != null) {
          // The label already names the action, so the glyph is decoration.
          Icon(leadingIcon, contentDescription = null, tint = contentColor, modifier = Modifier.size(20.dp))
          Spacer(Modifier.width(8.dp))
        }
        Text(text, style = LocalBelayType.current.bodyLarge, color = contentColor, textAlign = TextAlign.Center)
      }
    }
  }
}

/**
 * An icon-only control: a back arrow, a remove button, a password reveal.
 *
 * [contentDescription] is required, not optional — an icon-only button with no description is the
 * single most common way a Compose screen becomes unusable with a screen reader, and making the
 * parameter non-null means the compiler asks for it (WCAG 4.1.2 Name, Role, Value).
 */
@Composable
fun BelayIconButton(
  icon: ImageVector,
  contentDescription: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  tint: Color = LocalBelayColors.current.ink,
  containerColor: Color = Color.Transparent,
) {
  val colors = LocalBelayColors.current
  val interactions = remember { MutableInteractionSource() }
  Box(
    modifier =
      modifier
        .minTouchTarget()
        .belayInteraction(interactions, BelayShape.pill, pressScale = 0.92f)
        .background(containerColor, BelayShape.pill)
        .clickable(
          enabled = enabled,
          role = Role.Button,
          interactionSource = interactions,
          indication = ripple(color = colors.brandInk),
          onClick = onClick,
        ),
    contentAlignment = Alignment.Center,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = contentDescription,
      tint = if (enabled) tint else tint.copy(alpha = 0.38f),
      modifier = Modifier.size(22.dp),
    )
  }
}

/** A text-only action — "Export my data", "Clear". [danger] is for the destructive ones. */
@Composable
fun BelayTextAction(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  danger: Boolean = false,
) {
  val colors = LocalBelayColors.current
  val interactions = remember { MutableInteractionSource() }
  val tint = if (danger) colors.danger else colors.brandInk
  Box(
    modifier =
      modifier
        .defaultMinSize(minHeight = MinTouchTarget)
        .belayInteraction(interactions, BelayShape.sm, pressScale = 0.97f)
        .clickable(
          enabled = enabled,
          role = Role.Button,
          interactionSource = interactions,
          indication = ripple(color = tint),
          onClick = onClick,
        )
        .padding(horizontal = 12.dp, vertical = 12.dp),
    contentAlignment = Alignment.CenterStart,
  ) {
    Text(
      text,
      style = LocalBelayType.current.bodyLarge,
      color = if (enabled) tint else tint.copy(alpha = 0.38f),
    )
  }
}

/**
 * The dashed full-width row that adds something — "+ Add a habit", "+ Add or edit habits".
 *
 * The dash is drawn rather than bordered because Compose's `border` has no dash option, and the
 * dashed edge is what separates "there could be more here" from a solid, filled row.
 */
@Composable
fun DashedActionRow(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  shape: Shape = BelayShape.md,
) {
  val colors = LocalBelayColors.current
  val interactions = remember { MutableInteractionSource() }
  val tint = if (enabled) colors.brandInk else colors.dim
  val strokeColor = if (enabled) colors.dashed else colors.dashed.copy(alpha = 0.5f)

  Box(
    modifier =
      modifier
        .fillMaxWidth()
        .defaultMinSize(minHeight = MinTouchTarget)
        .belayInteraction(interactions, shape, pressScale = 0.99f)
        .drawBehind {
          drawOutline(
            outline = shape.createOutline(size, layoutDirection, this),
            color = strokeColor,
            style =
              Stroke(
                width = 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 5.dp.toPx())),
              ),
          )
        }
        .clickable(
          enabled = enabled,
          role = Role.Button,
          interactionSource = interactions,
          indication = ripple(color = colors.brandInk),
          onClick = onClick,
        )
        .padding(vertical = 15.dp, horizontal = 16.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(text, style = LocalBelayType.current.bodyLarge, color = tint, textAlign = TextAlign.Center)
  }
}
