package com.codigitech.belay.data.remote

import com.codigitech.belay.core.ErrorReporter
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * "Something on the server may have changed — re-fetch." Raised by a `sync` FCM data push (sent by
 * the `api` function to the other member of a challenge after a write), by any other Belay push,
 * and by the app coming to the foreground (BelayApplication).
 */
@Singleton
class SyncSignal @Inject constructor() {
  private val requests = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
  val events: SharedFlow<Unit> = requests.asSharedFlow()

  fun request() {
    requests.tryEmit(Unit)
  }
}

/**
 * The Catalyst stand-in for a realtime subscription (docs/TECH_STACK.md §4; Supabase Realtime did
 * this before the move). Catalyst has no change feed a phone can subscribe to, so a live query is:
 * fetch now, and fetch again on every
 * [SyncSignal] and on a slow fallback tick (in case a push was missed). Conflated, so a burst of
 * signals is one re-fetch; de-duplicated, so an unchanged result doesn't rewrite Room.
 */
class CatalystLiveQuery
internal constructor(
  private val signal: SyncSignal,
  private val errorReporter: ErrorReporter,
  private val fallbackIntervalMillis: Long,
) {

  @Inject constructor(signal: SyncSignal, errorReporter: ErrorReporter) : this(signal, errorReporter, FALLBACK_INTERVAL_MILLIS)

  fun <T> observe(fetch: suspend () -> T): Flow<T> =
    channelFlow {
        val refetch = Channel<Unit>(Channel.CONFLATED)
        launch { signal.events.collect { refetch.trySend(Unit) } }
        launch {
          while (true) {
            delay(fallbackIntervalMillis)
            refetch.trySend(Unit)
          }
        }
        refetch.trySend(Unit)
        for (unit in refetch) {
          try {
            send(fetch())
          } catch (cancellation: CancellationException) {
            throw cancellation
          } catch (offline: IOException) {
            // Expected on a train; the next signal or tick tries again. Room keeps the last good state.
          } catch (failure: Exception) {
            errorReporter.recordException(failure)
          }
        }
      }
      .distinctUntilChanged()

  private companion object {
    const val FALLBACK_INTERVAL_MILLIS = 60_000L
  }
}
