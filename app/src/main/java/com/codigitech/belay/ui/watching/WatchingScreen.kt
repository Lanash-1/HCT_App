package com.codigitech.belay.ui.watching

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.codigitech.belay.data.repository.CheerOrNudgeResult
import com.codigitech.belay.theme.BelayShape
import com.codigitech.belay.theme.LocalBelayColors
import com.codigitech.belay.theme.LocalBelayType
import com.codigitech.belay.ui.common.CheerNudgeDialog
import com.codigitech.belay.ui.components.AnimatedEntrance
import com.codigitech.belay.ui.components.BelayAvatar
import com.codigitech.belay.ui.components.BelayButton
import com.codigitech.belay.ui.components.BelayButtonTone
import com.codigitech.belay.ui.components.BelayCard
import com.codigitech.belay.ui.components.CountPill
import com.codigitech.belay.ui.components.DashedNote
import com.codigitech.belay.ui.components.DayState
import com.codigitech.belay.ui.components.EmptyState
import com.codigitech.belay.ui.components.LoadingScreen
import com.codigitech.belay.ui.components.ScreenHeading
import com.codigitech.belay.ui.components.ScreenPadding
import com.codigitech.belay.ui.components.StateDot

@Composable
fun WatchingRoute(onOpenPerson: (String) -> Unit, modifier: Modifier = Modifier, viewModel: WatchingViewModel = hiltViewModel()) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()

  WatchingScreen(
    uiState = uiState,
    onOpenPerson = onOpenPerson,
    onSendCheer = viewModel::sendCheer,
    onSendNudge = viewModel::sendNudge,
    modifier = modifier,
  )
}

@Composable
fun WatchingScreen(
  uiState: WatchingUiState,
  onOpenPerson: (String) -> Unit,
  onSendCheer: suspend (String, String) -> CheerOrNudgeResult,
  onSendNudge: suspend (String, String) -> CheerOrNudgeResult,
  modifier: Modifier = Modifier,
) {
  val colors = LocalBelayColors.current

  Column(
    modifier =
      modifier.fillMaxWidth().background(colors.bg).verticalScroll(rememberScrollState()).padding(horizontal = ScreenPadding),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Spacer(Modifier.height(8.dp))

    ScreenHeading(
      text = WatchingCopy.watchingCount(uiState.people.size),
      eyebrow = WatchingCopy.WITNESS_MODE_EYEBROW,
    )

    when {
      uiState.isLoading -> LoadingScreen(description = WatchingCopy.LOADING)
      uiState.people.isEmpty() -> EmptyState(title = WatchingCopy.EMPTY_TITLE, detail = WatchingCopy.EMPTY_DETAIL)
      else ->
        uiState.people.forEachIndexed { index, person ->
          AnimatedEntrance(index = index) {
            PersonCard(
              person = person,
              onOpen = { onOpenPerson(person.challengeId) },
              onSendCheer = { message -> onSendCheer(person.challengeId, message) },
              onSendNudge = { message -> onSendNudge(person.challengeId, message) },
            )
          }
        }
    }

    DashedNote(WatchingCopy.FOOTNOTE)
    Spacer(Modifier.height(24.dp))
  }
}

/**
 * One person a witness is watching.
 *
 * The card body is tappable to open their day, but the two actions inside it are not part of that
 * tap — they're separate controls, so the card's `onClick` sits on the header row rather than on
 * the whole card. Nesting a button inside a clickable card would leave a screen reader with one
 * item that has three conflicting actions.
 */
@Composable
private fun PersonCard(
  person: WatchingPersonUiState,
  onOpen: () -> Unit,
  onSendCheer: suspend (String) -> CheerOrNudgeResult,
  onSendNudge: suspend (String) -> CheerOrNudgeResult,
  modifier: Modifier = Modifier,
) {
  var dialog by remember { mutableStateOf<Boolean?>(null) } // null = closed, true = nudge, false = cheer
  val colors = LocalBelayColors.current
  val type = LocalBelayType.current

  BelayCard(
    modifier = modifier.semantics { isTraversalGroup = true },
    color = colors.surface,
    shape = BelayShape.xl,
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    // The header is the "open their day" target, described as one item.
    BelayCard(
      modifier =
        Modifier.semantics(mergeDescendants = true) {
          contentDescription =
            WatchingCopy.personCardLabel(person.challengerName, person.subtitle, person.doneCount, person.habitCount)
        },
      color = colors.surface,
      shape = BelayShape.lg,
      contentPadding = PaddingValues(0.dp),
      onClick = onOpen,
      onClickLabel = WatchingCopy.openDescription(person.challengerName),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        BelayAvatar(name = person.challengerName, size = 46.dp)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
          Text(person.challengerName, style = type.bodyLargeEmphasis, color = colors.ink)
          Text(person.subtitle, style = type.bodySmall, color = colors.ink2)
        }
        CountPill(
          text = WatchingCopy.countPill(person.doneCount, person.habitCount),
          description = WatchingCopy.countPillDescription(person.doneCount, person.habitCount),
          onTrack = person.onTrack,
        )
      }
    }

    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
      person.habits.forEach { habit ->
        // Read as one line: the name plus what the check time (or its em dash) means (PRD §7).
        val description = WatchingCopy.habitStatusDescription(habit.name, habit.time, habit.checkedToday)
        Row(
          modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = description },
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          StateDot(state = if (habit.checkedToday) DayState.Done else DayState.Todo, surface = colors.surface)
          Text(habit.name, modifier = Modifier.weight(1f), style = type.bodyMedium, color = colors.ink1)
          Text(habit.time, style = type.bodySmall, color = colors.ink3)
        }
      }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
      BelayButton(
        text = WatchingCopy.CHEER_LABEL,
        onClick = { dialog = false },
        modifier = Modifier.weight(1f),
        minHeight = 48.dp,
      )
      BelayButton(
        text = WatchingCopy.NUDGE_LABEL,
        onClick = { dialog = true },
        modifier = Modifier.weight(1f),
        tone = BelayButtonTone.Secondary,
        minHeight = 48.dp,
      )
    }
  }

  dialog?.let { isNudge ->
    CheerNudgeDialog(
      isNudge = isNudge,
      onDismiss = { dialog = null },
      onSend = { message -> if (isNudge) onSendNudge(message) else onSendCheer(message) },
    )
  }
}
