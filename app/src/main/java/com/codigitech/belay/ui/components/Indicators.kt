package com.codigitech.belay.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.codigitech.belay.theme.BelayMotion
import com.codigitech.belay.theme.BelayShape
import com.codigitech.belay.theme.LocalBelayColors
import com.codigitech.belay.theme.LocalBelayType
import com.codigitech.belay.theme.LocalReduceMotion
import com.codigitech.belay.theme.belaySpring
import com.codigitech.belay.theme.belayTween
import com.codigitech.belay.theme.highestContrast
import com.codigitech.belay.ui.icons.BelayIcons

/**
 * The day ring: how much of today is done, as one number inside one arc.
 *
 * The sweep animates over [BelayMotion.Ring] on the design's own easing, and the whole ring gives
 * a single pulse when the last habit lands — the app's one celebration, deliberately small.
 *
 * Accessibility work here is the reason it isn't just a `Canvas`:
 * - The arc and the "3/5" inside it are one thing to a reader, so descendants are merged and the
 *   node carries [description] instead of a bare fraction that reads as "three fifths".
 * - It's a `progressBarRangeInfo` node, so a reader announces it as a progress indicator rather
 *   than as an image with a label.
 * - It's a polite live region: checking a habit off updates the ring without moving focus, and
 *   without this the change is silent to a screen-reader user (WCAG 4.1.3 Status Messages).
 * - The ring fill is held to 3:1 against its own track (1.4.11) — which is why light mode sweeps
 *   in brand green rather than the lime accent.
 */
@Composable
fun DayRing(
  fraction: Float,
  centerLabel: String,
  centerSubLabel: String,
  description: String,
  modifier: Modifier = Modifier,
  size: Dp = 132.dp,
  strokeWidth: Dp = 13.dp,
) {
  val colors = LocalBelayColors.current
  val type = LocalBelayType.current
  val reduceMotion = LocalReduceMotion.current
  val safeFraction = fraction.coerceIn(0f, 1f)

  val sweep by
    animateFloatAsState(
      targetValue = safeFraction,
      animationSpec = belayTween(BelayMotion.Ring, BelayMotion.Emphasized),
      label = "ringSweep",
    )

  // Pulse only on the transition into a complete day, not on every recomposition of one.
  val complete = safeFraction >= 1f
  var pulseTrigger by remember { mutableIntStateOf(0) }
  var wasComplete by remember { mutableStateOf(complete) }
  LaunchedEffect(complete) {
    if (complete && !wasComplete && BelayMotion.shouldCelebrate(dayComplete = true, reduceMotion = reduceMotion)) {
      pulseTrigger++
    }
    wasComplete = complete
  }
  val pulse = remember { androidx.compose.animation.core.Animatable(1f) }
  LaunchedEffect(pulseTrigger) {
    if (pulseTrigger > 0) {
      pulse.animateTo(1.04f, tween(BelayMotion.Pulse / 2, easing = BelayMotion.Decelerate))
      pulse.animateTo(1f, tween(BelayMotion.Pulse / 2, easing = BelayMotion.Emphasized))
    }
  }

  Box(
    modifier =
      modifier
        .size(size)
        .graphicsLayer {
          scaleX = pulse.value
          scaleY = pulse.value
        }
        .semantics(mergeDescendants = true) {
          contentDescription = description
          progressBarRangeInfo = ProgressBarRangeInfo(current = safeFraction, range = 0f..1f)
          liveRegion = LiveRegionMode.Polite
        },
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val stroke = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round)
      val inset = stroke.width / 2f
      val arcSize = Size(this.size.width - stroke.width, this.size.height - stroke.width)
      drawArc(
        color = colors.track,
        startAngle = 0f,
        sweepAngle = 360f,
        useCenter = false,
        topLeft = Offset(inset, inset),
        size = arcSize,
        style = stroke,
      )
      if (sweep > 0f) {
        drawArc(
          color = colors.ringFill,
          startAngle = -90f,
          sweepAngle = 360f * sweep,
          useCenter = false,
          topLeft = Offset(inset, inset),
          size = arcSize,
          style = stroke,
        )
      }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Text(centerLabel, style = type.displayLarge, color = colors.ink)
      Text(centerSubLabel, style = type.labelSmall, color = colors.ink2)
    }
  }
}

/**
 * A horizontal progress bar — the witness's view of how far through a challenge someone is.
 *
 * Announced as a progress indicator with a spoken [description], because "62%" next to a coloured
 * strip tells a reader nothing about what is 62% done.
 */
