package com.codigitech.belay.data.remote

import android.content.Context
import androidx.core.content.edit
import com.codigitech.belay.BuildConfig
import com.codigitech.belay.core.BelayClock
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.io.StringReader
import java.util.Properties
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

/**
 * The signed-in Catalyst session: an OAuth access token for `Authorization: Zoho-oauthtoken …` on
 * every `api` call (docs/TECH_STACK.md §10).
 *
 * Catalyst's "third-party authentication" is: the `auth` function mints a custom JWT, and the app
 * exchanges it at the project's Zoho Accounts portal for an access + refresh token. Belay does that
 * exchange itself over the shared OkHttp client instead of through the Catalyst Android SDK, which
 * was tried first and dropped (2026-11-27): SDK 3.0.4's `handleCustomLogin` crashes on a device's
 * first login (it reads the portal id from a not-yet-existing user), and its IAM library's exchange
 * failed with `general_error` while the identical request from curl succeeded. Doing it here is a
 * few dozen lines, removes two Zoho libraries (and Jetifier) from the app, and puts login traffic
 * behind the same BackendHealth interceptor as everything else.
 */
interface CatalystSession {
  /** Starts a session from a custom token minted by the `auth` function. */
  suspend fun signInWithCustomToken(jwtToken: String)

  /** A current access token, refreshed when within a minute of expiry. */
  suspend fun accessToken(): String

  fun isSignedIn(): Boolean

  suspend fun signOut()
}

/** What the portal OAuth needs, read from the Catalyst console's `app_configuration_*.properties`. */
data class PortalConfig(val accountsBaseUrl: String, val portalId: String, val clientId: String, val clientSecret: String, val scopes: String) {
  val oauthBaseUrl: String
    get() = "${accountsBaseUrl.trimEnd('/')}/accounts/op/$portalId/oauth/v2"
}

/**
 * Null unless the file has the custom-login ("JWT") client — the plain `clientID` belongs to
 * Catalyst's hosted login, which Belay doesn't use.
 */
fun parsePortalConfig(text: String): PortalConfig? {
  val properties = Properties().apply { load(StringReader(text)) }
  fun value(key: String) = properties.getProperty(key)?.trim()?.takeIf { it.isNotEmpty() }
  return PortalConfig(
    accountsBaseUrl = value("AccountsPortalDomain") ?: return null,
    portalId = value("portalID") ?: return null,
    clientId = value("JWTClientID") ?: return null,
    clientSecret = value("JWTClientSecret") ?: return null,
    scopes = value("oauthScopes") ?: return null,
  )
}

data class PortalTokens(val accessToken: String, val refreshToken: String, val expiresAtMillis: Long) {
  fun isFresh(nowMillis: Long): Boolean = expiresAtMillis - REFRESH_MARGIN_MILLIS > nowMillis

  private companion object {
    const val REFRESH_MARGIN_MILLIS = 60_000L
  }
}

/** The portal refused a token request. [sessionIsDead] when the refresh token itself is no good. */
class PortalAuthException(val code: String) : Exception("Couldn't start your Belay session ($code). Please try again.") {
  val sessionIsDead: Boolean
    get() = code in DEAD_SESSION_CODES

  private companion object {
    val DEAD_SESSION_CODES = setOf("invalid_code", "invalid_token")
  }
}

/**
 * Reads a token response. The portal answers errors with HTTP 200 and `{"error": …}`, and a refresh
 * response gives `expires_in` in *milliseconds* next to `expires_in_sec` — see PortalOAuthTest.
 */
fun parsePortalTokenResponse(body: String, previousRefreshToken: String?, nowMillis: Long): PortalTokens {
  val json = runCatching { BelayJson.parseToJsonElement(body) as JsonObject }.getOrNull() ?: throw PortalAuthException("bad_response")
  json["error"]?.jsonPrimitive?.contentOrNull?.let { throw PortalAuthException(it) }
  val accessToken = json["access_token"]?.jsonPrimitive?.contentOrNull ?: throw PortalAuthException("no_access_token")
  val refreshToken = json["refresh_token"]?.jsonPrimitive?.contentOrNull ?: previousRefreshToken ?: throw PortalAuthException("no_refresh_token")
  val expiresInSeconds = json["expires_in_sec"]?.jsonPrimitive?.longOrNull ?: json["expires_in"]?.jsonPrimitive?.longOrNull ?: DEFAULT_EXPIRY_SECONDS
  return PortalTokens(accessToken, refreshToken, nowMillis + expiresInSeconds * 1_000L)
}

private const val DEFAULT_EXPIRY_SECONDS = 3_600L

