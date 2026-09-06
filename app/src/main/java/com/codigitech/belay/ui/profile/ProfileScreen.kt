package com.codigitech.belay.ui.profile

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.codigitech.belay.theme.BelayShape
import com.codigitech.belay.theme.LocalBelayColors
import com.codigitech.belay.theme.LocalBelayType
import com.codigitech.belay.ui.common.BelayTimePickerDialog
import com.codigitech.belay.ui.components.AnimatedEntrance
import com.codigitech.belay.ui.components.BelayAvatar
import com.codigitech.belay.ui.components.BelayCard
import com.codigitech.belay.ui.components.BelayDivider
import com.codigitech.belay.ui.components.BelaySegmentedControl
import com.codigitech.belay.ui.components.BelaySettingsRow
import com.codigitech.belay.ui.components.BelaySwitchRow
import com.codigitech.belay.ui.components.BelayTextAction
import com.codigitech.belay.ui.components.Footnote
import com.codigitech.belay.ui.components.InlineError
import com.codigitech.belay.ui.components.LoadingScreen
import com.codigitech.belay.ui.components.ScreenPadding
import com.codigitech.belay.ui.components.SectionLabel
import com.codigitech.belay.ui.components.StatTile
import com.codigitech.belay.ui.icons.BelayIcons
import kotlinx.coroutines.launch

@Composable
fun ProfileRoute(
  onOpenPerson: (String) -> Unit,
  onSignedOut: () -> Unit,
  modifier: Modifier = Modifier,
  viewModel: ProfileViewModel = hiltViewModel(),
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()

  LaunchedEffect(uiState.didDeleteAccount) {
    if (uiState.didDeleteAccount) onSignedOut()
  }

  ProfileScreen(
    uiState = uiState,
    onOpenPerson = onOpenPerson,
    onSetMode = viewModel::setMode,
    onSetThemePref = viewModel::setThemePref,
    onSetNudgeAllowed = viewModel::setNudgeAllowed,
    onSetDailyReminderTime = viewModel::setDailyReminderTime,
    onExportData = viewModel::exportData,
    onDeleteAccount = viewModel::deleteAccount,
    modifier = modifier,
  )
}

