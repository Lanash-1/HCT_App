package com.codigitech.belay

import com.codigitech.belay.data.local.entity.UserEntity
import com.codigitech.belay.data.repository.AuthOutcome
import com.codigitech.belay.data.repository.AuthRepository
import com.codigitech.belay.data.repository.PushTokenRepository
import com.codigitech.belay.data.repository.UserRepository
import com.codigitech.belay.data.sync.RemoteMirror
import com.codigitech.belay.testutil.MainDispatcherRule
import com.codigitech.belay.testutil.RecordingErrorReporter
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private class FakeAuthRepositoryForSession(userId: String? = "user-1") : AuthRepository {
  val signedIn = MutableStateFlow(userId)

  override suspend fun signUp(email: String, password: String): AuthOutcome = AuthOutcome.Success("unused")

  override suspend fun logIn(email: String, password: String): AuthOutcome = AuthOutcome.Success("unused")

  override fun currentUserId(): String? = signedIn.value

  override fun observeCurrentUserId(): Flow<String?> = signedIn

  override fun currentUserEmail(): String? = "arun@example.com"

  override suspend fun logOut() = Unit

  override suspend fun deleteAccount(): com.codigitech.belay.data.repository.AccountDeletionResult = error("not used")
}

private class FakeUserRepositoryForSession(private val user: MutableStateFlow<UserEntity?>) : UserRepository {
  val touched = mutableListOf<String>()

  override suspend fun ensureProfile(userId: String, displayName: String) = error("not used")

  override suspend fun setDefaultMode(userId: String, mode: String) = error("not used")

  override suspend fun setThemePref(userId: String, pref: String) = error("not used")

  override suspend fun setDailyReminderTime(userId: String, time: String?) = error("not used")

  override suspend fun setNudgeAllowed(userId: String, allowed: Boolean) = error("not used")

  override suspend fun touchLastSeen(userId: String) {
    touched.add(userId)
  }


  override suspend fun getProfile(userId: String): UserEntity? = user.value

  override fun observeLocalUser(userId: String): Flow<UserEntity?> = user
}

private class RecordingRemoteMirror : RemoteMirror {
  val mirrored = mutableListOf<String>()
  var cancelled = false

  override suspend fun mirrorForUser(userId: String) {
    mirrored.add(userId)
    // The real one never returns; suspend forever so the test sees the same shape.
    try {
      awaitCancellation()
    } finally {
      cancelled = true
    }
  }
}

private class FakeSessionPushTokenRepository : PushTokenRepository {
  val registered = mutableListOf<String>()

  override suspend fun register(userId: String) {
    registered.add(userId)
  }

  override suspend fun unregister(userId: String) = Unit
}

class AppSessionViewModelTest {

  @get:Rule val mainDispatcherRule = MainDispatcherRule()

  private val errorReporter = RecordingErrorReporter()
  private val pushTokenRepository = FakeSessionPushTokenRepository()
  private val remoteMirror = RecordingRemoteMirror()

  @Test
  fun `starts mirroring the server into Room for the signed-in user`() = runTest {
    // Nothing else pulls remote state down: without this the witness screens stay empty and a
    // reinstalled challenger never gets their own challenge back (TECH_STACK.md §5).
    AppSessionViewModel(
      errorReporter,
      pushTokenRepository,
      FakeAuthRepositoryForSession(),
      FakeUserRepositoryForSession(MutableStateFlow(null)),
      remoteMirror,
    )

    assertEquals(listOf("user-1"), remoteMirror.mirrored)
  }

  @Test
  fun `starts mirroring as soon as someone signs in, not only if they were already signed in`() = runTest {
    // The cold-start order: this ViewModel is created while the login screen is still being shown,
    // so at construction there is no user. Snapshotting `currentUserId()` there meant the mirror
    // never started for the whole first session after signing in — the witness screens stayed
    // empty and the tab bar kept the default challenger mode.
    val auth = FakeAuthRepositoryForSession(userId = null)
    AppSessionViewModel(
      errorReporter,
      pushTokenRepository,
      auth,
      FakeUserRepositoryForSession(MutableStateFlow(null)),
      remoteMirror,
    )
    assertTrue(remoteMirror.mirrored.isEmpty())

    auth.signedIn.value = "user-1"

    assertEquals(listOf("user-1"), remoteMirror.mirrored)
  }

  @Test
  fun `signing out stops the mirror rather than leaving it on the previous account`() = runTest {
    val auth = FakeAuthRepositoryForSession()
    AppSessionViewModel(
      errorReporter,
      pushTokenRepository,
      auth,
      FakeUserRepositoryForSession(MutableStateFlow(null)),
      remoteMirror,
    )
    assertEquals(listOf("user-1"), remoteMirror.mirrored)

    auth.signedIn.value = null

    assertTrue("the mirror's scope should be cancelled on sign-out", remoteMirror.cancelled)
  }

