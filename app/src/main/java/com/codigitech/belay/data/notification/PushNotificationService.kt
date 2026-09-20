package com.codigitech.belay.data.notification

/**
 * Provider-agnostic wrapper around FCM token access (CLAUDE.md: no `com.google.firebase.*`
 * import outside an `Impl` class, `BelayMessagingService` or a DI module). FCM is the one
 * Firebase service kept after the move to Supabase — push delivery only.
 */
interface PushNotificationService {
  /** This device's current push token, or null if the device can't get one (e.g. no Play Services). */
  suspend fun currentToken(): String?

  /** Drops this device's token entirely — used on sign-out so pushes stop reaching a signed-out device. */
  suspend fun deleteToken()
}
