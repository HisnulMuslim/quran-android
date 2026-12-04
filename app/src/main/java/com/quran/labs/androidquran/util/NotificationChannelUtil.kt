package com.quran.labs.androidquran.util

import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build

object NotificationChannelUtil {

  @JvmOverloads
  fun setupNotificationChannel(
    notificationManager: NotificationManager,
    channelId: String,
    channelName: String,
    importance: Int = NotificationManager.IMPORTANCE_LOW
  ) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val notificationChannel = NotificationChannel(channelId, channelName, importance)
      if (notificationManager.getNotificationChannel(channelId) == null) {
        notificationManager.createNotificationChannel(notificationChannel)
      }
    }
  }
}
