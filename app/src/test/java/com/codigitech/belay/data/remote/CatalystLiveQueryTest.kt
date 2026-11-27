package com.codigitech.belay.data.remote

import com.codigitech.belay.testutil.RecordingErrorReporter
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Realtime replacement: a live query re-fetches on start, on every sync signal (FCM data push
 * or app foreground), and on a slow fallback tick — and a failed fetch never clears what the
 * mirror already wrote to Room.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CatalystLiveQueryTest {

  private val signal = SyncSignal()
  private val errors = RecordingErrorReporter()
  private val query = CatalystLiveQuery(signal, errors, fallbackIntervalMillis = 60_000L)

  @Test
  fun `fetches straight away, without waiting for a signal`() = runTest {
    val seen = mutableListOf<Int>()
    var calls = 0
    val job = launch { query.observe { ++calls }.collect { seen += it } }

    runCurrent()

    assertEquals(listOf(1), seen)
    job.cancel()
  }

  @Test
  fun `a sync signal triggers a re-fetch`() = runTest {
    val seen = mutableListOf<Int>()
    var calls = 0
    val job = launch { query.observe { ++calls }.collect { seen += it } }
    runCurrent()

    signal.request()
    runCurrent()

    assertEquals(listOf(1, 2), seen)
    job.cancel()
  }

  @Test
  fun `with no signal at all, the fallback tick still re-fetches`() = runTest {
    val seen = mutableListOf<Int>()
    var calls = 0
    val job = launch { query.observe { ++calls }.collect { seen += it } }
    runCurrent()

    advanceTimeBy(60_001L)
    runCurrent()

    assertEquals(listOf(1, 2), seen)
    job.cancel()
  }

  @Test
  fun `an unchanged result is not emitted again`() = runTest {
    val seen = mutableListOf<String>()
    val job = launch { query.observe { "same" }.collect { seen += it } }
    runCurrent()

    signal.request()
    runCurrent()

    assertEquals(listOf("same"), seen)
    job.cancel()
  }

  @Test
  fun `a failed fetch emits nothing, is reported, and the next signal tries again`() = runTest {
    val seen = mutableListOf<Int>()
    var calls = 0
    val job =
      launch {
        query
          .observe {
            calls += 1
            if (calls == 1) throw IllegalStateException("boom")
            calls
          }
          .collect { seen += it }
      }
    runCurrent()
    assertEquals(emptyList<Int>(), seen)

    signal.request()
    runCurrent()

    assertEquals(listOf(2), seen)
    assertEquals(1, errors.recorded.size)
    job.cancel()
  }

  @Test
  fun `being offline is expected, not something to report`() = runTest {
    val job = launch { query.observe<Int> { throw IOException("Unable to resolve host") }.collect {} }
    runCurrent()

    assertTrue(errors.recorded.isEmpty())
    job.cancel()
  }
}
