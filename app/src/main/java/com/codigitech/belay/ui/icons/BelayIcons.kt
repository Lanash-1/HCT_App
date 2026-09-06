package com.codigitech.belay.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.unit.dp

/**
 * The app's icons, drawn here rather than pulled from an icon library.
 *
 * Two reasons. The brief rules out third-party libraries, and the design's glyphs aren't Material
 * glyphs anyway — they're geometric marks (a ring, a stack of bars, a grid) that read as the same
 * family as the wordmark. Fourteen simple paths is less weight than an icon font and stays exactly
 * on-design.
 *
 * All of them are 24x24, stroked at 2dp with round caps, so they sit optically level with each
 * other and tint cleanly from a single [androidx.compose.material3.Icon] colour. Strokes rather
 * than fills also means they hold up at 200% font scale, where a filled glyph starts to look
 * heavy next to scaled-up text.
 */
object BelayIcons {

  /** A checked habit. */
  val Check: ImageVector by lazy {
    stroked("Check") {
      moveTo(5f, 12.8f)
      lineTo(9.6f, 17.4f)
      lineTo(19f, 7f)
    }
  }

  /** Back navigation. */
  val ArrowBack: ImageVector by lazy {
    stroked("ArrowBack") {
      moveTo(19f, 12f)
      lineTo(5f, 12f)
      moveTo(11f, 6f)
      lineTo(5f, 12f)
      lineTo(11f, 18f)
    }
  }

  /** "There's a screen behind this row." */
  val ChevronRight: ImageVector by lazy {
    stroked("ChevronRight") {
      moveTo(9.5f, 5.5f)
      lineTo(16f, 12f)
      lineTo(9.5f, 18.5f)
    }
  }

  /** Add a habit. */
  val Plus: ImageVector by lazy {
    stroked("Plus") {
      moveTo(12f, 5f)
      lineTo(12f, 19f)
      moveTo(5f, 12f)
      lineTo(19f, 12f)
    }
  }

  /** One fewer grace day. */
  val Minus: ImageVector by lazy {
    stroked("Minus") {
      moveTo(5f, 12f)
      lineTo(19f, 12f)
    }
  }

  /** Remove a habit, dismiss a banner. */
  val Close: ImageVector by lazy {
    stroked("Close") {
      moveTo(6f, 6f)
      lineTo(18f, 18f)
      moveTo(18f, 6f)
      lineTo(6f, 18f)
    }
  }

  /** Share a recap card or an invite link. */
  val Share: ImageVector by lazy {
    stroked("Share") {
      moveTo(12f, 3.5f)
      lineTo(12f, 14f)
      moveTo(8f, 7.5f)
      lineTo(12f, 3.5f)
      lineTo(16f, 7.5f)
      moveTo(5.5f, 12.5f)
      lineTo(5.5f, 19f)
      lineTo(18.5f, 19f)
      lineTo(18.5f, 12.5f)
    }
  }

  /** Save a recap card to the gallery. */
  val Download: ImageVector by lazy {
    stroked("Download") {
      moveTo(12f, 3.5f)
      lineTo(12f, 14f)
      moveTo(8f, 10f)
      lineTo(12f, 14f)
      lineTo(16f, 10f)
      moveTo(5.5f, 13f)
      lineTo(5.5f, 19f)
      lineTo(18.5f, 19f)
      lineTo(18.5f, 13f)
    }
  }

  /** A reminder time. */
  val Bell: ImageVector by lazy {
    stroked("Bell") {
      moveTo(7f, 16f)
      lineTo(7f, 10.5f)
      arcTo(5f, 5f, 0f, isMoreThanHalf = false, isPositiveArc = true, 17f, 10.5f)
      lineTo(17f, 16f)
      lineTo(19f, 16f)
      lineTo(5f, 16f)
      moveTo(10f, 19f)
      arcTo(2.4f, 2.4f, 0f, isMoreThanHalf = false, isPositiveArc = true, 14f, 19f)
    }
  }