/** Persisted tokens. Private prefs, and the app sets allowBackup=false so they never leave the device. */
@Singleton
class PortalTokenStore @Inject constructor(@param:ApplicationContext context: Context) {
  private val prefs = context.getSharedPreferences("belay_oauth", Context.MODE_PRIVATE)

  fun load(): PortalTokens? {
    val access = prefs.getString(KEY_ACCESS, null) ?: return null
    val refresh = prefs.getString(KEY_REFRESH, null) ?: return null
    return PortalTokens(access, refresh, prefs.getLong(KEY_EXPIRES_AT, 0L))
  }

  fun save(tokens: PortalTokens) =
    prefs.edit {
      putString(KEY_ACCESS, tokens.accessToken)
      putString(KEY_REFRESH, tokens.refreshToken)
      putLong(KEY_EXPIRES_AT, tokens.expiresAtMillis)
    }

  fun clear() = prefs.edit { clear() }

  private companion object {
    const val KEY_ACCESS = "access_token"
    const val KEY_REFRESH = "refresh_token"
    const val KEY_EXPIRES_AT = "expires_at"
  }
}

/** The flavor's Catalyst config file, from assets; null when it isn't there (a fresh checkout). */
fun loadPortalConfig(context: Context): PortalConfig? =
  runCatching {
      val name = "app_configuration_${BuildConfig.CATALYST_ENVIRONMENT.lowercase()}.properties"
      context.assets.open(name).bufferedReader().use { parsePortalConfig(it.readText()) }
    }
    .getOrNull()

@Singleton
class PortalOAuthSession
@Inject
constructor(
  @param:ApplicationContext private val context: Context,
  private val client: OkHttpClient,
  private val store: PortalTokenStore,
  private val clock: BelayClock,
) : CatalystSession {

  private val config by lazy { loadPortalConfig(context) }
  private val refreshLock = Mutex()

  private fun requireConfig(): PortalConfig = config ?: throw PortalAuthException("not_configured")

  override suspend fun signInWithCustomToken(jwtToken: String) {
    val config = requireConfig()
    val form =
      FormBody.Builder()
        .add("scope", config.scopes)
        .add("client_id", config.clientId)
        .add("grant_type", "client_mobile_sso")
        .add("client_secret", config.clientSecret)
        .add("jwt_token", jwtToken)
        .build()
    val body = post("${config.oauthBaseUrl}/mobile/remote/auth", form)
    store.save(parsePortalTokenResponse(body, previousRefreshToken = null, nowMillis = clock.nowEpochMillis()))
  }

  override suspend fun accessToken(): String =
    refreshLock.withLock {
      val tokens = store.load() ?: throw sessionEnded()
      if (tokens.isFresh(clock.nowEpochMillis())) return@withLock tokens.accessToken
      val config = requireConfig()
      val form =
        FormBody.Builder()
          .add("grant_type", "refresh_token")
          .add("client_id", config.clientId)
          .add("client_secret", config.clientSecret)
          .add("refresh_token", tokens.refreshToken)
          .build()
      try {
        val refreshed = parsePortalTokenResponse(post("${config.oauthBaseUrl}/token", form), tokens.refreshToken, clock.nowEpochMillis())
        store.save(refreshed)
        refreshed.accessToken
      } catch (refused: PortalAuthException) {
        if (refused.sessionIsDead) {
          store.clear()
          throw sessionEnded()
        }
        throw refused
      }
    }

  override fun isSignedIn(): Boolean = store.load() != null

  override suspend fun signOut() {
    val tokens = store.load()
    store.clear()
    val config = config ?: return
    if (tokens != null) {
      // Best effort: an offline sign-out still signs out locally; the refresh token is then
      // orphaned on the server until it expires.
      runCatching { post("${config.oauthBaseUrl}/token/revoke", FormBody.Builder().add("token", tokens.refreshToken).build()) }
    }
  }

  private fun sessionEnded() = CatalystApiException(401, "UNAUTHENTICATED", "Please sign in again.")

  private suspend fun post(url: String, form: FormBody): String =
    client.newCall(Request.Builder().url(url).post(form).build()).awaitBody()
}

private suspend fun Call.awaitBody(): String = suspendCancellableCoroutine { continuation ->
  continuation.invokeOnCancellation { cancel() }
  enqueue(
    object : Callback {
      override fun onFailure(call: Call, e: IOException) {
        if (continuation.isActive) continuation.resumeWithException(e)
      }

      override fun onResponse(call: Call, response: Response) {
        val body = response.use { it.body?.string().orEmpty() }
        if (continuation.isActive) continuation.resume(body)
      }
    }
  )
}
