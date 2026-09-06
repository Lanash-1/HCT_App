package com.codigitech.belay.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WCAG 2.2 conformance for the palette itself, asserted rather than eyeballed.
 *
 * The Claude Design handoff (`app-logo-and-names/project/Habit Challenge.dc.html`) picked its
 * tokens for looks, and several of them fail AA: light `ink3` reached only 3.15:1 on a card,
 * `outline` 1.59:1, the light progress ring 1.06:1 against its own track. Those tokens have been
 * darkened/lightened until they pass, and this test is what keeps them passing — a token nudged
 * back toward the prototype's value fails here rather than in a store review.
 *
 * - 1.4.3 Contrast (Minimum), AA: 4.5:1 for body text.
 * - 1.4.11 Non-text Contrast, AA: 3:1 for control boundaries and state indicators.
 *
 * Every pair below is one that the UI actually renders. Large-text relaxations (3:1 for >=24sp, or
 * >=18.66sp bold) are deliberately *not* claimed anywhere — holding all text to 4.5:1 means a
 * style can be re-used at any size without re-checking it.
 */
class BelayContrastTest {

  /** Text on its background — WCAG 1.4.3, AA. */
  private val textPairs: List<Triple<String, (BelayColors) -> Color, (BelayColors) -> Color>> =
    listOf(
      Triple("ink on bg", { it.ink }, { it.bg }),
      Triple("ink on surface", { it.ink }, { it.surface }),
      Triple("ink on surface2", { it.ink }, { it.surface2 }),
      Triple("ink on warn", { it.ink }, { it.warn }),
      Triple("ink on brandSoft", { it.ink }, { it.brandSoft }),
      Triple("ink on chip", { it.ink }, { it.chip }),
      Triple("ink on dangerSoft", { it.ink }, { it.dangerSoft }),
      Triple("ink1 on bg", { it.ink1 }, { it.bg }),
      Triple("ink1 on surface", { it.ink1 }, { it.surface }),
      Triple("ink2 on bg", { it.ink2 }, { it.bg }),
      Triple("ink2 on surface", { it.ink2 }, { it.surface }),
      Triple("ink2 on surface2", { it.ink2 }, { it.surface2 }),
      Triple("ink2 on chip", { it.ink2 }, { it.chip }),
      Triple("ink2 on brandSoft", { it.ink2 }, { it.brandSoft }),
      Triple("ink3 on bg", { it.ink3 }, { it.bg }),
      Triple("ink3 on surface", { it.ink3 }, { it.surface }),
      Triple("ink3 on surface2", { it.ink3 }, { it.surface2 }),
      Triple("onBrand on brand", { it.onBrand }, { it.brand }),
      Triple("brandInk on bg", { it.brandInk }, { it.bg }),
      Triple("brandInk on surface", { it.brandInk }, { it.surface }),
      Triple("brandInk on brandSoft", { it.brandInk }, { it.brandSoft }),
      Triple("onAccent on accent", { it.onAccent }, { it.accent }),
      Triple("warnInk on warn", { it.warnInk }, { it.warn }),
      Triple("warnLabel on warn", { it.warnLabel }, { it.warn }),
      Triple("warnSub on warn", { it.warnSub }, { it.warn }),
      Triple("toastInk on toast", { it.toastInk }, { it.toast }),
      Triple("toastAction on toast", { it.toastAction }, { it.toast }),
      Triple("tabActiveFg on tabActiveBg", { it.tabActiveFg }, { it.tabActiveBg }),
      Triple("danger on bg", { it.danger }, { it.bg }),
      Triple("danger on surface", { it.danger }, { it.surface }),
      Triple("danger on dangerSoft", { it.danger }, { it.dangerSoft }),
      Triple("onDanger on danger", { it.onDanger }, { it.danger }),
      Triple("onBrandCard on brandCard", { it.onBrandCard }, { it.brandCard }),
      Triple("brandCardMuted on brandCard", { it.brandCardMuted }, { it.brandCard }),
      Triple("brandCardLabel on brandCard", { it.brandCardLabel }, { it.brandCard }),
      Triple("accent on brandCard", { it.accent }, { it.brandCard }),
    )

