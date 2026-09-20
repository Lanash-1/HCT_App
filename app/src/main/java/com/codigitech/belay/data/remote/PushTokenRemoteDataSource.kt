package com.codigitech.belay.data.remote

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import javax.inject.Inject
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * This device's FCM registration tokens (docs/DATA_MODEL.md `push_tokens`).
 *
 * Deliberately not a column on `users`: that row is readable by any signed-in user (a witness
 * needs to resolve a challenger's display name), and row-level security can't hide one column —
 * so a token stored there would be readable by everyone. `push_tokens` is owner-only, and the
 * `notify` Edge Function reads it with the service role.
 */
interface PushTokenRemoteDataSource {
  suspend fun addPushToken(userId: String, token: String)

  suspend fun removePushToken(userId: String, token: String)
}

private const val TABLE = "push_tokens"

class SupabasePushTokenRemoteDataSource @Inject constructor(private val supabase: SupabaseClient) : PushTokenRemoteDataSource {

  // One row per (user, token) with a composite primary key, so two devices registering at once
  // can't clobber each other — the equivalent of Firestore's arrayUnion.
  override suspend fun addPushToken(userId: String, token: String) {
    supabase.from(TABLE).upsert(PushTokenRow(userId = userId, token = token)) { ignoreDuplicates = true }
  }

  override suspend fun removePushToken(userId: String, token: String) {
    supabase.from(TABLE).delete {
      filter {
        eq("user_id", userId)
        eq("token", token)
      }
    }
  }
}

@Serializable internal data class PushTokenRow(@SerialName("user_id") val userId: String, val token: String)
