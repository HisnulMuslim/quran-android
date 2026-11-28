package com.quran.labs.androidquran.ui.helpers

import android.content.Context
import android.text.TextPaint
import android.text.style.MetricAffectingSpan
import com.quran.mobile.feature.translationview.TranslationViewHostProvider

class UthmaniSpan(context: Context) : MetricAffectingSpan() {

  private val typeFace = TranslationViewHostProvider.resolve(context).currentStyleSettings(context).uthmaniTypeface

  override fun updateDrawState(ds: TextPaint) {
    ds.typeface = typeFace
  }

  override fun updateMeasureState(paint: TextPaint) {
    paint.typeface = typeFace
  }
}

class HafsAyahNumberSpan(context: Context) : MetricAffectingSpan() {

  private val typeFace = TranslationViewHostProvider.resolve(context).currentStyleSettings(context).hafsAyahNumberTypeface

  override fun updateDrawState(ds: TextPaint) {
    ds.typeface = typeFace
  }

  override fun updateMeasureState(paint: TextPaint) {
    paint.typeface = typeFace
  }
}
