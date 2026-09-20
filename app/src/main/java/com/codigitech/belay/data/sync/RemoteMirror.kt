package com.codigitech.belay.data.sync

import com.codigitech.belay.core.ErrorReporter
import com.codigitech.belay.data.local.dao.ChallengeDao
import com.codigitech.belay.data.local.dao.CheckInDao
import com.codigitech.belay.data.local.dao.HabitDao
import com.codigitech.belay.data.local.dao.InteractionDao
import com.codigitech.belay.data.local.dao.RecapDao
import com.codigitech.belay.data.local.entity.ChallengeEntity
import com.codigitech.belay.data.local.entity.CheckInEntity
import com.codigitech.belay.data.remote.ChallengeRemoteDataSource
import com.codigitech.belay.data.remote.CheckInRemoteDataSource
import com.codigitech.belay.data.remote.HabitRemoteDataSource
import com.codigitech.belay.data.remote.InteractionRemoteDataSource
import com.codigitech.belay.data.remote.RecapRemoteDataSource
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * The pull half of the sync model.
 *
 * TECH_STACK.md §5 says Room "mirrors the subset of backend data relevant to the signed-in user
 * (their own challenge + the challenges they witness)". Only the push half was ever built at
 * first: every screen read local Room and nothing wrote a *remote* challenge into it, so a
 * correctly paired witness sat permanently on "Not watching anyone yet", and a challenger who
 * reinstalled lost a challenge that was sitting on the server the whole time.
 *
 * Scoped to what the screens actually read — challenges, their habits, their check-ins, their
 * cheers/nudges, and the weekly recaps the `weekly-recap` Edge Function writes for them.
 */
interface RemoteMirror {
  /**
   * Keeps Room in step with Supabase for [userId] for as long as this is collected. Never
   * returns — cancel the caller's scope to stop, which also closes every Realtime subscription.
   */
  suspend fun mirrorForUser(userId: String)
}

class RemoteMirrorImpl
@Inject
constructor(
  private val challengeDao: ChallengeDao,
  private val habitDao: HabitDao,
  private val checkInDao: CheckInDao,
  private val interactionDao: InteractionDao,
  private val recapDao: RecapDao,
  private val challengeRemoteDataSource: ChallengeRemoteDataSource,
  private val habitRemoteDataSource: HabitRemoteDataSource,
  private val checkInRemoteDataSource: CheckInRemoteDataSource,
  private val interactionRemoteDataSource: InteractionRemoteDataSource,
  private val recapRemoteDataSource: RecapRemoteDataSource,
  private val errorReporter: ErrorReporter,
) : RemoteMirror {

  @OptIn(ExperimentalCoroutinesApi::class)
  override suspend fun mirrorForUser(userId: String) {
    combine(
        challengeRemoteDataSource.observeForChallenger(userId),
        challengeRemoteDataSource.observeWitnessed(userId),
      ) { asChallenger, asWitness ->
        // A user can be both roles at once, and nothing in the data model stops someone
        // witnessing their own challenge — de-duplicate rather than writing the row twice.
        (asChallenger + asWitness).distinctBy { it.challengeId }
      }
      // collectLatest, so a challenge appearing or ending tears down the per-challenge listeners
      // and starts the new set. Without it, listeners for an ended challenge would leak for the
      // rest of the session.
      .collectLatest { challenges -> mirrorAll(challenges) }
  }

  private suspend fun mirrorAll(challenges: List<ChallengeEntity>) = coroutineScope {
    challenges.forEach { challengeDao.upsert(it) }
    challenges.forEach { challenge -> launch { mirrorDetail(challenge.challengeId) } }
  }

  private suspend fun mirrorDetail(challengeId: String) = coroutineScope {
    // Independent listeners rather than a combine: a challenge with no cheers or recaps yet
    // shouldn't hold back its habits, and combine would wait for every stream to emit at least once.
    launch {
      isolated {
        habitRemoteDataSource.observeForChallenge(challengeId).collect { habits ->
          if (habits.isNotEmpty()) habitDao.upsertAll(habits)
        }
      }
    }
    launch { isolated { checkInRemoteDataSource.observeForChallenge(challengeId).collect(::mirrorCheckIns) } }
    launch {
      isolated {
        interactionRemoteDataSource.observeForChallenge(challengeId).collect { interactions ->
          interactions.forEach { interactionDao.upsert(it) }
        }
      }
    }
    launch { isolated { recapRemoteDataSource.observeForChallenge(challengeId).collect { recaps -> recaps.forEach { recapDao.upsert(it) } } } }
  }

  /**
   * Keeps one listener's failure from cancelling its siblings, and reports it rather than
   * swallowing it.
   *
   * Deliberately not `ErrorReporter.bestEffort`: that is `runCatching`, which also catches
   * [CancellationException] — so every normal teardown would be recorded as a crash, and the
   * coroutine would complete instead of actually cancelling.
   */
  private suspend fun isolated(block: suspend () -> Unit) {
    try {
      block()
    } catch (cancellation: CancellationException) {
      throw cancellation
    } catch (failure: Exception) {
      errorReporter.recordException(failure)
    }
  }

  /**
   * Writes the server's check-ins into Room, except where a local row is still queued for upload.
   *
   * That exception is the whole point: a habit tapped offline lives in Room with `synced = false`
   * until WorkManager pushes it (PRD §6.6). Overwriting it with the server's older copy would make
   * the tap visibly undo itself, and the queued write would then push the wrong value back up.
   */
  private suspend fun mirrorCheckIns(remote: List<CheckInEntity>) {
    val pending = checkInDao.getUnsynced().map { it.habitId to it.date }.toSet()
    remote.filterNot { (it.habitId to it.date) in pending }.forEach { checkInDao.upsert(it.copy(synced = true)) }
  }
}
