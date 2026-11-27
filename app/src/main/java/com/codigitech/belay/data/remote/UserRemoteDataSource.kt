package com.codigitech.belay.data.remote

import com.codigitech.belay.data.local.entity.UserEntity
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import javax.inject.Inject
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Catalyst-backed access to the `users` table (DATA_MODEL.md), keyed by Belay's own user id (minted by the `auth` function). */
interface UserRemoteDataSource {
  suspend fun get(userId: String): UserEntity?

  suspend fun upsert(user: UserEntity)
}

class CatalystUserRemoteDataSource @Inject constructor(private val api: CatalystApi) : UserRemoteDataSource {

  override suspend fun get(userId: String): UserEntity? = api.fetch<UserRow?>("user.get", buildJsonObject { put("user_id", userId) })?.toEntity()

  override suspend fun upsert(user: UserEntity) {
    api.call("user.upsert", buildJsonObject { put("user", user.toRow().toJson()) })
  }
}

@Serializable
internal data class UserRow(
  @SerialName("user_id") val userId: String,
  @SerialName("display_name") val displayName: String,
  @SerialName("pair_code") val pairCode: String,
  @SerialName("default_mode") val defaultMode: String,
  @SerialName("theme_pref") val themePref: String,
  @SerialName("notif_daily_reminder_time") val notifDailyReminderTime: String? = null,
  @SerialName("notif_allow_nudge") val notifAllowNudge: Boolean = true,
  @SerialName("created_at") val createdAt: Long,
  @SerialName("last_seen_at") val lastSeenAt: Long? = null,
)

internal fun UserRow.toEntity() =
  UserEntity(
    userId = userId,
    displayName = displayName,
    pairCode = pairCode,
    defaultMode = defaultMode,
    themePref = themePref,
    notifDailyReminderTime = notifDailyReminderTime,
    notifAllowNudge = notifAllowNudge,
    createdAt = createdAt,
    lastSeenAt = lastSeenAt,
  )

internal fun UserEntity.toRow() =
  UserRow(
    userId = userId,
    displayName = displayName,
    pairCode = pairCode,
    defaultMode = defaultMode,
    themePref = themePref,
    notifDailyReminderTime = notifDailyReminderTime,
    notifAllowNudge = notifAllowNudge,
    createdAt = createdAt,
    lastSeenAt = lastSeenAt,
  )
