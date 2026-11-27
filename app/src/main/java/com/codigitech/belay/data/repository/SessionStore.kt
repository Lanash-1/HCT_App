package com.codigitech.belay.data.repository

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Who is signed in, in Belay's terms: the account's Belay user id (not Catalyst's) and its email. */
data class StoredSession(val userId: String, val email: String)

/**
 * The signed-in Belay user, persisted across launches. The Catalyst SDK keeps its own OAuth session;
 * this keeps the id every table is keyed on, which the SDK doesn't know about (the `auth` function
 * mints it at sign-up). Readable synchronously because AuthRepository.currentUserId() is.
 */
interface SessionStore {
  val session: StateFlow<StoredSession?>

  fun save(session: StoredSession)

  fun clear()
}

@Singleton
class SharedPreferencesSessionStore @Inject constructor(@param:ApplicationContext context: Context) : SessionStore {

  private val prefs = context.getSharedPreferences("belay_session", Context.MODE_PRIVATE)
  private val state = MutableStateFlow(read())
  override val session: StateFlow<StoredSession?> = state.asStateFlow()

  private fun read(): StoredSession? {
    val userId = prefs.getString(KEY_USER_ID, null) ?: return null
    return StoredSession(userId, prefs.getString(KEY_EMAIL, null).orEmpty())
  }

  override fun save(session: StoredSession) {
    prefs.edit {
      putString(KEY_USER_ID, session.userId)
      putString(KEY_EMAIL, session.email)
    }
    state.value = session
  }

  override fun clear() {
    prefs.edit { clear() }
    state.value = null
  }

  private companion object {
    const val KEY_USER_ID = "user_id"
    const val KEY_EMAIL = "email"
  }
}
