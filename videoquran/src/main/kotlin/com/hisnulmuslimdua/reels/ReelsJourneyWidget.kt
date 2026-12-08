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
import com.quran.mobile.feature.sharestudio.RecitationMilestoneTracker
import java.util.Calendar
import java.util.concurrent.Executors

internal data class JourneyWidgetState(
  val totalDays: Int,
  val todayMinutes: Int,
  val dailyGoalMinutes: Int,
  val totalMinutes: Int,
  val week: List<ReelsQuranDays.WeekDay>,
  val surahsCount: Int,
  val milestoneLine: String?,
  val khatmahCompletedPages: Int? = null,
  val khatmahTotalPages: Int = ReelsKhatmahPlanEngine.TOTAL_MUSHAF_PAGES,
  val khatmahJuz: Int? = null
)

/**
 * Home Screen "My Qur'an Journey" widget: days with the Qur'an, 7-day activity dots,
 * today's reading goal, and next milestone. iOS: VQJourneyWidget.
 */
object ReelsJourneyWidget {
  const val ACTION_OPEN_JOURNEY = "widget_open_journey"
  private const val REQUEST_OPEN = 4900

  private val worker = Executors.newSingleThreadExecutor()
  private val dayViewIds = listOf(
    R.id.journey_day_0, R.id.journey_day_1, R.id.journey_day_2, R.id.journey_day_3,
    R.id.journey_day_4, R.id.journey_day_5, R.id.journey_day_6
  )

  internal fun computeState(context: Context, now: Calendar = Calendar.getInstance()): JourneyWidgetState {
    val totalDays = ReelsQuranDays.totalDays(context)
    val week = ReelsQuranDays.week(context)
    val snapshot = RecitationMilestoneTracker.currentJournalSnapshot(context)
    val surahsCount = ReelsQuranDays.surahs(context, 7).size
    val plan = ReelsKhatmahStore.getState(context)
    val daySnapshot = if (plan.isActive && !plan.isPaused) {
      ReelsKhatmahStore.buildSnapshot(
        context,
        { page ->
          val sura = ReelsQuranRepository.quranInfo.getSuraOnPage(page)
          ReelsQuranRepository.loadSurahList(context).firstOrNull { it.number == sura }?.name ?: "Surah $sura"
        },
        now
      )
    } else {
      null
    }
    return JourneyWidgetState(
      totalDays = totalDays,
      todayMinutes = snapshot.todaySeconds / 60,
      dailyGoalMinutes = snapshot.dailyGoalMinutes,
      totalMinutes = snapshot.totalActiveSeconds / 60,
      week = week,
      surahsCount = surahsCount,
      milestoneLine = daySnapshot?.let { ReelsMilestones.line(it) },
      khatmahCompletedPages = daySnapshot?.completedPagesTotal,
      khatmahTotalPages = daySnapshot?.totalPages ?: ReelsKhatmahPlanEngine.TOTAL_MUSHAF_PAGES,
      khatmahJuz = daySnapshot?.currentJuz
    )
  }

