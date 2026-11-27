package com.codigitech.belay.data.remote

import java.io.IOException
import javax.inject.Inject
import javax.inject.Named
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

/**
 * The client side of the Catalyst `api` and `auth` functions (catalyst/functions, docs/TECH_STACK.md
 * §3). Every remote read/write is one POST to `api` with `{ op, args }`; the function resolves the
 * caller from the Catalyst session and enforces who may see what — there is no direct Data Store
 * access from the app at all.
 *
 * Calls go through the one OkHttp client from di/BackendModule.kt, so BackendHealth's interceptor
 * sees every response the backend sends.
 */
internal val BelayJson = Json {
  ignoreUnknownKeys = true
  encodeDefaults = true
}

/** The backend answered, and said no. Not an IOException: the server *was* reachable. */
class CatalystApiException(val status: Int, val code: String, override val message: String) : Exception(message) {
  val isUnauthenticated: Boolean
    get() = status == 401
}

/**
 * Turns one HTTP response into its payload or a [CatalystApiException]. [enveloped] responses (the
 * `api` function) carry the payload under `data`; the `auth` function returns its body directly.
 */
internal fun parseCatalystResponse(status: Int, body: String?, json: Json, enveloped: Boolean = true): JsonElement {
  val parsed = body?.let { runCatching { json.parseToJsonElement(it) }.getOrNull() }
  if (status in 200..299) {
    val obj = (parsed as? JsonObject) ?: throw CatalystApiException(status, "BAD_RESPONSE", "Belay's server sent an unreadable response.")
    return if (enveloped) obj["data"] ?: JsonNull else obj
  }
  val error = (parsed as? JsonObject)?.get("error") as? JsonObject
  val code = error?.get("code")?.jsonPrimitive?.content ?: "HTTP_$status"
  val message = error?.get("message")?.jsonPrimitive?.content ?: "Belay's server returned an error (HTTP $status)."
  throw CatalystApiException(status, code, message)
}

interface CatalystApi {
  /** Runs one `api` op and returns its `data` (JsonNull for ops that return nothing). */
  suspend fun call(op: String, args: JsonObject = JsonObject(emptyMap())): JsonElement
}

private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

class OkHttpCatalystApi
@Inject
constructor(
  private val client: OkHttpClient,
  @param:Named(CATALYST_FUNCTIONS_URL) private val functionsUrl: String,
  private val session: CatalystSession,
) : CatalystApi {

  override suspend fun call(op: String, args: JsonObject): JsonElement {
    // `ping` (the BackendHealth probe) is answered without a session; everything else needs one.
    val token = if (session.isSignedIn()) session.accessToken() else null
    val body = buildJsonObject {
      put("op", op)
      put("args", args)
    }
    val request =
      Request.Builder()
        .url("$functionsUrl/api/")
        .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
        .apply { if (token != null) header("Authorization", "Zoho-oauthtoken $token") }
        .build()
    return client.newCall(request).await { response -> parseCatalystResponse(response.code, response.body?.string(), BelayJson) }
  }
}

/** What the `auth` function hands back: a Catalyst custom token and Belay's own user id. */
@Serializable
data class AuthToken(@SerialName("jwt_token") val jwtToken: String, @SerialName("user_id") val userId: String)

/** Belay's email + password endpoints (catalyst/functions/auth) — public, called before a session exists. */
interface AuthEndpoint {
  suspend fun signUp(email: String, password: String): AuthToken

  suspend fun logIn(email: String, password: String): AuthToken
}

class OkHttpAuthEndpoint
@Inject
constructor(private val client: OkHttpClient, @param:Named(CATALYST_FUNCTIONS_URL) private val functionsUrl: String) : AuthEndpoint {

  override suspend fun signUp(email: String, password: String): AuthToken = post("signup", email, password)

  override suspend fun logIn(email: String, password: String): AuthToken = post("login", email, password)

  private suspend fun post(route: String, email: String, password: String): AuthToken {
    val body = buildJsonObject {
      put("email", email)
      put("password", password)
    }
    val request = Request.Builder().url("$functionsUrl/auth/$route").post(body.toString().toRequestBody(JSON_MEDIA_TYPE)).build()
    return client.newCall(request).await { response ->
      BelayJson.decodeFromJsonElement<AuthToken>(parseCatalystResponse(response.code, response.body?.string(), BelayJson, enveloped = false).jsonObject)
    }
  }
}

const val CATALYST_FUNCTIONS_URL = "catalystFunctionsUrl"

/** Suspends on an OkHttp call, cancelling it if the coroutine is cancelled. */
private suspend fun <T> Call.await(read: (Response) -> T): T = suspendCancellableCoroutine { continuation ->
  continuation.invokeOnCancellation { cancel() }
  enqueue(
    object : Callback {
      override fun onFailure(call: Call, e: IOException) {
        if (continuation.isActive) continuation.resumeWithException(e)
      }

      override fun onResponse(call: Call, response: Response) {
        val result = response.use { runCatching { read(it) } }
        if (continuation.isActive) result.fold(continuation::resume, continuation::resumeWithException)
      }
    }
  )
}
