package com.codigitech.belay.ui.a11y

import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.state.ToggleableState
import com.codigitech.belay.theme.BelayTheme
import com.codigitech.belay.ui.today.TodayCopy
import com.codigitech.belay.ui.today.TodayHabitUiState
import com.codigitech.belay.ui.today.TodayScreen
import com.codigitech.belay.ui.today.TodayUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/**
 * The Today screen's semantics tree, asserted against a real Compose composition.
 *
 * `AccessibilityCopyTest` covers the *strings*; this covers whether they are actually attached to
 * the right nodes with the right roles — the part that silently breaks when a screen is
 * refactored. A habit row that loses its `Role.Checkbox`, or a ring that stops being a live region,
 * still renders perfectly and is still unusable with TalkBack.
 *
 * Run with `./gradlew connectedDevDebugAndroidTest` (needs a device or emulator).
 */
class TodayAccessibilityTest {

  @get:Rule val composeRule = createComposeRule()

  private val habits =
    listOf(
      TodayHabitUiState("h1", "Run 3km", "before 8am", streak = 4, checkedToday = false),
      TodayHabitUiState("h2", "Read 20 pages", null, streak = 2, checkedToday = true),
    )

  private val state =
    TodayUiState(
      isLoading = false,
      hasActiveChallenge = true,
      challengeTitle = "Morning reset",
      habits = habits,
      progressFraction = 0.5f,
      perfectDays = 8,
      graceDaysLeft = 1,
      daysToGo = 18,
      witnessStatusText = "Priya is watching · watching you finish",
      hasWitness = true,
      dayNo = 12,
      totalDays = 30,
      witnessName = "Priya",
    )

  private fun setContent(uiState: TodayUiState = state, onToggle: (String) -> Unit = {}) {
    composeRule.setContent {
      BelayTheme(darkTheme = false, reduceMotion = true) {
        TodayScreen(
          uiState = uiState,
          onToggleHabit = onToggle,
          onDismissNudge = {},
          onDismissRecovery = {},
        )
      }
    }
  }

  @Test
  fun habitRowIsOneCheckboxNamedWithItsStateAndStreak() {
    setContent()

    composeRule
      .onNodeWithContentDescription(
        TodayCopy.habitRowDescription("Run 3km", "before 8am", streak = 4, checked = false)
      )
      .assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.Off))
      .assertIsOff()
  }

  @Test
  fun aCheckedHabitReportsItselfAsChecked() {
    setContent()

    composeRule
      .onNodeWithContentDescription(
        TodayCopy.habitRowDescription("Read 20 pages", null, streak = 2, checked = true)
      )
      .assertIsOn()
  }

  @Test
  fun habitRowCarriesAStateDescriptionSeparateFromItsName() {
    // The name says what the habit is; the state description is what a reader repeats when the
    // user asks "what is this again?" without re-reading the whole row.
    setContent()

    composeRule
      .onNodeWithContentDescription(
        TodayCopy.habitRowDescription("Run 3km", "before 8am", streak = 4, checked = false)
      )
      .assert(
        SemanticsMatcher.expectValue(
          SemanticsProperties.StateDescription,
          TodayCopy.habitStateDescription(checked = false),
        )
      )
  }

  @Test
  fun habitRowSaysWhatTappingItWillDo() {
    setContent()

    composeRule
      .onNodeWithContentDescription(
        TodayCopy.habitRowDescription("Run 3km", "before 8am", streak = 4, checked = false)
      )
      .assert(
        SemanticsMatcher("has a labelled click action") { node ->
          node.config.contains(SemanticsActions.OnClick) &&
            node.config[SemanticsActions.OnClick].label == TodayCopy.habitToggleAction(checked = false)
        }
      )
  }

  @Test
  fun tappingAnywhereOnTheRowTogglesIt() {
    // The whole row is the target, not just the 34dp circle (WCAG 2.5.8).
    val toggled = mutableListOf<String>()
    setContent(onToggle = { toggled.add(it) })

    composeRule
      .onNodeWithContentDescription(
        TodayCopy.habitRowDescription("Run 3km", "before 8am", streak = 4, checked = false)
      )
      .performClick()

    assertEquals(listOf("h1"), toggled)
  }

  @Test
  fun theDayRingIsAProgressIndicatorThatSaysWhatItMeasures() {
    setContent()

    composeRule
      .onNodeWithContentDescription(TodayCopy.progressRingDescription(checked = 1, total = 2))
      .assert(
        SemanticsMatcher.expectValue(
          SemanticsProperties.ProgressBarRangeInfo,
          ProgressBarRangeInfo(current = 0.5f, range = 0f..1f),
        )
      )
  }

  @Test
  fun theDayRingIsALiveRegionSoCheckingOffIsAnnounced() {
    // Checking a habit updates the ring without moving focus. Without a live region that change
    // is silent to a screen-reader user (WCAG 4.1.3 Status Messages).
    setContent()

    composeRule
      .onNodeWithContentDescription(TodayCopy.progressRingDescription(checked = 1, total = 2))
      .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))
  }

  @Test
  fun statTilesAreOneSpokenPhraseEachRatherThanANumberAndALooseLabel() {
    setContent()

    composeRule.onNodeWithContentDescription("8 ${TodayCopy.PERFECT_DAYS_LABEL}").assertExists()
    composeRule.onNodeWithContentDescription("1 ${TodayCopy.GRACE_LEFT_LABEL}").assertExists()
    composeRule.onNodeWithContentDescription("18 ${TodayCopy.DAYS_TO_GO_LABEL}").assertExists()
  }

  @Test
  fun theAvatarShortcutHasANameEvenThoughItIsJustAnInitial() {
    setContent()

    composeRule.onNodeWithContentDescription(TodayCopy.OPEN_PROFILE).assertExists()
  }

  @Test
  fun aNudgeBannerIsALiveRegionSoItIsAnnouncedWhenItArrives() {
    setContent(state.copy(nudgeMessage = "Priya counted your empty boxes."))

    composeRule
      .onNodeWithText("Priya counted your empty boxes.")
      .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))
  }

  @Test
  fun aCheerIsAttributedToWhoeverSentIt() {
    setContent(state.copy(cheerMessage = "Two down. The third one counts too."))

    composeRule
      .onNodeWithContentDescription(
        TodayCopy.cheerDescription("Priya", "Two down. The third one counts too.")
      )
      .assertExists()
  }

  @Test
  fun theEmptyStateIsReachableRatherThanABlankScreen() {
    setContent(TodayUiState(isLoading = false, hasActiveChallenge = false))

    composeRule.onNodeWithText(TodayCopy.EMPTY_TITLE).assertExists()
    composeRule.onNodeWithText(TodayCopy.EMPTY_DETAIL).assertExists()
  }
}
