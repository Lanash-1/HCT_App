package com.codigitech.belay.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.codigitech.belay.data.repository.CheerOrNudgeResult
import com.codigitech.belay.data.repository.InteractionRepository
import com.codigitech.belay.theme.BelayShape
import com.codigitech.belay.theme.LocalBelayColors
import com.codigitech.belay.theme.LocalBelayType
import com.codigitech.belay.ui.components.BelayButton
import com.codigitech.belay.ui.components.BelayButtonTone
import com.codigitech.belay.ui.components.BelayCard
import com.codigitech.belay.ui.components.BelayTextField
import kotlinx.coroutines.launch

/** Centralized user-facing copy for the shared cheer/nudge compose dialog. */
object CheerNudgeCopy {
  const val CHEER_TITLE = "Send a cheer"
  const val NUDGE_TITLE = "Send a nudge"
  const val PLACEHOLDER = "Say something..."
  const val MESSAGE_LABEL = "Your message"
  const val SEND_LABEL = "Send"
  const val CANCEL_LABEL = "Cancel"
  const val SENDING = "Sending"
  const val MESSAGE_BLANK_ERROR = "Say something first."
  val MESSAGE_TOO_LONG_ERROR = "Keep it under ${InteractionRepository.MAX_MESSAGE_LENGTH} characters."
  const val ALREADY_NUDGED_ERROR = "Already nudged today — try a cheer instead."

  const val CHEER_HINT = "They'll see this on their Today screen."
  const val NUDGE_HINT = "One nudge a day. Use it well."

  /**
   * PRD §7 — a bare "128/140" is a pair of numbers to a screen reader. Announced as a remaining
   * count, and only once it starts to matter, so the field isn't chattering on every keystroke.
   */
  fun charactersLeft(used: Int): String = "${InteractionRepository.MAX_MESSAGE_LENGTH - used}"

  fun charactersLeftDescription(used: Int): String {
    val left = InteractionRepository.MAX_MESSAGE_LENGTH - used
    return if (left < 0) "${-left} characters over the limit" else "$left characters left"
  }

  /** Below this many characters remaining, the counter appears. */
  const val COUNTER_THRESHOLD = 20

  fun errorFor(result: CheerOrNudgeResult): String? =
    when (result) {
      is CheerOrNudgeResult.Success -> null
      CheerOrNudgeResult.MessageBlank -> MESSAGE_BLANK_ERROR
      CheerOrNudgeResult.MessageTooLong -> MESSAGE_TOO_LONG_ERROR
      CheerOrNudgeResult.AlreadyNudgedToday -> ALREADY_NUDGED_ERROR
    }
}

/**
 * A free-text compose dialog for sending a cheer or nudge (PRD §6.10 — witness-typed, not preset
 * copy).
 *
 * Accessibility notes:
 * - Focus is moved into the field when the dialog opens, so a keyboard or switch user isn't left
 *   hunting for it and a screen reader announces what the dialog wants (WCAG 2.4.3).
 * - The character counter is a polite live region and only appears near the limit — a counter that
 *   speaks on every keystroke is worse than none.
 * - The send failure is attached to the field via `errorMessage`, so it's announced against the
 *   thing that has to change (3.3.1).
 * - Cancel comes first in the layout and Send second, both full-height targets; neither is a bare
 *   text label floating in a corner.
 */
@Composable
fun CheerNudgeDialog(isNudge: Boolean, onDismiss: () -> Unit, onSend: suspend (String) -> CheerOrNudgeResult, modifier: Modifier = Modifier) {
  var message by remember { mutableStateOf("") }
  var error by remember { mutableStateOf<String?>(null) }
  var sending by remember { mutableStateOf(false) }
  val scope = rememberCoroutineScope()
  val colors = LocalBelayColors.current
  val type = LocalBelayType.current
  val focusRequester = remember { FocusRequester() }

  LaunchedEffect(Unit) { focusRequester.requestFocus() }

  Dialog(onDismissRequest = onDismiss) {
    BelayCard(
      modifier = modifier,
      color = colors.surface,
      shape = BelayShape.xxl,
      contentPadding = PaddingValues(24.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Text(
        text = if (isNudge) CheerNudgeCopy.NUDGE_TITLE else CheerNudgeCopy.CHEER_TITLE,
        modifier = Modifier.semantics { heading() },
        style = type.titleMedium,
        color = colors.ink,
      )
      Text(
        text = if (isNudge) CheerNudgeCopy.NUDGE_HINT else CheerNudgeCopy.CHEER_HINT,
        style = type.bodySmall,
        color = colors.ink2,
      )

      BelayTextField(
        value = message,
        onValueChange = {
          message = it
          error = null
        },
        label = CheerNudgeCopy.MESSAGE_LABEL,
        placeholder = CheerNudgeCopy.PLACEHOLDER,
        modifier = Modifier.focusRequester(focusRequester),
        singleLine = false,
        errorMessage = error,
      )

      val remaining = InteractionRepository.MAX_MESSAGE_LENGTH - message.length
      if (remaining <= CheerNudgeCopy.COUNTER_THRESHOLD) {
        Text(
          text = CheerNudgeCopy.charactersLeft(message.length),
          modifier =
            Modifier.fillMaxWidth().semantics {
              contentDescription = CheerNudgeCopy.charactersLeftDescription(message.length)
              liveRegion = LiveRegionMode.Polite
            },
          style = type.labelSmall,
          color = if (remaining < 0) colors.danger else colors.ink2,
        )
      }

      Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        BelayButton(
          text = CheerNudgeCopy.CANCEL_LABEL,
          onClick = onDismiss,
          modifier = Modifier.weight(1f),
          tone = BelayButtonTone.Secondary,
          minHeight = 50.dp,
          enabled = !sending,
        )
        BelayButton(
          text = CheerNudgeCopy.SEND_LABEL,
          onClick = {
            sending = true
            scope.launch {
              val result = onSend(message)
              sending = false
              val resultError = CheerNudgeCopy.errorFor(result)
              if (resultError == null) onDismiss() else error = resultError
            }
          },
          modifier = Modifier.weight(1f),
          minHeight = 50.dp,
          enabled = !sending,
          loading = sending,
          loadingDescription = CheerNudgeCopy.SENDING,
        )
      }
    }
  }
}
