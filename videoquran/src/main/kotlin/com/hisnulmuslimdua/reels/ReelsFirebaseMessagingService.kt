package com.hisnulmuslimdua.reels

import android.app.PendingIntent
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import timber.log.Timber

/**
 * Pushes that arrive while the app is open (Android only shows console notifications by itself
 * when the app is in the background). The tap carries the custom data to ReelsMainActivity,
 * where ReelsPush.translate routes it, exactly like a background tap.
 */
class ReelsFirebaseMessagingService : FirebaseMessagingService() {

  override fun onNewToken(token: String) {
    super.onNewToken(token)
    if (BuildConfig.DEBUG) Timber.d("FCM refreshed token: %s", token)
    ReelsPush.syncTopics()
  }

  override fun onMessageReceived(message: RemoteMessage) {
    super.onMessageReceived(message)
    val data = message.data
    val title = message.notification?.title?.takeIf { it.isNotBlank() }
      ?: data[ReelsPush.KEY_TITLE]?.takeIf { it.isNotBlank() }
      ?: getString(R.string.app_name)
    val body = message.notification?.body?.takeIf { it.isNotBlank() }
      ?: data[ReelsPush.KEY_MESSAGE]?.takeIf { it.isNotBlank() }
      ?: data[ReelsPush.KEY_BODY]?.takeIf { it.isNotBlank() }
      ?: return

    ReelsPush.ensureChannel(this)
    val launch = Intent(this, ReelsMainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
      for (key in ReelsPush.ALL_KEYS) {
        data[key]?.takeIf { it.isNotBlank() }?.let { putExtra(key, it) }
      }
      // An in-app message shows the notification's own title and text when the data has none.
      val target = data[ReelsPush.KEY_TARGET]?.trim()?.lowercase()
      if (target in setOf("message", "eid", "announcement")) {
        if (!hasExtra(ReelsPush.KEY_TITLE)) putExtra(ReelsPush.KEY_TITLE, title)
        if (!hasExtra(ReelsPush.KEY_MESSAGE) && !hasExtra(ReelsPush.KEY_BODY)) putExtra(ReelsPush.KEY_MESSAGE, body)
      }
    }
    val id = PUSH_NOTIFICATION_BASE + ((message.messageId?.hashCode() ?: System.currentTimeMillis().toInt()) and 0x7FFF)
    val pending = PendingIntent.getActivity(
      this, id, launch, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    val notification = NotificationCompat.Builder(this, ReelsPush.CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_notif_daily_verse)
      .setColor(0xFF032B23.toInt())
      .setContentTitle(title)
      .setContentText(body)
      .setStyle(NotificationCompat.BigTextStyle().bigText(body))
      .setAutoCancel(true)
      .setContentIntent(pending)
      .build()
    try {
      if (NotificationManagerCompat.from(this).areNotificationsEnabled()) {
        NotificationManagerCompat.from(this).notify(id, notification)
      }
    } catch (se: SecurityException) {
      Timber.w(se, "No notification permission for push")
    }
  }

  private companion object {
    const val PUSH_NOTIFICATION_BASE = 0x5A000
  }
}
