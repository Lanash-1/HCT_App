package com.codigitech.belay.data.remote

import com.codigitech.belay.data.local.entity.InteractionEntity
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/**
 * Firestore-backed read/write path for the `interactions` collection (DATA_MODEL.md).
 *
 * Cheers and nudges were previously written to Room and nowhere else, which meant a witness could
 * type one and it would never leave their phone. This is the other half of PRD §6.10.
 */
interface InteractionRemoteDataSource {
  suspend fun upsert(interaction: InteractionEntity)

  fun observeForChallenge(challengeId: String): Flow<List<InteractionEntity>>
}

private const val COLLECTION = "interactions"

class FirestoreInteractionRemoteDataSource
@Inject
constructor(private val firestore: FirebaseFirestore) : InteractionRemoteDataSource {

  override suspend fun upsert(interaction: InteractionEntity) {
    firestore.collection(COLLECTION).document(interaction.interactionId).set(interaction.toFirestoreMap()).await()
  }

  override fun observeForChallenge(challengeId: String): Flow<List<InteractionEntity>> = callbackFlow {
    val registration =
      firestore.collection(COLLECTION).whereEqualTo("challenge_id", challengeId).addSnapshotListener { snapshot, _ ->
        snapshot?.let { trySend(it.documents.mapNotNull { doc -> doc.toInteractionEntity() }) }
      }
    awaitClose { registration.remove() }
  }
}

private fun InteractionEntity.toFirestoreMap(): Map<String, Any?> =
  mapOf(
    "interaction_id" to interactionId,
    "challenge_id" to challengeId,
    "from_user_id" to fromUserId,
    "type" to type,
    // Same ISO-string convention as check_ins, so the Cloud Functions can query both the same way.
    "date" to LocalDate.ofEpochDay(date).toString(),
    "message" to message,
    "created_at" to createdAt,
  )

private fun DocumentSnapshot.toInteractionEntity(): InteractionEntity? {
  val interactionId = getString("interaction_id") ?: return null
  val challengeId = getString("challenge_id") ?: return null
  val fromUserId = getString("from_user_id") ?: return null
  val type = getString("type") ?: return null
  val date = getString("date")?.let { runCatching { LocalDate.parse(it).toEpochDay() }.getOrNull() } ?: return null
  return InteractionEntity(
    interactionId = interactionId,
    challengeId = challengeId,
    fromUserId = fromUserId,
    type = type,
    date = date,
    message = getString("message").orEmpty(),
    createdAt = getLong("created_at") ?: 0L,
  )
}
