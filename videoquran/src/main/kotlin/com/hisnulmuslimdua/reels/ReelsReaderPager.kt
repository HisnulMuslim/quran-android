package com.hisnulmuslimdua.reels

import android.content.Context
import android.content.res.ColorStateList
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ProgressBar
import androidx.core.view.isVisible
import androidx.viewpager.widget.PagerAdapter
import androidx.viewpager.widget.ViewPager
import com.quran.data.model.SuraAyah
import com.quran.labs.androidquran.ui.translation.TranslationView
import com.quran.mobile.feature.translationview.TranslationSelectionController

internal object ReelsReaderPagerMath {
  fun pageToAdapterPosition(page: Int, totalPages: Int): Int {
    if (totalPages <= 1) return 0
    return (totalPages - page).coerceIn(0, totalPages - 1)
  }

  fun adapterPositionToPage(position: Int, totalPages: Int): Int {
    if (totalPages <= 1) return 1
    return (totalPages - position).coerceIn(1, totalPages)
  }
}

/**
 * Wraps AndroidX [ViewPager] with safe multi-touch error handling matching `:app`'s
 * `QuranViewPager` so horizontal page swipes vs. vertical/diagonal scrolls use identical physics.
 */
internal class SafeQuranViewPager(context: Context) : ViewPager(context) {
  override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
    return try {
      super.onInterceptTouchEvent(ev)
    } catch (_: IllegalArgumentException) {
      false
    }
  }

  override fun onTouchEvent(ev: MotionEvent): Boolean {
    return try {
      super.onTouchEvent(ev)
    } catch (_: IllegalArgumentException) {
      false
    }
  }
}

internal class ReelsReaderPageHost(
  context: Context,
  val pageNum: Int
) : FrameLayout(context) {
  val translationView: TranslationView = TranslationView(context)
  val loadingSpinner: ProgressBar = ProgressBar(context)

  var boundDataKey: String = ""
  var appliedStyleRevision: Int = -1
  var appliedBgInt: Int = Int.MIN_VALUE
  var appliedAccentInt: Int = Int.MIN_VALUE
  var appliedTopPad: Int = -1
  var appliedBottomPad: Int = -1

  init {
    addView(
      translationView,
      LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
    )
    addView(
      loadingSpinner,
      LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER)
    )
  }
}

internal class ReelsReaderPagerBindState(
  var pageViews: MutableMap<Int, TranslationView>,
  var pageVersesProvider: (Int) -> ReelsSurahVersesResult?,
  var dataRevisionProvider: () -> Int,
  var styleRevisionProvider: () -> Int,
  var readingBgIntProvider: () -> Int,
  var accentIntProvider: () -> Int,
  var paddingPairProvider: () -> Pair<Int, Int>,
  var pendingScrollTargetProvider: () -> SuraAyah?,
  var isPageMatchForTarget: (Int, SuraAyah) -> Boolean,
  var onScrollToPageTarget: (TranslationView, Int, SuraAyah) -> Unit,
  var onClearPendingScroll: () -> Unit,
  var onToggleFullscreen: () -> Unit,
  var controllerFactory: (Int, TranslationView) -> TranslationSelectionController,
  var onApplyHighlightsForPage: (Int, TranslationView) -> Unit
)

internal class ReelsReaderPagerAdapter(
  private val totalPages: Int,
  private val bindState: ReelsReaderPagerBindState
) : PagerAdapter() {

  private val attachedHosts = mutableMapOf<Int, ReelsReaderPageHost>()

  override fun getCount(): Int = totalPages

  override fun isViewFromObject(view: View, `object`: Any): Boolean = view === `object`

  override fun instantiateItem(container: ViewGroup, position: Int): Any {
    val pageNum = ReelsReaderPagerMath.adapterPositionToPage(position, totalPages)
    val host = ReelsReaderPageHost(container.context, pageNum)
    host.translationView.apply {
      setSelectOnSingleTap(false)
      setTranslationClickedListener { bindState.onToggleFullscreen() }
      setPageController(bindState.controllerFactory(pageNum, this))
    }
    attachedHosts[pageNum] = host
    bindState.pageViews[pageNum] = host.translationView
    syncHost(host)
    container.addView(
      host,
      ViewGroup.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.MATCH_PARENT
      )
    )
    return host
  }

  override fun destroyItem(container: ViewGroup, position: Int, `object`: Any) {
    val host = `object` as? ReelsReaderPageHost ?: return
    container.removeView(host)
    attachedHosts.remove(host.pageNum)
    if (bindState.pageViews[host.pageNum] === host.translationView) {
      bindState.pageViews.remove(host.pageNum)
    }
  }

  fun syncAllAttachedPages() {
    if (attachedHosts.isEmpty()) return
    // Iterate snapshot to avoid concurrent modification if callbacks trigger UI changes
    for (host in attachedHosts.values.toList()) {
      syncHost(host)
    }
  }

  private fun syncHost(host: ReelsReaderPageHost) {
    val pageNum = host.pageNum
    val view = host.translationView
    if (bindState.pageViews[pageNum] !== view) {
      bindState.pageViews[pageNum] = view
    }

    val bgInt = bindState.readingBgIntProvider()
    if (host.appliedBgInt != bgInt) {
      host.appliedBgInt = bgInt
      host.setBackgroundColor(bgInt)
      view.setBackgroundColor(bgInt)
    }

    val accentInt = bindState.accentIntProvider()
    if (host.appliedAccentInt != accentInt) {
      host.appliedAccentInt = accentInt
      host.loadingSpinner.indeterminateTintList = ColorStateList.valueOf(accentInt)
    }

    val (topPad, botPad) = bindState.paddingPairProvider()
    if (host.appliedTopPad != topPad || host.appliedBottomPad != botPad) {
      host.appliedTopPad = topPad
      host.appliedBottomPad = botPad
      view.setExtraPadding(topPad, botPad)
    }

    val loaded = bindState.pageVersesProvider(pageNum)
    val dataRevision = bindState.dataRevisionProvider()
    val styleRevision = bindState.styleRevisionProvider()
    host.loadingSpinner.isVisible = (loaded == null)

    val currentDataKey = "$pageNum:$dataRevision:${loaded?.hashCode() ?: 0}"
    var reboundOrRefreshed = false
    if (loaded != null && host.boundDataKey != currentDataKey) {
      host.boundDataKey = currentDataKey
      host.appliedStyleRevision = styleRevision
      view.setVerses(loaded.translations, loaded.verses)
      reboundOrRefreshed = true
    } else if (host.appliedStyleRevision != styleRevision) {
      host.appliedStyleRevision = styleRevision
      if (loaded != null) {
        view.refresh()
        reboundOrRefreshed = true
      }
    }

    if (loaded != null && reboundOrRefreshed) {
      bindState.onApplyHighlightsForPage(pageNum, view)
    }

    val target = bindState.pendingScrollTargetProvider()
    if (loaded != null && target != null && bindState.isPageMatchForTarget(pageNum, target)) {
      bindState.onScrollToPageTarget(view, pageNum, target)
      bindState.onClearPendingScroll()
    }
  }
}
