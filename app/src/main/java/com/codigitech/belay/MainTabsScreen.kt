package com.codigitech.belay

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import com.codigitech.belay.theme.LocalBelayColors
import com.codigitech.belay.ui.components.BelayTab
import com.codigitech.belay.ui.components.BelayTabBar
import com.codigitech.belay.ui.components.fadeThroughTransition
import com.codigitech.belay.ui.createchallenge.CreateChallengeRoute
import com.codigitech.belay.ui.icons.BelayIcons
import com.codigitech.belay.ui.profile.ProfileRoute
import com.codigitech.belay.ui.recap.RecapRoute
import com.codigitech.belay.ui.today.TodayRoute
import com.codigitech.belay.ui.watching.WatchingRoute

/**
 * The app's destinations.
 *
 * `Habits` is new here: the design's challenger bar has four tabs, and editing habits was
 * previously reachable only by a one-way trip out of Today. As a tab it's where the design puts it,
 * and it stops "Add or edit habits" from being a navigation dead end.
 */
private enum class MainTab(val key: String, val label: String, val icon: ImageVector) {
  Today("today", "Today", BelayIcons.TabToday),
  Habits("habits", "Habits", BelayIcons.TabHabits),
  Recap("recap", "Recap", BelayIcons.TabRecap),
  Watching("watching", "Watching", BelayIcons.TabWatching),
  Profile("profile", "Profile", BelayIcons.TabProfile),
}

private fun tabsFor(mode: String): List<MainTab> =
  if (mode == "witness") {
    listOf(MainTab.Watching, MainTab.Profile)
  } else {
    listOf(MainTab.Today, MainTab.Habits, MainTab.Recap, MainTab.Profile)
  }

/**
 * The tabbed shell.
 *
 * Two accessibility details worth naming. The content is given a lower `traversalIndex` than the
 * bar, so a screen reader reads the screen before its navigation rather than announcing four tabs
 * first (WCAG 2.4.3 Focus Order). And the selected tab survives configuration changes via
 * `rememberSaveable`, so rotating the phone doesn't silently bounce the user back to Today.
 */
@Composable
fun MainTabsScreen(
  mode: String,
  onOpenWitnessDetail: (String) -> Unit,
  onSignedOut: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = LocalBelayColors.current
  val tabs = tabsFor(mode)
  var selectedKey by rememberSaveable { mutableStateOf(tabs.first().key) }
  // Switching modes changes which tabs exist; land somewhere real rather than on a missing one.
  LaunchedEffect(mode) {
    if (tabs.none { it.key == selectedKey }) selectedKey = tabs.first().key
  }
  val selected = tabs.firstOrNull { it.key == selectedKey } ?: tabs.first()

  Column(modifier = modifier.fillMaxSize().background(colors.bg)) {
    AnimatedContent(
      targetState = selected,
      transitionSpec = fadeThroughTransition(),
      modifier =
        Modifier.weight(1f).semantics {
          isTraversalGroup = true
          traversalIndex = 0f
        },
      label = "tabContent",
    ) { tab ->
      when (tab) {
        MainTab.Today ->
          TodayRoute(
            onEditHabits = { selectedKey = MainTab.Habits.key },
            onOpenProfile = { selectedKey = MainTab.Profile.key },
          )
        MainTab.Habits -> CreateChallengeRoute(onDone = { selectedKey = MainTab.Today.key })
        MainTab.Recap -> RecapRoute()
        MainTab.Watching -> WatchingRoute(onOpenPerson = onOpenWitnessDetail)
        MainTab.Profile -> ProfileRoute(onOpenPerson = onOpenWitnessDetail, onSignedOut = onSignedOut)
      }
    }

    BelayTabBar(
      tabs = tabs.map { BelayTab(key = it.key, label = it.label, icon = it.icon) },
      selectedKey = selected.key,
      onSelect = { key -> selectedKey = key },
      modifier = Modifier.semantics { traversalIndex = 1f },
    )
  }
}
