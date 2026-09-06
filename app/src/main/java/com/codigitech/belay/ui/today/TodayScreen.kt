package com.codigitech.belay.ui.today

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.codigitech.belay.theme.BelayMotion
import com.codigitech.belay.theme.BelayShape
import com.codigitech.belay.theme.LocalBelayColors
import com.codigitech.belay.theme.LocalBelayType
import com.codigitech.belay.theme.belayTween
import com.codigitech.belay.ui.components.AnimatedEntrance
import com.codigitech.belay.ui.components.BelayAvatar
import com.codigitech.belay.ui.components.BelayButton
import com.codigitech.belay.ui.components.BelayButtonTone
import com.codigitech.belay.ui.components.BelayCard
import com.codigitech.belay.ui.components.CheckCircle
import com.codigitech.belay.ui.components.DashedActionRow
import com.codigitech.belay.ui.components.DayRing
import com.codigitech.belay.ui.components.EmptyState
import com.codigitech.belay.ui.components.LivePill
import com.codigitech.belay.ui.components.LoadingScreen
import com.codigitech.belay.ui.components.MessageCard
import com.codigitech.belay.ui.components.NoticeCard
import com.codigitech.belay.ui.components.NoticeTone
import com.codigitech.belay.ui.components.NudgeBanner
import com.codigitech.belay.ui.components.ScreenPadding
import com.codigitech.belay.ui.components.StatTile
import com.codigitech.belay.ui.components.belayInteraction
import com.codigitech.belay.ui.components.minTouchTarget

@Composable
fun TodayRoute(
  modifier: Modifier = Modifier,
  onEditHabits: () -> Unit = {},
  onOpenProfile: () -> Unit = {},
  viewModel: TodayViewModel = hiltViewModel(),
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()

  TodayScreen(
    uiState = uiState,
    onToggleHabit = viewModel::toggleHabit,
    onDismissNudge = viewModel::dismissNudge,
    onDismissRecovery = viewModel::dismissRecovery,
    onEditHabits = onEditHabits,
    onOpenProfile = onOpenProfile,
    modifier = modifier,
  )
}

@Composable
fun TodayScreen(
  uiState: TodayUiState,
  onToggleHabit: (String) -> Unit,
  onDismissNudge: () -> Unit,
  onDismissRecovery: () -> Unit,
  modifier: Modifier = Modifier,
  onEditHabits: () -> Unit = {},
  onOpenProfile: () -> Unit = {},
) {
  val colors = LocalBelayColors.current
  val type = LocalBelayType.current
  val checkedCount = uiState.habits.count { it.checkedToday }
  val total = uiState.habits.size

  Column(modifier = modifier.fillMaxWidth().background(colors.bg)) {
    Column(
      modifier =
        Modifier.weight(1f)
          .verticalScroll(rememberScrollState())
          .padding(horizontal = ScreenPadding),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Spacer(Modifier.height(4.dp))

      when {
        uiState.isLoading -> LoadingScreen(description = TodayCopy.LOADING)
        !uiState.hasActiveChallenge -> EmptyState(title = TodayCopy.EMPTY_TITLE, detail = TodayCopy.EMPTY_DETAIL)
        else -> {
          AnimatedEntrance {
            Header(uiState = uiState, onOpenProfile = onOpenProfile)
          }

          AnimatedEntrance(index = 1) {
            // Dulled when nobody's actually watching (no witness, invite unopened, gone quiet) — a
            // live green pill for an absent witness overstates the one thing this app is for
            // (PRD §6.7).
            LivePill(
              text = uiState.witnessStatusText,
              isLive = uiState.hasWitness && !uiState.isWitnessAway,
            )
          }

          if (uiState.hasEnded) {
            AnimatedEntrance(index = 2) {
              NoticeCard(title = TodayCopy.ENDED_TITLE, detail = TodayCopy.ENDED_DETAIL)
            }
          }

          AnimatedEntrance(index = 2) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
              DayRing(
                fraction = uiState.progressFraction,
                centerLabel = TodayCopy.progressLabel(checked = checkedCount, total = total),
                centerSubLabel = TodayCopy.RING_CENTER_SUBLABEL,
                description = TodayCopy.progressRingDescription(checked = checkedCount, total = total),
              )
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(TodayCopy.dayHeadline(checkedCount, total), style = type.titleMedium, color = colors.ink)
                Text(
                  TodayCopy.daySubtitle(uiState.witnessName, allDone = total > 0 && checkedCount == total),
                  style = type.bodySmall,
                  color = colors.ink2,
                )
              }
            }
          }

          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            uiState.habits.forEachIndexed { index, habit ->
              AnimatedEntrance(index = index + 3) {
                HabitRow(habit = habit, onToggle = { onToggleHabit(habit.habitId) })
              }
            }
          }

          AnimatedEntrance(index = uiState.habits.size + 3) {
            DashedActionRow(text = TodayCopy.EDIT_HABITS, onClick = onEditHabits)
          }

          uiState.cheerMessage?.let { message ->
            MessageCard(
              authorName = uiState.witnessName.orEmpty(),
              message = message,
              description = TodayCopy.cheerDescription(uiState.witnessName.orEmpty(), message),
            )
          }

          AnimatedEntrance(index = uiState.habits.size + 4) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              StatTile(
                value = uiState.perfectDays.toString(),
                label = TodayCopy.PERFECT_DAYS_LABEL,
                modifier = Modifier.weight(1f),
              )
              StatTile(
                value = uiState.graceDaysLeft.toString(),
                label = TodayCopy.GRACE_LEFT_LABEL,
                modifier = Modifier.weight(1f),
              )
              StatTile(
                value = uiState.daysToGo.toString(),
                label = TodayCopy.DAYS_TO_GO_LABEL,
                modifier = Modifier.weight(1f),
              )
            }
          }

          // Grace is decided at creation and only spent (PRD §4.6), so running out is worth saying
          // plainly rather than leaving as a "0" in the summary strip.
          if (uiState.isGraceExhausted && !uiState.hasEnded) {
            NoticeCard(
              title = TodayCopy.GRACE_EXHAUSTED_TITLE,
              detail = TodayCopy.GRACE_EXHAUSTED_DETAIL,
              tone = NoticeTone.Warning,
            )
          }

          Spacer(Modifier.height(8.dp))
        }
      }
    }

    // Pinned below the scroll: a nudge is a message about right now, and shouldn't need scrolling
    // to find or to dismiss.
    Box(modifier = Modifier.padding(horizontal = ScreenPadding, vertical = 8.dp)) {
      NudgeBanner(
        message = uiState.nudgeMessage,
        actionLabel = TodayCopy.NUDGE_DISMISS_LABEL,
        onDismiss = onDismissNudge,
      )
    }
  }

  if (uiState.brokenHabitNames.isNotEmpty()) {
    StreakRecoveryDialog(habitNames = uiState.brokenHabitNames, onDismiss = onDismissRecovery)
  }
}

