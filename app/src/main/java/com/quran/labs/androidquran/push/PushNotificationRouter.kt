package com.quran.labs.androidquran.push

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import com.google.firebase.messaging.FirebaseMessaging
import com.quran.labs.androidquran.BuildConfig
import com.quran.labs.androidquran.R
import com.quran.labs.androidquran.data.Constants
import com.quran.labs.androidquran.util.NotificationChannelUtil
import timber.log.Timber
import java.net.URI

data class PushRoute(
  val target: String,
  val surah: Int? = null,
  val ayah: Int = 1,
  val endAyah: Int? = null,
  val juz: Int? = null,
  val page: Int? = null,
  val qariId: Int? = null,
  val backgroundId: String? = null,
  val url: String? = null,
  val title: String? = null,
  val message: String? = null
)

object PushNotificationRouter {
  const val TOPIC_ALL_USERS = "all_users"
  const val TOPIC_DEBUG_TESTERS = "debug_testers"

  const val KEY_TARGET = "target"
  const val KEY_SURAH = "surah"
  const val KEY_AYAH = "ayah"
  const val KEY_END_AYAH = "end_ayah"
  const val KEY_JUZ = "juz"
  const val KEY_PAGE = "page"
  const val KEY_QARI_ID = "qari_id"
  const val KEY_BACKGROUND_ID = "background_id"
  const val KEY_URL = "url"
  const val KEY_TITLE = "title"
  const val KEY_MESSAGE = "message"
  const val KEY_BODY = "body"

  val ALL_ROUTE_KEYS = listOf(
    KEY_TARGET,
    KEY_SURAH,
    KEY_AYAH,
    KEY_END_AYAH,
    KEY_JUZ,
    KEY_PAGE,
    KEY_QARI_ID,
    KEY_BACKGROUND_ID,
    KEY_URL,
    KEY_TITLE,
    KEY_MESSAGE,
    KEY_BODY
  )

  const val TARGET_TRANSLATIONS = "translations"
  const val TARGET_SURAH = "surah"
  const val TARGET_JUZ = "juz"
  const val TARGET_PAGE = "page"
  const val TARGET_AUDIO = "audio"
  const val TARGET_BOOKMARKS = "bookmarks"
  const val TARGET_SEARCH = "search"
  const val TARGET_SETTINGS = "settings"
  const val TARGET_SHARE_IMAGE = "share_image"
  const val TARGET_SHARE_VIDEO = "share_video"
  const val TARGET_MESSAGE = "message"
  const val TARGET_URL = "url"
  const val TARGET_HOME = "home"

  private const val MAX_MADANI_PAGES = 604

