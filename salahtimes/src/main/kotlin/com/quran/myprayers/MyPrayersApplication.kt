package com.quran.myprayers

import android.app.Application
import com.quran.myprayers.notifications.PrayerNotificationScheduler

class MyPrayersApplication : Application() {
  override fun onCreate() {
    super.onCreate()
    PrayerNotificationScheduler.ensureChannels(this)
    PrayerNotificationScheduler.rescheduleAll(this)
  }
}
