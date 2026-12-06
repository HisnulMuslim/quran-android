package com.hisnulmuslimdua.reels

import android.content.Context
import android.icu.util.IslamicCalendar
import android.icu.util.ULocale
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quran.mobile.feature.sharestudio.RecitationMilestoneTracker
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * "Days with the Qur'an" (port of iOS VQQuranDays): a count that never resets (no streaks). A day
 * counts when the reader spends a minute with the Qur'an (journal), finishes a Reading Plan
 * block, recites Before Sleep or Al-Kahf on Friday. Also keeps the Journey records: surahs touched,
 * hasanat for plan pages and the ayah that stayed with the reader each day.
 */
object ReelsQuranDays {
  const val JOURNAL_THRESHOLD_SECONDS = 60
  const val CONSISTENCY_HADITH = "“The most beloved deeds to Allah are the most consistent, even if small.” · Bukhari 6464, Muslim 783"

  private const val PREFS = "reels_quran_days"
  private const val KEY_DAYS = "marked_days"
  private const val KEY_SURAH_LOG = "surah_log"
  private const val KEY_SURAHS_EVER = "surahs_ever"
  private const val KEY_HASANAT_LOG = "hasanat_log"
  private const val KEY_KEPT_AYAHS = "kept_ayahs"

  /** Bumped on every change so Compose readers refresh. */
  private val _revision = MutableStateFlow(0)
  val revision: StateFlow<Int> = _revision.asStateFlow()

  /** The completion moment to show: a block read in the reader, or the whole day. */
  data class Completion(
    val title: String?,
    val pages: IntRange,
    /** Where the next block starts, for Next Block; null when it is not ready yet. */
    val nextPage: Int?,
    val isDay: Boolean
  )

  private val _completion = MutableStateFlow<Completion?>(null)
  val completion: StateFlow<Completion?> = _completion.asStateFlow()

  /** The reader turns to this page (Next Block from the completion sheet). */
  private val _readerJumpPage = MutableStateFlow<Int?>(null)
  val readerJumpPage: StateFlow<Int?> = _readerJumpPage.asStateFlow()

  fun showCompletion(completion: Completion) { _completion.value = completion }
  fun dismissCompletion() { _completion.value = null }
  fun jumpReader(page: Int) { _readerJumpPage.value = page }
  fun consumeReaderJump() { _readerJumpPage.value = null }

  private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
  private fun bump() { _revision.value = _revision.value + 1 }
  private fun todayKey(cal: Calendar = Calendar.getInstance()) = ReelsKhatmahPlanEngine.formatDateKey(cal)
  private fun daysAgoKey(days: Int): String = ReelsHijriCalendar.addDaysToDateKey(todayKey(), -days)

  private fun readMap(context: Context, key: String): JSONObject =
    runCatching { JSONObject(prefs(context).getString(key, null) ?: "{}") }.getOrDefault(JSONObject())

  // region Days

  fun markToday(context: Context) {
    val days = markedDays(context)
    val today = todayKey()
    if (today in days) return
    prefs(context).edit().putString(KEY_DAYS, (days + today).sorted().joinToString(",")).apply()
    bump()
  }

  private fun markedDays(context: Context): Set<String> =
    (prefs(context).getString(KEY_DAYS, "") ?: "").split(",").filter { it.isNotBlank() }.toSet()

  /** Every day that counts: marked days plus journal days with at least a minute. */
  fun allDays(context: Context): Set<String> =
    markedDays(context) + RecitationMilestoneTracker.journalDayKeys(JOURNAL_THRESHOLD_SECONDS)

  fun totalDays(context: Context): Int = allDays(context).size

  fun daysThisMonth(context: Context): Int {
    val prefix = todayKey().take(7)
    return allDays(context).count { it.startsWith(prefix) }
  }

  /** Counted days in the rolling last [lastDays] days (inclusive of today). */
  fun daysInLast(context: Context, lastDays: Int): Int {
    val cutoff = daysAgoKey((lastDays - 1).coerceAtLeast(0))
    return allDays(context).count { it >= cutoff }
  }

