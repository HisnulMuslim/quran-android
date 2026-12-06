package com.hisnulmuslimdua.reels

import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Healing
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/*
 * Ruqyah (iOS VQRuqyah): an on-demand routine on the recitation engine. The user picks the ayat,
 * recites each an odd number of times, and chooses what follows each recitation: blow and wipe (or blow
 * into water, see [ReelsRuqyah.overWater]), a
 * pause, or nothing. No Today window: it is played from the Recitations card.
 */

/** Ayat to choose from. The first four are the default (Fatihah, Kursi, end of Al-Baqarah, the Quls). */
enum class RuqyahAyat(val key: String, @StringRes val referenceRes: Int, val segments: List<RecitationSegment>) {
  FATIHAH("fatihah", R.string.reels_ruqyah_ref_fatihah, listOf(RecitationSegment(1, 1, 7))),
  KURSI("kursi", R.string.reels_ruqyah_ref_kursi, listOf(RecitationSegment(2, 255, 255))),
  BAQARAH_END("baqarah_end", R.string.reels_ruqyah_ref_baqarah_end, listOf(RecitationSegment(2, 285, 286))),
  QULS(
    "quls",
    R.string.reels_ruqyah_ref_quls,
    listOf(RecitationSegment(112, 1, 4), RecitationSegment(113, 1, 5), RecitationSegment(114, 1, 6))
  ),
  BAQARAH_START("baqarah_start", R.string.reels_ruqyah_ref_often, listOf(RecitationSegment(2, 1, 5))),
  BAQARAH_102("baqarah_102", R.string.reels_ruqyah_ref_magic, listOf(RecitationSegment(2, 102, 102))),
  BAQARAH_163("baqarah_163", R.string.reels_ruqyah_ref_often, listOf(RecitationSegment(2, 163, 164))),
  IMRAN_18("imran_18", R.string.reels_ruqyah_ref_often, listOf(RecitationSegment(3, 18, 19))),
  ARAF_117("araf_117", R.string.reels_ruqyah_ref_musa, listOf(RecitationSegment(7, 117, 122))),
  YUNUS_79("yunus_79", R.string.reels_ruqyah_ref_musa, listOf(RecitationSegment(10, 79, 82))),
  TAHA_65("taha_65", R.string.reels_ruqyah_ref_musa, listOf(RecitationSegment(20, 65, 70))),
  MUMINUN_115("muminun_115", R.string.reels_ruqyah_ref_often, listOf(RecitationSegment(23, 115, 118))),
  SAFFAT_1("saffat_1", R.string.reels_ruqyah_ref_often, listOf(RecitationSegment(37, 1, 10))),
  AHQAF_29("ahqaf_29", R.string.reels_ruqyah_ref_jinn, listOf(RecitationSegment(46, 29, 32))),
  RAHMAN_33("rahman_33", R.string.reels_ruqyah_ref_often, listOf(RecitationSegment(55, 33, 36))),
  HASHR_21("hashr_21", R.string.reels_ruqyah_ref_often, listOf(RecitationSegment(59, 21, 24))),
  JINN_1("jinn_1", R.string.reels_ruqyah_ref_jinn, listOf(RecitationSegment(72, 1, 9)));

  fun title(context: Context): String = when (this) {
    FATIHAH -> context.getString(R.string.reels_ruqyah_title_fatihah)
    KURSI -> context.getString(R.string.reels_night_item_kursi)
    BAQARAH_END -> context.getString(R.string.reels_night_item_baqarah_end)
    QULS -> context.getString(R.string.reels_ruqyah_title_quls)
    else -> segments.joinToString(" · ") { segment ->
      val name = ReelsQuranRepository.loadSurahList(context).firstOrNull { it.number == segment.sura }?.name ?: "Surah ${segment.sura}"
      if (segment.startAyah == segment.endAyah) "$name ${segment.startAyah}" else "$name ${segment.startAyah}–${segment.endAyah}"
    }
  }

  companion object {
    val DEFAULTS = listOf(FATIHAH, KURSI, BAQARAH_END, QULS)
    fun fromKey(key: String?): RuqyahAyat? = entries.firstOrNull { it.key == key }
  }
}

/** What follows each recitation in the ruqyah. */
enum class RuqyahPause(val key: String, @StringRes val labelRes: Int) {
  BLOW("blow", R.string.reels_ruqyah_pause_blow),
  BREATHER("breather", R.string.reels_ruqyah_pause_breather),
  NONE("none", R.string.reels_ruqyah_pause_none);

  val recitationPause: RecitationPause
    get() = recitationPause(RecitationPause.BLOW_SECONDS, overWater = false)

  fun recitationPause(blowSeconds: Int, overWater: Boolean): RecitationPause = when (this) {
    BLOW -> if (overWater) RecitationPause.BlowWater(blowSeconds) else RecitationPause.Blow(blowSeconds)
    BREATHER -> RecitationPause.Breather(5)
    NONE -> RecitationPause.None
  }

  /** "Blow & wipe" over yourself; just "Blow" when the ruqyah is recited over water. */
  @StringRes
  fun labelRes(overWater: Boolean): Int = if (this == BLOW && overWater) R.string.reels_ruqyah_pause_blow_water else labelRes

  companion object {
    fun fromKey(key: String?): RuqyahPause = entries.firstOrNull { it.key == key } ?: BLOW
  }
}

/** One chosen ayat entry: which, how many times, and what follows each recitation. */
data class RuqyahEntry(val ayat: RuqyahAyat, val repeats: Int, val pause: RuqyahPause)

object ReelsRuqyah {

  private const val PREFS_NAME = "reels_ruqyah_prefs"
  private const val KEY_ENTRIES = "entries"
  private const val KEY_ON_TODAY = "on_today"
  private const val KEY_OVER_WATER = "over_water"
  private const val KEY_BLOW_SECONDS = "blow_seconds"

