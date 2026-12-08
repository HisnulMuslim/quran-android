package com.hisnulmuslimdua.reels

import android.content.Context
import android.content.res.XmlResourceParser
import android.widget.RemoteViews
import androidx.annotation.DrawableRes
import androidx.annotation.LayoutRes
import androidx.annotation.StringRes

/**
 * The widgets' colour theme, picked on the Widgets page. Same six as My Prayers (WidgetTheme, same
 * keys); Deep Emerald is Video Quran's original look and the default. iOS: VQWidgetTheme.
 */
enum class ReelsWidgetTheme(val key: String, @StringRes val labelRes: Int) {
  CHARCOAL("charcoal", R.string.reels_widget_style_charcoal),
  CHARCOAL_GOLD("charcoal_gold", R.string.reels_widget_style_charcoal_gold),
  FROSTED_GLASS("frosted_glass", R.string.reels_widget_style_frosted_glass),
  MIDNIGHT_GOLD("midnight_gold", R.string.reels_widget_style_midnight_gold),
  EMERALD("emerald", R.string.reels_widget_style_emerald),
  LIGHT("light", R.string.reels_widget_style_light);

  internal val colors: ReelsWidgetColors get() = ReelsWidgetColors.of(this)

  companion object {
    private const val PREFS = "reels_widget_prefs"
    private const val KEY = "widget_theme"

    fun get(context: Context): ReelsWidgetTheme {
      val key = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
      return entries.firstOrNull { it.key == key } ?: EMERALD
    }

    /** Saves the theme and redraws every Video Quran widget on the Home Screen. */
    fun set(context: Context, theme: ReelsWidgetTheme) {
      context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, theme.key).apply()
      ReelsTodayWidget.requestUpdate(context)
      ReelsPrayerTimesWidget.requestUpdate(context)
      ReelsRecitationsWidget.requestUpdate(context)
      ReelsDailyAyahWidget.requestUpdate(context)
      ReelsJourneyWidget.requestUpdate(context)
    }
  }
}

/** One theme's colours (ARGB). Values match My Prayers' widget palettes and iOS VQWidgetPalette. */
internal data class ReelsWidgetColors(
  val text: Int,
  val textSoft: Int,
  val secondary: Int,
  val faint: Int,
  val accent: Int,
  val gold: Int,
  val onAccent: Int,
  /** Swatch on the style picker: the background. */
  val swatch: Int,
  val isLight: Boolean
) {
  companion object {
    private const val GOLD = 0xFFE8C987.toInt()

    fun of(theme: ReelsWidgetTheme): ReelsWidgetColors = when (theme) {
      ReelsWidgetTheme.CHARCOAL, ReelsWidgetTheme.CHARCOAL_GOLD -> ReelsWidgetColors(
        text = 0xFFECEEF2.toInt(), textSoft = 0xE6ECEEF2.toInt(), secondary = 0xFFA6AAB6.toInt(), faint = 0xB3A6AAB6.toInt(),
        accent = if (theme == ReelsWidgetTheme.CHARCOAL) 0xFF6FD3B8.toInt() else GOLD, gold = GOLD,
        onAccent = 0xFF141416.toInt(), swatch = 0xFF1C1C1F.toInt(), isLight = false
      )
      ReelsWidgetTheme.FROSTED_GLASS -> ReelsWidgetColors(
        text = 0xFFFFFFFF.toInt(), textSoft = 0xE6FFFFFF.toInt(), secondary = 0xB8FFFFFF.toInt(), faint = 0x7AFFFFFF.toInt(),
        accent = 0xFF7D8CE0.toInt(), gold = GOLD, onAccent = 0xFF101218.toInt(), swatch = 0xFF181B24.toInt(), isLight = false
      )
      ReelsWidgetTheme.MIDNIGHT_GOLD -> ReelsWidgetColors(
        text = 0xFFFFFFFF.toInt(), textSoft = 0xE6FFFFFF.toInt(), secondary = 0xADFFFFFF.toInt(), faint = 0x73FFFFFF.toInt(),
        accent = 0xFF7CC4FA.toInt(), gold = GOLD, onAccent = 0xFF0D1628.toInt(), swatch = 0xFF0D1628.toInt(), isLight = false
      )
      ReelsWidgetTheme.EMERALD -> ReelsWidgetColors(
        text = 0xFFFFFFFF.toInt(), textSoft = 0xE6FFFFFF.toInt(), secondary = 0xADFFFFFF.toInt(), faint = 0x80FFFFFF.toInt(),
        accent = 0xFF6FD3B8.toInt(), gold = GOLD, onAccent = 0xFF07221C.toInt(), swatch = 0xFF0F3D33.toInt(), isLight = false
      )
      ReelsWidgetTheme.LIGHT -> ReelsWidgetColors(
        text = 0xFF181A20.toInt(), textSoft = 0xE6181A20.toInt(), secondary = 0xFF5A5F70.toInt(), faint = 0xFF8F95A6.toInt(),
        accent = 0xFF4758B8.toInt(), gold = 0xFF9A6B1E.toInt(), onAccent = 0xFFFFFFFF.toInt(), swatch = 0xFFFFFFFF.toInt(),
        isLight = true
      )
    }
  }
}

