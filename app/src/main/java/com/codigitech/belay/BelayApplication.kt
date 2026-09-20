package com.codigitech.belay

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.codigitech.belay.data.notification.HabitReminderReceiver
import com.codigitech.belay.data.notification.PushChannels
import com.codigitech.belay.data.notification.ReminderNotificationCopy
import dagger.hilt.android.HiltAndroidApp
import io.sentry.android.core.SentryAndroid

@HiltAndroidApp
class BelayApplication : Application() {
  override fun onCreate() {
    super.onCreate()
    // Crash reporting (docs/TECH_STACK.md §6a). Started by hand rather than by Sentry's manifest
    // auto-init so the DSN can come from the flavor's gitignored supabase.properties — and so a
    // checkout without one simply runs unreported instead of failing at start-up.
    if (BuildConfig.SENTRY_DSN.isNotBlank()) {
      SentryAndroid.init(this) { options ->
        options.dsn = BuildConfig.SENTRY_DSN
        options.environment = BuildConfig.FLAVOR
        options.isEnableAutoSessionTracking = true
      }
    }
    val channel =
      NotificationChannel(HabitReminderReceiver.CHANNEL_ID, ReminderNotificationCopy.CHANNEL_NAME, NotificationManager.IMPORTANCE_DEFAULT).apply {
        description = ReminderNotificationCopy.CHANNEL_DESCRIPTION
      }
    val notificationManager = getSystemService(NotificationManager::class.java)
    notificationManager.createNotificationChannel(channel)

    // One channel per push event type (docs/TECH_STACK.md §4). Created up front rather than on
    // first push: Android drops a notification whose channel doesn't exist yet, so the very first
    // cheer someone receives would otherwise never appear.
    PushChannels.all.forEach { pushChannel ->
      notificationManager.createNotificationChannel(
        NotificationChannel(pushChannel.id, pushChannel.displayName, NotificationManager.IMPORTANCE_DEFAULT).apply {
          description = pushChannel.description
        }
      )
    }
  }
}