  /** Seconds to choose from for blowing after each recitation (Continue goes on sooner). */
  val BLOW_SECONDS_OPTIONS = listOf(5, 8, 10, 15, 20, 30, 45, 60)
  /** Blowing into water and stirring takes longer than into the hands. */
  const val WATER_BLOW_SECONDS = 15

  private val _revision = MutableStateFlow(0)
  /** Bumped on every change, so the Recitations card refreshes. */
  val revision: StateFlow<Int> = _revision

  private fun prefs(context: Context): SharedPreferences =
    (context.applicationContext ?: context).getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  val defaultEntries: List<RuqyahEntry>
    get() = RuqyahAyat.DEFAULTS.map { RuqyahEntry(it, if (it == RuqyahAyat.QULS) 3 else 1, RuqyahPause.BLOW) }

  /** The chosen ayat in recitation order; never empty. */
  fun getEntries(context: Context): List<RuqyahEntry> {
    val raw = prefs(context).getString(KEY_ENTRIES, null) ?: return defaultEntries
    val parsed = runCatching {
      val array = JSONArray(raw)
      (0 until array.length()).mapNotNull { index ->
        val obj = array.getJSONObject(index)
        val ayat = RuqyahAyat.fromKey(obj.optString("key")) ?: return@mapNotNull null
        RuqyahEntry(ayat, RecitationItem.oddRepeats(obj.optInt("repeats", 1)), RuqyahPause.fromKey(obj.optString("pause")))
      }.distinctBy { it.ayat }
    }.getOrNull().orEmpty()
    return parsed.ifEmpty { defaultEntries }
  }

  fun setEntries(context: Context, entries: List<RuqyahEntry>) {
    if (entries.isEmpty()) return
    val array = JSONArray()
    entries.forEach { array.put(JSONObject().put("key", it.ayat.key).put("repeats", it.repeats).put("pause", it.pause.key)) }
    prefs(context).edit().putString(KEY_ENTRIES, array.toString()).apply()
    _revision.value++
    ReelsRecitationsWidget.requestUpdate(context)
  }

  private fun changed(context: Context) {
    _revision.value++
    ReelsRecitationsWidget.requestUpdate(context)
  }

  /** On the Today Recitations card (off by default: ruqyah has no time of day). */
  fun showOnToday(context: Context): Boolean = prefs(context).getBoolean(KEY_ON_TODAY, false)

  fun setShowOnToday(context: Context, show: Boolean) {
    prefs(context).edit().putBoolean(KEY_ON_TODAY, show).apply()
    changed(context)
  }

  /** Recited over water: "Blow" blows lightly into the water instead of into the hands to wipe. */
  fun overWater(context: Context): Boolean = prefs(context).getBoolean(KEY_OVER_WATER, false)

  fun setOverWater(context: Context, overWater: Boolean) {
    val seconds = blowSeconds(blowSeconds(context), switchingFrom = overWater(context), to = overWater)
    prefs(context).edit().putBoolean(KEY_OVER_WATER, overWater).putInt(KEY_BLOW_SECONDS, seconds).apply()
    changed(context)
  }

  /** Follows the default for the new choice (8 s, or 15 over water) unless the user picked their own time. */
  fun blowSeconds(current: Int, switchingFrom: Boolean, to: Boolean): Int {
    if (switchingFrom == to) return current
    val from = if (switchingFrom) WATER_BLOW_SECONDS else RecitationPause.BLOW_SECONDS
    return if (current == from) (if (to) WATER_BLOW_SECONDS else RecitationPause.BLOW_SECONDS) else current
  }

  /** The countdown after each "Blow". */
  fun blowSeconds(context: Context): Int =
    prefs(context).getInt(KEY_BLOW_SECONDS, RecitationPause.BLOW_SECONDS).takeIf { it in BLOW_SECONDS_OPTIONS }
      ?: RecitationPause.BLOW_SECONDS

  fun setBlowSeconds(context: Context, seconds: Int) {
    prefs(context).edit().putInt(KEY_BLOW_SECONDS, seconds).apply()
    changed(context)
  }

  fun recitationPause(context: Context, pause: RuqyahPause): RecitationPause =
    pause.recitationPause(blowSeconds(context), overWater(context))

  fun reset(context: Context) {
    prefs(context).edit().remove(KEY_ENTRIES).apply()
    _revision.value++
    ReelsRecitationsWidget.requestUpdate(context)
  }

  /** About 6 seconds an ayah (at least 25 a range, for long ayat like Al-Kursi), plus the pauses. */
  fun minutes(context: Context, entry: RuqyahEntry): Int =
    ReelsRecitationEngine.estimateMinutes(entry.ayat.segments, entry.repeats, recitationPause(context, entry.pause).seconds)

  fun totalMinutes(context: Context, entries: List<RuqyahEntry>): Int = entries.sumOf { minutes(context, it) }

  fun routine(context: Context, entries: List<RuqyahEntry> = getEntries(context)): RecitationRoutine = RecitationRoutine(
    name = context.getString(R.string.reels_ruqyah_title),
    icon = Icons.Filled.Healing,
    items = entries.map { entry ->
      RecitationItem(
        key = entry.ayat.key,
        title = entry.ayat.title(context),
        reference = context.getString(entry.ayat.referenceRes),
        approxMinutes = minutes(context, entry),
        segments = entry.ayat.segments,
        repeats = entry.repeats,
        pause = recitationPause(context, entry.pause),
        pauseAfterLast = true
      )
    },
    completion = RecitationCompletion.Dua(RecitationDua.HEALING)
  )

  fun session(context: Context): RecitationSession = RecitationSession(routine(context), RecitationSettings.RUQYAH)
}
