package com.codigitech.belay.data.remote

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import javax.inject.Inject
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * This device's FCM registration tokens (docs/DATA_MODEL.md `push_tokens`).
 *
 * Deliberately not a column on `users`: that row is readable by any signed-in user (a witness
 * needs to resolve a challenger's display name), so a token stored there would be readable by
 * everyone. `push_tokens` is never returned by any `api` op; only the server-side push code reads it.
 */
interface PushTokenRemoteDataSource {
  suspend fun addPushToken(userId: String, token: String)

  suspend fun removePushToken(userId: String, token: String)
}

class CatalystPushTokenRemoteDataSource @Inject constructor(private val api: CatalystApi) : PushTokenRemoteDataSource {

  // One row per token (the column is unique), so two devices registering at once can't clobber
  // each other, and a token that moves to a new account on the same device is re-pointed.
  override suspend fun addPushToken(userId: String, token: String) {
    api.call("pushToken.add", buildJsonObject {
      put("user_id", userId)
      put("token", token)
    })
  }

  override suspend fun removePushToken(userId: String, token: String) {
    api.call("pushToken.remove", buildJsonObject {
      put("user_id", userId)
      put("token", token)
    })
  }
}

@Serializable internal data class PushTokenRow(@SerialName("user_id") val userId: String, val token: String)
