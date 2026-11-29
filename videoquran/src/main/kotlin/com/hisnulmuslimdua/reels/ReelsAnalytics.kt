package com.hisnulmuslimdua.reels

import android.content.Context
import android.os.Bundle
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.quran.mobile.feature.sharestudio.VideoExportEvent

/**
 * Privacy-first wrapper around Firebase Analytics & Crashlytics for `:videoquran`.
 * Disables collection in debug builds, never uses Advertising ID, and never logs personal
 * Reading Journal data, search queries, or custom Closing Du'a names.
 */
object ReelsAnalytics {

  @Volatile
  private var collectionEnabled = false

  fun initialize(context: Context) {
    val appCtx = context.applicationContext ?: context
    if (BuildConfig.DEBUG) {
      collectionEnabled = false
      runCatching { FirebaseCrashlytics.getInstance().isCrashlyticsCollectionEnabled = false }
      runCatching { FirebaseAnalytics.getInstance(appCtx).setAnalyticsCollectionEnabled(false) }
      return
    }
    collectionEnabled = true
    runCatching { FirebaseCrashlytics.getInstance().isCrashlyticsCollectionEnabled = true }
    runCatching { FirebaseAnalytics.getInstance(appCtx).setAnalyticsCollectionEnabled(true) }
  }

  fun logEvent(
    context: Context,
    name: String,
    params: Map<String, String> = emptyMap()
  ) {
    if (BuildConfig.DEBUG || !collectionEnabled) return
    val appCtx = context.applicationContext ?: context
    runCatching {
      val bundle = Bundle().apply {
        params.forEach { (k, v) -> putString(k, v.take(100)) }
      }
      FirebaseAnalytics.getInstance(appCtx).logEvent(name, bundle)
    }
  }

  fun logVideoExportEvent(context: Context, event: VideoExportEvent) {
    if (BuildConfig.DEBUG || !collectionEnabled) return
    when (event) {
      is VideoExportEvent.Completed -> logEvent(
        context = context,
        name = "video_export_completed",
        params = mapOf(
          "action" to event.action.name.lowercase(),
          "source_tag" to event.sourceTag,
          "was_backgrounded" to event.wasBackgrounded.toString(),
          "saved_to_photos" to event.savedToPhotos.toString()
        )
      )

      is VideoExportEvent.Failed -> {
        logEvent(
          context = context,
          name = "video_export_failed",
          params = mapOf(
            "action" to event.action.name.lowercase(),
            "source_tag" to event.sourceTag,
            "was_backgrounded" to event.wasBackgrounded.toString()
          )
        )
        runCatching {
          FirebaseCrashlytics.getInstance().recordException(
            RuntimeException("VideoExportFailed: ${event.message.take(120)}")
          )
        }
      }

      is VideoExportEvent.Cancelled -> logEvent(
        context = context,
        name = "video_export_cancelled",
        params = mapOf(
          "source_tag" to event.sourceTag,
          "was_backgrounded" to event.wasBackgrounded.toString()
        )
      )
    }
  }

  fun logTabSelected(context: Context, tabName: String) {
    logEvent(context, "home_tab_selected", mapOf("tab" to tabName))
  }

  fun logDailyReminderToggled(context: Context, enabled: Boolean) {
    logEvent(context, "daily_reminder_toggled", mapOf("enabled" to enabled.toString()))
  }

  fun logNotificationOpened(context: Context, action: String) {
    logEvent(context, "notification_opened", mapOf("action" to action))
  }
}
