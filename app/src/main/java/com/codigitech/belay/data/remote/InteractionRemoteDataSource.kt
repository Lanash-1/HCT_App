package com.codigitech.belay.data.remote

import com.codigitech.belay.data.local.entity.InteractionEntity
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Supabase-backed read/write path for the `interactions` table (DATA_MODEL.md).
 *
 * Cheers and nudges were once written to Room and nowhere else, which meant a witness could type
 * one and it would never leave their phone. This is the other half of PRD §6.10. The insert is
 * what fans the push out: a database trigger hands the new row to the `notify` Edge Function.
 */
interface InteractionRemoteDataSource {
  suspend fun upsert(interaction: InteractionEntity)

  fun observeForChallenge(challengeId: String): Flow<List<InteractionEntity>>
}

private const val TABLE = "interactions"

class SupabaseInteractionRemoteDataSource
@Inject
constructor(private val supabase: SupabaseClient, private val liveQuery: SupabaseLiveQuery) : InteractionRemoteDataSource {

  override suspend fun upsert(interaction: InteractionEntity) {
    // Interactions are immutable server-side (no UPDATE grant), so this is an insert that
    // tolerates its own retry: the same id twice is a no-op, not an error.
    supabase.from(TABLE).upsert(interaction.toRow()) { ignoreDuplicates = true }
  }

  override fun observeForChallenge(challengeId: String): Flow<List<InteractionEntity>> =
    liveQuery
      .observe(TABLE, "challenge_id", challengeId) {
        supabase.from(TABLE).select { filter { eq("challenge_id", challengeId) } }.decodeList<InteractionRow>()
      }
      .map { rows -> rows.mapNotNull { it.toEntity() } }
}

@Serializable
internal data class InteractionRow(
  @SerialName("interaction_id") val interactionId: String,
  @SerialName("challenge_id") val challengeId: String,
  @SerialName("from_user_id") val fromUserId: String,
  val type: String,
  /** Same ISO-date convention as check_ins, so the Edge Functions can query both the same way. */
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
