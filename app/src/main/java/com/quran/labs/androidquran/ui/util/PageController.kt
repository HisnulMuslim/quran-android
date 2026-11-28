package com.quran.labs.androidquran.ui.util

import android.view.MotionEvent
import com.quran.labs.androidquran.ui.helpers.AyahSelectedListener
import com.quran.mobile.feature.translationview.TranslationSelectionController

interface PageController : TranslationSelectionController {
  fun handleTouchEvent(
    event: MotionEvent,
    eventType: AyahSelectedListener.EventType,
    page: Int
  ): Boolean

  fun handleRetryClicked()
  fun handleLongPress(suraAyah: com.quran.data.model.SuraAyah)
}
