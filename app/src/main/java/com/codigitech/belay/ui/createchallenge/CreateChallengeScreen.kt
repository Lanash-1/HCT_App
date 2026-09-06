@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.codigitech.belay.ui.createchallenge

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.codigitech.belay.theme.BelayShape
import com.codigitech.belay.theme.LocalBelayColors
import com.codigitech.belay.theme.LocalBelayType
import com.codigitech.belay.theme.belayTween
import com.codigitech.belay.ui.common.BelayTimePickerDialog
import com.codigitech.belay.ui.components.AnimatedEntrance
import com.codigitech.belay.ui.components.BelayAvatar
import com.codigitech.belay.ui.components.BelayButton
import com.codigitech.belay.ui.components.BelayCard
import com.codigitech.belay.ui.components.BelayChoiceChip
import com.codigitech.belay.ui.components.BelayIconButton
import com.codigitech.belay.ui.components.BelaySettingsRow
import com.codigitech.belay.ui.components.BelayStepper
import com.codigitech.belay.ui.components.BelayTextField
import com.codigitech.belay.ui.components.BelayTopBar
import com.codigitech.belay.ui.components.DashedActionRow
import com.codigitech.belay.ui.components.InlineError
import com.codigitech.belay.ui.components.NoticeCard
import com.codigitech.belay.ui.components.NoticeTone
import com.codigitech.belay.ui.components.ScreenPadding
import com.codigitech.belay.ui.components.SectionHeader
import com.codigitech.belay.ui.components.SectionLabel
import com.codigitech.belay.ui.components.SelectionRing
import com.codigitech.belay.ui.icons.BelayIcons

@Composable
fun CreateChallengeRoute(
  onDone: () -> Unit,
  modifier: Modifier = Modifier,
  onBack: (() -> Unit)? = null,
  viewModel: CreateChallengeViewModel = hiltViewModel(),
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()

  LaunchedEffect(uiState.didCreate) {
    if (uiState.didCreate) {
      onDone()
      // Consume it, or coming back to this screen re-fires the navigation immediately.
      viewModel.onCreateHandled()
    }
  }

  NotificationPermissionPrompt(triggerKey = uiState.selectedWitnessId)

  CreateChallengeScreen(
    uiState = uiState,
    onTitleChange = viewModel::onTitleChange,
    onHabitNameChange = viewModel::onHabitNameChange,
    onHabitDetailChange = viewModel::onHabitDetailChange,
    onHabitReminderTimeChange = viewModel::onHabitReminderTimeChange,
    onAddHabit = viewModel::addHabit,
    onRemoveHabit = viewModel::removeHabit,
    onSelectDuration = viewModel::selectDuration,
    onSelectWitness = viewModel::selectWitness,
    onIncrementGrace = viewModel::incrementGraceDays,
    onDecrementGrace = viewModel::decrementGraceDays,
    onSubmit = viewModel::submit,
    onBack = onBack,
    modifier = modifier,
  )
}

