package com.codigitech.belay.data.remote

import com.codigitech.belay.data.local.entity.PairingEntity
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import javax.inject.Inject
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Catalyst-backed lookup for the `pairings` table (DATA_MODEL.md). A pairing is created by one
 * device and completed by another, so it can never be resolved from local Room alone — this is
 * the source of truth `PairingRepository` reads/writes through.
 */
interface PairingRemoteDataSource {
  /** Creates (or re-sends) a pairing the caller initiated. */
  suspend fun upsert(pairing: PairingEntity)

  /**
   * Completes someone else's pending pairing as its witness — the one write made by someone other
   * than the row's creator, so it is its own op rather than [upsert]: the `api` function allows it
   * only on a pending row, only with the caller as `to_user_id` (catalyst/shared/apiRules.js).
   */
  suspend fun markPaired(pairingId: String, toUserId: String)

  suspend fun findPendingByCode(pairCode: String): PairingEntity?

  /** Completed pairings involving this user, either side — used to populate a witness picker. */
  suspend fun findPairedContacts(userId: String): List<PairingEntity>
}

class CatalystPairingRemoteDataSource @Inject constructor(private val api: CatalystApi) : PairingRemoteDataSource {

  override suspend fun upsert(pairing: PairingEntity) {
    api.call("pairing.upsert", buildJsonObject { put("pairing", pairing.toRow().toJson()) })
  }

  override suspend fun markPaired(pairingId: String, toUserId: String) {
    api.call(
      "pairing.markPaired",
      buildJsonObject {
        put("pairing_id", pairingId)
        put("to_user_id", toUserId)
      },
    )
  }

  override suspend fun findPendingByCode(pairCode: String): PairingEntity? =
    api.fetch<PairingRow?>("pairing.findPendingByCode", buildJsonObject { put("pair_code", pairCode) })?.toEntity()

  override suspend fun findPairedContacts(userId: String): List<PairingEntity> =
    api.fetch<List<PairingRow>>("pairing.pairedContacts", buildJsonObject { put("user_id", userId) }).map { it.toEntity() }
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
