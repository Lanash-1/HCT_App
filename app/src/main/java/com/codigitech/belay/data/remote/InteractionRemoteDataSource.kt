package com.codigitech.belay.data.remote

import com.codigitech.belay.data.local.entity.InteractionEntity
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Catalyst-backed read/write path for the `interactions` table (DATA_MODEL.md).
 *
 * Cheers and nudges were once written to Room and nowhere else, which meant a witness could type
 * one and it would never leave their phone. This is the other half of PRD §6.10. The insert is
 * what fans the push out: the `api` function sends the cheer/nudge push after it stores the row.
 */
interface InteractionRemoteDataSource {
  suspend fun upsert(interaction: InteractionEntity)

  fun observeForChallenge(challengeId: String): Flow<List<InteractionEntity>>
}

class CatalystInteractionRemoteDataSource
@Inject
constructor(private val api: CatalystApi, private val liveQuery: CatalystLiveQuery) : InteractionRemoteDataSource {

  override suspend fun upsert(interaction: InteractionEntity) {
    // Interactions are immutable server-side, so this is an insert that tolerates its own retry:
    // the `api` function treats the same id twice as a no-op, not an error.
    api.call("interaction.upsert", buildJsonObject { put("interaction", interaction.toRow().toJson()) })
  }

  override fun observeForChallenge(challengeId: String): Flow<List<InteractionEntity>> =
    liveQuery
      .observe { api.fetch<List<InteractionRow>>("interactions.forChallenge", buildJsonObject { put("challenge_id", challengeId) }) }
      .map { rows -> rows.mapNotNull { it.toEntity() } }
}

@Serializable
internal data class InteractionRow(
  @SerialName("interaction_id") val interactionId: String,
  @SerialName("challenge_id") val challengeId: String,
  @SerialName("from_user_id") val fromUserId: String,
  val type: String,
  /** Same ISO-date convention as check_ins, so the Catalyst functions can query both the same way. */
  val date: String,
  val message: String = "",
  @SerialName("created_at") val createdAt: Long = 0L,
)

internal fun InteractionRow.toEntity(): InteractionEntity? {
  val epochDay = parseIsoDate(date) ?: return null
  return InteractionEntity(
    interactionId = interactionId,
    challengeId = challengeId,
    fromUserId = fromUserId,
    type = type,
    date = epochDay,
    message = message,
    createdAt = createdAt,
  )
}

internal fun InteractionEntity.toRow() =
  InteractionRow(
    interactionId = interactionId,
    challengeId = challengeId,
    fromUserId = fromUserId,
    type = type,
    date = isoDate(date),
    message = message,
    createdAt = createdAt,
  )