@Composable
fun BelayProgressBar(
  fraction: Float,
  description: String,
  modifier: Modifier = Modifier,
  height: Dp = 10.dp,
  fillColor: Color = LocalBelayColors.current.ringFill,
) {
  val colors = LocalBelayColors.current
  val safeFraction = fraction.coerceIn(0f, 1f)
  val width by
    animateFloatAsState(safeFraction, belayTween(BelayMotion.Ring, BelayMotion.Emphasized), label = "progressFill")

  Box(
    modifier =
      modifier
        .fillMaxWidth()
        .height(height)
        .background(colors.track, BelayShape.pill)
        .semantics {
          contentDescription = description
          progressBarRangeInfo = ProgressBarRangeInfo(current = safeFraction, range = 0f..1f)
        }
  ) {
    Box(modifier = Modifier.fillMaxWidth(width).fillMaxSize().background(fillColor, BelayShape.pill))
  }
}

/**
 * The circle at the leading edge of a habit row.
 *
 * Three things change at once when a habit is checked: the circle fills, the tick scales in on a
 * spring, and the ring's outline disappears. That redundancy is on purpose — WCAG 1.4.1 rules out
 * conveying state by colour alone, and the tick glyph is the part that isn't a colour.
 *
 * Semantics are cleared: the row that owns this circle carries the state and the label, and a
 * second announcement here would make every habit read twice.
 */
@Composable
fun CheckCircle(checked: Boolean, modifier: Modifier = Modifier, size: Dp = 34.dp) {
  val colors = LocalBelayColors.current
  val fill by animateColorAsState(if (checked) colors.checkFill else Color.Transparent, belayTween(), label = "checkFill")
  val ring by animateColorAsState(if (checked) colors.checkFill else colors.dim, belayTween(), label = "checkRing")
  val tickScale by animateFloatAsState(if (checked) 1f else 0.4f, belaySpring(dampingRatio = 0.5f), label = "tickScale")
  val tickAlpha by animateFloatAsState(if (checked) 1f else 0f, belayTween(BelayMotion.Quick), label = "tickAlpha")

  Box(
    modifier =
      modifier
        .size(size)
        .clearAndSetSemantics {}
        .background(fill, BelayShape.pill),
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val stroke = 2.dp.toPx()
      drawCircle(color = ring, radius = (this.size.minDimension - stroke) / 2f, style = Stroke(width = stroke))
    }
    Icon(
      imageVector = BelayIcons.Check,
      contentDescription = null,
      tint = colors.checkMark,
      modifier =
        Modifier.size(size * 0.56f).graphicsLayer {
          scaleX = tickScale
          scaleY = tickScale
          alpha = tickAlpha
        },
    )
  }
}

/** What happened on a given day, for the small dots in a witness's habit list. */
enum class DayState {
  Done,
  Todo,
  Missed,
}

/**
 * One day's dot.
 *
 * Filled for done, soft-filled for not-yet, and a *dashed outline* for missed — the shape carries
 * the difference as well as the colour, so the three states stay distinguishable to someone who
 * can't separate the hues (WCAG 1.4.1). Decorative: the row around it says the same thing in words.
 *
 * [surface] is the colour this dot is being drawn on, and it isn't optional in practice. The same
 * dot appears on the cream page, on the amber "not done yet" card and on the dark green "finished"
 * one; in light mode a done dot is brand green, which against the green card would be a 1:1 match
 * and simply invisible. [highestContrast] picks the visible tone from the state's candidates
 * instead (WCAG 1.4.11).
 */
@Composable
fun StateDot(
  state: DayState,
  modifier: Modifier = Modifier,
  surface: Color = LocalBelayColors.current.surface,
  size: Dp = 12.dp,
) {
  val colors = LocalBelayColors.current
  val target =
    when (state) {
      DayState.Done -> highestContrast(surface, listOf(colors.checkFill, colors.accent, colors.brandInk))
      DayState.Todo -> highestContrast(surface, listOf(colors.dotIdle, colors.dotIdleAlt))
      DayState.Missed -> highestContrast(surface, listOf(colors.dotMiss, colors.dotMissAlt))
    }
  val tone by animateColorAsState(target, belayTween(), label = "dotTone")

  Canvas(modifier = modifier.size(size).clearAndSetSemantics {}) {
    val radius = this.size.minDimension / 2f
    if (state == DayState.Missed) {
      val stroke = 2.dp.toPx()
      drawCircle(
        color = tone,
        radius = radius - stroke / 2f,
        style = Stroke(width = stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.dp.toPx()))),
      )
    } else {
      drawCircle(color = tone, radius = radius)
    }
  }
}

/**
 * The "someone is watching" pill.
 *
 * [isLive] is the whole point of the component: a green dot next to "Priya is watching" when Priya
 * has never opened the app would be the app telling a lie about the one thing it does. Dulled and
 * dot-less when nobody is actually looking.
 */