  /** Reveal a typed password. */
  val Eye: ImageVector by lazy {
    stroked("Eye") {
      moveTo(2.5f, 12f)
      curveTo(5f, 7f, 8.5f, 5.5f, 12f, 5.5f)
      curveTo(15.5f, 5.5f, 19f, 7f, 21.5f, 12f)
      curveTo(19f, 17f, 15.5f, 18.5f, 12f, 18.5f)
      curveTo(8.5f, 18.5f, 5f, 17f, 2.5f, 12f)
      close()
      moveTo(12f, 8.9f)
      arcTo(3.1f, 3.1f, 0f, isMoreThanHalf = true, isPositiveArc = true, 11.9f, 8.9f)
      close()
    }
  }

  /** Hide a typed password. */
  val EyeOff: ImageVector by lazy {
    stroked("EyeOff") {
      moveTo(4f, 9f)
      curveTo(3.2f, 10f, 2.8f, 11f, 2.5f, 12f)
      curveTo(5f, 17f, 8.5f, 18.5f, 12f, 18.5f)
      curveTo(13.4f, 18.5f, 14.8f, 18.2f, 16.1f, 17.6f)
      moveTo(19.4f, 15.2f)
      curveTo(20.3f, 14.3f, 21f, 13.3f, 21.5f, 12f)
      curveTo(19f, 7f, 15.5f, 5.5f, 12f, 5.5f)
      curveTo(11.2f, 5.5f, 10.4f, 5.6f, 9.6f, 5.8f)
      moveTo(4f, 4f)
      lineTo(20f, 20f)
    }
  }

  // --- Tab glyphs. Abstract on purpose: the design's bar uses marks, not pictograms, and each
  // one is paired with a visible text label so nothing rests on recognising the shape. ---

  /** Today: the day ring, open at the top, with the witness in the middle. Belay's own mark. */
  val TabToday: ImageVector by lazy {
    stroked("TabToday", strokeWidth = 2.2f) {
      moveTo(16.9f, 5.4f)
      arcTo(8f, 8f, 0f, isMoreThanHalf = true, isPositiveArc = true, 7.1f, 5.4f)
      moveTo(12f, 12f)
      lineTo(12f, 12f)
    }
  }

  /** Habits: the stack. */
  val TabHabits: ImageVector by lazy {
    stroked("TabHabits") {
      moveTo(5f, 7f)
      lineTo(19f, 7f)
      moveTo(5f, 12f)
      lineTo(19f, 12f)
      moveTo(5f, 17f)
      lineTo(13f, 17f)
    }
  }

  /** Recap: the week grid. */
  val TabRecap: ImageVector by lazy {
    stroked("TabRecap") {
      moveTo(4.5f, 15f)
      lineTo(4.5f, 19f)
      moveTo(9.5f, 10f)
      lineTo(9.5f, 19f)
      moveTo(14.5f, 6f)
      lineTo(14.5f, 19f)
      moveTo(19.5f, 12f)
      lineTo(19.5f, 19f)
    }
  }

  /** Watching: two shapes that don't match — the doer and the second, from the identity set. */
  val TabWatching: ImageVector by lazy {
    stroked("TabWatching") {
      moveTo(9f, 5.5f)
      arcTo(6.5f, 6.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, 8.9f, 5.5f)
      close()
      moveTo(17.5f, 9f)
      arcTo(3f, 3f, 0f, isMoreThanHalf = true, isPositiveArc = true, 17.4f, 9f)
      close()
    }
  }

  /** Profile. */
  val TabProfile: ImageVector by lazy {
    stroked("TabProfile") {
      moveTo(12f, 4.5f)
      arcTo(3.7f, 3.7f, 0f, isMoreThanHalf = true, isPositiveArc = true, 11.9f, 4.5f)
      close()
      moveTo(5.5f, 19.5f)
      curveTo(5.5f, 15.9f, 8.4f, 14f, 12f, 14f)
      curveTo(15.6f, 14f, 18.5f, 15.9f, 18.5f, 19.5f)
    }
  }

  private fun stroked(name: String, strokeWidth: Float = 2f, path: PathBuilder.() -> Unit): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
      )
      .addPath(
        pathData = PathBuilder().apply(path).nodes,
        fill = null,
        stroke = SolidColor(Color.Black),
        strokeLineWidth = strokeWidth,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
      )
      .build()
}
