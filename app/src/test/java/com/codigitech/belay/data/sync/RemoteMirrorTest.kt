package com.codigitech.belay.data.sync

import com.codigitech.belay.data.local.dao.ChallengeDao
import com.codigitech.belay.data.local.dao.CheckInDao
import com.codigitech.belay.data.local.dao.HabitDao
import com.codigitech.belay.data.local.dao.InteractionDao
import com.codigitech.belay.data.local.dao.RecapDao
import com.codigitech.belay.data.local.entity.ChallengeEntity
import com.codigitech.belay.data.local.entity.CheckInEntity
import com.codigitech.belay.data.local.entity.HabitEntity
import com.codigitech.belay.data.local.entity.InteractionEntity
import com.codigitech.belay.data.local.entity.RecapEntity
import com.codigitech.belay.data.remote.ChallengeRemoteDataSource
import com.codigitech.belay.data.remote.CheckInRemoteDataSource
import com.codigitech.belay.data.remote.HabitRemoteDataSource
import com.codigitech.belay.data.remote.InteractionRemoteDataSource
import com.codigitech.belay.data.remote.RecapRemoteDataSource
import com.codigitech.belay.testutil.RecordingErrorReporter
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private fun challenge(
  id: String,
  challenger: String = "arun",
  witness: String? = "bala",
  status: String = "active",
) = ChallengeEntity(id, challenger, witness, "Morning reset", 30, 1, 0, 0, 0L, status)

private class FakeChallengeDao : ChallengeDao {
  val stored = linkedMapOf<String, ChallengeEntity>()
  var upsertCount = 0

  override suspend fun upsert(challenge: ChallengeEntity) {
    upsertCount++
    stored[challenge.challengeId] = challenge
  }

  override suspend fun update(challenge: ChallengeEntity) {
    stored[challenge.challengeId] = challenge
  }

  override fun observe(challengeId: String): Flow<ChallengeEntity?> = MutableStateFlow(stored[challengeId])

  override fun observeActiveForChallenger(userId: String): Flow<ChallengeEntity?> = MutableStateFlow(null)

  override fun observeWitnessed(userId: String): Flow<List<ChallengeEntity>> =
    MutableStateFlow(stored.values.filter { it.witnessUserId == userId })

  override suspend fun getActiveForChallenger(userId: String): List<ChallengeEntity> = emptyList()
}

private class FakeHabitDao : HabitDao {
  val stored = mutableListOf<HabitEntity>()

  override suspend fun upsertAll(habits: List<HabitEntity>) {
    stored += habits
  }

  override suspend fun update(habit: HabitEntity) = Unit

  override fun observeForChallenge(challengeId: String): Flow<List<HabitEntity>> = MutableStateFlow(emptyList())
}

private class FakeCheckInDao(private val unsynced: List<CheckInEntity> = emptyList()) : CheckInDao {
  val stored = mutableListOf<CheckInEntity>()

  override suspend fun upsert(checkIn: CheckInEntity) {
    stored += checkIn
  }

  override fun observeForChallengeAndDate(challengeId: String, date: Long): Flow<List<CheckInEntity>> =
    MutableStateFlow(emptyList())

  override fun observeForChallenge(challengeId: String): Flow<List<CheckInEntity>> = MutableStateFlow(emptyList())

  override fun observeForHabit(habitId: String): Flow<List<CheckInEntity>> = MutableStateFlow(emptyList())

  override suspend fun get(habitId: String, date: Long): CheckInEntity? = null

  override suspend fun getUnsynced(): List<CheckInEntity> = unsynced
}

private class FakeInteractionDao : InteractionDao {
  val stored = mutableListOf<InteractionEntity>()

  override suspend fun upsert(interaction: InteractionEntity) {
    stored += interaction
  }

  override fun observeForChallenge(challengeId: String): Flow<List<InteractionEntity>> = MutableStateFlow(emptyList())

  override suspend fun nudgeCountForDate(challengeId: String, date: Long): Int = 0
}

private class FakeRecapDao : RecapDao {
  val stored = mutableListOf<RecapEntity>()

  override suspend fun upsert(recap: RecapEntity) {
    stored += recap
  }

  override fun observeForChallenge(challengeId: String): Flow<List<RecapEntity>> = MutableStateFlow(emptyList())
}

private class FakeRecapRemote(private val byChallenge: Map<String, List<RecapEntity>> = emptyMap()) : RecapRemoteDataSource {
  override fun observeForChallenge(challengeId: String): Flow<List<RecapEntity>> = MutableStateFlow(byChallenge[challengeId].orEmpty())
}