  @Test
  fun `does not mirror anything when nobody is signed in`() = runTest {
    AppSessionViewModel(
      errorReporter,
      pushTokenRepository,
      FakeAuthRepositoryForSession(userId = null),
      FakeUserRepositoryForSession(MutableStateFlow(null)),
      remoteMirror,
    )

    assertTrue(remoteMirror.mirrored.isEmpty())
  }

  @Test
  fun `isSignedIn follows the auth state, so the nav graph can fall back to Auth from anywhere`() = runTest {
    // Seen live: deleting the account from Profile signed the user out server-side, but the Profile
    // tab that would have navigated away was torn down first — the mode fell back to "challenger",
    // which rebuilt the tab set — so the app sat on an empty tab shell. Navigation to Auth has to
    // hang off the session itself, not off whichever screen happened to start the sign-out.
    val auth = FakeAuthRepositoryForSession()
    val vm =
      AppSessionViewModel(
        errorReporter,
        pushTokenRepository,
        auth,
        FakeUserRepositoryForSession(MutableStateFlow(null)),
        remoteMirror,
      )
    assertTrue(vm.uiState.value.isSignedIn)

    auth.signedIn.value = null

    assertFalse(vm.uiState.value.isSignedIn)
    assertFalse(vm.uiState.value.isLoading)
  }

  @Test
  fun `no signed-in user defaults to system theme and challenger mode`() = runTest {
    val vm = AppSessionViewModel(errorReporter, pushTokenRepository, FakeAuthRepositoryForSession(userId = null), FakeUserRepositoryForSession(MutableStateFlow(null)), remoteMirror)

    assertEquals("system", vm.uiState.value.themePref)
    assertEquals("challenger", vm.uiState.value.mode)
  }

  @Test
  fun `reflects the signed-in user's stored theme and mode`() = runTest {
    val user = UserEntity("user-1", "Arun", "AB12", "witness", "dark", null, true, createdAt = 0L)
    val vm = AppSessionViewModel(errorReporter, pushTokenRepository, FakeAuthRepositoryForSession(), FakeUserRepositoryForSession(MutableStateFlow(user)), remoteMirror)

    assertEquals("dark", vm.uiState.value.themePref)
    assertEquals("witness", vm.uiState.value.mode)
  }

  @Test
  fun `updates when the underlying user profile changes`() = runTest {
    val userFlow = MutableStateFlow<UserEntity?>(UserEntity("user-1", "Arun", "AB12", "challenger", "light", null, true, createdAt = 0L))
    val vm = AppSessionViewModel(errorReporter, pushTokenRepository, FakeAuthRepositoryForSession(), FakeUserRepositoryForSession(userFlow), remoteMirror)
    assertEquals("challenger", vm.uiState.value.mode)

    userFlow.value = userFlow.value?.copy(defaultMode = "witness")

    assertEquals("witness", vm.uiState.value.mode)
    assertFalse(vm.uiState.value.isLoading)
  }

  @Test
  fun `tags crash reports with the signed-in user, so a report can be traced to one account`() = runTest {
    AppSessionViewModel(errorReporter, pushTokenRepository, FakeAuthRepositoryForSession(userId = "user-1"), FakeUserRepositoryForSession(MutableStateFlow(null)), remoteMirror)

    assertEquals(listOf("user-1"), errorReporter.identified)
  }

  @Test
  fun `clears the crash-report user tag when nobody is signed in`() = runTest {
    AppSessionViewModel(errorReporter, pushTokenRepository, FakeAuthRepositoryForSession(userId = null), FakeUserRepositoryForSession(MutableStateFlow(null)), remoteMirror)

    assertEquals(listOf<String?>(null), errorReporter.identified)
  }

  @Test
  fun `an already-signed-in user re-registers for push on app start`() = runTest {
    // FCM rotates tokens while the app is closed; without a re-register at start, a returning
    // user quietly stops getting cheers and nudges.
    AppSessionViewModel(errorReporter, pushTokenRepository, FakeAuthRepositoryForSession(userId = "user-1"), FakeUserRepositoryForSession(MutableStateFlow(null)), remoteMirror)

    assertEquals(listOf("user-1"), pushTokenRepository.registered)
  }

  @Test
  fun `a signed-out start registers nothing`() = runTest {
    AppSessionViewModel(errorReporter, pushTokenRepository, FakeAuthRepositoryForSession(userId = null), FakeUserRepositoryForSession(MutableStateFlow(null)), remoteMirror)

    assertEquals(emptyList<String>(), pushTokenRepository.registered)
  }

  @Test
  fun `opening the app records the user as seen today, which is what witness-away is measured from`() = runTest {
    val userRepository = FakeUserRepositoryForSession(MutableStateFlow(null))

    AppSessionViewModel(errorReporter, pushTokenRepository, FakeAuthRepositoryForSession(userId = "user-1"), userRepository, remoteMirror)

    assertEquals(listOf("user-1"), userRepository.touched)
  }
}
