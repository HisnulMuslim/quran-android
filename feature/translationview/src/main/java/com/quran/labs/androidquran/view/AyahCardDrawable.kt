package com.quran.labs.androidquran.view

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import androidx.annotation.ColorInt

internal enum class CardSliceRole {
  NONE,
  SINGLE,
  TOP,
  MIDDLE,
  BOTTOM
}

/**
 * Draws a contiguous vertical slice (`SINGLE`, `TOP`, `MIDDLE`, or `BOTTOM`) of an ayah block,
 * supporting full-bleed tinted bands, softly rounded bordered cards, and borderless cards with
 * a clipped left accent bar cleanly across multi-row Arabic/translation blocks.
 */
internal class AyahCardDrawable : Drawable() {

  private var role: CardSliceRole = CardSliceRole.NONE
  private var cornerRadiusPx: Float = 0f
  private var strokeWidthPx: Float = 0f
  private var accentBarWidthPx: Float = 0f
  private var baseFillColor: Int = 0
  private var baseStrokeColor: Int = 0
  private var baseAccentBarColor: Int = 0
  private var highlightFillColor: Int = 0
  private var highlightStrokeColor: Int = 0
  private var highlightAccentBarColor: Int = 0

  private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.FILL
  }
  private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.STROKE
    strokeCap = Paint.Cap.ROUND
    strokeJoin = Paint.Join.ROUND
  }

  private val rect = RectF()
  private val fillPath = Path()
  private val strokePath = Path()

  fun update(
    role: CardSliceRole,
    cornerRadiusPx: Float,
    strokeWidthPx: Float,
    accentBarWidthPx: Float,
    @ColorInt fillColor: Int,
    @ColorInt strokeColor: Int,
    @ColorInt baseAccentBarColor: Int = 0,
    @ColorInt highlightFill: Int = 0,
    @ColorInt highlightStroke: Int = 0,
    @ColorInt highlightAccentBar: Int = 0
  ) {
    val geometryChanged = this.role != role ||
      this.cornerRadiusPx != cornerRadiusPx ||
      this.strokeWidthPx != strokeWidthPx ||
      this.accentBarWidthPx != accentBarWidthPx
    val colorsChanged = this.baseFillColor != fillColor ||
      this.baseStrokeColor != strokeColor ||
      this.baseAccentBarColor != baseAccentBarColor ||
      this.highlightFillColor != highlightFill ||
      this.highlightStrokeColor != highlightStroke ||
      this.highlightAccentBarColor != highlightAccentBar
    if (!geometryChanged && !colorsChanged) return

    this.role = role
    this.cornerRadiusPx = cornerRadiusPx
    this.strokeWidthPx = strokeWidthPx
    this.accentBarWidthPx = accentBarWidthPx
    this.strokePaint.strokeWidth = strokeWidthPx
    this.baseFillColor = fillColor
    this.baseStrokeColor = strokeColor
    this.baseAccentBarColor = baseAccentBarColor
    this.highlightFillColor = highlightFill
    this.highlightStrokeColor = highlightStroke
    this.highlightAccentBarColor = highlightAccentBar
    if (geometryChanged) {
      rebuildPaths()
    }
    invalidateSelf()
  }

  fun setHighlightColors(
    @ColorInt highlightFill: Int,
    @ColorInt highlightStroke: Int,
    @ColorInt highlightAccentBar: Int
  ) {
    if (this.highlightFillColor == highlightFill &&
      this.highlightStrokeColor == highlightStroke &&
      this.highlightAccentBarColor == highlightAccentBar
    ) {
      return
    }
    this.highlightFillColor = highlightFill
    this.highlightStrokeColor = highlightStroke
    this.highlightAccentBarColor = highlightAccentBar
    invalidateSelf()
  }

  override fun onBoundsChange(bounds: android.graphics.Rect) {
    super.onBoundsChange(bounds)
    rebuildPaths()
  }

  private fun rebuildPaths() {
    fillPath.reset()
    strokePath.reset()
    val b = bounds
    if (b.isEmpty || role == CardSliceRole.NONE) return

    val topR = if (cornerRadiusPx > 0f && (role == CardSliceRole.SINGLE || role == CardSliceRole.TOP)) {
      cornerRadiusPx
    } else {
      0f
    }
    val botR = if (cornerRadiusPx > 0f && (role == CardSliceRole.SINGLE || role == CardSliceRole.BOTTOM)) {
      cornerRadiusPx
    } else {
      0f
    }
    rect.set(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat())
    val radii = floatArrayOf(topR, topR, topR, topR, botR, botR, botR, botR)
    fillPath.addRoundRect(rect, radii, Path.Direction.CW)

    if (strokeWidthPx <= 0f) return
    val halfStroke = strokeWidthPx / 2f
    val l = b.left + halfStroke
    val t = b.top + if (role == CardSliceRole.SINGLE || role == CardSliceRole.TOP) halfStroke else 0f
    val r = b.right - halfStroke
    val bt = b.bottom - if (role == CardSliceRole.SINGLE || role == CardSliceRole.BOTTOM) halfStroke else 0f
    val maxR = minOf((r - l) / 2f, (bt - t) / 2f).coerceAtLeast(0f)
    val rt = minOf(topR, maxR)
    val rb = minOf(botR, maxR)

    when (role) {
      CardSliceRole.SINGLE -> {
        val sr = RectF(l, t, r, bt)
        strokePath.addRoundRect(sr, floatArrayOf(rt, rt, rt, rt, rb, rb, rb, rb), Path.Direction.CW)
      }
      CardSliceRole.TOP -> {
        strokePath.moveTo(l, bt)
        strokePath.lineTo(l, t + rt)
        if (rt > 0f) strokePath.arcTo(RectF(l, t, l + 2f * rt, t + 2f * rt), 180f, 90f, false)
        strokePath.lineTo(r - rt, t)
        if (rt > 0f) strokePath.arcTo(RectF(r - 2f * rt, t, r, t + 2f * rt), 270f, 90f, false)
        strokePath.lineTo(r, bt)
      }
      CardSliceRole.MIDDLE -> {
        strokePath.moveTo(l, t)
        strokePath.lineTo(l, bt)
        strokePath.moveTo(r, t)
        strokePath.lineTo(r, bt)
      }
      CardSliceRole.BOTTOM -> {
        strokePath.moveTo(l, t)
        strokePath.lineTo(l, bt - rb)
        if (rb > 0f) strokePath.arcTo(RectF(l, bt - 2f * rb, l + 2f * rb, bt), 180f, -90f, false)
        strokePath.lineTo(r - rb, bt)
        if (rb > 0f) strokePath.arcTo(RectF(r - 2f * rb, bt - 2f * rb, r, bt), 90f, -90f, false)
        strokePath.lineTo(r, t)
      }
      CardSliceRole.NONE -> Unit
    }
  }

  override fun draw(canvas: Canvas) {
    if (role == CardSliceRole.NONE || fillPath.isEmpty) return

    if (baseFillColor != 0) {
      fillPaint.color = baseFillColor
      canvas.drawPath(fillPath, fillPaint)
    }
    if (highlightFillColor != 0) {
      fillPaint.color = highlightFillColor
      canvas.drawPath(fillPath, fillPaint)
    }
    val barColor = if (highlightAccentBarColor != 0) highlightAccentBarColor else baseAccentBarColor
    if (barColor != 0 && accentBarWidthPx > 0f) {
      val b = bounds
      val saveCount = canvas.save()
      canvas.clipPath(fillPath)
      fillPaint.color = barColor
      canvas.drawRect(
        b.left.toFloat(),
        b.top.toFloat(),
        (b.left + accentBarWidthPx).coerceAtMost(b.right.toFloat()),
        b.bottom.toFloat(),
        fillPaint
      )
      canvas.restoreToCount(saveCount)
    }
    val strokeColor = if (highlightStrokeColor != 0) highlightStrokeColor else baseStrokeColor
    if (strokeColor != 0 && strokeWidthPx > 0f && !strokePath.isEmpty) {
      strokePaint.color = strokeColor
      canvas.drawPath(strokePath, strokePaint)
    }
  }

  override fun setAlpha(alpha: Int) {
    fillPaint.alpha = alpha
    strokePaint.alpha = alpha
  }

  override fun setColorFilter(colorFilter: ColorFilter?) {
    fillPaint.colorFilter = colorFilter
    strokePaint.colorFilter = colorFilter
  }

  @Deprecated("Deprecated in Java")
  override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
