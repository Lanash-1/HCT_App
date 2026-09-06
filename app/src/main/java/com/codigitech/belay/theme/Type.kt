package com.codigitech.belay.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp

/**
 * The type scale, transcribed from the design handoff's `font:` shorthands.
 *
 * The prototype sets Space Grotesk for display and DM Sans for body. Neither is bundled here —
 * shipping them would mean either a font dependency or a runtime download, and the brief rules out
 * third-party libraries — so both roles use the platform sans (Roboto on most devices) and the
 * *metrics* carry the distinction instead: display styles are semi-bold with negative tracking,
 * body styles are regular with the prototype's line heights. Swapping in the real faces later is a
 * change to [displayFamily] / [bodyFamily] and nothing else.
 *
 * Every size is in `sp`, never `dp`, so the user's font-size setting scales all of it
 * (WCAG 1.4.4 Resize Text). Nothing in the app constrains a text container's height, so 200%
 * reflows rather than clips (1.4.10 Reflow), and paragraph styles sit at >=1.5x line height
 * (1.4.12 Text Spacing).
 */
private val displayFamily = FontFamily.SansSerif
private val bodyFamily = FontFamily.SansSerif

/** Font padding off, line height centred: keeps large font scales from clipping ascenders. */
private val metrics =
  LineHeightStyle(alignment = LineHeightStyle.Alignment.Center, trim = LineHeightStyle.Trim.None)

private fun display(size: Int, lineHeight: Int, tracking: Float, weight: FontWeight = FontWeight.SemiBold) =
  TextStyle(
    fontFamily = displayFamily,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    letterSpacing = tracking.sp,
    lineHeightStyle = metrics,
    platformStyle = PlatformTextStyle(includeFontPadding = false),
  )

private fun body(size: Double, lineHeight: Int, weight: FontWeight = FontWeight.Normal, tracking: Float = 0f) =
  TextStyle(
    fontFamily = bodyFamily,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    letterSpacing = tracking.sp,
    lineHeightStyle = metrics,
    platformStyle = PlatformTextStyle(includeFontPadding = false),
  )

@Immutable
data class BelayTypography(
  /** The recap card's headline number. */
  val figureHuge: TextStyle,
  /** A stat tile's number. */
  val figure: TextStyle,
  /** A habit row's streak count. */
  val figureSmall: TextStyle,
  /** The one big statement on a screen — the onboarding promise, the auth wordmark. */
  val displayLarge: TextStyle,
  /** A status card's headline. */
  val displayMedium: TextStyle,
  /** A screen's own title when it isn't in a top bar. */
  val displaySmall: TextStyle,
  /** "Day 12 of 30". */
  val titleLarge: TextStyle,
  /** A card's headline — "2 down, 1 to go". */
  val titleMedium: TextStyle,
  /** A top bar's title. Lighter than a display style on purpose; it isn't the content. */
  val topBarTitle: TextStyle,
  /** A person's name, a role card's title. */
  val bodyLargeEmphasis: TextStyle,
  /** A habit's name. */
  val bodyLarge: TextStyle,
  /** A settings row's label. */
  val body: TextStyle,
  /** Paragraph text. */
  val bodyMedium: TextStyle,
  /** A habit's detail line. */
  val bodySmall: TextStyle,
  /** A closing footnote. */
  val caption: TextStyle,
  /** A tab label, a stat tile's label. */
  val label: TextStyle,
  /** The smallest label the app uses. */
  val labelSmall: TextStyle,
  /** An uppercase section eyebrow. Tracking is wide because the text is short and shouty. */
  val sectionLabel: TextStyle,
  /** A pair code. Wide tracking so four characters can be read aloud one at a time. */
  val pairCode: TextStyle,
)

val BelayType =
  BelayTypography(
    figureHuge = display(size = 68, lineHeight = 62, tracking = -2.7f),
    figure = display(size = 24, lineHeight = 26, tracking = -0.4f),
    figureSmall = display(size = 15, lineHeight = 17, tracking = -0.1f),
    displayLarge = display(size = 32, lineHeight = 38, tracking = -0.64f),
    displayMedium = display(size = 26, lineHeight = 31, tracking = -0.26f),
    displaySmall = display(size = 23, lineHeight = 28, tracking = -0.2f),
    titleLarge = display(size = 21, lineHeight = 26, tracking = -0.2f),
    titleMedium = display(size = 19, lineHeight = 24, tracking = -0.15f),
    topBarTitle = body(size = 19.0, lineHeight = 24, weight = FontWeight.Medium),
    bodyLargeEmphasis = body(size = 17.0, lineHeight = 23, weight = FontWeight.Medium),
    bodyLarge = body(size = 16.0, lineHeight = 22, weight = FontWeight.Medium),
    body = body(size = 15.0, lineHeight = 23),
    bodyMedium = body(size = 14.0, lineHeight = 21),
    bodySmall = body(size = 13.0, lineHeight = 20),
    caption = body(size = 12.5, lineHeight = 19),
    label = body(size = 12.0, lineHeight = 16, weight = FontWeight.Medium),
    labelSmall = body(size = 11.5, lineHeight = 15),
    sectionLabel = body(size = 11.0, lineHeight = 14, weight = FontWeight.Medium, tracking = 1.3f),
    pairCode = display(size = 20, lineHeight = 24, tracking = 4.4f),
  )

val LocalBelayType = staticCompositionLocalOf { BelayType }

/**
 * The Material scale, derived from the same styles. Only the Material components the app still
 * leans on read this — text fields, the time picker, dialogs — so it maps the roles those use
 * rather than trying to be a full parallel scale.
 */
internal fun BelayTypography.toMaterialTypography(): Typography =
  Typography(
    displayLarge = figureHuge,
    displayMedium = displayLarge,
    displaySmall = displayMedium,
    headlineLarge = displayLarge,
    headlineMedium = displayMedium,
    headlineSmall = displaySmall,
    titleLarge = this.titleLarge,
    titleMedium = this.titleMedium,
    titleSmall = bodyLargeEmphasis,
    bodyLarge = body,
    bodyMedium = this.bodyMedium,
    bodySmall = this.bodySmall,
    labelLarge = bodyLarge,
    labelMedium = label,
    labelSmall = this.labelSmall,
  )