private class FakeChallengeRemote(
  mine: List<ChallengeEntity> = emptyList(),
  witnessed: List<ChallengeEntity> = emptyList(),
) : ChallengeRemoteDataSource {
  val asChallenger = MutableStateFlow(mine)
  val asWitness = MutableStateFlow(witnessed)

  override suspend fun upsert(challenge: ChallengeEntity) = Unit

  override fun observe(challengeId: String): Flow<ChallengeEntity?> = MutableStateFlow(null)

  override fun observeForChallenger(userId: String): Flow<List<ChallengeEntity>> = asChallenger

  override fun observeWitnessed(userId: String): Flow<List<ChallengeEntity>> = asWitness
}

private class FakeHabitRemote(
  private val byChallenge: Map<String, List<HabitEntity>> = emptyMap(),
  private val failingChallengeId: String? = null,
) : HabitRemoteDataSource {
  override suspend fun upsertAll(habits: List<HabitEntity>) = Unit

  override fun observeForChallenge(challengeId: String): Flow<List<HabitEntity>> =
    if (challengeId == failingChallengeId) flow { throw HabitStreamUnavailable() }
    else MutableStateFlow(byChallenge[challengeId].orEmpty())
}

private class HabitStreamUnavailable : Exception("listener failed")

private class FakeCheckInRemote(private val byChallenge: Map<String, List<CheckInEntity>> = emptyMap()) : CheckInRemoteDataSource {
  override suspend fun upsert(checkIn: CheckInEntity) = Unit

  override fun observeForChallenge(challengeId: String): Flow<List<CheckInEntity>> =
    MutableStateFlow(byChallenge[challengeId].orEmpty())
}

private class FakeInteractionRemote(private val byChallenge: Map<String, List<InteractionEntity>> = emptyMap()) :
  InteractionRemoteDataSource {
  override suspend fun upsert(interaction: InteractionEntity) = Unit

  override fun observeForChallenge(challengeId: String): Flow<List<InteractionEntity>> =
    MutableStateFlow(byChallenge[challengeId].orEmpty())
}