@Composable
fun CreateChallengeScreen(
  uiState: CreateChallengeUiState,
  onTitleChange: (String) -> Unit,
  onHabitNameChange: (Int, String) -> Unit,
  onHabitDetailChange: (Int, String) -> Unit,
  onHabitReminderTimeChange: (Int, String?) -> Unit,
  onAddHabit: () -> Unit,
  onRemoveHabit: (Int) -> Unit,
  onSelectDuration: (Int) -> Unit,
  onSelectWitness: (String) -> Unit,
  onIncrementGrace: () -> Unit,
  onDecrementGrace: () -> Unit,
  onSubmit: () -> Unit,
  modifier: Modifier = Modifier,
  onBack: (() -> Unit)? = null,
) {
  val colors = LocalBelayColors.current
  val type = LocalBelayType.current
  var showReplaceConfirm by remember { mutableStateOf(false) }

  Column(modifier = modifier.fillMaxSize().background(colors.bg).imePadding()) {
    BelayTopBar(
      title = CreateChallengeCopy.SCREEN_TITLE,
      onBack = onBack,
      backDescription = CreateChallengeCopy.BACK_DESCRIPTION,
    )

    Column(
      modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = ScreenPadding),
      verticalArrangement = Arrangement.spacedBy(28.dp),
    ) {
      Spacer(Modifier.height(4.dp))

      // Reachable mid-challenge from the Habits tab, where Save is destructive. Stated before the
      // button is pressed, and confirmed again when it is.
      if (uiState.replacesActiveChallenge && uiState.activeChallengeTitle != null) {
        AnimatedEntrance {
          NoticeCard(
            title = CreateChallengeCopy.REPLACE_WARNING_TITLE,
            detail = CreateChallengeCopy.replaceWarningDetail(uiState.activeChallengeTitle),
            tone = NoticeTone.Warning,
          )
        }
      }

      AnimatedEntrance {
        BelayTextField(
          value = uiState.title,
          onValueChange = onTitleChange,
          label = CreateChallengeCopy.TITLE_LABEL,
          placeholder = CreateChallengeCopy.TITLE_HINT,
        )
      }

      AnimatedEntrance(index = 1) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          SectionHeader(CreateChallengeCopy.HABITS_SECTION, trailing = CreateChallengeCopy.habitCount(uiState.habits.size))
          uiState.habits.forEachIndexed { index, habit ->
            HabitEditor(
              habit = habit,
              index = index,
              total = uiState.habits.size,
              showRemove = uiState.habits.size > 1,
              onNameChange = { onHabitNameChange(index, it) },
              onDetailChange = { onHabitDetailChange(index, it) },
              onReminderTimeChange = { onHabitReminderTimeChange(index, it) },
              onRemove = { onRemoveHabit(index) },
            )
          }
          if (uiState.habits.size < CreateChallengeViewModel.MAX_HABITS) {
            DashedActionRow(text = CreateChallengeCopy.ADD_HABIT, onClick = onAddHabit)
          }
          Text(CreateChallengeCopy.HABITS_HELPER, style = type.bodySmall, color = colors.ink2)
        }
      }

      AnimatedEntrance(index = 2) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          SectionLabel(CreateChallengeCopy.DURATION_SECTION)
          // Flow rather than four equal columns: "66 days" doesn't fit a quarter of the width, and
          // at 200% font scale none of them would. Wrapping is the correct answer to both
          // (WCAG 1.4.4, 1.4.10).
          FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            CreateChallengeViewModel.DURATIONS_DAYS.forEach { days ->
              BelayChoiceChip(
                label = CreateChallengeCopy.durationLabel(days),
                selected = uiState.selectedDurationDays == days,
                onClick = { onSelectDuration(days) },
              )
            }
          }
        }
      }

      AnimatedEntrance(index = 3) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          SectionLabel(CreateChallengeCopy.WITNESS_SECTION)
          if (uiState.witnessOptions.isEmpty()) {
            Text(CreateChallengeCopy.WITNESS_EMPTY, style = type.bodySmall, color = colors.ink2)
          }
          uiState.witnessOptions.forEach { option ->
            WitnessRow(
              option = option,
              selected = uiState.selectedWitnessId == option.userId,
              onClick = { onSelectWitness(option.userId) },
            )
          }
        }
      }

      AnimatedEntrance(index = 4) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          SectionLabel(CreateChallengeCopy.GRACE_SECTION)
          BelayCard(color = colors.surface, shape = BelayShape.lg, contentPadding = PaddingValues(16.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(CreateChallengeCopy.GRACE_TITLE, style = type.bodyLarge, color = colors.ink)
                Text(CreateChallengeCopy.GRACE_DETAIL, style = type.bodySmall, color = colors.ink2)
              }
              Spacer(Modifier.width(12.dp))
              BelayStepper(
                value = uiState.graceDays,
                onDecrement = onDecrementGrace,
                onIncrement = onIncrementGrace,
                decrementDescription = CreateChallengeCopy.GRACE_DECREMENT,
                incrementDescription = CreateChallengeCopy.GRACE_INCREMENT,
                valueDescription = CreateChallengeCopy.graceValueDescription(uiState.graceDays),
                canDecrement = uiState.graceDays > 0,
                canIncrement = uiState.graceDays < CreateChallengeViewModel.MAX_GRACE_DAYS,
              )
            }
          }
        }
      }

      InlineError(message = uiState.errorMessage)

      Spacer(Modifier.height(8.dp))
    }

    // Sticky: the save action is the point of the screen and shouldn't be somewhere down the page.
    Column(modifier = Modifier.background(colors.bg).padding(horizontal = ScreenPadding, vertical = 12.dp)) {
      BelayButton(
        text = CreateChallengeCopy.SAVE,
        onClick = { if (uiState.replacesActiveChallenge) showReplaceConfirm = true else onSubmit() },
        modifier = Modifier.fillMaxWidth(),
        enabled = !uiState.isLoading,
        loading = uiState.isLoading,
        loadingDescription = CreateChallengeCopy.SAVING,
      )
    }
  }

  if (showReplaceConfirm && uiState.activeChallengeTitle != null) {
    AlertDialog(
      onDismissRequest = { showReplaceConfirm = false },
      title = { Text(CreateChallengeCopy.REPLACE_WARNING_TITLE) },
      text = { Text(CreateChallengeCopy.replaceConfirmBody(uiState.activeChallengeTitle)) },
      confirmButton = {
        TextButton(
          onClick = {
            showReplaceConfirm = false
            onSubmit()
          }
        ) {
          Text(CreateChallengeCopy.REPLACE_CONFIRM_ACTION, color = colors.danger)
        }
      },
      dismissButton = {
        TextButton(onClick = { showReplaceConfirm = false }) { Text(CreateChallengeCopy.REPLACE_CANCEL) }
      },
    )
  }
}