@Composable
private fun Header(uiState: TodayUiState, onOpenProfile: () -> Unit) {
  val colors = LocalBelayColors.current
  val type = LocalBelayType.current
  Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Column(modifier = Modifier.weight(1f)) {
      Text(uiState.challengeTitle, style = type.bodySmall, color = colors.ink2)
      Text(
        TodayCopy.dayCount(uiState.dayNo, uiState.totalDays),
        modifier = Modifier.semantics { heading() },
        style = type.titleLarge,
        color = colors.ink,
      )
    }
    Spacer(Modifier.width(12.dp))
    AvatarButton(name = uiState.witnessName ?: uiState.challengeTitle, onClick = onOpenProfile)
  }
}

/**
 * The avatar in the corner, which is also the way into Profile.
 *
 * [BelayAvatar] clears its own semantics — an initial on a disc has nothing to say — so the name
 * and role have to come from the button around it, or this would be an unlabelled tap target
 * (WCAG 4.1.2).
 */
@Composable
private fun AvatarButton(name: String, onClick: () -> Unit) {
  val colors = LocalBelayColors.current
  val interactions = remember { MutableInteractionSource() }
  Box(
    modifier =
      Modifier.minTouchTarget()
        .belayInteraction(interactions, BelayShape.pill, pressScale = 0.92f)
        .clickable(
          role = Role.Button,
          interactionSource = interactions,
          indication = ripple(color = colors.brandInk),
          onClick = onClick,
        )
        .semantics { contentDescription = TodayCopy.OPEN_PROFILE },
    contentAlignment = Alignment.Center,
  ) {
    BelayAvatar(name = name, size = 44.dp)
  }
}

/**
 * A habit, and the app's primary action.
 *
 * The whole row toggles rather than just the circle: it's the thing this screen exists for, and a
 * 34dp circle is a small target for a thumb. Accessibility here is deliberate:
 * - Descendants merge, so a reader gets "Run 3km, before 8am. Not checked off yet. 4 day streak."
 *   as one item instead of an unlabelled checkbox followed by three loose strings.
 * - `Role.Checkbox` with `stateDescription` and an `onClick` label, so the state and what a tap
 *   will do are both available without re-reading the row (WCAG 4.1.2).
 * - The checked state is carried by four things at once — the filled circle, the tick, the card
 *   tint, and the struck-through name — so none of it rests on colour (1.4.1).
 */
