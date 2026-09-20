package com.codigitech.belay.data.repository

import com.codigitech.belay.core.LocalDataReset
import com.codigitech.belay.domain.auth.SignupValidationError
import com.codigitech.belay.domain.auth.validateSignup
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.exception.AuthRestException
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.functions.functions
import io.ktor.client.plugins.HttpRequestTimeoutException
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNot
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** The Supabase Auth user id (see docs/DATA_MODEL.md `users.user_id` and TECH_STACK.md §10). */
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

  /** Deletes the account and its data server-side (`supabase/functions/delete-account`), then clears local state. */
  suspend fun deleteAccount(): AccountDeletionResult
}

/**
 * Supabase Auth, email + password with email confirmation switched off in the project settings
 * (docs/SUPABASE_SETUP.md) — a sign-up is therefore a sign-in, exactly as the Firebase version was.
 */
class SupabaseAuthRepositoryImpl
@Inject
constructor(
  private val supabase: SupabaseClient,
  private val localDataReset: LocalDataReset,
) : AuthRepository {

  override suspend fun signUp(email: String, password: String): AuthOutcome {
    validateSignup(email, password)?.let { return AuthOutcome.ValidationFailed(it) }
    return try {
      supabase.auth.signUpWith(Email) {
        this.email = email
        this.password = password
      }
      // With confirmation disabled the sign-up lands a session straight away. If a project has
      // confirmation turned on after all, there is no session — say so rather than pretend.
      supabase.auth.currentUserOrNull()?.id?.let { AuthOutcome.Success(it) } ?: AuthOutcome.Failure(CONFIRMATION_REQUIRED)
    } catch (e: Exception) {
      AuthOutcome.Failure(e.userMessage("Sign up failed"))
    }
  }

  override suspend fun logIn(email: String, password: String): AuthOutcome {
    validateSignup(email, password)?.let { return AuthOutcome.ValidationFailed(it) }
    return try {
      supabase.auth.signInWith(Email) {
        this.email = email
        this.password = password
      }
      AuthOutcome.Success(supabase.auth.currentUserOrNull()?.id.orEmpty())
    } catch (e: Exception) {
      AuthOutcome.Failure(e.userMessage("Log in failed"))
    }
  }

  override fun currentUserId(): String? = supabase.auth.currentUserOrNull()?.id

  override fun observeCurrentUserId(): Flow<String?> =
    supabase.auth.sessionStatus
      // The stored session is still being loaded: neither "signed in" nor "signed out" yet, and
      // emitting null here would tear down a mirror that is about to be wanted.
      .filterNot { it is SessionStatus.Initializing }
      .map { status ->
        when (status) {
          is SessionStatus.Authenticated -> status.session.user?.id
          is SessionStatus.NotAuthenticated -> null
          // A failed token refresh (offline at launch) is not a sign-out: the session is kept and
          // retried, so whoever was signed in still is.
          else -> supabase.auth.currentUserOrNull()?.id
        }
      }
      .distinctUntilChanged()

  override fun currentUserEmail(): String? = supabase.auth.currentUserOrNull()?.email

  override suspend fun logOut() {
    // Room otherwise keeps mirroring the previous account's data — the next person who signs in
    // on this device would see it until it's overwritten.
    withContext(Dispatchers.IO) { localDataReset.clearAll() }
    supabase.auth.signOut()
  }

  override suspend fun deleteAccount(): AccountDeletionResult =
    try {
      // Deletes the auth user with the service role; every row that belongs to the account goes
      // with it through the foreign keys' on-delete rules (supabase/migrations, DATA_MODEL.md).
      supabase.functions.invoke("delete-account")
      withContext(Dispatchers.IO) { localDataReset.clearAll() }
      supabase.auth.signOut()
      AccountDeletionResult.Success
    } catch (e: Exception) {
      AccountDeletionResult.Failure(e.userMessage("Couldn't delete account"))
    }

  private fun Exception.userMessage(fallback: String): String =
    (this as? AuthRestException)?.errorDescription?.takeIf { it.isNotBlank() } ?: authFailureMessage(this, fallback)

  private companion object {
    const val CONFIRMATION_REQUIRED = "Check your inbox to confirm your email, then log in."
  }
}

object AuthFailureMessages {
  const val UNREACHABLE = "Couldn't reach Belay's server. Check your connection and try again."
}

/**
 * Turns a transport failure into something a person can act on. A timeout or socket error is not
 * an auth error, and Ktor's own message (URL, millisecond budget) is for logs, not a login form.
 */
internal fun authFailureMessage(failure: Throwable, fallback: String): String =
  when (failure) {
    is HttpRequestTimeoutException, is IOException -> AuthFailureMessages.UNREACHABLE
    else -> failure.message?.takeIf { it.isNotBlank() } ?: fallback
  }
