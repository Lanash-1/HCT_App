package com.codigitech.belay.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Belay's colour tokens, one value per role rather than per shade.
 *
 * These come from the Claude Design handoff (`app-logo-and-names/project/Habit Challenge.dc.html`,
 * the `:root` / `[data-theme="dark"]` blocks) and keep its names so the two can be diffed. The
 * design's own hues are unchanged; several tokens are darker or lighter than the prototype because
 * the prototype's values fail WCAG AA — see [BelayContrastTest] for the exact pairs and
 * docs/DESIGN_SYSTEM.md for the list of what moved.
 *
 * Material's [androidx.compose.material3.ColorScheme] can't hold this set — it has no "the witness
 * is live" green, no "this day was missed" dot, no separate label/body/sub tints for the warning
 * card — so the full set lives here and [BelayTheme] derives a ColorScheme from it for the handful
 * of Material components the app still uses (text fields, time picker, dialogs).
 */
@Immutable
data class BelayColors(
  /** The page behind everything. */
  val bg: Color,
  /** A card or row sitting on [bg]. */
  val surface: Color,
  /** A slightly recessed panel — the pair-code strip, a hover state. */
  val surface2: Color,
  /** Hairline dividers and the segmented-control trough. */
  val line: Color,
  /** The unfilled part of a ring or progress bar. */
  val track: Color,
  /** Primary text. */
  val ink: Color,
  /** Secondary text that still needs to read as content. */
  val ink1: Color,
  /** Supporting text — a habit's detail line, a card's explainer. */
  val ink2: Color,
  /** Section labels and captions. The quietest text the app is allowed to use. */
  val ink3: Color,
  /** The brand green as a fill: buttons, the active tab, filled check circles. */
  val brand: Color,
  /** The brand green as text or as an icon on a light background. */
  val brandInk: Color,
  /** Text on a [brand] fill. */
  val onBrand: Color,
  /** The soft brand tint — a checked habit's card, the witness pill. */
  val brandSoft: Color,
  /** Borders of outlined controls. */
  val outline: Color,
  /** The dashed border on "add a habit" and the witness-mode footnote. */
  val dashed: Color,
  /** An unchecked control's ring, and an inactive tab's glyph. */
  val dim: Color,
  /** A day with nothing logged yet. */
  val dotIdle: Color,
  /** A day that was missed. Paired with a dashed outline so it isn't colour-only. */
  val dotMiss: Color,
  /**
   * [dotIdle] and [dotMiss] for the opposite kind of background.
   *
   * The same dot is drawn on the page, on a card, on the amber "not done yet" panel and on the
   * dark green "finished" panel. No single tone clears 3:1 against all four, so each state has two
   * and [com.codigitech.belay.ui.components.StateDot] takes whichever wins against the surface
   * it's actually on.
   */
  val dotIdleAlt: Color,
  val dotMissAlt: Color,
  /** A neutral avatar or count chip. */
  val chip: Color,
  /** The "they haven't done it yet" card a witness sees. */
  val warn: Color,
  /** A heading on [warn]. */
  val warnInk: Color,
  /** An eyebrow label on [warn]. */
  val warnLabel: Color,
  /** Body text on [warn]. */
  val warnSub: Color,
  /** The inverted surface used for the nudge banner. */
  val toast: Color,
  /** Text on [toast]. */
  val toastInk: Color,
  /** The action word on [toast]. */
  val toastAction: Color,
  /** The dot that means a witness is actually watching right now. */
  val live: Color,
  /** The accent: check marks, the ring in dark mode, the big recap figure. */
  val accent: Color,
  /** Text or a glyph on [accent]. */
  val onAccent: Color,
  /** A switch thumb in its off position. */
  val knob: Color,
  /** The selected tab's pill. */
  val tabActiveBg: Color,
  /** The selected tab's glyph, on [tabActiveBg]. */
  val tabActiveFg: Color,
  /** The filled sweep of the day ring — brand in light, accent in dark, so it always wins. */
  val ringFill: Color,
  /** A checked habit's filled circle. */
  val checkFill: Color,
  /** The tick inside [checkFill]. */
  val checkMark: Color,
  /** The keyboard-focus ring on a page or card. */
  val focus: Color,
  /** The keyboard-focus ring on a brand-filled control, where [focus] would disappear. */
  val focusOnBrand: Color,
  /** Destructive actions and validation errors. */
  val danger: Color,
  /** Text on a [danger] fill. */
  val onDanger: Color,
  /** The tint behind an error message. */
  val dangerSoft: Color,
  /** The full-bleed dark green panel: the recap card, a finished day's status card. */
  val brandCard: Color,
  /** Primary text on [brandCard]. */
  val onBrandCard: Color,
  /** Supporting text on [brandCard]. */
  val brandCardMuted: Color,
  /** An eyebrow label on [brandCard]. */
  val brandCardLabel: Color,
  /** An empty cell's outline on [brandCard]. */
  val brandCardOutline: Color,
  /** Which of the two palettes this is. Drives status-bar icon colour, not styling decisions. */
  val isLight: Boolean,
)