  fun parseRoute(data: Map<String, String>): PushRoute? {
    val target = data[KEY_TARGET]?.trim()?.lowercase().orEmpty()
    if (target.isEmpty()) return null

    return when (target) {
      TARGET_TRANSLATIONS,
      TARGET_AUDIO,
      TARGET_BOOKMARKS,
      TARGET_SEARCH,
      TARGET_SETTINGS,
      TARGET_HOME -> PushRoute(target = target)

      TARGET_SURAH -> {
        val surah = data[KEY_SURAH]?.trim()?.toIntOrNull()
        if (surah == null || surah !in Constants.SURA_FIRST..Constants.SURA_LAST) {
          return null
        }
        val ayah = data[KEY_AYAH]?.trim()?.toIntOrNull()?.coerceAtLeast(1) ?: 1
        PushRoute(target = TARGET_SURAH, surah = surah, ayah = ayah)
      }

      TARGET_JUZ -> {
        val juz = data[KEY_JUZ]?.trim()?.toIntOrNull()
        if (juz == null || juz !in 1..Constants.JUZ2_COUNT) {
          return null
        }
        PushRoute(target = TARGET_JUZ, juz = juz)
      }

      TARGET_PAGE -> {
        val page = data[KEY_PAGE]?.trim()?.toIntOrNull()
        if (page == null || page !in Constants.PAGES_FIRST..MAX_MADANI_PAGES) {
          return null
        }
        PushRoute(target = TARGET_PAGE, page = page)
      }

      TARGET_SHARE_IMAGE,
      TARGET_SHARE_VIDEO -> {
        val rawSurah = data[KEY_SURAH]?.trim()
        val surah = if (rawSurah.isNullOrEmpty()) {
          1
        } else {
          rawSurah.toIntOrNull()?.takeIf { it in Constants.SURA_FIRST..Constants.SURA_LAST }
            ?: return null
        }
        val ayah = data[KEY_AYAH]?.trim()?.toIntOrNull()?.coerceAtLeast(1) ?: 1
        val endAyah = data[KEY_END_AYAH]?.trim()?.toIntOrNull()?.coerceAtLeast(ayah) ?: ayah
        val qariId = data[KEY_QARI_ID]?.trim()?.toIntOrNull()?.takeIf { it >= 0 }
        val backgroundId = data[KEY_BACKGROUND_ID]?.trim()?.takeIf { it.isNotEmpty() }
        PushRoute(
          target = target,
          surah = surah,
          ayah = ayah,
          endAyah = endAyah,
          qariId = qariId,
          backgroundId = backgroundId
        )
      }

      TARGET_MESSAGE, "eid", "announcement" -> {
        val title = data[KEY_TITLE]?.trim()?.takeIf { it.isNotEmpty() }
        val body = (data[KEY_MESSAGE] ?: data[KEY_BODY])?.trim()?.takeIf { it.isNotEmpty() }
          ?: return null
        PushRoute(target = TARGET_MESSAGE, title = title, message = body)
      }

      TARGET_URL -> {
        val rawUrl = data[KEY_URL]?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val parsed = try {
          URI(rawUrl)
        } catch (_: Exception) {
          return null
        }
        val scheme = parsed.scheme?.lowercase()
        val host = parsed.host
        if (scheme != "https" || host.isNullOrBlank()) {
          return null
        }
        PushRoute(target = TARGET_URL, url = rawUrl)
      }

      else -> null
    }
  }

  fun parseRoute(extras: Bundle?): PushRoute? {
    if (extras == null) return null
    val map = buildMap {
      for (key in ALL_ROUTE_KEYS) {
        extras.getString(key)?.let { put(key, it) }
      }
    }
    return parseRoute(map)
  }

  fun copyRouteExtras(from: Intent?, to: Intent) {
    val extras = from?.extras ?: return
    for (key in ALL_ROUTE_KEYS) {
      extras.getString(key)?.takeIf { it.isNotBlank() }?.let {
        to.putExtra(key, it)
      }
    }
  }

  fun clearRouteExtras(intent: Intent?) {
    intent ?: return
    for (key in ALL_ROUTE_KEYS) {
      intent.removeExtra(key)
    }
  }

  fun ensureNotificationChannel(context: Context) {
    val notificationManager =
      context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
    NotificationChannelUtil.setupNotificationChannel(
      notificationManager = notificationManager,
      channelId = Constants.GENERAL_UPDATES_CHANNEL,
      channelName = context.getString(R.string.notification_channel_general),
      importance = NotificationManager.IMPORTANCE_DEFAULT
    )
  }

  fun syncDefaultTopics(messaging: FirebaseMessaging = FirebaseMessaging.getInstance()) {
    try {
      val (subscribeTopic, unsubscribeTopic) = if (BuildConfig.DEBUG) {
        TOPIC_DEBUG_TESTERS to TOPIC_ALL_USERS
      } else {
        TOPIC_ALL_USERS to TOPIC_DEBUG_TESTERS
      }
      messaging.subscribeToTopic(subscribeTopic)
        .addOnFailureListener { e ->
          Timber.w(e, "Failed to subscribe to FCM topic %s", subscribeTopic)
        }
      messaging.unsubscribeFromTopic(unsubscribeTopic)
        .addOnFailureListener { e ->
          Timber.w(e, "Failed to unsubscribe from FCM topic %s", unsubscribeTopic)
        }
    } catch (t: Throwable) {
      Timber.w(t, "Failed to sync FCM topics")
    }
  }

  fun initializeFirebaseMessaging() {
    try {
      val messaging = FirebaseMessaging.getInstance()
      syncDefaultTopics(messaging)

      if (BuildConfig.DEBUG) {
        messaging.token.addOnSuccessListener { token ->
          Timber.d("FCM token: %s", token)
        }
      }
    } catch (t: Throwable) {
      Timber.w(t, "FirebaseMessaging initialization skipped")
    }
  }
}
