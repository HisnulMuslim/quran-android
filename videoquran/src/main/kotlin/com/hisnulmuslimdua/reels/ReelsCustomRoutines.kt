package com.hisnulmuslimdua.reels

import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ListAlt
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/*
 * My routines (iOS VQCustomRoutines): the user's own recitation routines on the engine. Start empty
 * or from a preset (Before Sleep, Morning & Evening, Ruqyah), add surah ranges, set odd repeats and
 * what follows each recitation, reorder, and send any range to Learning & Hifz Repeat.
 */

/** One entry of a routine: a range (or a preset's ranges, like the three Quls). */
data class CustomItem(
  val id: String,
  val title: String,
  val segments: List<RecitationSegment>,
  val repeats: Int = 1,
  val pause: RuqyahPause = RuqyahPause.NONE
) {
  fun minutes(blowSeconds: Int): Int =
    ReelsRecitationEngine.estimateMinutes(segments, repeats, pause.recitationPause(blowSeconds, overWater = false).seconds)

  companion object {
    /** "Al-Mulk 1–30" / "Al-Baqarah 255". */
    fun title(surahName: String, start: Int, end: Int): String =
      if (start == end) "$surahName $start" else "$surahName $start–$end"

    fun range(surahName: String, sura: Int, start: Int, end: Int): CustomItem =
      CustomItem(newId(), title(surahName, start, end), listOf(RecitationSegment(sura, start, end)))
  }
}

data class CustomRoutine(
  val id: String,
  val name: String,
  val items: List<CustomItem>,
  /** "Blow" blows lightly into water instead of into the hands to wipe (as in Ruqyah). */
  val overWater: Boolean = false,
  /** The countdown after each "Blow". */
  val blowSeconds: Int = RecitationPause.BLOW_SECONDS,
  /** In the Recitations card on Today. Off for a new routine. */
  val showInCard: Boolean = false
) {
  val hasBlow: Boolean get() = items.any { it.pause == RuqyahPause.BLOW }
  val minutes: Int get() = items.sumOf { minutes(it) }
  fun minutes(item: CustomItem): Int = item.minutes(blowSeconds)
  fun recitationPause(item: CustomItem): RecitationPause = item.pause.recitationPause(blowSeconds, overWater)
}

/** Presets a new routine can start from. */
enum class RoutineTemplate(@StringRes val titleRes: Int) {
  BEFORE_SLEEP(R.string.reels_night_card_label),
  PROTECTION(R.string.reels_protection_sheet_title),
  RUQYAH(R.string.reels_ruqyah_title);

  fun items(context: Context): List<CustomItem> {
    val routine = when (this) {
      BEFORE_SLEEP -> ReelsNightRecitation.routine(context)
      PROTECTION -> ReelsProtection.routine(context, ProtectionPeriod.MORNING)
      RUQYAH -> ReelsRuqyah.routine(context)
    }
    return routine.items.map { item ->
      val pause = when (item.pause) {
        is RecitationPause.Blow, is RecitationPause.BlowWater -> RuqyahPause.BLOW
        is RecitationPause.Breather -> RuqyahPause.BREATHER
        RecitationPause.None -> RuqyahPause.NONE
      }
      CustomItem(newId(), item.roundTitle ?: item.title, item.segments, item.rounds, pause)
    }
  }
}

private fun newId(): String = UUID.randomUUID().toString()

object ReelsCustomRoutines {

  private const val PREFS_NAME = "reels_custom_routines_prefs"
  private const val KEY_ROUTINES = "routines"

  private val _revision = MutableStateFlow(0)
  /** Bumped on every change, so the Recitations card refreshes. */
  val revision: StateFlow<Int> = _revision

  private fun prefs(context: Context): SharedPreferences =
    (context.applicationContext ?: context).getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  fun newRoutine(): CustomRoutine = CustomRoutine(newId(), "", emptyList())

  fun getAll(context: Context): List<CustomRoutine> {
    val raw = prefs(context).getString(KEY_ROUTINES, null) ?: return emptyList()
    return runCatching { decode(JSONArray(raw)) }.getOrNull().orEmpty()
  }

  fun get(context: Context, id: String): CustomRoutine? = getAll(context).firstOrNull { it.id == id }

  /** Inserts or replaces; a routine needs a name and at least one item. */
  fun save(context: Context, routine: CustomRoutine) {
    val clean = routine.copy(name = routine.name.trim())
    if (clean.name.isEmpty() || clean.items.isEmpty()) return
    val all = getAll(context).toMutableList()
    val index = all.indexOfFirst { it.id == clean.id }
    if (index >= 0) all[index] = clean else all.add(clean)
    write(context, all)
  }

