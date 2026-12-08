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
import java.util.concurrent.Executors

/** A row of the Recitations widget (iOS VQWidgetSnapshot.Recitation). */
internal data class RecitationsWidgetRow(
  /** [ReelsRecitationsWidget.ID_NIGHT], [ReelsRecitationsWidget.ID_PROTECTION], [ReelsRecitationsWidget.ID_RUQYAH] or a My routines id. */
  val id: String,
  val title: String,
  /** "3 recitations · ~6 min". */
  val detail: String,
  val minutes: Int
)

/**
 * Home Screen "Recitations" widget (the Recitations card on Today): My routines first, then Before
 * Sleep, Morning & Evening and Ruqyah, each one tap from reciting along. Small shows the first; medium
 * lists three, large five. No clock in it: it is re-rendered whenever a routine changes.
 * iOS: VQRecitationsWidget.
 */
object ReelsRecitationsWidget {
  /** Plays a routine; the id travels in EXTRA_TAG (ReelsMainActivity). */
  const val ACTION_RECITE = "widget_recite"
  const val ID_NIGHT = "night"
  const val ID_PROTECTION = "protection"
  const val ID_RUQYAH = "ruqyah"

  private const val REQUEST_BASE = 4700
  private const val MEDIUM_ROWS = 3
  private const val LARGE_ROWS = 5

  private val worker = Executors.newSingleThreadExecutor()

  internal fun rows(context: Context): List<RecitationsWidgetRow> {
    fun count(n: Int) = context.resources.getQuantityString(R.plurals.reels_recitation_count, n, n)
    val custom = ReelsCustomRoutines.getAll(context).map {
      RecitationsWidgetRow(it.id, it.name, "${count(it.items.size)} · ~${it.minutes} min", it.minutes)
    }
    val night = ReelsNightRecitation.getSelectedItems(context)
    val nightMinutes = ReelsNightRecitation.totalApproxMinutes(night)
    val protection = ReelsProtection.getSelectedItems(context)
    val protectionMinutes = ReelsProtection.totalApproxMinutes(protection)
    val ruqyah = ReelsRuqyah.getEntries(context)
    val ruqyahMinutes = ReelsRuqyah.totalMinutes(context, ruqyah)
    return custom + listOf(
      RecitationsWidgetRow(
        ID_NIGHT, context.getString(R.string.reels_night_card_label), "${count(night.size)} · ~$nightMinutes min", nightMinutes
      ),
      RecitationsWidgetRow(
        ID_PROTECTION,
        context.getString(R.string.reels_protection_sheet_title),
        context.getString(
          R.string.reels_recitations_protection_subtitle,
          protection.joinToString(" & ") {
            context.getString(if (it == ProtectionItem.AYAT_AL_KURSI) R.string.reels_night_item_kursi else R.string.reels_ruqyah_the_quls)
          },
          protectionMinutes
        ),
        protectionMinutes
      ),
      RecitationsWidgetRow(
        ID_RUQYAH, context.getString(R.string.reels_ruqyah_title), "${count(ruqyah.size)} · ~$ruqyahMinutes min", ruqyahMinutes
      )
    )
  }

  // MARK: Updates

  /** Re-renders every placed widget off the main thread (no-op when none are placed). */
  fun requestUpdate(context: Context) {
    val appContext = context.applicationContext ?: context
    val manager = AppWidgetManager.getInstance(appContext) ?: return
    val ids = runCatching { manager.getAppWidgetIds(ComponentName(appContext, ReelsRecitationsWidgetProvider::class.java)) }
      .getOrNull() ?: return
    if (ids.isEmpty()) return
    worker.execute {
      runCatching {
        val rows = rows(appContext)
        ids.forEach { id -> manager.updateAppWidget(id, buildViews(appContext, rows, manager.getAppWidgetOptions(id))) }
      }
    }
  }

  /** Asks the launcher to place the widget (it shows its own confirmation). False when unsupported. */
  fun requestPin(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
    val manager = AppWidgetManager.getInstance(context) ?: return false
    if (!manager.isRequestPinAppWidgetSupported) return false
    return runCatching {
      manager.requestPinAppWidget(ComponentName(context, ReelsRecitationsWidgetProvider::class.java), null, null)
    }.getOrDefault(false)
  }

  // MARK: Views

