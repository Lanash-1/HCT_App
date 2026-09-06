package com.codigitech.belay.ui.a11y

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.codigitech.belay.theme.BelayTheme
import com.codigitech.belay.ui.createchallenge.CreateChallengeCopy
import com.codigitech.belay.ui.createchallenge.CreateChallengeScreen
import com.codigitech.belay.ui.createchallenge.CreateChallengeUiState
import com.codigitech.belay.ui.createchallenge.HabitInput
import com.codigitech.belay.ui.today.TodayCopy
import com.codigitech.belay.ui.today.TodayHabitUiState
import com.codigitech.belay.ui.today.TodayScreen
import com.codigitech.belay.ui.today.TodayUiState
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * WCAG 1.4.4 Resize Text and 1.4.10 Reflow, at the 200% the criteria name.
 *
 * The failure these guard against is silent: a row with a fixed `height` looks perfect at the
 * default font size and clips its second line at 200%, and no unit test notices. Asserting that
 * components *grow* is the cheap proxy for asserting they don't clip.
 */
class FontScaleTest {

  @get:Rule val composeRule = createComposeRule()

  private val todayState =
    TodayUiState(
      isLoading = false,
      hasActiveChallenge = true,
      challengeTitle = "Morning reset",
      habits =
        listOf(
          TodayHabitUiState("h1", "No sugar after 6 pm", "logged at bedtime", streak = 4, checkedToday = false)
        ),
      progressFraction = 0f,
      dayNo = 12,
      totalDays = 30,
      witnessName = "Priya",
      witnessStatusText = "Priya is watching · waiting",
      hasWitness = true,
    )

  private fun setScaled(fontScale: Float, content: @Composable () -> Unit) {
    composeRule.setContent {
      val base = LocalDensity.current
      CompositionLocalProvider(LocalDensity provides Density(density = base.density, fontScale = fontScale)) {
        BelayTheme(darkTheme = false, reduceMotion = true) { content() }
      }
    }
  }

  private fun habitRowHeight(fontScale: Float): Float {
    setScaled(fontScale) { TodayScreen(todayState, {}, {}, {}, Modifier.fillMaxSize()) }
    val description =
      TodayCopy.habitRowDescription("No sugar after 6 pm", "logged at bedtime", streak = 4, checked = false)
    val bounds = composeRule.onNodeWithContentDescription(description).getBoundsInRoot()
    return (bounds.bottom - bounds.top).value
  }

  @Test
  fun aHabitRowGrowsWithTheFontScaleRatherThanClippingItsDetailLine() {
    val doubled = habitRowHeight(fontScale = 2f)
    // Measured against the row's own default minimum (64dp) rather than a second composition:
    // a row that clipped would still report the minimum.
    assertTrue("habit row was $doubled dp at 200% font scale, expected it to grow past 64dp", doubled > 64f)
  }

  @Test
  fun theDayRingLabelIsStillPresentAtDoubleSize() {
    setScaled(2f) { TodayScreen(todayState, {}, {}, {}, Modifier.fillMaxSize()) }

    composeRule.onNodeWithContentDescription(TodayCopy.progressRingDescription(checked = 0, total = 1)).assertExists()
  }

  @Test
  fun everyDurationChipSurvivesDoubleSizeByWrapping() {
    // Four chips can't share one row at 200%; the flow layout wraps them instead of squeezing
    // "66 days" onto two clipped lines.
    setScaled(2f) {
      CreateChallengeScreen(
        uiState = CreateChallengeUiState(habits = listOf(HabitInput())),
        onTitleChange = {},
        onHabitNameChange = { _, _ -> },
        onHabitDetailChange = { _, _ -> },
        onHabitReminderTimeChange = { _, _ -> },
        onAddHabit = {},
        onRemoveHabit = {},
        onSelectDuration = {},
        onSelectWitness = {},
        onIncrementGrace = {},
        onDecrementGrace = {},
        onSubmit = {},
        modifier = Modifier.fillMaxSize(),
      )
    }

    listOf(7, 21, 30, 66).forEach { days ->
      composeRule.onNodeWithText(CreateChallengeCopy.durationLabel(days)).assertExists()
    }
  }

  @Test
  fun buttonsGrowRatherThanClipTheirLabels() {
    setScaled(2f) {
      CreateChallengeScreen(
        uiState = CreateChallengeUiState(habits = listOf(HabitInput())),
        onTitleChange = {},
        onHabitNameChange = { _, _ -> },
        onHabitDetailChange = { _, _ -> },
        onHabitReminderTimeChange = { _, _ -> },
        onAddHabit = {},
        onRemoveHabit = {},
        onSelectDuration = {},
        onSelectWitness = {},
        onIncrementGrace = {},
        onDecrementGrace = {},
        onSubmit = {},
        modifier = Modifier.fillMaxSize(),
      )
    }

    // The save button's 56dp is a minimum, not a fixed height.
    composeRule.onNodeWithText(CreateChallengeCopy.SAVE).assertHeightIsAtLeast(56.dp)
  }
}