@Composable
fun ProfileScreen(
  uiState: ProfileUiState,
  onOpenPerson: (String) -> Unit,
  onSetMode: (String) -> Unit,
  onSetThemePref: (String) -> Unit,
  onSetNudgeAllowed: (Boolean) -> Unit,
  onSetDailyReminderTime: (String) -> Unit,
  onExportData: suspend () -> String,
  onDeleteAccount: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var showReminderDialog by remember { mutableStateOf(false) }
  var showDeleteConfirm by remember { mutableStateOf(false) }
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()
  val colors = LocalBelayColors.current
  val type = LocalBelayType.current

  Column(
    modifier =
      modifier.fillMaxWidth().background(colors.bg).verticalScroll(rememberScrollState()).padding(horizontal = ScreenPadding),
    verticalArrangement = Arrangement.spacedBy(22.dp),
  ) {
    Spacer(Modifier.height(8.dp))

    if (uiState.isLoading) {
      LoadingScreen(description = ProfileCopy.LOADING)
      return@Column
    }

    AnimatedEntrance {
      Row(
        modifier =
          Modifier.fillMaxWidth().semantics(mergeDescendants = true) {
            heading()
            contentDescription =
              ProfileCopy.profileHeaderDescription(uiState.displayName, uiState.pairCode, uiState.joinedLabel)
          },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        BelayAvatar(uiState.displayName, size = 68.dp)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(uiState.displayName, style = type.displaySmall, color = colors.ink)
          Text(
            ProfileCopy.pairCodeLine(uiState.pairCode, uiState.joinedLabel),
            style = type.bodySmall,
            color = colors.ink2,
          )
        }
      }
    }

    AnimatedEntrance(index = 1) {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionLabel(ProfileCopy.MODE_LABEL)
        BelaySegmentedControl(
          options = listOf("challenger" to ProfileCopy.CHALLENGER_LABEL, "witness" to ProfileCopy.WITNESS_LABEL),
          selected = uiState.mode,
          onSelect = onSetMode,
        )
        BelayCard(color = colors.surface, shape = BelayShape.lg, contentPadding = PaddingValues(16.dp)) {
          Text(
            if (uiState.mode == "witness") ProfileCopy.WITNESS_MODE_EXPLAINER else ProfileCopy.CHALLENGER_MODE_EXPLAINER,
            style = type.bodySmall,
            color = colors.ink1,
          )
        }
      }
    }

    AnimatedEntrance(index = 2) {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionLabel(ProfileCopy.APPEARANCE_LABEL)
        BelaySegmentedControl(
          options =
            listOf(
              "system" to ProfileCopy.SYSTEM_LABEL,
              "light" to ProfileCopy.LIGHT_LABEL,
              "dark" to ProfileCopy.DARK_LABEL,
            ),
          selected = uiState.themePref,
          onSelect = onSetThemePref,
        )
      }
    }

    AnimatedEntrance(index = 3) {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        StatTile(uiState.habitCount.toString(), ProfileCopy.HABITS_STAT_LABEL, Modifier.weight(1f))
        StatTile(uiState.bestStreak.toString(), ProfileCopy.BEST_STREAK_STAT_LABEL, Modifier.weight(1f))
        StatTile(uiState.peopleWatchedCount.toString(), ProfileCopy.PEOPLE_WATCHED_STAT_LABEL, Modifier.weight(1f))
      }
    }

    AnimatedEntrance(index = 4) {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionLabel(ProfileCopy.PEOPLE_LABEL)
        Column {
          uiState.witnessRow?.let { PersonRow(it, onClick = null) }
          uiState.watchingRows.forEach { row ->
            PersonRow(row, onClick = row.challengeId?.let { id -> { onOpenPerson(id) } })
          }
        }
      }
    }

    AnimatedEntrance(index = 5) {
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionLabel(ProfileCopy.SETTINGS_LABEL)
        BelaySettingsRow(
          label = ProfileCopy.DAILY_REMINDER_LABEL,
          value = uiState.dailyReminderTime ?: ProfileCopy.NO_REMINDER_SET,
          onClick = { showReminderDialog = true },
          onClickLabel = ProfileCopy.SET_REMINDER_ACTION,
        )
        BelayDivider()
        BelaySwitchRow(
          label = uiState.nudgeToggleLabel,
          checked = uiState.nudgeAllowed,
          onCheckedChange = onSetNudgeAllowed,
          onDescription = ProfileCopy.nudgeAllowedState(uiState.witnessRow?.title.orEmpty(), allowed = true),
          offDescription = ProfileCopy.nudgeAllowedState(uiState.witnessRow?.title.orEmpty(), allowed = false),
        )
        BelayDivider()
        BelaySettingsRow(
          label = ProfileCopy.GRACE_DAYS_LEFT_LABEL,
          value = uiState.graceDaysLeft?.toString() ?: ProfileCopy.NO_ACTIVE_CHALLENGE,
        )
        BelayDivider()
      }
    }

    AnimatedEntrance(index = 6) {
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        SectionLabel(ProfileCopy.ACCOUNT_LABEL)
        BelayTextAction(
          text = ProfileCopy.EXPORT_DATA_LABEL,
          onClick = { coroutineScope.launch { shareExport(context, onExportData()) } },
        )
        BelayTextAction(
          text = ProfileCopy.DELETE_ACCOUNT_LABEL,
          onClick = { showDeleteConfirm = true },
          danger = true,
        )
        if (uiState.isDeletingAccount) {
          Row(
            modifier = Modifier.padding(start = 12.dp).semantics { contentDescription = ProfileCopy.DELETING },
            verticalAlignment = Alignment.CenterVertically,
          ) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = colors.brandInk, strokeWidth = 2.dp)
          }
        }
        InlineError(message = uiState.deleteErrorMessage)
      }
    }

    Footnote(ProfileCopy.SWITCH_NOTE)
    Spacer(Modifier.height(24.dp))
  }

  if (showReminderDialog) {
    BelayTimePickerDialog(
      initial = uiState.dailyReminderTime,
      onDismiss = { showReminderDialog = false },
      onConfirm = { time ->
        onSetDailyReminderTime(time)
        showReminderDialog = false
      },
    )
  }

  if (showDeleteConfirm) {
    AlertDialog(
      onDismissRequest = { showDeleteConfirm = false },
      title = { Text(ProfileCopy.DELETE_CONFIRM_TITLE) },
      text = { Text(ProfileCopy.DELETE_CONFIRM_BODY) },
      confirmButton = {
        TextButton(
          onClick = {
            showDeleteConfirm = false
            onDeleteAccount()
          }
        ) {
          Text(ProfileCopy.DELETE_CONFIRM_ACTION, color = colors.danger)
        }
      },
      dismissButton = { TextButton(onClick = { showDeleteConfirm = false }) { Text(ProfileCopy.DELETE_CANCEL) } },
    )
  }
}

private fun shareExport(context: Context, json: String) {
  val intent =
    Intent(Intent.ACTION_SEND).apply {
      type = "application/json"
      putExtra(Intent.EXTRA_TEXT, json)
    }
  context.startActivity(Intent.createChooser(intent, ProfileCopy.EXPORT_DATA_LABEL))
}

/**
 * A person in the People list.
 *
 * A row with somewhere to go is a button carrying a description and an action label; a row without
 * (the witness, who has no detail screen) is plain text and isn't focusable as a control, so it
 * can't look tappable when there's nothing to tap.
 */
@Composable
private fun PersonRow(row: ProfilePersonRowUiState, onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
  val colors = LocalBelayColors.current
  val type = LocalBelayType.current

  Column(modifier = modifier.fillMaxWidth()) {
    BelayCard(
      modifier =
        Modifier.semantics(mergeDescendants = true) {
          contentDescription = ProfileCopy.personRowDescription(row.title, row.subtitle)
          isTraversalGroup = true
        },
      color = colors.bg,
      shape = BelayShape.sm,
      contentPadding = PaddingValues(vertical = 12.dp, horizontal = 2.dp),
      onClick = onClick,
      onClickLabel = onClick?.let { ProfileCopy.openPersonAction(row.title) },
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        BelayAvatar(name = row.title, size = 40.dp, accented = row.challengeId == null)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(row.title, style = type.bodyLarge, color = colors.ink)
          Text(row.subtitle, style = type.bodySmall, color = colors.ink2)
        }
        if (onClick != null) {
          Icon(BelayIcons.ChevronRight, contentDescription = null, tint = colors.dim, modifier = Modifier.size(18.dp))
        }
      }
    }
    BelayDivider()
  }
}