/**
 * Applies a theme to a widget's RemoteViews. The layouts are drawn in Deep Emerald; [apply] reads a
 * layout's colours and drawables once and swaps each for the theme's, and [drawable] / [color] do
 * the same for what the widget code sets at runtime.
 */
internal object ReelsWidgetTheming {
  private const val ANDROID_NS = "http://schemas.android.com/apk/res/android"

  private sealed interface Op {
    data class TextColor(val id: Int, val argb: Int) : Op
    data class BackgroundColor(val id: Int, val argb: Int) : Op
    data class BackgroundRes(val id: Int, val res: Int) : Op
    data class Src(val id: Int, val res: Int) : Op
  }

  private val cache = HashMap<Int, List<Op>>()

  fun apply(context: Context, views: RemoteViews, @LayoutRes layout: Int, theme: ReelsWidgetTheme) {
    if (theme == ReelsWidgetTheme.EMERALD) return
    val colors = theme.colors
    for (op in ops(context, layout)) {
      when (op) {
        is Op.TextColor -> views.setTextColor(op.id, color(theme, op.argb))
        is Op.BackgroundColor -> views.setInt(op.id, "setBackgroundColor", color(theme, op.argb))
        is Op.BackgroundRes -> {
          val themed = drawable(theme, op.res)
          if (themed != op.res) views.setInt(op.id, "setBackgroundResource", themed)
        }
        is Op.Src -> when (op.res) {
          R.drawable.reels_widget_ic_play -> views.setInt(op.id, "setColorFilter", colors.onAccent)
          else -> if (op.res in GOLD_ICONS) views.setInt(op.id, "setColorFilter", colors.gold)
        }
      }
    }
  }

  /** A colour from the Emerald layouts, in the theme. */
  fun color(theme: ReelsWidgetTheme, argb: Int): Int {
    val c = theme.colors
    return when (argb) {
      0xFFFFFFFF.toInt() -> c.text
      0xE6FFFFFF.toInt() -> c.textSoft
      0xADFFFFFF.toInt() -> c.secondary
      0x80FFFFFF.toInt() -> c.faint
      0xFFE8C987.toInt() -> c.gold
      0xFF6FD3B8.toInt() -> c.accent
      0xFF07221C.toInt() -> c.onAccent
      else -> {
        // Faint white overlays (dividers, cells): dark ink at the same strength on Light.
        val isWhiteOverlay = argb and 0x00FFFFFF == 0x00FFFFFF
        if (c.isLight && isWhiteOverlay) (argb and 0xFF000000.toInt()) or 0x181A20 else argb
      }
    }
  }

