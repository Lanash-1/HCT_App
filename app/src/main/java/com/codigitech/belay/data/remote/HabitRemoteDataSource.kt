package com.codigitech.belay.data.remote

import com.codigitech.belay.data.local.entity.HabitEntity
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Supabase-backed read/write path for the `habits` table (DATA_MODEL.md) — the read side lets a
 * device pick up server-computed fields (current_streak, streak_broken_at) written by the
 * day-rollover Edge Function.
 */
interface HabitRemoteDataSource {
  suspend fun upsertAll(habits: List<HabitEntity>)

  fun observeForChallenge(challengeId: String): Flow<List<HabitEntity>>
}

private const val TABLE = "habits"

class SupabaseHabitRemoteDataSource
@Inject
constructor(private val supabase: SupabaseClient, private val liveQuery: SupabaseLiveQuery) : HabitRemoteDataSource {

  override suspend fun upsertAll(habits: List<HabitEntity>) {
    if (habits.isEmpty()) return
    supabase.from(TABLE).upsert(habits.map { it.toWriteRow() })
  }

  override fun observeForChallenge(challengeId: String): Flow<List<HabitEntity>> =
    liveQuery
      .observe(TABLE, "challenge_id", challengeId) {
        supabase.from(TABLE).select { filter { eq("challenge_id", challengeId) } }.decodeList<HabitRow>()
      }
      .map { rows -> rows.map { it.toEntity() } }
}

@Serializable
internal data class HabitRow(
  @SerialName("habit_id") val habitId: String,
  @SerialName("challenge_id") val challengeId: String,
  val name: String,
  val detail: String? = null,
  val icon: String? = null,
  @SerialName("reminder_time") val reminderTime: String? = null,
  @SerialName("sort_order") val sortOrder: Int = 0,
  @SerialName("current_streak") val currentStreak: Int = 0,
  @SerialName("streak_broken_at") val streakBrokenAt: String? = null,
)

/** Client-writable columns only — `current_streak`/`streak_broken_at` are service-role-only. */
@Serializable
internal data class HabitWriteRow(
  @SerialName("habit_id") val habitId: String,
  @SerialName("challenge_id") val challengeId: String,
  val name: String,
  val detail: String?,
  val icon: String?,
  @SerialName("reminder_time") val reminderTime: String?,
  @SerialName("sort_order") val sortOrder: Int,
)

internal fun HabitRow.toEntity() =
  HabitEntity(
    habitId = habitId,
    challengeId = challengeId,
    name = name,
    detail = detail,
    icon = icon,
    reminderTime = reminderTime,
    sortOrder = sortOrder,
    currentStreak = currentStreak,
    streakBrokenAt = streakBrokenAt,
  )

internal fun HabitEntity.toWriteRow() =
  HabitWriteRow(
    habitId = habitId,
    challengeId = challengeId,
    name = name,
    detail = detail,
    icon = icon,
    reminderTime = reminderTime,
    sortOrder = sortOrder,
  )
