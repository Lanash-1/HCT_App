package com.codigitech.belay.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.codigitech.belay.theme.BelayMotion
import com.codigitech.belay.theme.BelayShape
import com.codigitech.belay.theme.LocalBelayColors
import com.codigitech.belay.theme.LocalBelayType
import com.codigitech.belay.theme.belayTween

/** "No active challenge", "Not watching anyone yet" — a state, with a way out of it stated. */
@Composable
fun EmptyState(title: String, detail: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
  val colors = LocalBelayColors.current
  val type = LocalBelayType.current
  Column(
    modifier = modifier.fillMaxWidth().padding(vertical = 40.dp, horizontal = 8.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Text(
      title,
      modifier = Modifier.semantics { heading() },
      style = type.titleMedium,
      color = colors.ink,
      textAlign = TextAlign.Center,
    )
    Text(detail, style = type.bodyMedium, color = colors.ink2, textAlign = TextAlign.Center)
    action?.invoke()
  }
}

/**
 * The inverted banner a nudge arrives in.
 *
 * A polite live region, so a nudge that lands while the challenger is on the screen is spoken
 * rather than silently appearing (WCAG 4.1.3 Status Messages). It slides up on arrival and is
 * dismissed explicitly — never on a timer, because a message that disappears on its own is a
 * message someone can miss (2.2.1 Timing Adjustable).
 */
@Composable
fun NudgeBanner(message: String?, actionLabel: String, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
  val colors = LocalBelayColors.current
  AnimatedVisibility(
    visible = message != null,
    enter = slideInVertically(belayTween(BelayMotion.Enter, BelayMotion.Decelerate)) { it } + fadeIn(belayTween(BelayMotion.Enter)),
    exit = slideOutVertically(belayTween(BelayMotion.Standard, BelayMotion.Accelerate)) { it } + fadeOut(belayTween(BelayMotion.Quick)),
    modifier = modifier,
  ) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .background(colors.toast, BelayShape.md)
          .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = message.orEmpty(),
        // The live region goes on the text, not the row around it: it's the message that changes,
        // and the row also holds a button that has to stay separately focusable. Announcing the
        // container would either swallow the button or re-read it on every update.
        modifier =
          Modifier.weight(1f)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(vertical = 10.dp),
        style = LocalBelayType.current.bodyMedium,
        color = colors.toastInk,
      )
      Box(modifier = Modifier.padding(start = 8.dp)) {
        DismissAction(label = actionLabel, color = colors.toastAction, onClick = onDismiss)
      }
    }
  }
}

@Composable
private fun DismissAction(label: String, color: Color, onClick: () -> Unit) {
  val interactions = remember { MutableInteractionSource() }
  Box(
    modifier =
      Modifier.minTouchTarget()
        .belayInteraction(interactions, BelayShape.sm, pressScale = 0.95f, focusColor = color)
        .clickable(
          role = Role.Button,
          interactionSource = interactions,
          indication = ripple(color = color),
          onClick = onClick,
        ),
    contentAlignment = Alignment.Center,
  ) {
    Text(label, style = LocalBelayType.current.bodyLarge, color = color)
  }
}

/**
 * A cheer from the witness, shown on the challenger's own screen.
 *
 * Also a polite live region — a cheer arriving is the payoff for checking a habit off, and it
 * shouldn't only exist for people who can see it appear.
 */
@Composable
fun MessageCard(authorName: String, message: String, description: String, modifier: Modifier = Modifier) {
  val colors = LocalBelayColors.current
  val type = LocalBelayType.current
  AnimatedEntrance(modifier = modifier) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .background(colors.surface, BelayShape.lg)
          .semantics(mergeDescendants = true) {
            contentDescription = description
            liveRegion = LiveRegionMode.Polite
          }
          .padding(16.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      BelayAvatar(name = authorName, size = 38.dp)
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(authorName, style = type.bodyMedium, color = colors.ink)
        Text(message, style = type.body, color = colors.ink1)
      }
    }
  }
}

/**
 * An inline validation message that isn't attached to a single field — a failed sign-in, a
 * challenge that wouldn't save.
 *
 * Assertive rather than polite: the user has just pressed a button and is waiting to hear whether
 * it worked, so this interrupts.
 */
@Composable
fun InlineError(message: String?, modifier: Modifier = Modifier) {
  val colors = LocalBelayColors.current
  AnimatedVisibility(
    visible = message != null,
    enter = fadeIn(belayTween(BelayMotion.Quick)) + slideInVertically(belayTween(BelayMotion.Quick)) { -it / 3 },
    exit = fadeOut(belayTween(BelayMotion.Quick)),
    modifier = modifier,
  ) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .background(colors.dangerSoft, BelayShape.sm)
          .semantics { liveRegion = LiveRegionMode.Assertive }
          .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
      Text(message.orEmpty(), style = LocalBelayType.current.bodySmall, color = colors.danger)
    }
  }
}

/**
 * A success confirmation — "You're paired." Polite: good news can wait for a gap in speech.
 */
@Composable
fun InlineSuccess(message: String?, modifier: Modifier = Modifier) {
  val colors = LocalBelayColors.current
  AnimatedVisibility(
    visible = message != null,
    enter = fadeIn(belayTween(BelayMotion.Quick)) + slideInVertically(belayTween(BelayMotion.Quick)) { -it / 3 },
    exit = fadeOut(belayTween(BelayMotion.Quick)),
    modifier = modifier,
  ) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .background(colors.brandSoft, BelayShape.sm)
          .semantics { liveRegion = LiveRegionMode.Polite }
          .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
      Text(message.orEmpty(), style = LocalBelayType.current.bodySmall, color = colors.brandInk)
    }
  }
}

/** The loading state a screen shows before its first data arrives. */
@Composable
fun LoadingScreen(description: String, modifier: Modifier = Modifier) {
  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .semantics {
          contentDescription = description
          liveRegion = LiveRegionMode.Polite
        }
        .padding(PaddingValues(vertical = 8.dp)),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    LoadingBlock(height = 96.dp)
    LoadingBlock(height = 72.dp)
    LoadingBlock(height = 72.dp)
  }
}
