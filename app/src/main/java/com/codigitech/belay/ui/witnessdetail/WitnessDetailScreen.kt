package com.codigitech.belay.ui.witnessdetail

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.codigitech.belay.data.repository.CheerOrNudgeResult
import com.codigitech.belay.theme.BelayShape
import com.codigitech.belay.theme.LocalBelayColors
import com.codigitech.belay.theme.LocalBelayType
import com.codigitech.belay.theme.belayTween
import com.codigitech.belay.ui.common.CheerNudgeDialog
import com.codigitech.belay.ui.components.AnimatedEntrance
import com.codigitech.belay.ui.components.BelayAvatar
import com.codigitech.belay.ui.components.BelayButton
import com.codigitech.belay.ui.components.BelayButtonTone
import com.codigitech.belay.ui.components.BelayCard
import com.codigitech.belay.ui.components.BelayDivider
import com.codigitech.belay.ui.components.BelayProgressBar
import com.codigitech.belay.ui.components.BelayTopBar
import com.codigitech.belay.ui.components.DashedNote
import com.codigitech.belay.ui.components.DayState
import com.codigitech.belay.ui.components.Footnote
import com.codigitech.belay.ui.components.LoadingScreen
import com.codigitech.belay.ui.components.ScreenPadding
import com.codigitech.belay.ui.components.SectionLabel
import com.codigitech.belay.ui.components.StateDot

@Composable
fun WitnessDetailRoute(
  challengeId: String,
  modifier: Modifier = Modifier,
  onBack: (() -> Unit)? = null,
  viewModel: WitnessDetailViewModel = hiltViewModel(),
) {
  LaunchedEffect(challengeId) { viewModel.load(challengeId) }
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()

  WitnessDetailScreen(
    uiState = uiState,
    onSendCheer = viewModel::sendCheer,
    onSendNudge = viewModel::sendNudge,
    onBack = onBack,
    modifier = modifier,
  )
}

@Composable
fun WitnessDetailScreen(
  uiState: WitnessDetailUiState,
  onSendCheer: suspend (String) -> CheerOrNudgeResult,
  onSendNudge: suspend (String) -> CheerOrNudgeResult,
  modifier: Modifier = Modifier,
  onBack: (() -> Unit)? = null,
) {
  var dialog by remember { mutableStateOf<Boolean?>(null) } // null = closed, true = nudge, false = cheer
  val colors = LocalBelayColors.current
  val type = LocalBelayType.current

  Column(modifier = modifier.fillMaxSize().background(colors.bg)) {
    BelayTopBar(
      title = WitnessDetailCopy.WATCHING_LABEL,
      onBack = onBack,
      backDescription = WitnessDetailCopy.BACK_DESCRIPTION,
    )

    Column(
      modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = ScreenPadding),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      if (uiState.isLoading) {
        LoadingScreen(description = WitnessDetailCopy.LOADING)
        return@Column
      }

      AnimatedEntrance {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
          BelayAvatar(name = uiState.challengerName, size = 44.dp)
          Spacer(Modifier.padding(horizontal = 6.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              WitnessDetailCopy.subtitle(uiState.challengerName, uiState.challengeTitle),
              modifier = Modifier.semantics { heading() },
              style = type.titleMedium,
              color = colors.ink,
            )
          }
          Text(
            WitnessDetailCopy.dayCount(uiState.dayNo, uiState.totalDays),
            style = type.bodySmall,
            color = colors.ink3,
          )
        }
      }

      AnimatedEntrance(index = 1) { StatusCard(uiState) }

      // A finished challenge would otherwise read as a day of misses in the warning-coloured status
      // card above — there's nothing left to miss (PRD §6.7).
      if (uiState.hasEnded) {
        Text(WitnessDetailCopy.ENDED_NOTE, style = type.bodySmall, color = colors.ink2)
      }

      AnimatedEntrance(index = 2) { ProgressCard(uiState) }

      AnimatedEntrance(index = 3) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            BelayButton(
              text = WitnessDetailCopy.CHEER_LABEL,
              onClick = { dialog = false },
              modifier = Modifier.weight(1f),
              minHeight = 52.dp,
            )
            BelayButton(
              text = WitnessDetailCopy.NUDGE_LABEL,
              onClick = { dialog = true },
              modifier = Modifier.weight(1f),
              tone = BelayButtonTone.Secondary,
              minHeight = 52.dp,
            )
          }
          Footnote(WitnessDetailCopy.NUDGE_HINT)
        }
      }

      AnimatedEntrance(index = 4) { LogSection(uiState) }

      DashedNote(WitnessDetailCopy.FOOTNOTE)
      Spacer(Modifier.height(24.dp))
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

