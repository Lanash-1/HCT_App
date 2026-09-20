package com.codigitech.belay.data.remote

import com.codigitech.belay.data.local.entity.ChallengeEntity
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Supabase-backed read/write path for the `challenges` table (DATA_MODEL.md) — lets a witness's
 * device see a new challenge, and lets the challenger's own device pick up server-computed fields
 * (grace/perfect-days) written by the day-rollover Edge Function.
 */
interface ChallengeRemoteDataSource {
  suspend fun upsert(challenge: ChallengeEntity)

  fun observe(challengeId: String): Flow<ChallengeEntity?>

  /** The signed-in user's own active challenges. */
  fun observeForChallenger(userId: String): Flow<List<ChallengeEntity>>

  /** The active challenges this user is the witness on (PRD §5.6). */
  fun observeWitnessed(userId: String): Flow<List<ChallengeEntity>>
}

private const val TABLE = "challenges"

class SupabaseChallengeRemoteDataSource
@Inject
constructor(private val supabase: SupabaseClient, private val liveQuery: SupabaseLiveQuery) : ChallengeRemoteDataSource {

  override suspend fun upsert(challenge: ChallengeEntity) {
    supabase.from(TABLE).upsert(challenge.toWriteRow())
  }

  override fun observe(challengeId: String): Flow<ChallengeEntity?> =
    liveQuery.observe(TABLE, "challenge_id", challengeId) {
      supabase.from(TABLE).select { filter { eq("challenge_id", challengeId) } }.decodeSingleOrNull<ChallengeRow>()?.toEntity()
    }

  override fun observeForChallenger(userId: String): Flow<List<ChallengeEntity>> = observeActive("challenger_user_id", userId)

  override fun observeWitnessed(userId: String): Flow<List<ChallengeEntity>> = observeActive("witness_user_id", userId)

  private fun observeActive(column: String, userId: String): Flow<List<ChallengeEntity>> =
    liveQuery
      .observe(TABLE, column, userId) {
        supabase
          .from(TABLE)
          .select {
            filter {
              eq(column, userId)
              eq("status", "active")
            }
          }
          .decodeList<ChallengeRow>()
      }
      .map { rows -> rows.map { it.toEntity() } }
}

@Serializable
internal data class ChallengeRow(
  @SerialName("challenge_id") val challengeId: String,
  @SerialName("challenger_user_id") val challengerUserId: String,
  // Absent when nobody has accepted yet, or when the witness deleted their account — the
  // challenge is still the challenger's, so it must survive the read (PRD §6.7).
  @SerialName("witness_user_id") val witnessUserId: String? = null,
  val title: String,
  @SerialName("duration_days") val durationDays: Int,
  @SerialName("grace_days_total") val graceDaysTotal: Int,
  @SerialName("grace_days_used") val graceDaysUsed: Int = 0,
  @SerialName("perfect_days") val perfectDays: Int = 0,
  @SerialName("start_date") val startDate: Long,
  val status: String,
)

/**
 * What a client is allowed to write. `grace_days_used`/`perfect_days` are deliberately missing:
 * the database grants the `authenticated` role no INSERT/UPDATE on them (scoring lives on the
 * server), so sending them — even unchanged — would be rejected.
 */
@Serializable
internal data class ChallengeWriteRow(
  @SerialName("challenge_id") val challengeId: String,
  @SerialName("challenger_user_id") val challengerUserId: String,
  @SerialName("witness_user_id") val witnessUserId: String?,
  val title: String,
  @SerialName("duration_days") val durationDays: Int,
  @SerialName("grace_days_total") val graceDaysTotal: Int,
  @SerialName("start_date") val startDate: Long,
  val status: String,
)

internal fun ChallengeRow.toEntity() =
  ChallengeEntity(
    challengeId = challengeId,
    challengerUserId = challengerUserId,
    witnessUserId = witnessUserId,
    title = title,
    durationDays = durationDays,
    graceDaysTotal = graceDaysTotal,
    graceDaysUsed = graceDaysUsed,
    perfectDays = perfectDays,
    startDate = startDate,
    status = status,
  )

internal fun ChallengeEntity.toWriteRow() =
  ChallengeWriteRow(
    challengeId = challengeId,
    challengerUserId = challengerUserId,
    witnessUserId = witnessUserId,
    title = title,
    durationDays = durationDays,
    graceDaysTotal = graceDaysTotal,
    startDate = startDate,
    status = status,
  )