  /** The month with the most days, e.g. ("Ramadan 1447", 29): Hijri months, as worship is counted. */
  fun bestMonth(context: Context): Pair<String, Int>? =
    allDays(context).groupingBy { hijriMonthLabel(it) }.eachCount().maxByOrNull { it.value }?.toPair()

  fun hijriMonthLabel(dateKey: String): String {
    val parts = dateKey.split("-").mapNotNull { it.toIntOrNull() }
    val gregorian = Calendar.getInstance().apply {
      if (parts.size == 3) set(parts[0], parts[1] - 1, parts[2], 12, 0, 0)
    }
    val hijri = IslamicCalendar(ULocale("en@calendar=islamic-umalqura")).apply {
      calculationType = IslamicCalendar.CalculationType.ISLAMIC_UMALQURA
      timeInMillis = gregorian.timeInMillis
    }
    val months = listOf(
      "Muharram", "Safar", "Rabi’ I", "Rabi’ II", "Jumada I", "Jumada II",
      "Rajab", "Sha’ban", "Ramadan", "Shawwal", "Dhu al-Qi’dah", "Dhu al-Hijjah"
    )
    return "${months[hijri.get(IslamicCalendar.MONTH)]} ${hijri.get(IslamicCalendar.YEAR)}"
  }

  data class WeekDay(val dateKey: String, val dayOfMonth: Int, val letter: String, val counts: Boolean, val isToday: Boolean)

  /** This week, Monday to Sunday. */
  fun week(context: Context): List<WeekDay> {
    val counted = allDays(context)
    val today = todayKey()
    val cal = Calendar.getInstance().apply {
      firstDayOfWeek = Calendar.MONDAY
      set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
      if (todayKey(this) > today) add(Calendar.DAY_OF_MONTH, -7)
    }
    return (0 until 7).map {
      val key = todayKey(cal)
      val letter = cal.getDisplayName(Calendar.DAY_OF_WEEK, Calendar.SHORT, Locale.ENGLISH)?.take(1) ?: ""
      val day = WeekDay(key, cal.get(Calendar.DAY_OF_MONTH), letter, key in counted, key == today)
      cal.add(Calendar.DAY_OF_MONTH, 1)
      day
    }
  }

  // endregion

  // region Journey records

  fun recordSurah(context: Context, sura: Int) {
    if (sura !in 1..114) return
    val p = prefs(context)
    val ever = (p.getString(KEY_SURAHS_EVER, "") ?: "").split(",").mapNotNull { it.toIntOrNull() }.toMutableSet()
    val log = readMap(context, KEY_SURAH_LOG)
    val today = todayKey()
    val todays = log.optJSONArray(today) ?: JSONArray()
    val already = (0 until todays.length()).any { todays.optInt(it) == sura }
    if (sura in ever && already) return
    ever.add(sura)
    if (!already) todays.put(sura)
    log.put(today, todays)
    val cutoff = daysAgoKey(60)
    log.keys().asSequence().toList().filter { it < cutoff }.forEach { log.remove(it) }
    p.edit().putString(KEY_SURAHS_EVER, ever.sorted().joinToString(",")).putString(KEY_SURAH_LOG, log.toString()).apply()
    bump()
  }

  fun recordPage(context: Context, page: Int) {
    val b = ReelsQuranRepository.quranInfo.getPageBounds(page.coerceIn(1, ReelsKhatmahPlanEngine.TOTAL_MUSHAF_PAGES))
    for (sura in b[0]..b[2]) recordSurah(context, sura)
  }

  fun surahsEver(context: Context): Set<Int> =
    (prefs(context).getString(KEY_SURAHS_EVER, "") ?: "").split(",").mapNotNull { it.toIntOrNull() }.toSet()

  /** Surahs logged on a specific date key ("yyyy-MM-dd"). */
  fun surahsOnDate(context: Context, dateKey: String): List<Int> {
    val arr = readMap(context, KEY_SURAH_LOG).optJSONArray(dateKey) ?: return emptyList()
    return (0 until arr.length()).mapNotNull { i -> arr.optInt(i).takeIf { it in 1..114 } }
  }

