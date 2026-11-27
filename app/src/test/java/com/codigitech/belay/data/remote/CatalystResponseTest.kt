package com.codigitech.belay.data.remote

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** The `api`/`auth` Catalyst functions' response contract (catalyst/shared/http.js). */
class CatalystResponseTest {

  @Test
  fun `a 200 from api yields what is under data`() {
    val data = parseCatalystResponse(200, """{"data":{"ok":true}}""", BelayJson)

    assertEquals(JsonPrimitive(true), data.jsonObject["ok"])
  }

  @Test
  fun `a 200 with null data is JsonNull, not an error`() {
    assertEquals(JsonNull, parseCatalystResponse(200, """{"data":null}""", BelayJson))
  }

  @Test
  fun `an unenveloped 200 (the auth function) yields the whole body`() {
    val body = parseCatalystResponse(200, """{"jwt_token":"t","user_id":"u"}""", BelayJson, enveloped = false)

    assertEquals(JsonPrimitive("u"), body.jsonObject["user_id"])
  }

  @Test
  fun `an error response surfaces the server's status, code and message`() {
    val error =
      assertThrows(CatalystApiException::class.java) {
        parseCatalystResponse(409, """{"error":{"code":"NUDGE_LIMIT","message":"Only one nudge per day."}}""", BelayJson)
      }

    assertEquals(409, error.status)
    assertEquals("NUDGE_LIMIT", error.code)
    assertEquals("Only one nudge per day.", error.message)
  }

  @Test
  fun `a non-JSON error page from the gateway still becomes a readable error`() {
    val error = assertThrows(CatalystApiException::class.java) { parseCatalystResponse(502, "<html>Bad Gateway</html>", BelayJson) }

    assertEquals(502, error.status)
    assertEquals("HTTP_502", error.code)
  }

  @Test
  fun `a 200 that isn't JSON is a bad response, not a silent null`() {
    val error = assertThrows(CatalystApiException::class.java) { parseCatalystResponse(200, "<html/>", BelayJson) }

    assertEquals("BAD_RESPONSE", error.code)
  }

  @Test
  fun `an expired session is recognisable`() {
    val error =
      assertThrows(CatalystApiException::class.java) {
        parseCatalystResponse(401, """{"error":{"code":"UNAUTHENTICATED","message":"Please sign in again."}}""", BelayJson)
      }

    assertEquals(true, error.isUnauthenticated)
  }
}