/**
 * One habit being written.
 *
 * The card is one traversal group described by its position ("Habit 2 of 3"), so a reader moving
 * through five near-identical cards of two text fields each knows which one it is in (WCAG 1.3.1,
 * 2.4.3). The remove button names the habit it removes rather than being a generic "Remove", which
 * is the difference between a safe destructive action and a guess.
 */
@Composable
private fun HabitEditor(
  habit: HabitInput,
  index: Int,
  total: Int,
  showRemove: Boolean,
  onNameChange: (String) -> Unit,
  onDetailChange: (String) -> Unit,
  onReminderTimeChange: (String?) -> Unit,
  onRemove: () -> Unit,
) {
  var showReminderDialog by remember { mutableStateOf(false) }
  val colors = LocalBelayColors.current

  BelayCard(
    modifier = Modifier.semantics { isTraversalGroup = true },
    color = colors.surface,
    shape = BelayShape.xl,
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
      // Only worth saying once there's more than one card to tell apart.
      if (total > 1) {
        SectionLabel(CreateChallengeCopy.habitPosition(index, total), modifier = Modifier.weight(1f))
      } else {
        Spacer(Modifier.weight(1f))
      }
      if (showRemove) {
        BelayIconButton(
          icon = BelayIcons.Close,
          contentDescription = CreateChallengeCopy.removeHabitDescription(habit.name, index),
          onClick = onRemove,
          tint = colors.ink2,
        )
      }
    }
    BelayTextField(
      value = habit.name,
      onValueChange = onNameChange,
      label = CreateChallengeCopy.HABIT_NAME_LABEL,
      placeholder = CreateChallengeCopy.HABIT_NAME_HINT,
    )
    BelayTextField(
      value = habit.detail,
      onValueChange = onDetailChange,
      label = CreateChallengeCopy.HABIT_DETAIL_LABEL,
      placeholder = CreateChallengeCopy.HABIT_DETAIL_HINT,
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
      BelaySettingsRow(
        label = CreateChallengeCopy.reminderRowLabel(habit.reminderTime),
        value = "",
        modifier = Modifier.weight(1f),
        onClick = { showReminderDialog = true },
      )
      if (habit.reminderTime != null) {
        BelayIconButton(
          icon = BelayIcons.Close,
          contentDescription = CreateChallengeCopy.CLEAR_REMINDER,
          onClick = { onReminderTimeChange(null) },
          tint = colors.ink2,
        )
      }
    }
  }

  if (showReminderDialog) {
    BelayTimePickerDialog(
      initial = habit.reminderTime,
      onDismiss = { showReminderDialog = false },
      onConfirm = { time ->
        onReminderTimeChange(time)
        showReminderDialog = false
      },
    )
  }
}

/** One of the people this challenger has paired with. A radio choice, announced as one. */
@Composable
private fun WitnessRow(option: WitnessOption, selected: Boolean, onClick: () -> Unit) {
  val colors = LocalBelayColors.current
  val type = LocalBelayType.current
  val container by
    animateColorAsState(if (selected) colors.brandSoft else colors.surface, belayTween(), label = "witnessRow")

  BelayCard(
    modifier =
      Modifier.semantics(mergeDescendants = true) {
        contentDescription = CreateChallengeCopy.witnessDescription(option.displayName)
      },
    color = container,
    shape = BelayShape.lg,
    border = if (selected) colors.brandInk else null,
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    onClick = onClick,
    role = Role.RadioButton,
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
      BelayAvatar(name = option.displayName, size = 40.dp, accented = selected)
      Text(option.displayName, modifier = Modifier.weight(1f), style = type.bodyLarge, color = colors.ink)
      Spacer(Modifier.size(4.dp))
      SelectionRing(selected = selected)
    }
  }
}

/**
 * Prompts for POST_NOTIFICATIONS (Android 13+) right after [triggerKey] first becomes non-null —
 * i.e. once the user has picked a witness and can see why reminders/cheers need it (PRD §6.5),
 * rather than firing blind on first launch. A no-op below API 33 or once already granted.
 */
@Composable
private fun NotificationPermissionPrompt(triggerKey: String?) {
  var showRationale by remember { mutableStateOf(false) }
  val context = LocalContext.current
  val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

  LaunchedEffect(triggerKey) {
    if (
      triggerKey != null &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    ) {
      showRationale = true
    }
  }

  if (showRationale) {
    AlertDialog(
      onDismissRequest = { showRationale = false },
      title = { Text(CreateChallengeCopy.NOTIFICATION_RATIONALE_TITLE) },
      text = { Text(CreateChallengeCopy.NOTIFICATION_RATIONALE_BODY) },
      confirmButton = {
        TextButton(
          onClick = {
            showRationale = false
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
          }
        ) {
          Text(CreateChallengeCopy.NOTIFICATION_RATIONALE_CONFIRM)
        }
      },
      dismissButton = { TextButton(onClick = { showRationale = false }) { Text(CreateChallengeCopy.NOTIFICATION_RATIONALE_DISMISS) } },
    )
  }
}
