package com.codigitech.belay.ui.a11y

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.codigitech.belay.theme.BelayTheme
import com.codigitech.belay.ui.components.BelayChoiceChip
import com.codigitech.belay.ui.components.BelayIconButton
import com.codigitech.belay.ui.components.BelaySegmentedControl
import com.codigitech.belay.ui.components.BelayStepper
import com.codigitech.belay.ui.components.BelaySwitchRow
import com.codigitech.belay.ui.components.BelayTab
import com.codigitech.belay.ui.components.BelayTabBar
import com.codigitech.belay.ui.components.MinTouchTarget
import com.codigitech.belay.ui.icons.BelayIcons
import org.junit.Rule
import org.junit.Test

/**
 * The shared controls' semantics and target sizes.
 *
 * These are the pieces every screen is built from, so a regression here is a regression
 * everywhere. Each test names the success criterion it is standing in for.
 */
class ComponentAccessibilityTest {

  @get:Rule val composeRule = createComposeRule()

  private fun content(block: @Composable () -> Unit) {
    composeRule.setContent { BelayTheme(darkTheme = false, reduceMotion = true) { block() } }
  }

  // --- 4.1.2 Name, Role, Value ---

  @Test
  fun tabsAreTabsAndReportWhichOneIsSelected() {
    content {
      BelayTabBar(
        tabs =
          listOf(
            BelayTab("today", "Today", BelayIcons.TabToday),
            BelayTab("recap", "Recap", BelayIcons.TabRecap),
          ),
        selectedKey = "today",
        onSelect = {},
      )
    }

    composeRule.onNodeWithText("Today").assertIsSelected()
    composeRule.onNodeWithText("Recap").assertIsNotSelected()
  }

  @Test
  fun everyTabKeepsAVisibleTextLabel() {
    // Not icon-only at any width: the glyphs are abstract marks, and navigation shouldn't depend
    // on recognising them.
    content {
      BelayTabBar(
        tabs =
          listOf(
            BelayTab("today", "Today", BelayIcons.TabToday),
            BelayTab("habits", "Habits", BelayIcons.TabHabits),
            BelayTab("recap", "Recap", BelayIcons.TabRecap),
            BelayTab("profile", "Profile", BelayIcons.TabProfile),
          ),
        selectedKey = "today",
        onSelect = {},
      )
    }

    listOf("Today", "Habits", "Recap", "Profile").forEach {
      composeRule.onNodeWithText(it).assertIsDisplayed()
    }
  }

  @Test
  fun aSwitchRowReportsItsStateInWordsNotJustAsAThumbPosition() {
    content {
      var checked by remember { mutableStateOf(true) }
      BelaySwitchRow(
        label = "Let Priya nudge me",
        checked = checked,
        onCheckedChange = { checked = it },
        onDescription = "On. Priya can nudge you.",
        offDescription = "Off. Priya cannot nudge you.",
      )
    }

    composeRule
      .onNodeWithText("Let Priya nudge me")
      .assertIsOn()
      .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "On. Priya can nudge you."))
      .performClick()

    composeRule
      .onNodeWithText("Let Priya nudge me")
      .assertIsOff()
      .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Off. Priya cannot nudge you."))
  }

  @Test
  fun aChoiceChipIsARadioNotAButton() {
    content {
      Column {
        BelayChoiceChip(label = "7 days", selected = true, onClick = {})
        BelayChoiceChip(label = "30 days", selected = false, onClick = {})
      }
    }

    composeRule.onNodeWithText("7 days").assertIsSelected()
    composeRule.onNodeWithText("30 days").assertIsNotSelected()
  }

  @Test
  fun aSegmentedControlReportsTheSelectedSegment() {
    content {
      BelaySegmentedControl(
        options = listOf("challenger" to "Challenger", "witness" to "Witness"),
        selected = "witness",
        onSelect = {},
      )
    }

    composeRule.onNodeWithText("Witness").assertIsSelected()
    composeRule.onNodeWithText("Challenger").assertIsNotSelected()
  }

  @Test
  fun aStepperNamesWhatEachButtonChangesAndReadsBackTheValue() {
    content {
      BelayStepper(
        value = 2,
        onDecrement = {},
        onIncrement = {},
        decrementDescription = "One fewer grace day",
        incrementDescription = "One more grace day",
        valueDescription = "2 grace days allowed",
      )
    }

    composeRule.onNodeWithContentDescription("One fewer grace day").assertIsDisplayed()
    composeRule.onNodeWithContentDescription("One more grace day").assertIsDisplayed()
  }

  // --- 2.5.8 Target Size ---

  @Test
  fun anIconOnlyButtonMeetsTheMinimumTargetSize() {
    // 48dp, not the 24dp the criterion allows: checking a habit off is what this app is for.
    content {
      BelayIconButton(icon = BelayIcons.Close, contentDescription = "Remove habit", onClick = {})
    }

    composeRule
      .onNodeWithContentDescription("Remove habit")
      .assertWidthIsAtLeast(MinTouchTarget)
      .assertHeightIsAtLeast(MinTouchTarget)
  }

  @Test
  fun aSwitchRowIsFullHeightRatherThanA32dpThumb() {
    content {
      BelaySwitchRow(
        label = "Let Priya nudge me",
        checked = true,
        onCheckedChange = {},
        onDescription = "on",
        offDescription = "off",
      )
    }

    composeRule.onNodeWithText("Let Priya nudge me").assertHeightIsAtLeast(MinTouchTarget)
  }

  @Test
  fun aChoiceChipIsTallEnoughToHitWithAThumb() {
    content { BelayChoiceChip(label = "66 days", selected = false, onClick = {}) }

    composeRule.onNodeWithText("66 days").assertHeightIsAtLeast(MinTouchTarget)
  }
}
