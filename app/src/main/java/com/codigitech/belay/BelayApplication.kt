package com.codigitech.belay

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.codigitech.belay.data.notification.HabitReminderReceiver
import com.codigitech.belay.data.notification.PushChannels
import com.codigitech.belay.data.notification.ReminderNotificationCopy
import com.codigitech.belay.data.remote.SyncSignal
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import dagger.hilt.android.HiltAndroidApp
import io.sentry.android.core.SentryAndroid
import javax.inject.Inject

@HiltAndroidApp
class BelayApplication : Application() {

  @Inject lateinit var syncSignal: SyncSignal

  override fun onCreate() {
    super.onCreate()
    // Coming back to the app is a moment the other member may have changed something while no push
    // got through — re-fetch (the Realtime replacement, data/remote/CatalystLiveQuery.kt).
    ProcessLifecycleOwner.get().lifecycle.addObserver(
      object : DefaultLifecycleObserver {
        override fun onStart(owner: LifecycleOwner) = syncSignal.request()
      }
    )

    // Crash reporting (docs/TECH_STACK.md §6a). Started by hand rather than by Sentry's manifest
    // auto-init so the DSN can come from the flavor's gitignored catalyst.properties — and so a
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
