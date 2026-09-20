package com.codigitech.belay.data.remote

import com.codigitech.belay.data.local.entity.UserEntity
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import javax.inject.Inject
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Supabase-backed access to the `users` table (DATA_MODEL.md), keyed by the Supabase Auth user id. */
interface UserRemoteDataSource {
  suspend fun get(userId: String): UserEntity?

  suspend fun upsert(user: UserEntity)
}

private const val TABLE = "users"

class SupabaseUserRemoteDataSource @Inject constructor(private val supabase: SupabaseClient) : UserRemoteDataSource {

  override suspend fun get(userId: String): UserEntity? =
    supabase.from(TABLE).select { filter { eq("user_id", userId) } }.decodeSingleOrNull<UserRow>()?.toEntity()

  override suspend fun upsert(user: UserEntity) {
    supabase.from(TABLE).upsert(user.toRow())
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
