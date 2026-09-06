package com.codigitech.belay.data.repository

import com.codigitech.belay.core.BelayClock
import com.codigitech.belay.core.ErrorReporter
import com.codigitech.belay.core.bestEffort
import com.codigitech.belay.core.IdGenerator
import com.codigitech.belay.data.local.dao.InteractionDao
import com.codigitech.belay.data.local.entity.InteractionEntity
import com.codigitech.belay.data.remote.InteractionRemoteDataSource
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow

sealed interface CheerOrNudgeResult {
  data class Success(val interaction: InteractionEntity) : CheerOrNudgeResult

  data object MessageBlank : CheerOrNudgeResult

  data object MessageTooLong : CheerOrNudgeResult

  /** Client-side check for immediate UX feedback; the Catalyst Function re-enforces this server-side. */
  data object AlreadyNudgedToday : CheerOrNudgeResult
}

interface InteractionRepository {

  companion object {
    /**
     * The longest a cheer or nudge can be. Lives on the interface rather than the implementation
     * because the compose dialog counts down against it, and the UI has no business importing an
     * `Impl` (see CLAUDE.md — every backend touchpoint sits behind a wrapper interface).
     *
     * Mirrored by `backend/functions/lib/validateMessage.js`; the server is the authority, this
     * just stops the user typing past it.
     */
    const val MAX_MESSAGE_LENGTH = 140
  }

  suspend fun sendCheer(challengeId: String, fromUserId: String, message: String): CheerOrNudgeResult

  suspend fun sendNudge(challengeId: String, fromUserId: String, message: String): CheerOrNudgeResult

  fun observeForChallenge(challengeId: String): Flow<List<InteractionEntity>>
}

class InteractionRepositoryImpl
@Inject
constructor(
  private val interactionDao: InteractionDao,
  private val interactionRemoteDataSource: InteractionRemoteDataSource,
  private val clock: BelayClock,
  private val idGenerator: IdGenerator,
  private val errorReporter: ErrorReporter,
) : InteractionRepository {

  override suspend fun sendCheer(challengeId: String, fromUserId: String, message: String): CheerOrNudgeResult =
    send(challengeId, fromUserId, message, type = "cheer")

  override suspend fun sendNudge(challengeId: String, fromUserId: String, message: String): CheerOrNudgeResult {
    val today = todayEpochDay()
    if (interactionDao.nudgeCountForDate(challengeId, today) > 0) return CheerOrNudgeResult.AlreadyNudgedToday
    return send(challengeId, fromUserId, message, type = "nudge", today = today)
  }

  override fun observeForChallenge(challengeId: String): Flow<List<InteractionEntity>> =
    interactionDao.observeForChallenge(challengeId)

  private suspend fun send(
    challengeId: String,
    fromUserId: String,
    message: String,
    type: String,
    today: Long = todayEpochDay(),
  ): CheerOrNudgeResult {
    if (message.isBlank()) return CheerOrNudgeResult.MessageBlank
    if (message.length > InteractionRepository.MAX_MESSAGE_LENGTH) return CheerOrNudgeResult.MessageTooLong

    val interaction =
      InteractionEntity(
        interactionId = idGenerator.newId(),
        challengeId = challengeId,
        fromUserId = fromUserId,
        type = type,
        date = today,
        message = message,
        createdAt = clock.nowEpochMillis(),
      )
    // Local-first, then push: the witness sees their own message land immediately, and the
    // challenger's device picks it up through RemoteMirror. Best-effort rather than blocking —
    // Firestore's SDK queues the write itself when the connection is down, and a failure here is
    // reported rather than silently dropped (PRD §6.8).
    interactionDao.upsert(interaction)
    errorReporter.bestEffort { interactionRemoteDataSource.upsert(interaction) }
    return CheerOrNudgeResult.Success(interaction)
  }

  private fun todayEpochDay(): Long =
    Instant.ofEpochMilli(clock.nowEpochMillis()).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()

}