val LightBelayColors =
  BelayColors(
    bg = Color(0xFFFAF8F3),
    surface = Color(0xFFF1EEE6),
    surface2 = Color(0xFFEFEBE1),
    line = Color(0xFFDCD7C9),
    track = Color(0xFFE4E0D5),
    ink = Color(0xFF191C19),
    ink1 = Color(0xFF3C463D),
    ink2 = Color(0xFF4E5A50),
    // Prototype #7A8A7C — 3.15:1 on a card. Darkened to clear 4.5:1.
    ink3 = Color(0xFF5E6B60),
    brand = Color(0xFF1F3D2B),
    brandInk = Color(0xFF1F3D2B),
    onBrand = Color(0xFFFFFFFF),
    brandSoft = Color(0xFFE4EADF),
    // Prototype #B6C2B7 — 1.59:1 on a card, so an outlined button had no visible edge.
    outline = Color(0xFF738A76),
    // Prototype #C0C8BF — 1.61:1.
    dashed = Color(0xFF78897A),
    // Prototype #8A968B — 2.66:1, just under the bar for an unchecked control's ring.
    dim = Color(0xFF7B8A7D),
    // Prototype #D6D2C6 / #B9B2A2 — 1.30:1 and 1.82:1. These carry "did they do it?", so they
    // have to be seen; the shape difference (filled vs dashed ring) is the non-colour cue.
    dotIdle = Color(0xFF8A8165),
    dotMiss = Color(0xFF8C7F63),
    dotIdleAlt = Color(0xFFC6BFA8),
    dotMissAlt = Color(0xFFC4B79A),
    chip = Color(0xFFE1DCD1),
    warn = Color(0xFFF5E9D9),
    // Prototype #8A6A3E / #9A7B4F — 4.16:1 and 3.30:1.
    warnInk = Color(0xFF7B5F37),
    warnLabel = Color(0xFF77603E),
    warnSub = Color(0xFF5A5145),
    toast = Color(0xFF32302C),
    toastInk = Color(0xFFF3F0E9),
    toastAction = Color(0xFFCDE7D3),
    live = Color(0xFF3E8E5A),
    accent = Color(0xFFCDF564),
    onAccent = Color(0xFF1F3D2B),
    knob = Color(0xFFFAF8F3),
    // Prototype used a pale green pill (#C9E3CE) on a near-white bar — 1.18:1. Filled instead,
    // which also reads as the more current pattern.
    tabActiveBg = Color(0xFF1F3D2B),
    tabActiveFg = Color(0xFFCDF564),
    // The lime accent is only 1.06:1 on the light track, so light mode sweeps the ring in brand.
    ringFill = Color(0xFF1F3D2B),
    checkFill = Color(0xFF1F3D2B),
    checkMark = Color(0xFFCDF564),
    focus = Color(0xFF1F3D2B),
    focusOnBrand = Color(0xFFCDF564),
    danger = Color(0xFF8C2F2F),
    onDanger = Color(0xFFFFFFFF),
    dangerSoft = Color(0xFFF7E3E1),
    brandCard = Color(0xFF1F3D2B),
    onBrandCard = Color(0xFFFFFFFF),
    brandCardMuted = Color(0xFFC9D8CC),
    brandCardLabel = Color(0xFF9FB8A6),
    // Prototype rgba(255,255,255,.32) — too faint for an empty cell to register as a cell.
    brandCardOutline = Color(0xFF7B9985),
    isLight = true,
  )

