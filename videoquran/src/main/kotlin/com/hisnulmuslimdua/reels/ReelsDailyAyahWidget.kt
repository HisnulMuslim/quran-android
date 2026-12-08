package com.hisnulmuslimdua.reels

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import java.util.Calendar
import java.util.concurrent.Executors

internal data class DailyAyahWidgetState(
  val sura: Int,
  val startAyah: Int,
  val endAyah: Int,
  val surahName: String,
  val reference: String,
  val arabic: String,
  val translation: String
)

/**
 * Home Screen "Daily Ayah" widget: today's verse with Arabic, translation, and one tap to watch
 * in For You. iOS: VQDailyAyahWidget.
 */
object ReelsDailyAyahWidget {
  const val ACTION_OPEN_DAILY_AYAH = "widget_open_daily_ayah"
  private const val REQUEST_OPEN = 4800
  private val HTML_TAG_REGEX = Regex("<[^>]+>")
  private val WHITESPACE_REGEX = Regex("\\s+")

  private val worker = Executors.newSingleThreadExecutor()

  internal fun computeState(context: Context, now: Calendar = Calendar.getInstance()): DailyAyahWidgetState {
    val feed = ReelsDailyVerseCatalog.loadCachedOrBundledFeed(context)
    val entry = ReelsDailyVerseCatalog.resolvePrimaryEntry(feed, now, fridayCardOn = ReelsFriday.isEnabled(context))
    val surahName = ReelsQuranRepository.loadSurahList(context)
      .firstOrNull { it.number == entry.sura }?.name ?: "Surah ${entry.sura}"
    val reference = if (entry.startAyah == entry.endAyah) {
      "${entry.sura}:${entry.startAyah}"
    } else {
      "${entry.sura}:${entry.startAyah}–${entry.endAyah}"
    }
    val verses = runCatching {
      ReelsQuranRepository.loadSurahVerses(
        context = context,
        sura = entry.sura,
        forceIncludeArabic = true,
        forceIncludeTranslation = true
      ).verses.filter { it.ayah in entry.startAyah..entry.endAyah }
    }.getOrDefault(emptyList())
    val arabic = verses.mapNotNull { it.arabicText?.trim()?.takeIf(String::isNotEmpty) }
      .joinToString(" ")
      .ifBlank { "فَإِنَّ مَعَ ٱلْعُسْرِ يُسْرًا" }
    val translation = verses.mapNotNull { verse ->
      verse.texts.firstOrNull()?.text
        ?.replace(HTML_TAG_REGEX, "")
        ?.replace(WHITESPACE_REGEX, " ")
        ?.trim()
        ?.takeIf(String::isNotEmpty)
    }.joinToString(" ")
    return DailyAyahWidgetState(
      sura = entry.sura,
      startAyah = entry.startAyah,
      endAyah = entry.endAyah,
      surahName = surahName,
      reference = reference,
      arabic = arabic,
      translation = translation
    )
  }

  fun requestUpdate(context: Context) {
    val appContext = context.applicationContext ?: context
    val manager = AppWidgetManager.getInstance(appContext) ?: return
    val ids = runCatching { manager.getAppWidgetIds(ComponentName(appContext, ReelsDailyAyahWidgetProvider::class.java)) }
      .getOrNull() ?: return
    if (ids.isEmpty()) return
    worker.execute {
      runCatching {
        val state = computeState(appContext)
        ids.forEach { id -> manager.updateAppWidget(id, buildViews(appContext, state, manager.getAppWidgetOptions(id))) }
      }
    }
  }

  fun requestPin(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
    val manager = AppWidgetManager.getInstance(context) ?: return false
    if (!manager.isRequestPinAppWidgetSupported) return false
    return runCatching {
      manager.requestPinAppWidget(ComponentName(context, ReelsDailyAyahWidgetProvider::class.java), null, null)
    }.getOrDefault(false)
  }

  private fun buildViews(context: Context, state: DailyAyahWidgetState, options: Bundle?): RemoteViews {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      return RemoteViews(
        mapOf(
          SizeF(110f, 100f) to views(context, state, ReelsTodayWidget.Size.SMALL),
          SizeF(250f, 100f) to views(context, state, ReelsTodayWidget.Size.MEDIUM),
          SizeF(250f, 220f) to views(context, state, ReelsTodayWidget.Size.LARGE)
        )
      )
    }
    val width = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH) ?: 0
    val height = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT) ?: 0
    val size = when {
      height >= 220 -> ReelsTodayWidget.Size.LARGE
      width >= 250 -> ReelsTodayWidget.Size.MEDIUM
      else -> ReelsTodayWidget.Size.SMALL
    }
    return views(context, state, size)
  }

  internal fun views(
    context: Context,
    state: DailyAyahWidgetState,
    size: ReelsTodayWidget.Size,
    theme: ReelsWidgetTheme = ReelsWidgetTheme.get(context)
  ): RemoteViews {
    val views = RemoteViews(context.packageName, R.layout.reels_widget_daily_ayah)
    ReelsWidgetTheming.apply(context, views, R.layout.reels_widget_daily_ayah, theme)
    val isSmall = size == ReelsTodayWidget.Size.SMALL
    views.setTextViewText(
      R.id.daily_ayah_ref,
      if (isSmall) state.reference else "${state.surahName} · ${state.reference}"
    )
    views.setTextViewText(R.id.daily_ayah_arabic, state.arabic)
    views.setInt(R.id.daily_ayah_arabic, "setMaxLines", if (isSmall) 3 else 2)
    val showTranslation = !isSmall && state.translation.isNotBlank()
    views.setViewVisibility(R.id.daily_ayah_translation, if (showTranslation) View.VISIBLE else View.GONE)
    if (showTranslation) {
      views.setTextViewText(R.id.daily_ayah_translation, state.translation)
      views.setInt(R.id.daily_ayah_translation, "setMaxLines", if (size == ReelsTodayWidget.Size.LARGE) 4 else 2)
    }
    views.setViewVisibility(R.id.daily_ayah_surah_small, if (isSmall) View.VISIBLE else View.INVISIBLE)
    if (isSmall) {
      views.setTextViewText(R.id.daily_ayah_surah_small, state.surahName)
    }
    views.setOnClickPendingIntent(R.id.widget_root, openIntent(context, state))
    return views
  }

  private fun openIntent(context: Context, state: DailyAyahWidgetState): PendingIntent {
    val intent = Intent(context, ReelsMainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
      putExtra(ReelsDailyNotificationManager.EXTRA_NOTIFICATION_ACTION, ACTION_OPEN_DAILY_AYAH)
      putExtra(ReelsDailyNotificationManager.EXTRA_SURA, state.sura)
      putExtra(ReelsDailyNotificationManager.EXTRA_START_AYAH, state.startAyah)
      putExtra(ReelsDailyNotificationManager.EXTRA_END_AYAH, state.endAyah)
    }
    return PendingIntent.getActivity(
      context, REQUEST_OPEN, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
  }
}

class ReelsDailyAyahWidgetProvider : AppWidgetProvider() {
  override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
    ReelsDailyAyahWidget.requestUpdate(context)
  }

  override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle?) {
    ReelsDailyAyahWidget.requestUpdate(context)
  }
}