  /** Surahs touched in the last [days] days, most recent first. */
  fun surahs(context: Context, lastDays: Int): List<Int> {
    val log = readMap(context, KEY_SURAH_LOG)
    val cutoff = daysAgoKey(lastDays - 1)
    val seen = LinkedHashSet<Int>()
    log.keys().asSequence().filter { it >= cutoff }.sortedDescending().forEach { key ->
      val arr = log.optJSONArray(key) ?: return@forEach
      for (i in 0 until arr.length()) seen.add(arr.optInt(i))
    }
    return seen.toList()
  }

  /** Reading Plan pages read now: their surahs, and their hasanat estimate. */
  fun recordPlanPages(context: Context, pages: IntRange) {
    pages.forEach { recordPage(context, it) }
    val hasanat = ReelsHasanat.hasanat(pages) ?: return
    if (hasanat <= 0) return
    val log = readMap(context, KEY_HASANAT_LOG)
    val today = todayKey()
    log.put(today, log.optInt(today) + hasanat)
    prefs(context).edit().putString(KEY_HASANAT_LOG, log.toString()).apply()
    bump()
  }

  fun hasanat(context: Context, lastDays: Int?): Int {
    val log = readMap(context, KEY_HASANAT_LOG)
    val cutoff = lastDays?.let { daysAgoKey(it - 1) } ?: ""
    return log.keys().asSequence().filter { it >= cutoff }.sumOf { log.optInt(it) }
  }

  fun keepAyah(context: Context, sura: Int, ayah: Int) {
    val kept = readMap(context, KEY_KEPT_AYAHS)
    kept.put(todayKey(), "$sura:$ayah")
    val cutoff = daysAgoKey(400)
    kept.keys().asSequence().toList().filter { it < cutoff }.forEach { kept.remove(it) }
    prefs(context).edit().putString(KEY_KEPT_AYAHS, kept.toString()).apply()
    bump()
  }

  /** Ayahs kept in a month ("2026-12"), most recent first. */
  fun keptAyahs(context: Context, monthPrefix: String): List<Pair<Int, Int>> {
    val kept = readMap(context, KEY_KEPT_AYAHS)
    return kept.keys().asSequence().filter { it.startsWith(monthPrefix) }.sortedDescending().mapNotNull { key ->
      val parts = kept.optString(key).split(":").mapNotNull { it.toIntOrNull() }
      if (parts.size == 2) parts[0] to parts[1] else null
    }.toList()
  }

  fun clearJourney(context: Context) {
    prefs(context).edit().clear().apply()
    bump()
  }

  // endregion

  // region Reading Plan hook

  /**
   * Called by the Reading Plan store after pages or blocks are counted: marks the day, records the
   * plan pages read and, when the day's blocks are all done, raises the day-complete moment.
   */
  fun afterReading(context: Context, before: KhatmahPlanState, after: KhatmahPlanState) {
    val moreBlocks = after.completedBlockTimestamps.size > before.completedBlockTimestamps.size
    if (!moreBlocks && !after.dayCompletedAll) return
    if (after.planId != before.planId) return
    markToday(context)
    val readThrough = if (after.justCompletedKhatmah) ReelsKhatmahPlanEngine.TOTAL_MUSHAF_PAGES else after.currentPage - 1
    if (readThrough >= before.currentPage) recordPlanPages(context, before.currentPage..readThrough)
    if (before.dayCompletedAll || !after.dayCompletedAll || after.justCompletedKhatmah) return
    val lastPage = (after.currentPage - 1).coerceAtLeast(after.dayStartPage)
    showCompletion(Completion(title = null, pages = after.dayStartPage..lastPage, nextPage = null, isDay = true))
  }

  // endregion
}

/** Opens the Share Studio for one ayah (image or video). */
fun launchAyahShareStudio(context: Context, sura: Int, ayah: Int, asVideo: Boolean) {
  val data = ReelsQuranRepository.buildShareCardDataForRange(
    context = context,
    sura = sura,
    startAyah = ayah,
    endAyah = ayah,
    catalog = ReelsTranslationCatalog.loadCachedOrDefaultCatalog(context)
  )
  context.startActivity(
    com.quran.mobile.feature.sharestudio.ShareAyahImageActivity.createIntent(
      context,
      data,
      isVideoMode = asVideo,
      initialQariId = ReelsPreferences.getDefaultQariId(context)
    )
  )
}

