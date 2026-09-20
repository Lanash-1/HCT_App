package com.codigitech.belay.data.remote

import com.codigitech.belay.core.ErrorReporter
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.query.filter.FilterOperator
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.RealtimeChannel
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import java.util.UUID
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The Supabase stand-in for a Firestore snapshot listener (docs/TECH_STACK.md §4).
 *
 * Realtime delivers *changes*, not query results, and a change filtered on one column can't
 * express "status = active" as well. So each live query is: fetch the rows over PostgREST, and
 * fetch them again on every change event for the table filtered on one column — and on every
 * (re)subscribe, which is what catches up after a stretch offline without needing event replay.
 * Firestore did that reconciliation inside its SDK; here it is these few lines.
 */
class SupabaseLiveQuery @Inject constructor(private val supabase: SupabaseClient, private val errorReporter: ErrorReporter) {

  private companion object {
    const val CHANNEL_TEARDOWN_TIMEOUT_MILLIS = 1_500L
  }

  fun <T> observe(table: String, filterColumn: String, filterValue: String, fetch: suspend () -> T): Flow<T> = channelFlow {
    val channel = supabase.channel("belay:$table:$filterColumn:$filterValue:${UUID.randomUUID()}")
    val changes =
      channel.postgresChangeFlow<PostgresAction>(schema = "public") {
        this.table = table
        filter(filterColumn, FilterOperator.EQ, filterValue)
      }
    // Conflated: a burst of change events collapses into one refetch, which returns the same rows
    // anyway.
    val refetch = Channel<Unit>(Channel.CONFLATED)

    launch { changes.collect { refetch.trySend(Unit) } }
    launch { channel.status.filter { it == RealtimeChannel.Status.SUBSCRIBED }.collect { refetch.trySend(Unit) } }
    launch {
      for (unit in refetch) {
        try {
          send(fetch())
        } catch (cancellation: CancellationException) {
          throw cancellation
        } catch (failure: Exception) {
          // A failed fetch emits nothing rather than clearing what the mirror already wrote to
          // Room — that is the user's last-known-good state. The next change or resubscribe
          // tries again.
          errorReporter.recordException(failure)
        }
      }
    }

    // First paint shouldn't wait for the websocket handshake.
    refetch.trySend(Unit)
    channel.subscribe()

    try {
      awaitCancellation()
    } finally {
      // Bounded, because this runs on the sign-out path: the session is already gone, Realtime has
      // dropped the socket, and a leave that waits for the server's acknowledgement never gets one.
      // Unbounded, it held AppSessionViewModel's collectLatest open, so "signed out" was never
      // published and the app sat on an empty tab shell after deleting an account.
      withContext(NonCancellable) {
        withTimeoutOrNull(CHANNEL_TEARDOWN_TIMEOUT_MILLIS) { runCatching { supabase.realtime.removeChannel(channel) } }
      }
    }
  }
}
