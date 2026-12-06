package com.hisnulmuslimdua.reels

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import com.google.firebase.messaging.FirebaseMessaging
import timber.log.Timber
import java.net.URI

/**
 * Firebase Cloud Messaging for Video Quran, after Kannada Quran's PushNotificationRouter.
 *
 * Campaigns are sent from the Firebase console (project com-quran-video) to the `all_users`
 * topic (release builds) or `debug_testers` (debug builds). Custom data `target` picks the
 * screen a tap opens; the keys are the same on iOS (VQPush).
 *
 * | target | keys | opens |
 * | home | — | Today |
 * | quran | — | Quran tab (surah index) |
 * | surah | surah, ayah | the reader at that ayah |
 * | preview | surah, ayah, end_ayah, qari_id, background_id | Video Mode on those ayahs |
 * | share_video / share_image | same as preview | the share studio |
 * | plan | — | Reading Plan (a new user lands on the plan survey) |
 * | prayer_times | — | Prayer Times |
 * | friday_kahf | — | Friday Al-Kahf |
 * | night | — | Night Recitation setup (before sleep, reminder) |
 * | protection | — | Morning & Evening Protection setup |
 * | ruqyah | — | Ruqyah |
 * | routine | — | a new routine of their own |
 * | journey | — | My Qur'an Journey |
 * | daily_verse | — | Settings, with the Daily Verse Reminder |
 * | message (eid, announcement) | title, message | an in-app message with Share |
 * | url | url (https only) | the browser |
 */
internal object ReelsPush {
  const val TOPIC_ALL_USERS = "all_users"
  const val TOPIC_DEBUG_TESTERS = "debug_testers"
  const val CHANNEL_ID = "reels_general_updates"

  const val KEY_TARGET = "target"
  const val KEY_SURAH = "surah"
  const val KEY_AYAH = "ayah"
  const val KEY_END_AYAH = "end_ayah"
  const val KEY_QARI_ID = "qari_id"
  const val KEY_BACKGROUND_ID = "background_id"
  const val KEY_URL = "url"
  const val KEY_TITLE = "title"
  const val KEY_MESSAGE = "message"
  const val KEY_BODY = "body"

  val ALL_KEYS = listOf(
    KEY_TARGET, KEY_SURAH, KEY_AYAH, KEY_END_AYAH, KEY_QARI_ID, KEY_BACKGROUND_ID,
    KEY_URL, KEY_TITLE, KEY_MESSAGE, KEY_BODY
  )

  // App-side actions for targets that have no notification action of their own.
  const val ACTION_HOME = "push_home"
  const val ACTION_QURAN = "push_quran"
  const val ACTION_MESSAGE = "push_message"
  const val ACTION_URL = "push_url"
  const val ACTION_NIGHT_SETUP = "push_night"
  const val ACTION_PROTECTION_SETUP = "push_protection"
  const val ACTION_RUQYAH = "push_ruqyah"
  const val ACTION_NEW_ROUTINE = "push_routine"
  const val ACTION_JOURNEY = "push_journey"
  const val ACTION_DAILY_VERSE = "push_daily_verse"

  // Extras carried with those actions.
  const val EXTRA_TITLE = "reels_push_title"
  const val EXTRA_MESSAGE = "reels_push_message"
  const val EXTRA_URL = "reels_push_url"

  fun initialize(context: Context) {
    ensureChannel(context)
    try {
      val messaging = FirebaseMessaging.getInstance()
      syncTopics(messaging)
      if (BuildConfig.DEBUG) {
        messaging.token.addOnSuccessListener { Timber.d("FCM token: %s", it) }
      }
    } catch (t: Throwable) {
      // No google-services.json (or -PdisableFirebase): pushes are simply off.
      Timber.w(t, "FirebaseMessaging not available")
    }
  }

  fun syncTopics(messaging: FirebaseMessaging = FirebaseMessaging.getInstance()) {
    try {
      val (subscribe, unsubscribe) = if (BuildConfig.DEBUG) {
        TOPIC_DEBUG_TESTERS to TOPIC_ALL_USERS
      } else {
        TOPIC_ALL_USERS to TOPIC_DEBUG_TESTERS
      }
      messaging.subscribeToTopic(subscribe)
        .addOnFailureListener { Timber.w(it, "FCM subscribe %s failed", subscribe) }
      messaging.unsubscribeFromTopic(unsubscribe)
        .addOnFailureListener { Timber.w(it, "FCM unsubscribe %s failed", unsubscribe) }
    } catch (t: Throwable) {
      Timber.w(t, "FCM topic sync failed")
    }
  }

