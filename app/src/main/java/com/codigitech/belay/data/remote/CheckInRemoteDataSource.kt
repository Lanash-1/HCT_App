package com.codigitech.belay.data.remote

import com.codigitech.belay.data.local.entity.CheckInEntity
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/** Firestore-backed read/write path for the `check_ins` collection (DATA_MODEL.md) — how a witness's device sees today's check-ins. */
interface CheckInRemoteDataSource {
  suspend fun upsert(checkIn: CheckInEntity)

  /** Every check-in on a challenge — what a witness's day view and activity log are built from. */
  fun observeForChallenge(challengeId: String): Flow<List<CheckInEntity>>
}

private const val COLLECTION = "check_ins"

class FirestoreCheckInRemoteDataSource
@Inject
constructor(private val firestore: FirebaseFirestore) : CheckInRemoteDataSource {

  override suspend fun upsert(checkIn: CheckInEntity) {
    firestore.collection(COLLECTION).document(checkIn.checkInId).set(checkIn.toFirestoreMap()).await()
  }

  override fun observeForChallenge(challengeId: String): Flow<List<CheckInEntity>> = callbackFlow {
    val registration =
      firestore.collection(COLLECTION).whereEqualTo("challenge_id", challengeId).addSnapshotListener { snapshot, _ ->
        snapshot?.let { trySend(it.documents.mapNotNull { doc -> doc.toCheckInEntity() }) }
      }
    awaitClose { registration.remove() }
  }
}

private fun DocumentSnapshot.toCheckInEntity(): CheckInEntity? {
  val checkInId = getString("check_in_id") ?: return null
  val habitId = getString("habit_id") ?: return null
  val challengeId = getString("challenge_id") ?: return null
  // Written as an ISO "yyyy-MM-dd" string so the Cloud Functions can query it (see toFirestoreMap);
  // Room wants the epoch day back.
  val date = getString("date")?.let { runCatching { LocalDate.parse(it).toEpochDay() }.getOrNull() } ?: return null
  return CheckInEntity(
    checkInId = checkInId,
    habitId = habitId,
    challengeId = challengeId,
    date = date,
    done = getBoolean("done") ?: false,
    checkedAt = getLong("checked_at"),
    clientIdempotencyKey = getString("client_idempotency_key") ?: checkInId,
    // It came from the server, so there is nothing left to push.
    synced = true,
  )
}

private fun CheckInEntity.toFirestoreMap(): Map<String, Any?> =
  mapOf(
    "check_in_id" to checkInId,
    "habit_id" to habitId,
    "challenge_id" to challengeId,
    // Room stores `date` as an epoch day (Long); the backend's dayRollover/weeklyRecap Cloud
    // Functions query check_ins.date as an ISO "yyyy-MM-dd" string — convert so those queries
    // actually match.
    "date" to LocalDate.ofEpochDay(date).toString(),
    "done" to done,
    "checked_at" to checkedAt,
    "client_idempotency_key" to clientIdempotencyKey,
  )