val DarkBelayColors =
  BelayColors(
    bg = Color(0xFF12150F),
    surface = Color(0xFF1C201A),
    surface2 = Color(0xFF232821),
    line = Color(0xFF333A31),
    track = Color(0xFF2B3129),
    ink = Color(0xFFEEF2EA),
    ink1 = Color(0xFFD8DFD6),
    ink2 = Color(0xFFA5B0A4),
    ink3 = Color(0xFF879287),
    brand = Color(0xFF35624A),
    brandInk = Color(0xFF9DD3B0),
    onBrand = Color(0xFFF2F7F1),
    brandSoft = Color(0xFF22372A),
    // Prototype #4A5648 / #3B4238 — 2.14:1 and 1.77:1.
    outline = Color(0xFF6A7965),
    dashed = Color(0xFF6A7965),
    dim = Color(0xFF6F7B6E),
    // Prototype #333930 / #4A5145 — 1.39:1 and 2.01:1.
    dotIdle = Color(0xFF626E5F),
    dotMiss = Color(0xFF7A7259),
    dotIdleAlt = Color(0xFF9AA598),
    dotMissAlt = Color(0xFFA79C7E),
    chip = Color(0xFF262C24),
    warn = Color(0xFF3A2C1A),
    warnInk = Color(0xFFE9BE85),
    warnLabel = Color(0xFFC79A62),
    warnSub = Color(0xFFC6BAA6),
    toast = Color(0xFFEDEAE2),
    toastInk = Color(0xFF22261F),
    toastAction = Color(0xFF1F3D2B),
    live = Color(0xFF5FBF84),
    accent = Color(0xFFCDF564),
    onAccent = Color(0xFF14170F),
    // Prototype #8A968B — 2.27:1 against the on-track, so an off switch read as empty.
    knob = Color(0xFFEEF2EA),
    // #35624A on the dark bar is 2.36:1, so dark mode uses the mint as the pill instead. This is
    // the design's own note about dark mode — the accent stays the brightest thing on screen.
    tabActiveBg = Color(0xFF9DD3B0),
    tabActiveFg = Color(0xFF14170F),
    ringFill = Color(0xFFCDF564),
    checkFill = Color(0xFFCDF564),
    checkMark = Color(0xFF14170F),
    focus = Color(0xFFCDF564),
    focusOnBrand = Color(0xFFCDF564),
    danger = Color(0xFFF2A6A6),
    onDanger = Color(0xFF2A1010),
    dangerSoft = Color(0xFF3A1F1F),
    // Lifted off `brand` so the panel still separates from a near-black page.
    brandCard = Color(0xFF23422F),
    onBrandCard = Color(0xFFF5F9F4),
    brandCardMuted = Color(0xFFC9D8CC),
    brandCardLabel = Color(0xFF9FB8A6),
    brandCardOutline = Color(0xFF7B9985),
    isLight = false,
  )

/**
 * Static rather than dynamic: a theme flip should recompose the tree once, not make every colour
 * read a snapshot state on every frame.
 */
val LocalBelayColors = staticCompositionLocalOf { LightBelayColors }
