package com.codigitech.belay.data.remote

import com.codigitech.belay.data.local.entity.PairingEntity
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import javax.inject.Inject
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Supabase-backed lookup for the `pairings` table (DATA_MODEL.md). A pairing is created by one
 * device and completed by another, so it can never be resolved from local Room alone — this is
 * the source of truth `PairingRepository` reads/writes through.
 */
interface PairingRemoteDataSource {
  /** Creates (or re-sends) a pairing the caller initiated. */
  suspend fun upsert(pairing: PairingEntity)

  /**
   * Completes someone else's pending pairing as its witness. A plain UPDATE, deliberately not
   * [upsert]: an INSERT … ON CONFLICT DO UPDATE is still checked against the insert policy
   * (`from_user_id = auth.uid()`), which the witness can't satisfy — the row-level-security update
   * policy is written for exactly this transition (supabase/migrations/…_pairing_completion.sql).
   */
  suspend fun markPaired(pairingId: String, toUserId: String)

  suspend fun findPendingByCode(pairCode: String): PairingEntity?

  /** Completed pairings involving this user, either side — used to populate a witness picker. */
  suspend fun findPairedContacts(userId: String): List<PairingEntity>
}

private const val TABLE = "pairings"

class SupabasePairingRemoteDataSource @Inject constructor(private val supabase: SupabaseClient) : PairingRemoteDataSource {

  override suspend fun upsert(pairing: PairingEntity) {
    supabase.from(TABLE).upsert(pairing.toRow())
  }

  override suspend fun markPaired(pairingId: String, toUserId: String) {
    supabase.from(TABLE).update({
      set("to_user_id", toUserId)
      set("status", "paired")
    }) {
      filter {
        eq("pairing_id", pairingId)
        eq("status", "pending")
      }
    }
  }

  override suspend fun findPendingByCode(pairCode: String): PairingEntity? =
    supabase
      .from(TABLE)
      .select {
        filter {
          eq("pair_code", pairCode)
          eq("status", "pending")
        }
        limit(1)
      }
      .decodeSingleOrNull<PairingRow>()
      ?.toEntity()

  override suspend fun findPairedContacts(userId: String): List<PairingEntity> =
    supabase
      .from(TABLE)
      .select {
        filter {
          or {
            eq("from_user_id", userId)
            eq("to_user_id", userId)
          }
          eq("status", "paired")
        }
      }
      .decodeList<PairingRow>()
      .map { it.toEntity() }
}

@Serializable
internal data class PairingRow(
  @SerialName("pairing_id") val pairingId: String,
  @SerialName("pair_code") val pairCode: String,
  @SerialName("from_user_id") val fromUserId: String,
  @SerialName("to_user_id") val toUserId: String? = null,
  val status: String,
  @SerialName("created_at") val createdAt: Long,
)

internal fun PairingRow.toEntity() =
  PairingEntity(pairingId = pairingId, pairCode = pairCode, fromUserId = fromUserId, toUserId = toUserId, status = status, createdAt = createdAt)

internal fun PairingEntity.toRow() =
  PairingRow(pairingId = pairingId, pairCode = pairCode, fromUserId = fromUserId, toUserId = toUserId, status = status, createdAt = createdAt)