  /**
   * Control boundaries and state indicators — WCAG 1.4.11, AA. These are the shapes a sighted
   * user needs to see to know a control is there and what state it's in: the ring around an
   * unchecked habit, an outlined button's border, the filled part of a progress ring against its
   * track, the dots in a witness's habit list.
   */
  private val nonTextPairs: List<Triple<String, (BelayColors) -> Color, (BelayColors) -> Color>> =
    listOf(
      Triple("outline on bg", { it.outline }, { it.bg }),
      Triple("outline on surface", { it.outline }, { it.surface }),
      Triple("outline on surface2", { it.outline }, { it.surface2 }),
      Triple("dashed on bg", { it.dashed }, { it.bg }),
      Triple("dashed on surface", { it.dashed }, { it.surface }),
      Triple("dim on bg", { it.dim }, { it.bg }),
      Triple("dim on surface", { it.dim }, { it.surface }),
      Triple("dotIdle on bg", { it.dotIdle }, { it.bg }),
      Triple("dotIdle on surface", { it.dotIdle }, { it.surface }),
      Triple("dotMiss on bg", { it.dotMiss }, { it.bg }),
      Triple("dotMiss on surface", { it.dotMiss }, { it.surface }),
      Triple("ringFill on track", { it.ringFill }, { it.track }),
      Triple("checkFill on surface", { it.checkFill }, { it.surface }),
      Triple("checkFill on brandSoft", { it.checkFill }, { it.brandSoft }),
      Triple("live on bg", { it.live }, { it.bg }),
      Triple("live on brandSoft", { it.live }, { it.brandSoft }),
      Triple("tabActiveBg on surface", { it.tabActiveBg }, { it.surface }),
      Triple("knob on dotIdle", { it.knob }, { it.dotIdle }),
      Triple("accent on brand", { it.accent }, { it.brand }),
      Triple("brandCardOutline on brandCard", { it.brandCardOutline }, { it.brandCard }),
    )

  @Test
  fun `every text token meets AA against every background it is drawn on`() {
    val failures =
      themes().flatMap { (themeName, colors) ->
        textPairs.mapNotNull { (label, fg, bg) ->
          val ratio = contrastRatio(fg(colors), bg(colors))
          "$themeName: $label is %.2f:1, needs 4.5:1".format(ratio).takeIf { ratio < 4.5 }
        }
      }
    assertEquals("WCAG 1.4.3 (AA) text contrast failures", emptyList<String>(), failures)
  }

  @Test
  fun `every control boundary and state indicator meets AA against its background`() {
    val failures =
      themes().flatMap { (themeName, colors) ->
        nonTextPairs.mapNotNull { (label, fg, bg) ->
          val ratio = contrastRatio(fg(colors), bg(colors))
          "$themeName: $label is %.2f:1, needs 3:1".format(ratio).takeIf { ratio < 3.0 }
        }
      }
    assertEquals("WCAG 1.4.11 (AA) non-text contrast failures", emptyList<String>(), failures)
  }

  @Test
  fun `the focus indicator is visible on both page and brand-filled surfaces`() {
    // 2.4.11 Focus Appearance: the ring has to be visible wherever a control sits, and a control
    // on a brand-green button needs a different ring colour from one on the page.
    themes().forEach { (themeName, colors) ->
      assertTrue(
        "$themeName: focus ring on bg",
        contrastRatio(colors.focus, colors.bg) >= 3.0,
      )
      assertTrue(
        "$themeName: focus ring on surface",
        contrastRatio(colors.focus, colors.surface) >= 3.0,
      )
      assertTrue(
        "$themeName: focus ring on a brand button",
        contrastRatio(colors.focusOnBrand, colors.brand) >= 3.0,
      )
      assertTrue(
        "$themeName: focus ring on a brand card",
        contrastRatio(colors.focusOnBrand, colors.brandCard) >= 3.0,
      )
    }
  }

