package com.quran.labs.androidquran.push

import android.app.PendingIntent
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.quran.labs.androidquran.BuildConfig
import com.quran.labs.androidquran.QuranDataActivity
import com.quran.labs.androidquran.R
import com.quran.labs.androidquran.data.Constants
import com.quran.labs.androidquran.service.util.PermissionUtil
import timber.log.Timber

class QuranFirebaseMessagingService : FirebaseMessagingService() {

  override fun onNewToken(token: String) {
    super.onNewToken(token)
    if (BuildConfig.DEBUG) {
      Timber.d("FCM refreshed token: %s", token)
    }
    PushNotificationRouter.syncDefaultTopics()
  }

  override fun onMessageReceived(message: RemoteMessage) {
    super.onMessageReceived(message)

    val title = message.notification?.title?.takeIf { it.isNotBlank() }
      ?: message.data[PushNotificationRouter.KEY_TITLE]?.takeIf { it.isNotBlank() }
      ?: getString(R.string.app_name)
    val body = message.notification?.body?.takeIf { it.isNotBlank() }
      ?: message.data[PushNotificationRouter.KEY_MESSAGE]?.takeIf { it.isNotBlank() }
      ?: message.data[PushNotificationRouter.KEY_BODY]?.takeIf { it.isNotBlank() }
      ?: return

    PushNotificationRouter.ensureNotificationChannel(this)

    val launchIntent = Intent(this, QuranDataActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
      for (key in PushNotificationRouter.ALL_ROUTE_KEYS) {
        message.data[key]?.takeIf { it.isNotBlank() }?.let { putExtra(key, it) }
      }
      val normalizedTarget = message.data[PushNotificationRouter.KEY_TARGET]?.trim()?.lowercase()
      if (normalizedTarget in setOf(PushNotificationRouter.TARGET_MESSAGE, "eid", "announcement")) {
        if (!hasExtra(PushNotificationRouter.KEY_TITLE)) {
          putExtra(PushNotificationRouter.KEY_TITLE, title)
        }
        if (!hasExtra(PushNotificationRouter.KEY_MESSAGE) && !hasExtra(PushNotificationRouter.KEY_BODY)) {
          putExtra(PushNotificationRouter.KEY_MESSAGE, body)
        }
      }
    }

    val notificationId = Constants.NOTIFICATION_ID_PUSH_BASE +
      ((message.messageId?.hashCode() ?: System.currentTimeMillis().toInt()) and 0x7FFF)

    val pendingIntent = PendingIntent.getActivity(
      this,
      notificationId,
      launchIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    val notification = NotificationCompat.Builder(this, Constants.GENERAL_UPDATES_CHANNEL)
      .setSmallIcon(R.drawable.ic_notification)
      .setColor(ContextCompat.getColor(this, R.color.accent_color))
      .setContentTitle(title)
      .setContentText(body)
      .setStyle(NotificationCompat.BigTextStyle().bigText(body))
      .setAutoCancel(true)
      .setPriority(NotificationCompat.PRIORITY_DEFAULT)
      .setContentIntent(pendingIntent)
      .build()

    if (!PermissionUtil.havePostNotificationPermission(this)) {
      Timber.d("POST_NOTIFICATIONS not granted, skipping foreground FCM notification")
      return
    }

    try {
      NotificationManagerCompat.from(this).notify(notificationId, notification)
    } catch (se: SecurityException) {
      Timber.w(se, "Missing notification permission when posting FCM notification")
    }
  }
}