  fun ensureChannel(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
    manager.createNotificationChannel(
      NotificationChannel(
        CHANNEL_ID,
        context.getString(R.string.reels_push_channel_name),
        NotificationManager.IMPORTANCE_DEFAULT
      ).apply { description = context.getString(R.string.reels_push_channel_desc) }
    )
  }

  /**
   * A push tap arrives with the raw custom data as extras (`target`, `surah`, …). Rewrites them,
   * in place, into the extras the app's notification routing already reads. Returns false when
   * the intent is not a push or the data is not valid.
   */
  fun translate(intent: Intent?): Boolean {
    intent ?: return false
    val target = intent.getStringExtra(KEY_TARGET)?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
      ?: return false
    fun str(key: String) = intent.getStringExtra(key)?.trim()?.takeIf { it.isNotEmpty() }
    fun int(key: String) = str(key)?.toIntOrNull()

    var sura = 1
    var startAyah = 1
    var endAyah = 1
    var qariId: Int? = null
    var backgroundId: String? = null
    val action: String = when (target) {
      "home" -> ACTION_HOME
      "quran" -> ACTION_QURAN
      "plan", "ramadan" -> ReelsTodayWidget.ACTION_OPEN_PLAN
      "prayer_times", "prayers" -> ReelsTodayWidget.ACTION_OPEN_PRAYER_TIMES
      "friday_kahf", "kahf" -> ReelsFriday.ACTION_FRIDAY_KAHF
      "night", "sleep" -> ACTION_NIGHT_SETUP
      "protection", "morning", "evening" -> ACTION_PROTECTION_SETUP
      "ruqyah" -> ACTION_RUQYAH
      "routine", "routines" -> ACTION_NEW_ROUTINE
      "journey", "journal" -> ACTION_JOURNEY
      "daily_verse", "reminder" -> ACTION_DAILY_VERSE
      "surah", "read" -> {
        sura = int(KEY_SURAH)?.takeIf { it in 1..114 } ?: return clear(intent)
        startAyah = int(KEY_AYAH)?.coerceAtLeast(1) ?: 1
        endAyah = startAyah
        ReelsDailyNotificationManager.ACTION_READ
      }
      "preview", "share_video", "share_image" -> {
        sura = str(KEY_SURAH)?.let { raw -> raw.toIntOrNull()?.takeIf { it in 1..114 } ?: return clear(intent) } ?: 1
        startAyah = int(KEY_AYAH)?.coerceAtLeast(1) ?: 1
        endAyah = int(KEY_END_AYAH)?.coerceAtLeast(startAyah) ?: startAyah
        qariId = int(KEY_QARI_ID)?.takeIf { it >= 0 }
        backgroundId = str(KEY_BACKGROUND_ID)
        when (target) {
          "share_video" -> ReelsDailyNotificationManager.ACTION_SHARE_VIDEO
          "share_image" -> ReelsDailyNotificationManager.ACTION_SHARE_IMAGE
          else -> ReelsDailyNotificationManager.ACTION_PREVIEW
        }
      }
      "message", "eid", "announcement" -> {
        val body = str(KEY_MESSAGE) ?: str(KEY_BODY) ?: return clear(intent)
        intent.putExtra(EXTRA_MESSAGE, body)
        str(KEY_TITLE)?.let { intent.putExtra(EXTRA_TITLE, it) }
        ACTION_MESSAGE
      }
      "url" -> {
        val url = str(KEY_URL)?.takeIf(::isSafeUrl) ?: return clear(intent)
        intent.putExtra(EXTRA_URL, url)
        ACTION_URL
      }
      else -> return clear(intent)
    }
    clear(intent)
    intent.putExtra(ReelsDailyNotificationManager.EXTRA_NOTIFICATION_ACTION, action)
    intent.putExtra(ReelsDailyNotificationManager.EXTRA_SURA, sura)
    intent.putExtra(ReelsDailyNotificationManager.EXTRA_START_AYAH, startAyah)
    intent.putExtra(ReelsDailyNotificationManager.EXTRA_END_AYAH, endAyah)
    qariId?.let { intent.putExtra(ReelsDailyNotificationManager.EXTRA_QARI_ID, it) }
    backgroundId?.let { intent.putExtra(ReelsDailyNotificationManager.EXTRA_BACKGROUND_ID, it) }
    return true
  }

  fun clearPushExtras(intent: Intent?) {
    intent ?: return
    intent.removeExtra(EXTRA_TITLE)
    intent.removeExtra(EXTRA_MESSAGE)
    intent.removeExtra(EXTRA_URL)
  }

  private fun clear(intent: Intent): Boolean {
    ALL_KEYS.forEach(intent::removeExtra)
    return false
  }

  private fun isSafeUrl(raw: String): Boolean = try {
    val uri = URI(raw)
    uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
  } catch (_: Exception) {
    false
  }
}