// region Week dots

@Composable
fun ReelsWeekDots(palette: ReelsUiPalette, compact: Boolean = false) {
  val context = LocalContext.current
  val revision by ReelsQuranDays.revision.collectAsState()
  val journal by RecitationMilestoneTracker.journalState.collectAsState()
  val week = remember(revision, journal.todaySeconds >= ReelsQuranDays.JOURNAL_THRESHOLD_SECONDS) { ReelsQuranDays.week(context) }
  Row(horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 10.dp)) {
    week.forEach { day ->
      Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
          text = day.letter,
          fontSize = if (compact) 9.sp else 11.sp,
          fontWeight = FontWeight.SemiBold,
          color = if (day.isToday) palette.textPrimary else palette.textSecondary
        )
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .size(if (compact) 18.dp else 26.dp)
            .clip(CircleShape)
            .background(if (day.counts) ReelsGold else palette.surfaceElevated)
            .border(1.5.dp, if (day.isToday) palette.activeBorder else Color.Transparent, CircleShape)
        ) {
          if (day.counts) {
            Icon(
              imageVector = Icons.Filled.Check,
              contentDescription = null,
              tint = Color(0xFF07221C),
              modifier = Modifier.size(if (compact) 10.dp else 13.dp)
            )
          }
        }
      }
    }
  }
}

// endregion

// region Completion sheet

private data class CompletionAyah(val sura: Int, val ayah: Int, val arabic: String, val translation: String?, val surahName: String)

/** Closing ayahs, rotated by day: 29:69, 13:28, 94:5, 2:152. */
private val closingVerses = listOf(29 to 69, 13 to 28, 94 to 5, 2 to 152)

