package com.codigitech.belay.data.remote

import com.codigitech.belay.data.local.entity.ChallengeEntity
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Catalyst-backed read/write path for the `challenges` table (DATA_MODEL.md) — lets a witness's
 * device see a new challenge, and lets the challenger's own device pick up server-computed fields
 * (grace/perfect-days) written by the day_rollover job.
 */
interface ChallengeRemoteDataSource {
  suspend fun upsert(challenge: ChallengeEntity)

  fun observe(challengeId: String): Flow<ChallengeEntity?>

  /** The signed-in user's own active challenges. */
  fun observeForChallenger(userId: String): Flow<List<ChallengeEntity>>

  /** The active challenges this user is the witness on (PRD §5.6). */
  fun observeWitnessed(userId: String): Flow<List<ChallengeEntity>>
}

class CatalystChallengeRemoteDataSource
@Inject
constructor(private val api: CatalystApi, private val liveQuery: CatalystLiveQuery) : ChallengeRemoteDataSource {

  override suspend fun upsert(challenge: ChallengeEntity) {
    api.call("challenge.upsert", buildJsonObject { put("challenge", challenge.toWriteRow().toJson()) })
  }

  override fun observe(challengeId: String): Flow<ChallengeEntity?> =
    liveQuery.observe { api.fetch<ChallengeRow?>("challenge.get", buildJsonObject { put("challenge_id", challengeId) })?.toEntity() }

  override fun observeForChallenger(userId: String): Flow<List<ChallengeEntity>> = observeActive("challenges.forChallenger", userId)

  override fun observeWitnessed(userId: String): Flow<List<ChallengeEntity>> = observeActive("challenges.witnessed", userId)

  private fun observeActive(op: String, userId: String): Flow<List<ChallengeEntity>> =
    liveQuery.observe { api.fetch<List<ChallengeRow>>(op, buildJsonObject { put("user_id", userId) }) }.map { rows -> rows.map { it.toEntity() } }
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