@Composable
private fun HabitRow(habit: TodayHabitUiState, onToggle: () -> Unit) {
  val colors = LocalBelayColors.current
  val type = LocalBelayType.current
  val interactions = remember { MutableInteractionSource() }
  val description = TodayCopy.habitRowDescription(habit.name, habit.detail, habit.streak, habit.checkedToday)
  val container by
    animateColorAsState(if (habit.checkedToday) colors.brandSoft else colors.surface, belayTween(), label = "habitCard")

  Row(
    modifier =
      Modifier.fillMaxWidth()
        .defaultMinSize(minHeight = 64.dp)
        .belayInteraction(interactions, BelayShape.xl, pressScale = 0.985f)
        .background(container, BelayShape.xl)
        .toggleable(
          value = habit.checkedToday,
          role = Role.Checkbox,
          interactionSource = interactions,
          indication = ripple(color = colors.brandInk),
          onValueChange = { onToggle() },
        )
        .semantics(mergeDescendants = true) {
          contentDescription = description
          stateDescription = TodayCopy.habitStateDescription(habit.checkedToday)
          onClick(label = TodayCopy.habitToggleAction(habit.checkedToday)) { false }
          isTraversalGroup = true
        }
        .padding(16.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    CheckCircle(checked = habit.checkedToday)
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
      Text(
        text = habit.name,
        modifier = Modifier.animatedStrikethrough(habit.checkedToday, colors.dim),
        style = type.bodyLarge,
        color = colors.ink,
      )
      habit.detail?.let { Text(it, style = type.bodySmall, color = colors.ink2) }
    }
    Column(horizontalAlignment = Alignment.End) {
      Text(habit.streak.toString(), style = type.figureSmall, color = colors.ink)
      Text(TodayCopy.STREAK_LABEL, style = type.labelSmall, color = colors.ink3)
    }
  }
}

/**
 * Strikes the habit's name through as it's checked, the line drawing itself across rather than
 * appearing.
 *
 * Drawn rather than `TextDecoration.LineThrough` because a decoration can only be on or off, and
 * the point is the movement — the line travelling across the word is what makes the check-off feel
 * like it landed. Collapses to an instant line under reduce-motion, since the duration is zero.
 */
@Composable
private fun Modifier.animatedStrikethrough(struck: Boolean, color: Color): Modifier {
  val progress by
    animateFloatAsState(
      if (struck) 1f else 0f,
      belayTween(BelayMotion.Standard, BelayMotion.Emphasized),
      label = "strikethrough",
    )
  return this.drawWithContent {
    drawContent()
    if (progress > 0f) {
      // Slightly below the geometric centre — line-height padding puts the glyphs' optical
      // middle lower than the node's.
      val y = size.height * 0.56f
      drawLine(
        color = color,
        start = Offset(0f, y),
        end = Offset(size.width * progress, y),
        strokeWidth = 1.5.dp.toPx(),
        cap = StrokeCap.Round,
      )
    }
  }
}

/** A designed moment for hitting zero grace with a miss (PRD §6.2) — not a silent streak reset. */
@Composable
private fun StreakRecoveryDialog(habitNames: List<String>, onDismiss: () -> Unit) {
  val colors = LocalBelayColors.current
  val type = LocalBelayType.current
  Dialog(onDismissRequest = onDismiss) {
    BelayCard(
      color = colors.surface,
      shape = BelayShape.xxl,
      contentPadding = PaddingValues(28.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        TodayCopy.RECOVERY_TITLE,
        modifier = Modifier.fillMaxWidth().semantics { heading() },
        style = type.displaySmall,
        color = colors.ink,
        textAlign = TextAlign.Center,
      )
      Text(
        TodayCopy.recoveryHabitList(habitNames),
        modifier = Modifier.fillMaxWidth(),
        style = type.bodyLargeEmphasis,
        color = colors.brandInk,
        textAlign = TextAlign.Center,
      )
      Text(
        TodayCopy.RECOVERY_DETAIL,
        modifier = Modifier.fillMaxWidth(),
        style = type.bodyMedium,
        color = colors.ink2,
        textAlign = TextAlign.Center,
      )
      BelayButton(
        text = TodayCopy.RECOVERY_CONTINUE,
        onClick = onDismiss,
        modifier = Modifier.fillMaxWidth(),
        tone = BelayButtonTone.Tonal,
        minHeight = 52.dp,
      )
    }
  }
}