  private fun buildViews(context: Context, rows: List<RecitationsWidgetRow>, options: Bundle?): RemoteViews {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      return RemoteViews(
        mapOf(
          SizeF(110f, 100f) to views(context, rows, ReelsTodayWidget.Size.SMALL),
          SizeF(250f, 100f) to views(context, rows, ReelsTodayWidget.Size.MEDIUM),
          // 2×3 and other tall, narrow sizes: the list, so several routines fit (not one in a tall box).
          SizeF(110f, 220f) to views(context, rows, ReelsTodayWidget.Size.LARGE),
          SizeF(250f, 250f) to views(context, rows, ReelsTodayWidget.Size.LARGE)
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
    return views(context, rows, size)
  }

  private val rowIds = listOf(
    RowIds(R.id.widget_row_0, R.id.widget_row_icon_0, R.id.widget_row_title_0, R.id.widget_row_detail_0),
    RowIds(R.id.widget_row_1, R.id.widget_row_icon_1, R.id.widget_row_title_1, R.id.widget_row_detail_1),
    RowIds(R.id.widget_row_2, R.id.widget_row_icon_2, R.id.widget_row_title_2, R.id.widget_row_detail_2),
    RowIds(R.id.widget_row_3, R.id.widget_row_icon_3, R.id.widget_row_title_3, R.id.widget_row_detail_3),
    RowIds(R.id.widget_row_4, R.id.widget_row_icon_4, R.id.widget_row_title_4, R.id.widget_row_detail_4)
  )

  private data class RowIds(val row: Int, val icon: Int, val title: Int, val detail: Int)

  internal fun views(
    context: Context,
    rows: List<RecitationsWidgetRow>,
    size: ReelsTodayWidget.Size,
    theme: ReelsWidgetTheme = ReelsWidgetTheme.get(context)
  ): RemoteViews {
    val layout = when (size) {
      ReelsTodayWidget.Size.SMALL -> R.layout.reels_widget_recitations_small
      ReelsTodayWidget.Size.MEDIUM -> R.layout.reels_widget_recitations_medium
      ReelsTodayWidget.Size.LARGE -> R.layout.reels_widget_recitations_large
    }
    val views = RemoteViews(context.packageName, layout)
    ReelsWidgetTheming.apply(context, views, layout, theme)
    if (size == ReelsTodayWidget.Size.SMALL) {
      val first = rows.firstOrNull() ?: return views
      views.setImageViewResource(R.id.widget_row_icon_0, icon(first.id))
      views.setTextViewText(R.id.widget_row_title_0, first.title)
      views.setTextViewText(R.id.widget_row_detail_0, first.detail)
      views.setOnClickPendingIntent(R.id.widget_root, reciteIntent(context, first.id, 0))
      return views
    }
    val limit = if (size == ReelsTodayWidget.Size.LARGE) LARGE_ROWS else MEDIUM_ROWS
    rowIds.take(limit).forEachIndexed { index, ids ->
      val row = rows.getOrNull(index)
      if (row == null) {
        views.setViewVisibility(ids.row, View.GONE)
        return@forEachIndexed
      }
      views.setViewVisibility(ids.row, View.VISIBLE)
      views.setImageViewResource(ids.icon, icon(row.id))
      if (size == ReelsTodayWidget.Size.LARGE) {
        views.setTextViewText(ids.title, row.title)
        views.setTextViewText(ids.detail, row.detail)
      } else {
        // Medium: one line a row, so three fit under the header.
        views.setTextViewText(ids.title, "${row.title}  ~${row.minutes} min")
      }
      views.setContentDescription(ids.row, context.getString(R.string.reels_recitations_play_cd, row.title))
      views.setOnClickPendingIntent(ids.row, reciteIntent(context, row.id, index))
    }
    if (size == ReelsTodayWidget.Size.LARGE) {
      val more = rows.size - limit
      views.setViewVisibility(R.id.widget_more, if (more > 0) View.VISIBLE else View.GONE)
      if (more > 0) views.setTextViewText(R.id.widget_more, context.getString(R.string.reels_recitations_widget_more, more))
    }
    return views
  }

  private fun icon(id: String): Int = when (id) {
    ID_NIGHT -> R.drawable.reels_widget_ic_night
    ID_PROTECTION -> R.drawable.reels_widget_ic_protection
    ID_RUQYAH -> R.drawable.reels_widget_ic_ruqyah
    else -> R.drawable.reels_widget_ic_routine
  }

  private fun reciteIntent(context: Context, id: String, index: Int): PendingIntent {
    val intent = Intent(context, ReelsMainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
      putExtra(ReelsDailyNotificationManager.EXTRA_NOTIFICATION_ACTION, ACTION_RECITE)
      // The request needs a valid surah; the routine is the tag.
      putExtra(ReelsDailyNotificationManager.EXTRA_SURA, 1)
      putExtra(ReelsDailyNotificationManager.EXTRA_START_AYAH, 1)
      putExtra(ReelsDailyNotificationManager.EXTRA_END_AYAH, 1)
      putExtra(ReelsDailyNotificationManager.EXTRA_TAG, id)
    }
    return PendingIntent.getActivity(
      context, REQUEST_BASE + index, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
  }
}

class ReelsRecitationsWidgetProvider : AppWidgetProvider() {
  override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
    ReelsRecitationsWidget.requestUpdate(context)
  }

  override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle?) {
    ReelsRecitationsWidget.requestUpdate(context)
  }
}