  fun delete(context: Context, id: String) = write(context, getAll(context).filterNot { it.id == id })

  /** A copy right after the original, named "… (copy)"; returns its id. */
  fun duplicate(context: Context, id: String, copySuffix: String): String? {
    val all = getAll(context).toMutableList()
    val index = all.indexOfFirst { it.id == id }
    if (index < 0) return null
    val original = all[index]
    val copy = original.copy(
      id = newId(),
      name = "${original.name} $copySuffix",
      items = original.items.map { it.copy(id = newId()) }
    )
    all.add(index + 1, copy)
    write(context, all)
    return copy.id
  }

  fun routine(routine: CustomRoutine): RecitationRoutine = RecitationRoutine(
    name = routine.name,
    icon = Icons.AutoMirrored.Filled.ListAlt,
    items = routine.items.map {
      RecitationItem(
        key = it.id,
        title = it.title,
        approxMinutes = routine.minutes(it),
        segments = it.segments,
        repeats = it.repeats,
        pause = routine.recitationPause(it),
        pauseAfterLast = true
      )
    },
    completion = RecitationCompletion.Plain
  )

  fun session(context: Context, id: String): RecitationSession? = get(context, id)?.let {
    RecitationSession(routine(it), RecitationSettings.CUSTOM, customId = it.id)
  }

  private fun write(context: Context, routines: List<CustomRoutine>) {
    prefs(context).edit().putString(KEY_ROUTINES, encode(routines).toString()).apply()
    _revision.value++
    ReelsRecitationsWidget.requestUpdate(context)
  }

  internal fun encode(routines: List<CustomRoutine>): JSONArray = JSONArray().apply {
    routines.forEach { routine ->
      put(JSONObject().apply {
        put("id", routine.id)
        put("name", routine.name)
        put("overWater", routine.overWater)
        put("blowSeconds", routine.blowSeconds)
        put("showInCard", routine.showInCard)
        put("items", JSONArray().apply {
          routine.items.forEach { item ->
            put(JSONObject().apply {
              put("id", item.id)
              put("title", item.title)
              put("repeats", item.repeats)
              put("pause", item.pause.key)
              put("segments", JSONArray().apply {
                item.segments.forEach { put(JSONArray(listOf(it.sura, it.startAyah, it.endAyah))) }
              })
            })
          }
        })
      })
    }
  }

  internal fun decode(array: JSONArray): List<CustomRoutine> = (0 until array.length()).mapNotNull { r ->
    val obj = array.getJSONObject(r)
    val itemsJson = obj.optJSONArray("items") ?: return@mapNotNull null
    val items = (0 until itemsJson.length()).mapNotNull { i ->
      val item = itemsJson.getJSONObject(i)
      val segmentsJson = item.optJSONArray("segments") ?: return@mapNotNull null
      val segments = (0 until segmentsJson.length()).mapNotNull { s ->
        val seg = segmentsJson.getJSONArray(s)
        val sura = seg.getInt(0)
        val start = seg.getInt(1)
        val end = seg.getInt(2)
        if (sura !in 1..114 || start < 1 || end < start) null else RecitationSegment(sura, start, end)
      }
      if (segments.isEmpty()) null else CustomItem(
        id = item.optString("id").ifEmpty { newId() },
        title = item.optString("title"),
        segments = segments,
        repeats = RecitationItem.oddRepeats(item.optInt("repeats", 1)),
        pause = RuqyahPause.fromKey(item.optString("pause"))
      )
    }
    val name = obj.optString("name")
    // Routines saved before the water option have no overWater / blowSeconds.
    val blowSeconds = obj.optInt("blowSeconds", RecitationPause.BLOW_SECONDS)
      .takeIf { it in ReelsRuqyah.BLOW_SECONDS_OPTIONS } ?: RecitationPause.BLOW_SECONDS
    if (items.isEmpty() || name.isBlank()) null else CustomRoutine(
      obj.optString("id").ifEmpty { newId() }, name, items, obj.optBoolean("overWater", false), blowSeconds,
      // Routines saved before this switch were always in the card: keep them there.
      showInCard = obj.optBoolean("showInCard", true)
    )
  }
}

/** Reader handoff for "Practice in Hifz mode": select the range and open Learning & Hifz Repeat. */
object ReelsHifzRequest {
  data class Range(val sura: Int, val startAyah: Int, val endAyah: Int)

  val pending = MutableStateFlow<Range?>(null)
}