  /** A drawable from the Emerald layouts, in the theme. */
  @DrawableRes
  fun drawable(theme: ReelsWidgetTheme, @DrawableRes res: Int): Int {
    val light = theme == ReelsWidgetTheme.LIGHT
    val accent = when (theme) {
      ReelsWidgetTheme.CHARCOAL_GOLD -> "gold"
      ReelsWidgetTheme.FROSTED_GLASS -> "indigo"
      ReelsWidgetTheme.MIDNIGHT_GOLD -> "blue"
      ReelsWidgetTheme.LIGHT -> "light"
      else -> null
    }
    return when (res) {
      R.drawable.reels_widget_bg -> when (theme) {
        ReelsWidgetTheme.CHARCOAL, ReelsWidgetTheme.CHARCOAL_GOLD -> R.drawable.reels_widget_bg_charcoal
        ReelsWidgetTheme.FROSTED_GLASS -> R.drawable.reels_widget_bg_glass
        ReelsWidgetTheme.MIDNIGHT_GOLD -> R.drawable.reels_widget_bg_midnight
        ReelsWidgetTheme.EMERALD -> res
        ReelsWidgetTheme.LIGHT -> R.drawable.reels_widget_bg_light
      }
      R.drawable.reels_widget_band_next -> when (accent) {
        "gold" -> R.drawable.reels_widget_band_next_gold
        "indigo" -> R.drawable.reels_widget_band_next_indigo
        "blue" -> R.drawable.reels_widget_band_next_blue
        "light" -> R.drawable.reels_widget_band_next_light
        else -> res
      }
      R.drawable.reels_widget_cell_next -> when (accent) {
        "gold" -> R.drawable.reels_widget_cell_next_gold
        "indigo" -> R.drawable.reels_widget_cell_next_indigo
        "blue" -> R.drawable.reels_widget_cell_next_blue
        "light" -> R.drawable.reels_widget_cell_next_light
        else -> res
      }
      R.drawable.reels_widget_pill -> when (accent) {
        "gold" -> R.drawable.reels_widget_pill_gold
        "indigo" -> R.drawable.reels_widget_pill_indigo
        "blue" -> R.drawable.reels_widget_pill_blue
        "light" -> R.drawable.reels_widget_pill_light
        else -> res
      }
      R.drawable.reels_widget_play_bg -> when (accent) {
        "gold" -> R.drawable.reels_widget_play_bg_gold
        "indigo" -> R.drawable.reels_widget_play_bg_indigo
        "blue" -> R.drawable.reels_widget_play_bg_blue
        "light" -> R.drawable.reels_widget_play_bg_light
        else -> res
      }
      R.drawable.reels_widget_band -> if (light) R.drawable.reels_widget_band_light else res
      R.drawable.reels_widget_cell -> if (light) R.drawable.reels_widget_cell_light else res
      R.drawable.reels_widget_card -> if (light) R.drawable.reels_widget_card_light else res
      R.drawable.reels_widget_row -> if (light) R.drawable.reels_widget_row_light else res
      R.drawable.reels_widget_band_now -> if (light) R.drawable.reels_widget_band_now_light else res
      R.drawable.reels_widget_cell_now -> if (light) R.drawable.reels_widget_cell_now_light else res
      R.drawable.reels_widget_pill_gold -> if (light) R.drawable.reels_widget_pill_gold_light else res
      R.drawable.reels_widget_icon_bg -> if (light) R.drawable.reels_widget_icon_bg_light else res
      else -> res
    }
  }

  private val GOLD_ICONS = setOf(
    R.drawable.reels_widget_ic_night,
    R.drawable.reels_widget_ic_protection,
    R.drawable.reels_widget_ic_recitations,
    R.drawable.reels_widget_ic_routine,
    R.drawable.reels_widget_ic_ruqyah
  )

  @Synchronized
  private fun ops(context: Context, @LayoutRes layout: Int): List<Op> = cache.getOrPut(layout) {
    val ops = mutableListOf<Op>()
    context.resources.getLayout(layout).use { parser ->
      while (parser.next() != XmlResourceParser.END_DOCUMENT) {
        if (parser.eventType != XmlResourceParser.START_TAG) continue
        val id = parser.getAttributeResourceValue(ANDROID_NS, "id", 0)
        if (id == 0) continue
        if (parser.getAttributeValue(ANDROID_NS, "textColor") != null) {
          ops += Op.TextColor(id, parser.getAttributeIntValue(ANDROID_NS, "textColor", 0))
        }
        if (parser.getAttributeValue(ANDROID_NS, "background") != null) {
          val res = parser.getAttributeResourceValue(ANDROID_NS, "background", 0)
          ops += if (res != 0) Op.BackgroundRes(id, res)
          else Op.BackgroundColor(id, parser.getAttributeIntValue(ANDROID_NS, "background", 0))
        }
        val src = parser.getAttributeResourceValue(ANDROID_NS, "src", 0)
        if (src != 0) ops += Op.Src(id, src)
      }
    }
    ops
  }
}
