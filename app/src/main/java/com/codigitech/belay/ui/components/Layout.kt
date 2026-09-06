package com.codigitech.belay.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.codigitech.belay.theme.BelayMotion
import com.codigitech.belay.theme.LocalBelayColors
import com.codigitech.belay.theme.LocalBelayType
import com.codigitech.belay.theme.LocalReduceMotion
import com.codigitech.belay.theme.belayTween
import androidx.compose.material3.Text

/** The horizontal margin every screen shares. */
val ScreenPadding = 20.dp

/**
 * A screen's frame: the page colour, the shared margin, and a scroll container when the content
 * can run past one screen.
 *
 * `scrollable` is opt-in rather than always-on because a screen with its own sticky footer (create
 * a challenge) or its own scrolling list needs to place the scroll itself.
 */
@Composable
fun BelayScreen(
  modifier: Modifier = Modifier,
  scrollable: Boolean = true,
  horizontalPadding: androidx.compose.ui.unit.Dp = ScreenPadding,
  contentPadding: PaddingValues = PaddingValues(top = 8.dp, bottom = 32.dp),
  verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(20.dp),
  content: @Composable ColumnScope.() -> Unit,
) {
  val colors = LocalBelayColors.current
  Column(
    modifier =
      modifier
        .fillMaxSize()
        .background(colors.bg)
        .then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier)
        .padding(contentPadding)
        .padding(horizontal = horizontalPadding),
    verticalArrangement = verticalArrangement,
    content = content,
  )
}

/**
 * The uppercase eyebrow above a group of controls — "The habits", "Who's watching".
 *
 * Marked as a heading so a screen reader can jump between sections instead of reading a long
 * settings screen top to bottom (WCAG 1.3.1 Info and Relationships, 2.4.10 Section Headings). The
 * text is uppercased here rather than at each call site, and the *spoken* text stays the original
 * casing — TalkBack reads an all-caps string letter by letter in some voices.
 */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
  val colors = LocalBelayColors.current
  Text(
    text = text.uppercase(),
    modifier = modifier.semantics { heading() },
    style = LocalBelayType.current.sectionLabel,
    color = colors.ink3,
  )
}

/** A [SectionLabel] with a counter or hint on the right — "The habits · 3 of 5". */
@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier, trailing: String? = null) {
  val colors = LocalBelayColors.current
  Row(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.Bottom,
  ) {
    SectionLabel(text, modifier = Modifier.weight(1f, fill = false))
    if (trailing != null) {
      Text(trailing, style = LocalBelayType.current.label, color = colors.ink3)
    }
  }
}

/** A screen's own title, when it isn't in a top bar. */
@Composable
fun ScreenHeading(
  text: String,
  modifier: Modifier = Modifier,
  eyebrow: String? = null,
  trailing: (@Composable () -> Unit)? = null,
) {
  val colors = LocalBelayColors.current
  val type = LocalBelayType.current
  Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Column(modifier = Modifier.weight(1f)) {
      if (eyebrow != null) {
        Text(eyebrow, style = type.bodySmall, color = colors.ink2)
        Spacer(Modifier.height(2.dp))
      }
      Text(text, modifier = Modifier.semantics { heading() }, style = type.displaySmall, color = colors.ink)
    }
    trailing?.invoke()
  }
}

/** A closing note, centred and quiet — the "switching modes never deletes a challenge" line. */
@Composable
fun Footnote(text: String, modifier: Modifier = Modifier, textAlign: TextAlign = TextAlign.Center) {
  Text(
    text = text,
    modifier = modifier.fillMaxWidth(),
    style = LocalBelayType.current.caption,
    color = LocalBelayColors.current.ink3,
    textAlign = textAlign,
  )
}

@Composable
fun BelayDivider(modifier: Modifier = Modifier, color: Color = LocalBelayColors.current.line) {
  Box(modifier = modifier.fillMaxWidth().height(1.dp).background(color))
}

/**
 * A 0..1 progress value that runs once, shortly after this composable first appears.
 *
 * `animateFloatAsState` alone can't do this: it initialises at its target, so a value that is
 * always 1f never animates. The flag flipped in [LaunchedEffect] is what gives it somewhere to
 * travel from. Under reduce-motion the flag starts already set and the duration is zero, so the
 * content is simply there — never gated on an animation that isn't going to run.
 */
@Composable
fun rememberAppearProgress(index: Int = 0, durationMillis: Int = BelayMotion.Enter): Float {
  val reduceMotion = LocalReduceMotion.current
  var appeared by remember { mutableStateOf(reduceMotion) }
  LaunchedEffect(Unit) { appeared = true }
  val progress by
    animateFloatAsState(
      targetValue = if (appeared) 1f else 0f,
      animationSpec =
        belayTween(
          durationMillis = durationMillis,
          easing = BelayMotion.Decelerate,
          delayMillis = BelayMotion.staggerDelay(index, reduceMotion),
        ),
      label = "appear",
    )
  return progress
}

/**
 * Fades and lifts its content in once, the design's `slideUp .35s` on first paint.
 *
 * [index] staggers a list so rows arrive in reading order rather than all at once — capped inside
 * [BelayMotion.staggerDelay] so a long log doesn't take a second and a half to finish appearing.
 * Under reduce-motion this becomes an immediate, un-animated appearance: the content is never
 * gated on the animation, which is what keeps it from being a way to lose information.
 */
@Composable
fun AnimatedEntrance(
  modifier: Modifier = Modifier,
  index: Int = 0,
  content: @Composable () -> Unit,
) {
  val progress = rememberAppearProgress(index)
  Box(
    modifier =
      modifier.graphicsLayer {
        alpha = progress
        translationY = (1f - progress) * 20.dp.toPx()
      }
  ) {
    content()
  }
}
