package com.codigitech.belay.data.repository

import com.codigitech.belay.data.remote.AuthEndpoint
import com.codigitech.belay.data.remote.AuthToken
import com.codigitech.belay.data.remote.CatalystApi
import com.codigitech.belay.data.remote.CatalystApiException
import com.codigitech.belay.data.remote.CatalystSession
import com.codigitech.belay.domain.auth.SignupValidationError
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalystAuthRepositoryTest {

  private class FakeAuthEndpoint : AuthEndpoint {
    var failure: Exception? = null
    val calls = mutableListOf<Triple<String, String, String>>()

    override suspend fun signUp(email: String, password: String): AuthToken = respond("signup", email, password)

    override suspend fun logIn(email: String, password: String): AuthToken = respond("login", email, password)

    private fun respond(route: String, email: String, password: String): AuthToken {
      calls += Triple(route, email, password)
      failure?.let { throw it }
      return AuthToken(jwtToken = "jwt-for-$email", userId = "belay-user-1")
    }
  }

  private class FakeSession : CatalystSession {
    var signedInWith: String? = null
    var loginFailure: Exception? = null
    var signedOut = false

    override suspend fun signInWithCustomToken(jwtToken: String) {
      loginFailure?.let { throw it }
      signedInWith = jwtToken
    }

    override suspend fun accessToken(): String = "token"

    override fun isSignedIn(): Boolean = signedInWith != null && !signedOut

    override suspend fun signOut() {
      signedOut = true
    }
  }

  private class InMemorySessionStore : SessionStore {
    private val state = MutableStateFlow<StoredSession?>(null)
    override val session: StateFlow<StoredSession?> = state

    override fun save(session: StoredSession) {
      state.value = session
    }

    override fun clear() {
      state.value = null
    }
  }

  private class FakeApi : CatalystApi {
    val ops = mutableListOf<String>()
    var failure: Exception? = null

    override suspend fun call(op: String, args: JsonObject): JsonElement {
      ops += op
      failure?.let { throw it }
      return JsonNull
    }
  }

  private val endpoint = FakeAuthEndpoint()
  private val session = FakeSession()
  private val store = InMemorySessionStore()
  private val api = FakeApi()
  private var localResets = 0
  private val repository = CatalystAuthRepositoryImpl(endpoint, session, store, api) { localResets += 1 }

  @Test
  fun `an invalid form never reaches the server`() = runTest {
    val outcome = repository.signUp("not-an-email", "secret1")

    assertEquals(AuthOutcome.ValidationFailed(SignupValidationError.InvalidEmail), outcome)
    assertTrue(endpoint.calls.isEmpty())
  }

  @Test
  fun `signing up exchanges the custom token for a Catalyst session and remembers the Belay user`() = runTest {
    val outcome = repository.signUp("arun@example.com", "secret1")

    assertEquals(AuthOutcome.Success("belay-user-1"), outcome)
    assertEquals(listOf(Triple("signup", "arun@example.com", "secret1")), endpoint.calls)
    assertEquals("jwt-for-arun@example.com", session.signedInWith)
    assertEquals("belay-user-1", repository.currentUserId())
    assertEquals("arun@example.com", repository.currentUserEmail())
    assertEquals("belay-user-1", repository.observeCurrentUserId().first())
  }

  @Test
  fun `logging in goes to the login route`() = runTest {
    repository.logIn("arun@example.com", "secret1")

    assertEquals("login", endpoint.calls.single().first)
  }

  @Test
  fun `the server's own reason is shown when it refuses`() = runTest {
    endpoint.failure = CatalystApiException(409, "EMAIL_TAKEN", "An account with this email already exists.")

    val outcome = repository.signUp("arun@example.com", "secret1")

    assertEquals(AuthOutcome.Failure("An account with this email already exists."), outcome)
    assertNull(repository.currentUserId())
  }

  @Test
  fun `no network is explained as a connection problem`() = runTest {
    endpoint.failure = IOException("Unable to resolve host")

    assertEquals(AuthOutcome.Failure(AuthFailureMessages.UNREACHABLE), repository.logIn("arun@example.com", "secret1"))
  }

  @Test
  fun `if the SDK can't start the session, nobody is signed in`() = runTest {
    session.loginFailure = IllegalStateException("TOKEN_FETCH_ERROR")

    val outcome = repository.logIn("arun@example.com", "secret1")

    assertTrue(outcome is AuthOutcome.Failure)
    assertNull(repository.currentUserId())
  }

  @Test
  fun `logging out wipes local data, the SDK session and the remembered user`() = runTest {
    repository.logIn("arun@example.com", "secret1")

    repository.logOut()

    assertEquals(1, localResets)
    assertTrue(session.signedOut)
    assertNull(repository.currentUserId())
    assertNull(repository.observeCurrentUserId().first())
  }

  @Test
  fun `deleting the account asks the server first, then signs out`() = runTest {
    repository.logIn("arun@example.com", "secret1")

    val result = repository.deleteAccount()

    assertEquals(AccountDeletionResult.Success, result)
    assertEquals(listOf("account.delete"), api.ops)
    assertEquals(1, localResets)
    assertNull(repository.currentUserId())
  }

  @Test
  fun `a failed deletion leaves the user signed in and says so`() = runTest {
    repository.logIn("arun@example.com", "secret1")
    api.failure = CatalystApiException(500, "INTERNAL", "Something went wrong.")

    val result = repository.deleteAccount()

    assertEquals(AccountDeletionResult.Failure("Something went wrong."), result)
    assertEquals("belay-user-1", repository.currentUserId())
    assertEquals(0, localResets)
  }
}