@Composable
fun LivePill(text: String, isLive: Boolean, modifier: Modifier = Modifier) {
  if (text.isBlank()) return
  val colors = LocalBelayColors.current
  val container by
    animateColorAsState(if (isLive) colors.brandSoft else colors.surface2, belayTween(), label = "pillContainer")
  val textColor = if (isLive) colors.brandInk else colors.ink2

  // A slow breath on the live dot, so "live" reads as live. Two seconds a cycle, opacity only,
  // and gone entirely under reduce-motion — 2.2.2 exempts nothing that runs for more than five
  // seconds, so this stays an opacity nudge rather than movement.
  val reduceMotion = LocalReduceMotion.current
  val dotAlpha =
    if (isLive && !reduceMotion) {
      val transition = rememberInfiniteTransition(label = "liveDot")
      transition
        .animateFloat(
          initialValue = 1f,
          targetValue = 0.45f,
          animationSpec = infiniteRepeatable(tween(1000, easing = BelayMotion.Standard_), RepeatMode.Reverse),
          label = "liveDotAlpha",
        )
        .value
    } else {
      1f
    }

  Row(
    modifier = modifier.background(container, BelayShape.pill).padding(horizontal = 14.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    if (isLive) {
      Box(
        modifier =
          Modifier.size(7.dp)
            .clearAndSetSemantics {}
            .graphicsLayer { alpha = dotAlpha }
            .background(colors.live, BelayShape.pill)
      )
    }
    Text(text, style = LocalBelayType.current.bodySmall, color = textColor)
  }
}

/**
 * The "2/3" chip on a person a witness is watching.
 *
 * Tinted soft-green when they're on track and warm when they aren't — and given a spoken
 * [description], because "two slash three" is not a sentence.
 */
@Composable
fun CountPill(text: String, description: String, onTrack: Boolean, modifier: Modifier = Modifier) {
  val colors = LocalBelayColors.current
  val container by animateColorAsState(if (onTrack) colors.brandSoft else colors.warn, belayTween(), label = "countPill")
  Box(
    modifier =
      modifier
        .background(container, BelayShape.pill)
        .padding(horizontal = 12.dp, vertical = 6.dp)
        .semantics { contentDescription = description }
  ) {
    Text(
      text,
      style = LocalBelayType.current.figureSmall,
      color = if (onTrack) colors.brandInk else colors.warnInk,
    )
  }
}

/**
 * A person, as an initial on a coloured disc.
 *
 * Decorative in every place it's used: the name is always right next to it, and "A" announced as
 * an image would just be noise. [tone] separates the person this screen is about (brand) from
 * everyone else (neutral).
 */
@Composable
fun BelayAvatar(
  name: String,
  modifier: Modifier = Modifier,
  size: Dp = 44.dp,
  accented: Boolean = true,
  containerColor: Color = Color.Unspecified,
  contentColor: Color = Color.Unspecified,
) {
  val colors = LocalBelayColors.current
  // The overrides exist for the one place the defaults don't work: a brand-green disc on a
  // brand-green card is invisible, so the recap card passes the accent pair instead.
  val container = containerColor.takeIf { it != Color.Unspecified } ?: if (accented) colors.brand else colors.chip
  val content = contentColor.takeIf { it != Color.Unspecified } ?: if (accented) colors.accent else colors.ink2

  Box(
    modifier = modifier.size(size).clearAndSetSemantics {}.background(container, BelayShape.pill),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = name.trim().firstOrNull()?.uppercase() ?: "?",
      style = LocalBelayType.current.bodyLargeEmphasis,
      color = content,
    )
  }
}

/**
 * A loading placeholder.
 *
 * The highlight sweep is decoration; under reduce-motion it settles to a flat block. Either way
 * the node is hidden from screen readers — an empty animated rectangle has nothing to say, and the
 * screen that owns it announces its own loading state.
 */
@Composable
fun LoadingBlock(modifier: Modifier = Modifier, height: Dp = 72.dp) {
  val colors = LocalBelayColors.current
  val reduceMotion = LocalReduceMotion.current
  val shimmer =
    if (reduceMotion) {
      0f
    } else {
      rememberInfiniteTransition(label = "shimmer")
        .animateFloat(
          initialValue = -1f,
          targetValue = 2f,
          animationSpec = infiniteRepeatable(tween(BelayMotion.Shimmer, easing = BelayMotion.Standard_), RepeatMode.Restart),
          label = "shimmerSweep",
        )
        .value
    }

  Box(
    modifier =
      modifier
        .fillMaxWidth()
        .height(height)
        .clearAndSetSemantics {}
        .background(
          brush =
            if (reduceMotion) {
              androidx.compose.ui.graphics.SolidColor(colors.surface)
            } else {
              Brush.horizontalGradient(
                0f to colors.surface,
                0.5f to colors.surface2,
                1f to colors.surface,
                startX = shimmer * 400f,
                endX = (shimmer + 1f) * 400f,
              )
            },
          shape = BelayShape.lg,
        )
  )
}