  fun requestUpdate(context: Context) {
    val appContext = context.applicationContext ?: context
    val manager = AppWidgetManager.getInstance(appContext) ?: return
    val ids = runCatching { manager.getAppWidgetIds(ComponentName(appContext, ReelsJourneyWidgetProvider::class.java)) }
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
      manager.requestPinAppWidget(ComponentName(context, ReelsJourneyWidgetProvider::class.java), null, null)
    }.getOrDefault(false)
  }

  private fun buildViews(context: Context, state: JourneyWidgetState, options: Bundle?): RemoteViews {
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
    state: JourneyWidgetState,
    size: ReelsTodayWidget.Size,
    theme: ReelsWidgetTheme = ReelsWidgetTheme.get(context)
  ): RemoteViews {
    val views = RemoteViews(context.packageName, R.layout.reels_widget_journey)
    ReelsWidgetTheming.apply(context, views, R.layout.reels_widget_journey, theme)
    val isSmall = size == ReelsTodayWidget.Size.SMALL
    val goalReached = state.dailyGoalMinutes > 0 && state.todayMinutes >= state.dailyGoalMinutes
    val goalPct = if (state.dailyGoalMinutes > 0) {
      ((state.todayMinutes * 100) / state.dailyGoalMinutes).coerceIn(0, 100)
    } else 0
    val goalBadgeText = if (goalReached) "✓ Goal reached" else "${state.todayMinutes}m / ${state.dailyGoalMinutes}m"
    views.setTextViewText(R.id.journey_label, if (isSmall) "JOURNEY" else context.getString(R.string.reels_journey_widget_label))
    views.setViewVisibility(R.id.journey_goal_top, if (isSmall) View.GONE else View.VISIBLE)
    views.setTextViewText(R.id.journey_goal_top, goalBadgeText)
    views.setTextColor(
      R.id.journey_goal_top,
      ReelsWidgetTheming.color(theme, if (goalReached) 0xFFE8C987.toInt() else 0xFF6FD3B8.toInt())
    )
    views.setTextViewText(R.id.journey_days_count, state.totalDays.toString())
    views.setTextViewText(
      R.id.journey_days_label,
      if (state.totalDays == 1) "day with the Qur’an" else "days with the Qur’an"
    )
    val totalTimeLabel = if (state.totalMinutes > 0) {
      val h = state.totalMinutes / 60
      val m = state.totalMinutes % 60
      if (h > 0) (if (m > 0) "${h}h ${m}m total" else "${h}h total") else "${m}m total"
    } else null
    val secondaryStat = totalTimeLabel ?: if (state.surahsCount > 0) "${state.surahsCount} surahs" else null
    val showSecondary = !isSmall && secondaryStat != null
    views.setViewVisibility(R.id.journey_surahs, if (showSecondary) View.VISIBLE else View.GONE)
    if (showSecondary) {
      views.setTextViewText(R.id.journey_surahs, secondaryStat)
    }
    val khatmahDone = state.khatmahCompletedPages
    val hasKhatmah = khatmahDone != null && state.khatmahTotalPages > 0
    val barPct = if (hasKhatmah) {
      ((khatmahDone!! * 100) / state.khatmahTotalPages).coerceIn(0, 100)
    } else {
      goalPct
    }
    views.setViewVisibility(R.id.journey_path_row, if (!isSmall && hasKhatmah) View.VISIBLE else View.GONE)
    if (!isSmall && hasKhatmah) {
      val juzPrefix = state.khatmahJuz?.let { "Juz’ $it · " }.orEmpty()
      views.setTextViewText(R.id.journey_path_label, "$juzPrefix$khatmahDone / ${state.khatmahTotalPages} pages")
      views.setTextViewText(R.id.journey_path_pct, "$barPct%")
    }
    views.setProgressBar(R.id.journey_goal_progress, 100, barPct, false)

    dayViewIds.forEachIndexed { index, viewId ->
      val day = state.week.getOrNull(index)
      val counts = day?.counts == true
      val isToday = day?.isToday == true
      views.setTextViewText(viewId, day?.letter.orEmpty())
      views.setInt(
        viewId,
        "setBackgroundResource",
        ReelsWidgetTheming.drawable(
          theme,
          if (counts) R.drawable.reels_widget_pill else R.drawable.reels_widget_row
        )
      )
      views.setTextColor(
        viewId,
        ReelsWidgetTheming.color(
          theme,
          when {
            counts -> 0xFF07221C.toInt()
            isToday -> 0xFFE8C987.toInt()
            else -> 0xADFFFFFF.toInt()
          }
        )
      )
    }

    val footerText = if (isSmall) {
      if (goalReached) "✓ Daily goal reached" else "${state.todayMinutes}m / ${state.dailyGoalMinutes}m today"
    } else {
      state.milestoneLine ?: "View reading log & surah map"
    }
    views.setViewVisibility(R.id.journey_footer, View.VISIBLE)
    views.setTextViewText(R.id.journey_footer, footerText)
    views.setOnClickPendingIntent(R.id.widget_root, openIntent(context))
    return views
  }

  private fun openIntent(context: Context): PendingIntent {
    val intent = Intent(context, ReelsMainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
      putExtra(ReelsDailyNotificationManager.EXTRA_NOTIFICATION_ACTION, ACTION_OPEN_JOURNEY)
      // extractNotificationRequest requires a valid sura (1..114).
      putExtra(ReelsDailyNotificationManager.EXTRA_SURA, 1)
      putExtra(ReelsDailyNotificationManager.EXTRA_START_AYAH, 1)
      putExtra(ReelsDailyNotificationManager.EXTRA_END_AYAH, 1)
    }
    return PendingIntent.getActivity(
      context, REQUEST_OPEN, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
  }
}

class ReelsJourneyWidgetProvider : AppWidgetProvider() {
  override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
    ReelsJourneyWidget.requestUpdate(context)
  }

  override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle?) {
    ReelsJourneyWidget.requestUpdate(context)
  }
}