  @Test
  fun `a checked habit is distinguishable from an unchecked one by more than hue`() {
    // 1.4.1 Use of Colour: the check itself has to be legible inside its filled circle, not just
    // a differently-coloured blob. The tick glyph is what carries the state.
    themes().forEach { (themeName, colors) ->
      assertTrue(
        "$themeName: tick glyph inside the checked circle",
        contrastRatio(colors.checkMark, colors.checkFill) >= 4.5,
      )
    }
  }

  @Test
  fun `the two themes define the same token set`() {
    // A token added to one theme and forgotten in the other is the usual way a dark-mode
    // regression ships, and BelayColors being a data class makes that a compile error — this
    // just pins the sanity check that they are genuinely distinct palettes.
    assertTrue("light and dark must not be the same palette", LightBelayColors != DarkBelayColors)
    assertTrue("light theme flag", LightBelayColors.isLight)
    assertTrue("dark theme flag", !DarkBelayColors.isLight)
  }

  @Test
  fun `contrast ratio math matches the WCAG worked examples`() {
    // Black on white is the canonical 21:1; identical colours are 1:1. If this drifts, every
    // other assertion in the file is measuring the wrong thing.
    assertEquals(21.0, contrastRatio(Color.Black, Color.White), 0.01)
    assertEquals(1.0, contrastRatio(Color.White, Color.White), 0.001)
    assertEquals(contrastRatio(Color.Black, Color.White), contrastRatio(Color.White, Color.Black), 0.001)
  }

  private fun themes() = listOf("light" to LightBelayColors, "dark" to DarkBelayColors)
}

/**
 * The state dots specifically, because they are the one mark the app draws on backgrounds of
 * opposite lightness.
 *
 * A witness's habit list appears on the page, on a card, on the amber "not done yet" panel and on
 * the dark green "finished" one. In light mode a done dot is brand green, which on the green panel
 * is a literal 1:1 match — invisible. [highestContrast] is what fixes that, and this is the test
 * that says so: for every theme, every surface and every state, the chosen tone clears 3:1.
 */
class StateDotContrastTest {

  private fun surfaces(colors: BelayColors) =
    listOf(
      "bg" to colors.bg,
      "surface" to colors.surface,
      "surface2" to colors.surface2,
      "warn" to colors.warn,
      "brandSoft" to colors.brandSoft,
      "brandCard" to colors.brandCard,
    )

  private fun candidates(colors: BelayColors) =
    listOf(
      "done" to listOf(colors.checkFill, colors.accent, colors.brandInk),
      "todo" to listOf(colors.dotIdle, colors.dotIdleAlt),
      "missed" to listOf(colors.dotMiss, colors.dotMissAlt),
    )

  @Test
  fun `every dot state has a visible tone on every surface it can be drawn on`() {
    val failures =
      listOf("light" to LightBelayColors, "dark" to DarkBelayColors).flatMap { (themeName, colors) ->
        surfaces(colors).flatMap { (surfaceName, surface) ->
          candidates(colors).mapNotNull { (stateName, options) ->
            val chosen = highestContrast(surface, options)
            val ratio = contrastRatio(chosen, surface)
            "$themeName: $stateName dot on $surfaceName is %.2f:1, needs 3:1".format(ratio).takeIf { ratio < 3.0 }
          }
        }
      }
    assertEquals("WCAG 1.4.11 (AA) state-dot contrast failures", emptyList<String>(), failures)
  }

  @Test
  fun `the light theme's done dot switches tone rather than vanishing on the green card`() {
    // The specific bug this mechanism exists for: checkFill and brandCard are the same green in
    // light mode, so the picker has to reach for the accent instead.
    val onCard = highestContrast(
      LightBelayColors.brandCard,
      listOf(LightBelayColors.checkFill, LightBelayColors.accent, LightBelayColors.brandInk),
    )
    assertEquals(LightBelayColors.accent, onCard)

    val onPage = highestContrast(
      LightBelayColors.surface,
      listOf(LightBelayColors.checkFill, LightBelayColors.accent, LightBelayColors.brandInk),
    )
    assertEquals(LightBelayColors.checkFill, onPage)
  }
}
