package com.codigitech.belay.data.repository

import com.codigitech.belay.core.LocalDataReset
import com.codigitech.belay.data.remote.AuthEndpoint
import com.codigitech.belay.data.remote.AuthToken
import com.codigitech.belay.data.remote.CatalystApi
import com.codigitech.belay.data.remote.CatalystApiException
import com.codigitech.belay.data.remote.CatalystSession
import com.codigitech.belay.domain.auth.SignupValidationError
import com.codigitech.belay.domain.auth.validateSignup
import java.io.IOException
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** Belay's user id — minted by the `auth` function at sign-up (docs/DATA_MODEL.md `users.user_id`, TECH_STACK.md §10). */
sealed interface AuthOutcome {
  data class Success(val userId: String) : AuthOutcome

  data class ValidationFailed(val reason: SignupValidationError) : AuthOutcome

  data class Failure(val message: String) : AuthOutcome
}

/** PRD §6.3: in-app account deletion, required for Play Store release. */
sealed interface AccountDeletionResult {
  data object Success : AccountDeletionResult

  data class Failure(val message: String) : AccountDeletionResult
}

interface AuthRepository {
  suspend fun signUp(email: String, password: String): AuthOutcome

  suspend fun logIn(email: String, password: String): AuthOutcome

  fun currentUserId(): String?

  /**
   * The signed-in user's id as it changes, starting with the current value.
   *
   * A one-shot [currentUserId] read is not enough for anything that has to start *because* someone
   * signed in: on a cold start the session is set up before the login screen is even shown, so a
   * snapshot taken then is always null and never revisited.
   */
  fun observeCurrentUserId(): Flow<String?>

  fun currentUserEmail(): String?

  suspend fun logOut()

  /** Deletes the account and its data server-side (the `api` function's `account.delete`), then clears local state. */
  suspend fun deleteAccount(): AccountDeletionResult
}

/**
 * Email + password against Belay's own `auth` Catalyst function, which answers with a Catalyst custom
 * token; the SDK exchanges that for its session ("third-party authentication" — Catalyst's Android
 * SDK has no native email/password sign-in). There is no email confirmation step, so a sign-up is a
 * sign-in.
 */
class CatalystAuthRepositoryImpl
@Inject
constructor(
  private val endpoint: AuthEndpoint,
  private val session: CatalystSession,
  private val sessionStore: SessionStore,
  private val api: CatalystApi,
  private val localDataReset: LocalDataReset,
) : AuthRepository {

  override suspend fun signUp(email: String, password: String): AuthOutcome = authenticate(email, password, "Sign up failed") { e, p -> endpoint.signUp(e, p) }

  override suspend fun logIn(email: String, password: String): AuthOutcome = authenticate(email, password, "Log in failed") { e, p -> endpoint.logIn(e, p) }

  private suspend fun authenticate(
    email: String,
    password: String,
    fallback: String,
    request: suspend (String, String) -> AuthToken,
  ): AuthOutcome {
    validateSignup(email, password)?.let { return AuthOutcome.ValidationFailed(it) }
    val normalizedEmail = email.trim().lowercase()
    return try {
      val token = request(normalizedEmail, password)
      session.signInWithCustomToken(token.jwtToken)
      // Only once the SDK holds a session: a remembered user with no session would make every
      // `api` call fail with 401.
      sessionStore.save(StoredSession(token.userId, normalizedEmail))
      AuthOutcome.Success(token.userId)
    } catch (cancellation: CancellationException) {
      throw cancellation
    } catch (e: Exception) {
      AuthOutcome.Failure(authFailureMessage(e, fallback))
    }
  }

  override fun currentUserId(): String? = sessionStore.session.value?.userId

  override fun observeCurrentUserId(): Flow<String?> = sessionStore.session.map { it?.userId }.distinctUntilChanged()

  override fun currentUserEmail(): String? = sessionStore.session.value?.email

  override suspend fun logOut() {
    // Room otherwise keeps mirroring the previous account's data — the next person who signs in
    // on this device would see it until it's overwritten.
    withContext(Dispatchers.IO) { localDataReset.clearAll() }
    endSession()
  }

  override suspend fun deleteAccount(): AccountDeletionResult =
    try {
      // Server-side: every row that belongs to the account, its credentials and its Catalyst user.
      api.call("account.delete")
      withContext(Dispatchers.IO) { localDataReset.clearAll() }
      endSession()
      AccountDeletionResult.Success
    } catch (cancellation: CancellationException) {
      throw cancellation
    } catch (e: Exception) {
      AccountDeletionResult.Failure(authFailureMessage(e, "Couldn't delete account"))
    }

  /** Signed out locally even if the SDK's logout call fails (offline) — the user asked to leave. */
  private suspend fun endSession() {
    try {
      session.signOut()
    } catch (cancellation: CancellationException) {
      throw cancellation
    } catch (ignored: Exception) {
      // The SDK session is discarded on the next sign-in anyway.
    }
    sessionStore.clear()
  }
}

object AuthFailureMessages {
  const val UNREACHABLE = "Couldn't reach Belay's server. Check your connection and try again."
}

/**
 * Turns a failure into something a person can act on. A timeout or socket error is not an auth
 * error, and the HTTP client's own message (URL, millisecond budget) is for logs, not a login form;
 * a [CatalystApiException] carries the server's own user-facing reason.
 */
internal fun authFailureMessage(failure: Throwable, fallback: String): String =
  when (failure) {
    is IOException -> AuthFailureMessages.UNREACHABLE
    is CatalystApiException -> failure.message.ifBlank { fallback }
    else -> failure.message?.takeIf { it.isNotBlank() } ?: fallback
  }
