@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.codigitech.belay.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.codigitech.belay.theme.BelayShape
import com.codigitech.belay.theme.LocalBelayColors
import com.codigitech.belay.theme.LocalBelayType
import com.codigitech.belay.ui.components.BelayButton
import com.codigitech.belay.ui.components.BelayButtonTone

/** Centralized user-facing copy for the shared reminder time picker. */
object TimePickerCopy {
  const val TITLE = "Reminder time"
  const val CANCEL = "Cancel"
  const val SAVE = "Save"
}

/**
 * A Material 3 [TimePicker] in the app's own dialog frame.
 *
 * Material's picker is kept rather than rebuilt: it already handles the clock-face gesture, the
 * keyboard-entry mode and their screen-reader behaviour, and all three are a lot of accessibility
 * work to get right from scratch. It's re-coloured from the Belay palette so it doesn't read as a
 * borrowed component.
 */
@Composable
fun BelayTimePickerDialog(initial: String?, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
  val (initialHour, initialMinute) = parseTime(initial)
  val state = rememberTimePickerState(initialHour = initialHour, initialMinute = initialMinute, is24Hour = false)
  val colors = LocalBelayColors.current
  val type = LocalBelayType.current

  Dialog(onDismissRequest = onDismiss) {
    com.codigitech.belay.ui.components.BelayCard(
      color = colors.surface,
      shape = BelayShape.xxl,
      contentPadding = PaddingValues(24.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Text(
        TimePickerCopy.TITLE,
        modifier = Modifier.semantics { heading() },
        style = type.titleMedium,
        color = colors.ink,
      )
      Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        TimePicker(
          state = state,
          colors =
            TimePickerDefaults.colors(
              clockDialColor = colors.surface2,
              clockDialSelectedContentColor = colors.onBrand,
              clockDialUnselectedContentColor = colors.ink,
              selectorColor = colors.brand,
              containerColor = colors.surface,
              periodSelectorBorderColor = colors.outline,
              periodSelectorSelectedContainerColor = colors.brandSoft,
              periodSelectorUnselectedContainerColor = colors.surface,
              periodSelectorSelectedContentColor = colors.brandInk,
              periodSelectorUnselectedContentColor = colors.ink2,
              timeSelectorSelectedContainerColor = colors.brandSoft,
              timeSelectorUnselectedContainerColor = colors.surface2,
              timeSelectorSelectedContentColor = colors.brandInk,
              timeSelectorUnselectedContentColor = colors.ink,
            ),
        )
      }
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        BelayButton(
          text = TimePickerCopy.CANCEL,
          onClick = onDismiss,
          modifier = Modifier.weight(1f),
          tone = BelayButtonTone.Secondary,
          minHeight = 50.dp,
        )
        BelayButton(
          text = TimePickerCopy.SAVE,
          onClick = { onConfirm("%02d:%02d".format(state.hour, state.minute)) },
          modifier = Modifier.weight(1f),
          minHeight = 50.dp,
        )
      }
    }
  }
}

fun parseTime(time: String?): Pair<Int, Int> {
  val parts = time?.split(":")
  val hour = parts?.getOrNull(0)?.toIntOrNull() ?: 7
  val minute = parts?.getOrNull(1)?.toIntOrNull() ?: 0
  return hour to minute
}