/**
 * The one card a witness comes here for: has this person done today's habits or not?
 *
 * Brand green when the day is done, warm amber when it isn't — and the state is *also* in the
 * headline sentence and in each habit's dot shape, so it never rests on the card's colour alone
 * (WCAG 1.4.1). Amber rather than red on purpose: an unfinished morning is not an error.
 */
@Composable
private fun StatusCard(uiState: WitnessDetailUiState, modifier: Modifier = Modifier) {
  val colors = LocalBelayColors.current
  val type = LocalBelayType.current
  val allDone = uiState.allDone

  val container by animateColorAsState(if (allDone) colors.brandCard else colors.warn, belayTween(), label = "statusCard")
  val labelColor = if (allDone) colors.brandCardLabel else colors.warnLabel
  val headlineColor = if (allDone) colors.onBrandCard else colors.ink
  val bodyColor = if (allDone) colors.brandCardMuted else colors.warnSub

  BelayCard(
    modifier = modifier.semantics { isTraversalGroup = true },
    color = container,
    contentColor = headlineColor,
    shape = BelayShape.xxl,
    contentPadding = PaddingValues(22.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Text(WitnessDetailCopy.TODAY_LABEL.uppercase(), style = type.sectionLabel, color = labelColor)
    Text(uiState.headline, style = type.displayMedium, color = headlineColor)

    Spacer(Modifier.height(6.dp))

    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
      uiState.habits.forEach { habit ->
        val description = WitnessDetailCopy.habitStatusDescription(habit.name, habit.time, habit.checkedToday)
        Row(
          modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = description },
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(11.dp),
        ) {
          // The card is green when the day is done and amber when it isn't, so the dot has to be
          // told which one it is sitting on.
          StateDot(state = if (habit.checkedToday) DayState.Done else DayState.Todo, surface = container)
          Text(habit.name, modifier = Modifier.weight(1f), style = type.bodyMedium, color = headlineColor)
          Text(habit.time, style = type.bodySmall, color = bodyColor)
        }
      }
    }
  }
}

@Composable
private fun ProgressCard(uiState: WitnessDetailUiState, modifier: Modifier = Modifier) {
  val colors = LocalBelayColors.current
  val type = LocalBelayType.current

  BelayCard(
    modifier = modifier,
    color = colors.surface,
    shape = BelayShape.xl,
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
      Text(WitnessDetailCopy.PROGRESS_LABEL, modifier = Modifier.weight(1f), style = type.bodyLarge, color = colors.ink)
      Text("${uiState.progressPercent}%", style = type.figureSmall, color = colors.ink2)
    }
    BelayProgressBar(
      fraction = uiState.progressPercent / 100f,
      description = WitnessDetailCopy.progressDescription(uiState.progressPercent),
    )
    Text(
      WitnessDetailCopy.progressDetail(uiState.perfectDays, uiState.checkInsTotal, uiState.graceDaysLeft),
      style = type.bodySmall,
      color = colors.ink2,
    )
  }
}

@Composable
private fun LogSection(uiState: WitnessDetailUiState, modifier: Modifier = Modifier) {
  val colors = LocalBelayColors.current
  val type = LocalBelayType.current

  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    SectionLabel(WitnessDetailCopy.LOG_LABEL)
    Column {
      uiState.log.forEach { row ->
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .semantics(mergeDescendants = true) {
                contentDescription = WitnessDetailCopy.logRowDescription(row.dayLabel, row.detail, row.score)
              }
              .padding(vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          StateDot(state = row.dayState(), surface = colors.bg)
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(row.dayLabel, style = type.bodyMedium, color = colors.ink)
            Text(row.detail, style = type.bodySmall, color = colors.ink2)
          }
          Text(row.score, style = type.figureSmall, color = colors.ink2)
        }
        BelayDivider()
      }
    }
  }
}

/**
 * Which dot a log row gets.
 *
 * A day with nothing logged is a *miss*, not a "not yet" — the log only ever shows days that have
 * already closed, so an empty one is a day that was missed and should read as one.
 */
private fun WitnessDetailLogRowUiState.dayState(): DayState =
  when (detail) {
    WitnessDetailCopy.NOTHING_LOGGED -> DayState.Missed
    else -> DayState.Done
  }