/**
 * The pull half of the sync model.
 *
 * TECH_STACK.md §5 says Room "mirrors the subset of backend data relevant to the signed-in user
 * (their own challenge + the challenges they witness)". Only the push half existed: every screen
 * read local Room, and nothing ever wrote a remote challenge into it. The visible symptoms were a
 * witness permanently stuck on "Not watching anyone yet" even when correctly paired, and a
 * challenger losing their whole challenge on reinstall despite it sitting on the server.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RemoteMirrorTest {

  private val errorReporter = RecordingErrorReporter()

  private fun mirror(
    challengeDao: ChallengeDao = FakeChallengeDao(),
    habitDao: HabitDao = FakeHabitDao(),
    checkInDao: CheckInDao = FakeCheckInDao(),
    interactionDao: InteractionDao = FakeInteractionDao(),
    recapDao: RecapDao = FakeRecapDao(),
    challengeRemote: ChallengeRemoteDataSource = FakeChallengeRemote(),
    habitRemote: HabitRemoteDataSource = FakeHabitRemote(),
    checkInRemote: CheckInRemoteDataSource = FakeCheckInRemote(),
    interactionRemote: InteractionRemoteDataSource = FakeInteractionRemote(),
    recapRemote: RecapRemoteDataSource = FakeRecapRemote(),
  ) =
    RemoteMirrorImpl(
      challengeDao,
      habitDao,
      checkInDao,
      interactionDao,
      recapDao,
      challengeRemote,
      habitRemote,
      checkInRemote,
      interactionRemote,
      recapRemote,
      errorReporter,
    )

  @Test
  fun `a challenger's own challenge is pulled back out of the server`() = runTest {
    // The reinstall case: the server has the challenge, Room is empty, and nothing used to bridge
    // the two — so Today showed "No active challenge" for a challenge that plainly existed.
    val challengeDao = FakeChallengeDao()
    val remote = FakeChallengeRemote(mine = listOf(challenge("c1")))

    backgroundScope.launch { mirror(challengeDao = challengeDao, challengeRemote = remote).mirrorForUser("arun") }
    runCurrent()

    assertEquals(listOf("c1"), challengeDao.stored.keys.toList())
  }

  @Test
  fun `a challenge the user witnesses is pulled in too`() = runTest {
    // The witness case: correctly paired, named as the witness on an active challenge, and still
    // shown "Not watching anyone yet" because observeWitnessed only ever read local Room.
    val challengeDao = FakeChallengeDao()
    val remote = FakeChallengeRemote(witnessed = listOf(challenge("c9", challenger = "meera", witness = "bala")))

    backgroundScope.launch { mirror(challengeDao = challengeDao, challengeRemote = remote).mirrorForUser("bala") }
    runCurrent()

    assertEquals(listOf("c9"), challengeDao.stored.keys.toList())
  }

  @Test
  fun `both roles are mirrored at once, since a user can be challenger and witness`() = runTest {
    val challengeDao = FakeChallengeDao()
    val remote =
      FakeChallengeRemote(
        mine = listOf(challenge("mine", challenger = "arun")),
        witnessed = listOf(challenge("theirs", challenger = "meera", witness = "arun")),
      )

    backgroundScope.launch { mirror(challengeDao = challengeDao, challengeRemote = remote).mirrorForUser("arun") }
    runCurrent()

    assertEquals(setOf("mine", "theirs"), challengeDao.stored.keys)
  }

  @Test
  fun `a challenge returned by both queries is written once, not twice`() = runTest {
    // Nothing stops a user witnessing their own challenge in the data model, and a double write
    // would mean two Room upserts per remote emission for the rest of the session.
    val challengeDao = FakeChallengeDao()
    val both = challenge("c1", challenger = "arun", witness = "arun")
    val remote = FakeChallengeRemote(mine = listOf(both), witnessed = listOf(both))

    backgroundScope.launch { mirror(challengeDao = challengeDao, challengeRemote = remote).mirrorForUser("arun") }
    runCurrent()

    assertEquals(1, challengeDao.upsertCount)
  }

  @Test
  fun `each mirrored challenge brings its habits with it`() = runTest {
    val habitDao = FakeHabitDao()
    val habit = HabitEntity("h1", "c1", "Run 3km", "before 8am", null, null, 0, currentStreak = 4)

    backgroundScope.launch {
      mirror(
          habitDao = habitDao,
          challengeRemote = FakeChallengeRemote(mine = listOf(challenge("c1"))),
          habitRemote = FakeHabitRemote(mapOf("c1" to listOf(habit))),
        )
        .mirrorForUser("arun")
    }
    runCurrent()

    assertEquals(listOf(habit), habitDao.stored)
  }

  @Test
  fun `check-ins arrive marked as synced, because the server already has them`() = runTest {
    val checkInDao = FakeCheckInDao()
    val remoteCheckIn = CheckInEntity("ci1", "h1", "c1", 20_000L, done = true, checkedAt = 1L, clientIdempotencyKey = "ci1")

    backgroundScope.launch {
      mirror(
          checkInDao = checkInDao,
          challengeRemote = FakeChallengeRemote(mine = listOf(challenge("c1"))),
          checkInRemote = FakeCheckInRemote(mapOf("c1" to listOf(remoteCheckIn))),
        )
        .mirrorForUser("arun")
    }
    runCurrent()

    assertEquals(1, checkInDao.stored.size)
    assertTrue("a row that came from the server is by definition synced", checkInDao.stored.single().synced)
  }

  @Test
  fun `a check-in still waiting to upload is never overwritten by the server's older copy`() = runTest {
    // The user taps a habit offline; WorkManager still owes the server that write (PRD §6.6). If
    // the mirror wrote the server's stale row over it, the tap would visibly undo itself and the
    // queued write would then push the wrong value back up.
    val pending = CheckInEntity("ci1", "h1", "c1", 20_000L, done = true, checkedAt = 5L, clientIdempotencyKey = "ci1", synced = false)
    val serverCopy = pending.copy(done = false, checkedAt = null, synced = true)
    val checkInDao = FakeCheckInDao(unsynced = listOf(pending))

    backgroundScope.launch {
      mirror(
          checkInDao = checkInDao,
          challengeRemote = FakeChallengeRemote(mine = listOf(challenge("c1"))),
          checkInRemote = FakeCheckInRemote(mapOf("c1" to listOf(serverCopy))),
        )
        .mirrorForUser("arun")
    }
    runCurrent()

    assertTrue("the pending local tap must survive the mirror", checkInDao.stored.isEmpty())
  }

  @Test
  fun `a check-in for a different day than the pending one is still mirrored`() = runTest {
    // The guard is per habit-and-day, not "skip everything whenever anything is pending".
    val pending = CheckInEntity("ci1", "h1", "c1", 20_000L, done = true, checkedAt = 5L, clientIdempotencyKey = "ci1", synced = false)
    val yesterday = CheckInEntity("ci0", "h1", "c1", 19_999L, done = true, checkedAt = 1L, clientIdempotencyKey = "ci0")
    val checkInDao = FakeCheckInDao(unsynced = listOf(pending))

    backgroundScope.launch {
      mirror(
          checkInDao = checkInDao,
          challengeRemote = FakeChallengeRemote(mine = listOf(challenge("c1"))),
          checkInRemote = FakeCheckInRemote(mapOf("c1" to listOf(yesterday))),
        )
        .mirrorForUser("arun")
    }
    runCurrent()

    assertEquals(listOf("ci0"), checkInDao.stored.map { it.checkInId })
  }

  @Test
  fun `cheers and nudges are mirrored, so the challenger actually receives them`() = runTest {
    val interactionDao = FakeInteractionDao()
    val cheer = InteractionEntity("i1", "c1", "bala", "cheer", 20_000L, "Two down. The third one counts too.", 1L)

    backgroundScope.launch {
      mirror(
          interactionDao = interactionDao,
          challengeRemote = FakeChallengeRemote(mine = listOf(challenge("c1"))),
          interactionRemote = FakeInteractionRemote(mapOf("c1" to listOf(cheer))),
        )
        .mirrorForUser("arun")
    }
    runCurrent()

    assertEquals(listOf(cheer), interactionDao.stored)
  }

  @Test
  fun `weekly recaps are mirrored, so the Recap tab has something to show`() = runTest {
    // Recaps are written only by the weekly-recap Edge Function; before this nothing ever put one
    // on a device, so the Recap tab could only ever show its empty state.
    val recapDao = FakeRecapDao()
    val recap = RecapEntity("r1", "c1", 20_000L, 20_006L, 18, 21, 4, "[]", 1_700_000_000_000L)

    backgroundScope.launch {
      mirror(recapDao = recapDao, challengeRemote = FakeChallengeRemote(mine = listOf(challenge("c1"))), recapRemote = FakeRecapRemote(mapOf("c1" to listOf(recap))))
        .mirrorForUser("arun")
    }
    runCurrent()

    assertEquals(listOf(recap), recapDao.stored)
  }

  @Test
  fun `a challenge that appears later is picked up without restarting the mirror`() = runTest {
    // The challenger creates a challenge on their phone while the witness has the app open —
    // the witness's Watching screen has to fill in on its own.
    val challengeDao = FakeChallengeDao()
    val remote = FakeChallengeRemote()

    backgroundScope.launch { mirror(challengeDao = challengeDao, challengeRemote = remote).mirrorForUser("bala") }
    runCurrent()
    assertTrue(challengeDao.stored.isEmpty())

    remote.asWitness.value = listOf(challenge("c-late", challenger = "arun", witness = "bala"))
    runCurrent()

    assertEquals(listOf("c-late"), challengeDao.stored.keys.toList())
  }

  @Test
  fun `one challenge's broken listener is reported without taking the rest of the mirror down`() = runTest {
    // Structured concurrency would otherwise cancel every sibling listener: a single unreadable
    // challenge would silently stop the witness's other challenges from updating.
    val habitDao = FakeHabitDao()
    val goodHabit = HabitEntity("h2", "ok", "Read", null, null, null, 0, currentStreak = 1)

    backgroundScope.launch {
      mirror(
          habitDao = habitDao,
          challengeRemote =
            FakeChallengeRemote(mine = listOf(challenge("broken"), challenge("ok"))),
          habitRemote = FakeHabitRemote(mapOf("ok" to listOf(goodHabit)), failingChallengeId = "broken"),
        )
        .mirrorForUser("arun")
    }
    runCurrent()

    assertEquals(listOf(goodHabit), habitDao.stored)
    assertTrue("the failure should reach Sentry, not vanish", errorReporter.recorded.any { it is HabitStreamUnavailable })
  }

  @Test
  fun `shutting the mirror down is not reported as a crash`() = runTest {
    // runCatching would treat the CancellationException from a normal teardown as a failure and
    // page someone about it every time the user closes the app.
    val job =
      backgroundScope.launch {
        mirror(challengeRemote = FakeChallengeRemote(mine = listOf(challenge("c1")))).mirrorForUser("arun")
      }
    runCurrent()

    job.cancel()
    runCurrent()

    assertTrue("teardown is not an error", errorReporter.recorded.isEmpty())
  }

  @Test
  fun `a user with nothing to mirror simply stores nothing`() = runTest {
    val challengeDao = FakeChallengeDao()

    backgroundScope.launch { mirror(challengeDao = challengeDao).mirrorForUser("nobody") }
    runCurrent()

    assertTrue(challengeDao.stored.isEmpty())
  }
}
