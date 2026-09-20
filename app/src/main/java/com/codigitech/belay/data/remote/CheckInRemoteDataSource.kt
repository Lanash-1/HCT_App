package com.codigitech.belay.data.remote

import com.codigitech.belay.data.local.entity.CheckInEntity
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Supabase-backed read/write path for the `check_ins` table (DATA_MODEL.md) — how a witness's device sees today's check-ins. */
interface CheckInRemoteDataSource {
  suspend fun upsert(checkIn: CheckInEntity)

  /** Every check-in on a challenge — what a witness's day view and activity log are built from. */
  fun observeForChallenge(challengeId: String): Flow<List<CheckInEntity>>
}

private const val TABLE = "check_ins"

class SupabaseCheckInRemoteDataSource
@Inject
constructor(private val supabase: SupabaseClient, private val liveQuery: SupabaseLiveQuery) : CheckInRemoteDataSource {

  override suspend fun upsert(checkIn: CheckInEntity) {
    supabase.from(TABLE).upsert(checkIn.toRow())
  }

  override fun observeForChallenge(challengeId: String): Flow<List<CheckInEntity>> =
    liveQuery
      .observe(TABLE, "challenge_id", challengeId) {
        supabase.from(TABLE).select { filter { eq("challenge_id", challengeId) } }.decodeList<CheckInRow>()
      }
      .map { rows -> rows.mapNotNull { it.toEntity() } }
}

@Serializable
internal data class CheckInRow(
  @SerialName("check_in_id") val checkInId: String,
  @SerialName("habit_id") val habitId: String,
  @SerialName("challenge_id") val challengeId: String,
  /**
   * A Postgres `date`, carried as ISO "yyyy-MM-dd" so the Edge Functions can query it by day;
   * Room wants the epoch day back.
   */
  val date: String,
  val done: Boolean = false,
  @SerialName("checked_at") val checkedAt: Long? = null,
  @SerialName("client_idempotency_key") val clientIdempotencyKey: String,
)

internal fun CheckInRow.toEntity(): CheckInEntity? {
  val epochDay = parseIsoDate(date) ?: return null
  return CheckInEntity(
    checkInId = checkInId,
    habitId = habitId,
    challengeId = challengeId,
    date = epochDay,
    done = done,
    checkedAt = checkedAt,
    clientIdempotencyKey = clientIdempotencyKey,
    // It came from the server, so there is nothing left to push.
    synced = true,
  )
}

internal fun CheckInEntity.toRow() =
  CheckInRow(
    checkInId = checkInId,
    habitId = habitId,
    challengeId = challengeId,
    date = isoDate(date),
    done = done,
    checkedAt = checkedAt,
    clientIdempotencyKey = clientIdempotencyKey,
  )

/** Room stores calendar days as epoch days; the database and its functions use ISO date strings. */
internal fun isoDate(epochDay: Long): String = LocalDate.ofEpochDay(epochDay).toString()

internal fun parseIsoDate(iso: String): Long? = runCatching { LocalDate.parse(iso).toEpochDay() }.getOrNull()
