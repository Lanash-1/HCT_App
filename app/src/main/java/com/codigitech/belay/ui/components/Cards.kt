package com.codigitech.belay.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.codigitech.belay.theme.BelayMotion
import com.codigitech.belay.theme.BelayShape
import com.codigitech.belay.theme.LocalBelayColors
import com.codigitech.belay.theme.LocalBelayType
import com.codigitech.belay.theme.belayTween

/**
 * A surface with a colour, a radius and inherited content colour.
 *
 * Setting [LocalContentColor] is the point: children call `Text(...)` without naming a colour and
 * get the right one for whatever this card is filled with, so a card that switches from `surface`
 * to `brandCard` can't leave dark text on a dark green panel.
 *
 * A card with an [onClick] is marked as one traversal group, so a screen reader announces "Meera,
 * evening wind-down, 2 of 3 done" as a single focusable item rather than as six loose fragments
 * (WCAG 1.3.1, 2.4.3 Focus Order).
 */
@Composable
fun BelayCard(
  modifier: Modifier = Modifier,
  color: Color = LocalBelayColors.current.surface,
  contentColor: Color = LocalBelayColors.current.ink,
  shape: Shape = BelayShape.xl,
  border: Color? = null,
  borderWidth: Dp = 2.dp,
  contentPadding: PaddingValues = PaddingValues(18.dp),
  onClick: (() -> Unit)? = null,
  onClickLabel: String? = null,
  role: Role = Role.Button,
  verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(12.dp),
  content: @Composable ColumnScope.() -> Unit,
) {
  val colors = LocalBelayColors.current
  val interactions = remember { MutableInteractionSource() }
  val animatedColor by animateColorAsState(color, belayTween(), label = "cardColor")
  val animatedBorder by
    animateColorAsState(border ?: Color.Transparent, belayTween(), label = "cardBorder")

  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .then(
          if (onClick != null) {
            Modifier.semantics { isTraversalGroup = true }
              .belayInteraction(interactions, shape, pressScale = 0.985f)
          } else {
            Modifier
          }
        )
        .background(animatedColor, shape)
        .then(if (border != null) Modifier.border(borderWidth, animatedBorder, shape) else Modifier)
        .then(
          if (onClick != null) {
            Modifier.clickable(
              role = role,
              onClickLabel = onClickLabel,
              interactionSource = interactions,
              indication = ripple(color = contentColor),
              onClick = onClick,
            )
          } else {
            Modifier
          }
        )
        .padding(contentPadding),
    verticalArrangement = verticalArrangement,
  ) {
    CompositionLocalProvider(LocalContentColor provides contentColor) { content() }
  }
}

/** The full-bleed dark green panel: a recap card, a finished day's status card. */
@Composable
fun BrandPanel(
  modifier: Modifier = Modifier,
  shape: Shape = BelayShape.xxl,
  contentPadding: PaddingValues = PaddingValues(22.dp),
  verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(16.dp),
  content: @Composable ColumnScope.() -> Unit,
) {
  val colors = LocalBelayColors.current
  BelayCard(
    modifier = modifier,
    color = colors.brandCard,
    contentColor = colors.onBrandCard,
    shape = shape,
    contentPadding = contentPadding,
    verticalArrangement = verticalArrangement,
    content = content,
  )
}

/**
 * A stated situation rather than an empty space — no witness yet, grace ran out, the challenge is
 * over. Used for every one of the PRD's edge states so they all read the same way.
 */
@Composable
fun NoticeCard(
  title: String,
  detail: String,
  modifier: Modifier = Modifier,
  tone: NoticeTone = NoticeTone.Neutral,
) {
  val colors = LocalBelayColors.current
  val type = LocalBelayType.current
  val (container, titleColor, detailColor) =
    when (tone) {
      NoticeTone.Neutral -> Triple(colors.surface2, colors.ink, colors.ink2)
      NoticeTone.Warning -> Triple(colors.warn, colors.warnInk, colors.warnSub)
      NoticeTone.Danger -> Triple(colors.dangerSoft, colors.danger, colors.ink1)
    }
  BelayCard(
    modifier = modifier.semantics { isTraversalGroup = true },
    color = container,
    contentColor = titleColor,
    shape = BelayShape.lg,
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Text(title, style = type.bodyLarge, color = titleColor)
    Text(detail, style = type.bodySmall, color = detailColor)
  }
}

enum class NoticeTone {
  Neutral,
  Warning,
  Danger,
}

/**
 * The dashed panel that states a rule rather than offering an action — "No streak here, no score,
 * nothing to lose."
 */
@Composable
fun DashedNote(text: String, modifier: Modifier = Modifier) {
  val colors = LocalBelayColors.current
  val shape = BelayShape.lg
  Box(
    modifier =
      modifier
        .fillMaxWidth()
        .drawBehind {
          drawOutline(
            outline = shape.createOutline(size, layoutDirection, this),
            color = colors.dashed,
            style =
              Stroke(
                width = 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 5.dp.toPx())),
              ),
          )
        }
        .padding(16.dp)
  ) {
    Text(text, style = LocalBelayType.current.bodySmall, color = colors.ink2)
  }
}

/**
 * One of the three figures in a screen's summary strip.
 *
 * The number and its label are merged into a single spoken phrase, because "8" followed by
 * "perfect days" as two separate nodes is a worse read than one item that says both. The number
 * itself animates between values when the underlying count changes — a check-off should visibly
 * land somewhere other than the ring.
 */
@Composable
fun StatTile(value: String, label: String, modifier: Modifier = Modifier, spokenLabel: String = "$value $label") {
  val colors = LocalBelayColors.current
  val type = LocalBelayType.current

  BelayCard(
    modifier = modifier,
    color = colors.surface,
    shape = BelayShape.lg,
    contentPadding = PaddingValues(14.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Box(modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = spokenLabel }) {
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        AnimatedContent(targetState = value, transitionSpec = rollingNumberTransition(), label = "statValue") { shown ->
          Text(shown, style = type.figure, color = colors.ink)
        }
        Text(label, style = type.label, color = colors.ink2)
      }
    }
  }
}
