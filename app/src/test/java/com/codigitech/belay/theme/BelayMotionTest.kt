package com.codigitech.belay.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The animation budget, and what "reduce motion" actually does to it.
 *
 * WCAG 2.3.3 (Animation from Interactions, AAA) asks that motion triggered by interaction can be
 * disabled. On Android the switch is Settings > Accessibility > Remove animations, which zeroes
 * `ANIMATOR_DURATION_SCALE`. Honouring it means every duration in the app has to route through
 * [BelayMotion.duration] rather than being written inline as a literal — these tests pin the
 * behaviour that makes that worth doing.
 */
class BelayMotionTest {

  @Test
  fun `durations pass through untouched when motion is allowed`() {
    assertEquals(BelayMotion.Standard, BelayMotion.duration(BelayMotion.Standard, reduceMotion = false))
    assertEquals(BelayMotion.Ring, BelayMotion.duration(BelayMotion.Ring, reduceMotion = false))
  }

  @Test
  fun `reduce motion collapses every duration to an instant state change`() {
    // Zero, not "short": the point is to remove the movement, and a 60ms version of a slide is
    // still a slide. The end state is identical either way, so nothing is lost by snapping.
    assertEquals(0, BelayMotion.duration(BelayMotion.Ring, reduceMotion = true))
    assertEquals(0, BelayMotion.duration(BelayMotion.Press, reduceMotion = true))
    assertEquals(0, BelayMotion.duration(BelayMotion.Enter, reduceMotion = true))
  }

  @Test
  fun `stagger delays collapse too, so a list appears at once rather than in sequence`() {
    assertEquals(0, BelayMotion.staggerDelay(index = 4, reduceMotion = true))
    assertEquals(BelayMotion.StaggerStep * 4, BelayMotion.staggerDelay(index = 4, reduceMotion = false))
  }

  @Test
  fun `a stagger stops accumulating past a point instead of making long lists crawl`() {
    // A challenger can have five habits, but a witness's log runs to dozens of rows. Without a
    // cap the last row of a 30-row list would wait 1.4s before appearing.
    val cappedDelay = BelayMotion.staggerDelay(index = BelayMotion.MaxStaggeredItems + 10, reduceMotion = false)
    assertEquals(BelayMotion.StaggerStep * BelayMotion.MaxStaggeredItems, cappedDelay)
  }

  @Test
  fun `the celebration pulse is suppressed under reduce motion`() {
    // 2.3.3 again: the ring pulse on a finished day is decoration on top of a state change that
    // is already conveyed by the ring being full and the label saying so.
    assertFalse(BelayMotion.shouldCelebrate(dayComplete = true, reduceMotion = true))
    assertTrue(BelayMotion.shouldCelebrate(dayComplete = true, reduceMotion = false))
    assertFalse(BelayMotion.shouldCelebrate(dayComplete = false, reduceMotion = false))
  }

  @Test
  fun `no interaction animation outruns the five second mark`() {
    // 2.2.2 Pause, Stop, Hide applies to anything that moves for more than five seconds. Keeping
    // the whole budget an order of magnitude below that means the app never has to offer a pause
    // control, and a slow spec added later trips this instead of shipping.
    val everyDuration =
      listOf(
        BelayMotion.Press,
        BelayMotion.Quick,
        BelayMotion.Standard,
        BelayMotion.Enter,
        BelayMotion.Ring,
        BelayMotion.Pulse,
        BelayMotion.Shimmer,
      )
    everyDuration.forEach { assertTrue("$it ms is too long for an interaction animation", it <= 1500) }
  }
}