/**
 * "Alhamdulillah": shown when a Reading Plan block is read in the reader (with Next Block), and
 * once when the day's blocks are all done (with a closing ayah). "Which ayah stayed with you?"
 * leads into the Share Studio.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReelsReadingCompleteSheet(completion: ReelsQuranDays.Completion, palette: ReelsUiPalette) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val revision by ReelsQuranDays.revision.collectAsState()
  var closing by remember { mutableStateOf<CompletionAyah?>(null) }
  var ayahs by remember { mutableStateOf<List<CompletionAyah>>(emptyList()) }
  val arabicFont = remember { ReelsComposeFonts.arabicFontFamily(context) }
  val gold = reelsGoldText(palette)
  val daysThisMonth = remember(revision) { ReelsQuranDays.daysThisMonth(context) }

  LaunchedEffect(completion) {
    withContext(Dispatchers.IO) {
      val catalog = ReelsTranslationCatalog.loadCachedOrDefaultCatalog(context)
      val names = ReelsQuranRepository.loadSurahList(context).associate { it.number to it.name }
      fun toAyahs(result: ReelsSurahVersesResult) = result.verses.map { v ->
        CompletionAyah(
          v.sura, v.ayah, v.arabicText.orEmpty(),
          v.texts.firstOrNull()?.text?.let(ReelsQuranRepository::stripInlineFootnoteMarkers),
          names[v.sura] ?: "Surah ${v.sura}"
        )
      }
      if (completion.isDay) {
        val (sura, ayah) = closingVerses[Calendar.getInstance().get(Calendar.DAY_OF_YEAR) % closingVerses.size]
        val page = ReelsQuranRepository.quranInfo.getPageFromSuraAyah(sura, ayah)
        closing = toAyahs(ReelsQuranRepository.loadPageVerses(context, page, catalog, forceIncludeArabic = true))
          .firstOrNull { it.sura == sura && it.ayah == ayah }
      }
      ayahs = completion.pages.flatMap { page ->
        toAyahs(ReelsQuranRepository.loadPageVerses(context, page, catalog, forceIncludeArabic = true))
      }.take(300)
    }
  }

  fun share(item: CompletionAyah) {
    ReelsQuranDays.keepAyah(context, item.sura, item.ayah)
    ReelsQuranDays.dismissCompletion()
    scope.launch(Dispatchers.IO) { launchAyahShareStudio(context, item.sura, item.ayah, asVideo = true) }
  }

  ModalBottomSheet(
    onDismissRequest = { ReelsQuranDays.dismissCompletion() },
    sheetState = sheetState,
    containerColor = palette.background,
    contentColor = palette.textPrimary
  ) {
    LazyColumn(
      modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      item {
        Column(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, tint = ReelsGold, modifier = Modifier.size(36.dp))
          Text("Alhamdulillah", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
          completion.title?.let { Text(it, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = gold) }
          Text(
            text = if (daysThisMonth == 1) "Your first day with the Qur’an this month" else "$daysThisMonth days with the Qur’an this month",
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.textSecondary,
            textAlign = TextAlign.Center
          )
          ReelsWeekDots(palette = palette)
          Text(ReelsQuranDays.CONSISTENCY_HADITH, fontSize = 12.sp, color = palette.textSecondary, textAlign = TextAlign.Center)
          // The intention written before the plan, shown back on the day's finish.
          val intention = remember { ReelsPlanIntention.active(context) }
          intention?.let {
            Text(
              text = "You started this: “$it”",
              fontSize = 13.sp,
              fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
              color = gold,
              textAlign = TextAlign.Center
            )
          }
          completion.nextPage?.let { page ->
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = Color(0xFF0E5A47),
              modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable {
                ReelsQuranDays.dismissCompletion()
                ReelsQuranDays.jumpReader(page)
              }
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
              ) {
                Text("Next Block", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
              }
            }
          }
        }
      }
      closing?.let { item -> item { AyahCard(item, palette, arabicFont, large = true, onClick = null) } }
      if (ayahs.isNotEmpty()) {
        item {
          Text(
            text = "Which ayah stayed with you?",
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.textSecondary,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp)
          )
        }
        items(ayahs, key = { "${it.sura}:${it.ayah}" }) { item -> AyahCard(item, palette, arabicFont, large = false) { share(item) } }
        item {
          Text(
            text = "Tap it to share as a video. “Whoever guides to good gets a reward like the one who does it” · Muslim 1893",
            fontSize = 12.sp,
            color = palette.textSecondary,
            modifier = Modifier.padding(horizontal = 18.dp)
          )
        }
      }
      item { Spacer(Modifier.height(16.dp)) }
      item {
        TextButton(onClick = { ReelsQuranDays.dismissCompletion() }, modifier = Modifier.fillMaxWidth()) {
          Text("Done", color = palette.textPrimary, fontWeight = FontWeight.SemiBold)
        }
      }
    }
  }
}

@Composable
private fun AyahCard(
  item: CompletionAyah,
  palette: ReelsUiPalette,
  arabicFont: androidx.compose.ui.text.font.FontFamily,
  large: Boolean,
  onClick: (() -> Unit)?
) {
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = palette.cardSurface,
    border = BorderStroke(0.8.dp, palette.cardStroke),
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 14.dp)
      .clip(RoundedCornerShape(14.dp))
      .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Text(
        text = item.arabic,
        fontFamily = arabicFont,
        fontSize = if (large) 22.sp else 18.sp,
        color = palette.textPrimary,
        maxLines = if (large) Int.MAX_VALUE else 2,
        overflow = TextOverflow.Ellipsis,
        style = androidx.compose.ui.text.TextStyle(textDirection = TextDirection.Rtl),
        modifier = Modifier.fillMaxWidth()
      )
      item.translation?.let {
        Text(
          text = it,
          fontSize = if (large) 14.sp else 12.5.sp,
          color = palette.textSecondary,
          maxLines = if (large) Int.MAX_VALUE else 2,
          overflow = TextOverflow.Ellipsis
        )
      }
      Text(
        text = "${item.surahName} ${item.sura}:${item.ayah}",
        fontSize = 11.5.sp,
        fontWeight = FontWeight.SemiBold,
        color = if (large) reelsGoldText(palette) else palette.textSecondary
      )
    }
  }
}

// endregion
