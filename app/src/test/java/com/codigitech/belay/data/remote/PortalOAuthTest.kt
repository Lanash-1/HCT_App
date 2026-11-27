package com.codigitech.belay.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Zoho Accounts (Catalyst customer portal) OAuth responses, as seen live on 2026-11-27:
 *  * remote auth: {"access_token","refresh_token","token_type":"Bearer","expires_in":3600}   (seconds)
 *  * refresh:     {"access_token","expires_in_sec":3600,"token_type":"Bearer","expires_in":3600000} (ms!)
 *  * failure:     {"error":"invalid_client"} / {"error":"invalid_code"} with HTTP 200
 */
class PortalOAuthTest {

  private val now = 1_000_000L

  @Test
  fun `the initial exchange gives both tokens, expiry in seconds`() {
    val tokens = parsePortalTokenResponse("""{"access_token":"a1","refresh_token":"r1","token_type":"Bearer","expires_in":3600}""", previousRefreshToken = null, nowMillis = now)

    assertEquals(PortalTokens(accessToken = "a1", refreshToken = "r1", expiresAtMillis = now + 3_600_000L), tokens)
  }

  @Test
  fun `a refresh keeps the existing refresh token and reads expires_in_sec, not the millisecond expires_in`() {
    val tokens =
      parsePortalTokenResponse("""{"access_token":"a2","expires_in_sec":3600,"token_type":"Bearer","expires_in":3600000}""", previousRefreshToken = "r1", nowMillis = now)

    assertEquals(PortalTokens(accessToken = "a2", refreshToken = "r1", expiresAtMillis = now + 3_600_000L), tokens)
  }

  @Test
  fun `an error body is an error even though the status was 200`() {
    val error = assertThrows(PortalAuthException::class.java) { parsePortalTokenResponse("""{"error":"invalid_code"}""", "r1", now) }

    assertEquals("invalid_code", error.code)
    assertTrue(error.sessionIsDead)
  }

  @Test
  fun `a transient-looking error does not end the session`() {
    val error = assertThrows(PortalAuthException::class.java) { parsePortalTokenResponse("""{"error":"general_error"}""", "r1", now) }

    assertFalse(error.sessionIsDead)
  }

  @Test
  fun `garbage is an error, not a crash`() {
    assertThrows(PortalAuthException::class.java) { parsePortalTokenResponse("<html>", "r1", now) }
  }

  @Test
  fun `no refresh token anywhere means there is no session to keep`() {
    assertThrows(PortalAuthException::class.java) { parsePortalTokenResponse("""{"access_token":"a","expires_in":3600}""", previousRefreshToken = null, nowMillis = now) }
  }

  @Test
  fun `an access token is reused until a minute before it expires`() {
    val tokens = PortalTokens("a", "r", expiresAtMillis = now + 120_000L)

    assertTrue(tokens.isFresh(now))
    assertTrue(tokens.isFresh(now + 59_000L))
    assertFalse(tokens.isFresh(now + 60_000L))
  }

  @Test
  fun `the SDK config file is read for the keys the portal OAuth needs`() {
    val config =
      parsePortalConfig(
        """
        clientID=1000.MOBILE
        JWTClientID=1000.JWT
        JWTClientSecret=s3cret
        portalID=50048196251
        AccountsPortalDomain=https://belay-1.development.catalystserverless.in
        oauthScopes=ZohoCatalyst.zcql.CREATE,ZohoCatalyst.functions.execute.CUSTOM
        """.trimIndent()
      )

    assertEquals(
      PortalConfig(
        accountsBaseUrl = "https://belay-1.development.catalystserverless.in",
        portalId = "50048196251",
        clientId = "1000.JWT",
        clientSecret = "s3cret",
        scopes = "ZohoCatalyst.zcql.CREATE,ZohoCatalyst.functions.execute.CUSTOM",
      ),
      config,
    )
    assertEquals("https://belay-1.development.catalystserverless.in/accounts/op/50048196251/oauth/v2", config?.oauthBaseUrl)
  }

  @Test
  fun `a config without the custom-login client is not usable`() {
    assertNull(parsePortalConfig("clientID=1000.MOBILE\nportalID=1\nAccountsPortalDomain=https://x\noauthScopes=a"))
  }
}
