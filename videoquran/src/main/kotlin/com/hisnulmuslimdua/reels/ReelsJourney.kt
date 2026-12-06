package com.hisnulmuslimdua.reels

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.quran.mobile.feature.sharestudio.ReadingJournalSnapshot
import com.quran.mobile.feature.sharestudio.RecitationMilestoneTracker
import java.io.File
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * My Qur'an Journey sections (port of iOS VQJournal / VQMonthlyRecap): the week as a sentence,
 * the month calendar of days with the Qur'an, the monthly recap card, the Khatmah path, the
 * surah map and the hasanat estimate.
 */

@Composable
internal fun JourneyCard(palette: ReelsUiPalette, content: @Composable () -> Unit) {
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = if (palette.isDark) palette.cardSurface else palette.surfaceElevated,
    border = BorderStroke(0.8.dp, palette.cardStroke),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
  }
}

@Composable
internal fun JourneyHeader(text: String, palette: ReelsUiPalette) {
  Text(text = text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = palette.textSecondary)
}

@Composable
internal fun JourneyFooter(text: String, palette: ReelsUiPalette) {
  Text(text = text, fontSize = 11.5.sp, lineHeight = 15.sp, color = palette.textSecondary)
}

/** "This week you spent 42m with the Qur'an on 5 days, with Al-Mulk, Al-Kahf and 3 more." */
internal fun journeyWeekStory(
  context: Context,
  snapshot: ReadingJournalSnapshot,
  surahNames: Map<Int, String>,
  formatDuration: (Int) -> String
): String {
  val dayCount = ReelsQuranDays.week(context).count { it.counts }
  val seconds = snapshot.last7Days.sumOf { it.activeSeconds }
  if (dayCount == 0 && seconds == 0) {
    return "Your journey starts with a single ayah. Open the Qur’an today, even for a minute."
  }
  val sb = StringBuilder("This week you spent ${formatDuration(seconds)} with the Qur’an on $dayCount day${if (dayCount == 1) "" else "s"}")
  val names = ReelsQuranDays.surahs(context, 7).map { surahNames[it] ?: "Surah $it" }
  if (names.isNotEmpty()) {
    val shown = names.take(3).joinToString(", ")
    sb.append(if (names.size > 3) ", with $shown and ${names.size - 3} more" else ", with $shown")
  }
  sb.append(".")
  val hasanat = ReelsQuranDays.hasanat(context, 7)
  if (ReelsHasanat.isShown(context) && hasanat > 0) {
    sb.append(" About ${ReelsHasanat.format(hasanat)} hasanat from your plan pages, in sha Allah.")
  }
  return sb.toString()
}

// region Month calendar

/** This month, Monday first; gold days are days with the Qur'an. */
@Composable
internal fun JourneyMonthCalendar(palette: ReelsUiPalette) {
  val context = LocalContext.current
  val revision by ReelsQuranDays.revision.collectAsState()
  val now = remember { Calendar.getInstance() }
  val counted = remember(revision) { ReelsQuranDays.allDays(context) }
  val todayKey = ReelsKhatmahPlanEngine.formatDateKey(now)
  val first = remember { (now.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, 1) } }
  val dayCount = now.getActualMaximum(Calendar.DAY_OF_MONTH)
  val lead = (first.get(Calendar.DAY_OF_WEEK) - Calendar.MONDAY + 7) % 7
  val cells: List<Int?> = List(lead) { null } + (1..dayCount).toList()
  val weeks = cells.chunked(7).map { it + List(7 - it.size) { null } }

  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
      Text(
        text = "${now.getDisplayName(Calendar.MONTH, Calendar.LONG, Locale.ENGLISH)} ${now.get(Calendar.YEAR)}",
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        color = palette.textPrimary,
        modifier = Modifier.weight(1f)
      )
      Text(ReelsQuranDays.hijriMonthLabel(todayKey), fontSize = 12.sp, color = palette.textSecondary)
    }
    Row(modifier = Modifier.fillMaxWidth()) {
      listOf("M", "T", "W", "T", "F", "S", "S").forEach {
        Text(it, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = palette.textSecondary, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
      }
    }
    weeks.forEach { week ->
      Row(modifier = Modifier.fillMaxWidth()) {
        week.forEach { day ->
          Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
            if (day != null) {
              val key = todayKey.take(8) + String.format(Locale.US, "%02d", day)
              val isCounted = key in counted
              val isToday = key == todayKey
              Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                  .size(30.dp)
                  .clip(CircleShape)
                  .background(if (isCounted) ReelsGold else Color.Transparent)
                  .border(1.5.dp, if (isToday) palette.activeBorder else Color.Transparent, CircleShape)
              ) {
                Text(
                  text = "$day",
                  fontSize = 12.sp,
                  fontWeight = if (isCounted || isToday) FontWeight.Bold else FontWeight.Normal,
                  color = when {
                    isCounted -> Color(0xFF07221C)
                    key > todayKey -> palette.textSecondary.copy(alpha = 0.5f)
                    else -> palette.textPrimary
                  }
                )
              }
            } else {
              Box(Modifier.size(30.dp))
            }
          }
        }
      }
    }
  }
}

// endregion

// region Khatmah path and surah map

@Composable
internal fun JourneyKhatmahPath(snapshot: KhatmahDaySnapshot?, palette: ReelsUiPalette, onOpenPlan: () -> Unit) {
  if (snapshot == null || !(snapshot.state.isActive || snapshot.state.isPaused)) {
    Column(modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenPlan), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text("Start a Reading Plan", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
      Text("Even 1 page a day finishes the Qur’an in under two years", fontSize = 12.sp, color = palette.textSecondary)
    }
    return
  }
  val accent = palette.emeraldAccent
  Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
    (1..30).forEach { juz ->
      Box(
        modifier = Modifier
          .weight(1f)
          .height(if (juz == snapshot.currentJuz) 14.dp else 10.dp)
          .clip(RoundedCornerShape(2.dp))
          .background(
            when {
              juz < snapshot.currentJuz -> ReelsGold
              juz == snapshot.currentJuz -> accent
              else -> palette.surfaceElevated.takeIf { palette.isDark } ?: palette.cardSurface
            }
          )
          .border(0.5.dp, palette.cardStroke, RoundedCornerShape(2.dp))
      )
    }
  }
  Text(
    "Juz’ ${snapshot.currentJuz} of 30 · Page ${snapshot.state.currentPage} of ${ReelsKhatmahPlanEngine.TOTAL_MUSHAF_PAGES}",
    fontSize = 14.sp,
    fontWeight = FontWeight.SemiBold,
    color = palette.textPrimary
  )
  ReelsMilestones.line(snapshot)?.let {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
      Icon(Icons.Filled.Flag, contentDescription = null, tint = reelsGoldText(palette), modifier = Modifier.size(14.dp))
      Text(it, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = reelsGoldText(palette))
    }
  }
  if (snapshot.state.completedKhatmahCount > 0) {
    Text("Khatmahs completed: ${snapshot.state.completedKhatmahCount} · MashaAllah", fontSize = 12.sp, color = palette.textSecondary)
  }
  Text(
    "Open Reading Plan",
    fontSize = 14.sp,
    fontWeight = FontWeight.SemiBold,
    color = palette.emeraldAccent,
    modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onOpenPlan).padding(vertical = 2.dp)
  )
}

/** 114 tiles that light up when a surah is read or listened to. */
@Composable
internal fun JourneySurahMap(palette: ReelsUiPalette) {
  val context = LocalContext.current
  val revision by ReelsQuranDays.revision.collectAsState()
  val lit = remember(revision) { ReelsQuranDays.surahsEver(context) }
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    (0 until 12).forEach { row ->
      Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
        (1..10).forEach { column ->
          val sura = row * 10 + column
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .weight(1f)
              .height(24.dp)
              .clip(RoundedCornerShape(5.dp))
              .background(
                when {
                  sura > 114 -> Color.Transparent
                  sura in lit -> ReelsGold
                  else -> if (palette.isDark) palette.background else palette.cardSurface
                }
              )
          ) {
            if (sura <= 114) {
              Text(
                "$sura",
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (sura in lit) Color(0xFF07221C) else palette.textSecondary
              )
            }
          }
        }
      }
    }
  }
}

// endregion

// region Hasanat

@Composable
internal fun JourneyHasanat(palette: ReelsUiPalette, stat: @Composable (label: String, value: String, modifier: Modifier) -> Unit) {
  val context = LocalContext.current
  val revision by ReelsQuranDays.revision.collectAsState()
  var shown by remember { mutableStateOf(ReelsHasanat.isShown(context)) }
  if (shown) {
    Row(modifier = Modifier.fillMaxWidth()) {
      val today = remember(revision) { ReelsQuranDays.hasanat(context, 1) }
      val week = remember(revision) { ReelsQuranDays.hasanat(context, 7) }
      val all = remember(revision) { ReelsQuranDays.hasanat(context, null) }
      stat("Today", "≈ ${ReelsHasanat.format(today)}", Modifier.weight(1f))
      stat("7 Days", "≈ ${ReelsHasanat.format(week)}", Modifier.weight(1f))
      stat("All", "≈ ${ReelsHasanat.format(all)}", Modifier.weight(1f))
    }
  }
  Row(verticalAlignment = Alignment.CenterVertically) {
    Text("Show Hasanat Estimate", fontSize = 14.sp, color = palette.textPrimary, modifier = Modifier.weight(1f))
    Switch(
      checked = shown,
      onCheckedChange = {
        shown = it
        ReelsHasanat.setShown(context, it)
      },
      colors = SwitchDefaults.colors(checkedTrackColor = palette.accentFill, checkedThumbColor = palette.onAccentFill)
    )
  }
}

// endregion

// region Monthly recap

private data class RecapAyah(val sura: Int, val ayah: Int, val arabic: String, val translation: String?, val reference: String)

/** "Indeed, with hardship comes ease" (94:6) when nothing was kept this month. */
private val recapFallback = 94 to 6

/** A preview of the recap card, choose among the ayahs kept this month, share as image or video. */
@Composable
internal fun ColumnScope.JourneyMonthlyRecap(palette: ReelsUiPalette) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val revision by ReelsQuranDays.revision.collectAsState()
  val now = remember { Calendar.getInstance() }
  val monthPrefix = ReelsKhatmahPlanEngine.formatDateKey(now).take(7)
  val kept = remember(revision) { ReelsQuranDays.keptAyahs(context, monthPrefix) }
  var choice by remember { mutableStateOf<Pair<Int, Int>?>(null) }
  var menuOpen by remember { mutableStateOf(false) }
  var bitmap by remember { mutableStateOf<Bitmap?>(null) }
  var ayah by remember { mutableStateOf<RecapAyah?>(null) }
  val selected = choice ?: kept.firstOrNull() ?: recapFallback

  LaunchedEffect(selected, revision) {
    val result = withContext(Dispatchers.IO) {
      val (sura, number) = selected
      val catalog = ReelsTranslationCatalog.loadCachedOrDefaultCatalog(context)
      val page = ReelsQuranRepository.quranInfo.getPageFromSuraAyah(sura, number)
      val verse = ReelsQuranRepository.loadPageVerses(context, page, catalog, forceIncludeArabic = true)
        .verses.firstOrNull { it.sura == sura && it.ayah == number } ?: return@withContext null
      val name = ReelsQuranRepository.loadSurahList(context).firstOrNull { it.number == sura }?.name ?: "Surah $sura"
      val item = RecapAyah(
        sura, number, verse.arabicText.orEmpty(),
        verse.texts.firstOrNull()?.text?.let(ReelsQuranRepository::stripInlineFootnoteMarkers),
        "$name • $sura:$number"
      )
      val month = "${now.getDisplayName(Calendar.MONTH, Calendar.LONG, Locale.ENGLISH)} ${now.get(Calendar.YEAR)} · ${ReelsQuranDays.hijriMonthLabel(ReelsKhatmahPlanEngine.formatDateKey(now))}"
      val surahCount = ReelsQuranDays.surahs(context, now.get(Calendar.DAY_OF_MONTH)).size
      item to renderRecapBitmap(context, item, ReelsQuranDays.daysThisMonth(context), surahCount, month)
    }
    ayah = result?.first
    bitmap = result?.second
  }

  bitmap?.let {
    Image(
      bitmap = it.asImageBitmap(),
      contentDescription = "Monthly recap card",
      modifier = Modifier.widthIn(max = 260.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).align(Alignment.CenterHorizontally)
    )
  }
  if (kept.size > 1) {
    Box {
      Text(
        "Ayah: ${ayah?.reference ?: ""} ▾",
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = palette.textPrimary,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { menuOpen = true }.padding(vertical = 4.dp)
      )
      DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
        kept.forEach { verse ->
          DropdownMenuItem(text = { Text("${verse.first}:${verse.second}") }, onClick = { choice = verse; menuOpen = false })
        }
      }
    }
  }
  Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable(enabled = bitmap != null) {
        bitmap?.let { shareRecapBitmap(context, it) }
      }.padding(vertical = 6.dp)
    ) {
      Icon(Icons.Filled.Image, contentDescription = null, tint = palette.emeraldAccent, modifier = Modifier.size(18.dp))
      Text("Share as Image", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = palette.emeraldAccent)
    }
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = ayah != null) {
        val item = ayah ?: return@clickable
        scope.launch(Dispatchers.IO) { launchAyahShareStudio(context, item.sura, item.ayah, asVideo = true) }
      }.padding(vertical = 6.dp)
    ) {
      Icon(Icons.Filled.Videocam, contentDescription = null, tint = palette.emeraldAccent, modifier = Modifier.size(18.dp))
      Text("Share as Video", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = palette.emeraldAccent)
    }
  }
}

/** The image people share: one ayah, the month, the days and the surahs (4:5, 1080×1350). */
private fun renderRecapBitmap(context: Context, ayah: RecapAyah, days: Int, surahs: Int, month: String): Bitmap {
  val width = 1080
  val height = 1350
  val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
  val canvas = Canvas(bitmap)
  canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), Paint().apply {
    shader = LinearGradient(0f, 0f, 0f, height.toFloat(), 0xFF0E4A38.toInt(), 0xFF07221C.toInt(), Shader.TileMode.CLAMP)
  })
  val gold = 0xFFE8C987.toInt()
  val margin = 96
  val textWidth = width - margin * 2
  fun paint(size: Float, color: Int, bold: Boolean = false, typeface: Typeface? = null) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
    textSize = size
    this.color = color
    this.typeface = typeface ?: Typeface.create(Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL)
  }
  fun layout(text: String, p: TextPaint, maxLines: Int = Int.MAX_VALUE) =
    StaticLayout.Builder.obtain(text, 0, text.length, p, textWidth)
      .setAlignment(Layout.Alignment.ALIGN_CENTER)
      .setLineSpacing(0f, 1.15f)
      .setMaxLines(maxLines)
      .setEllipsize(android.text.TextUtils.TruncateAt.END)
      .build()
  fun draw(l: StaticLayout, top: Float) {
    canvas.save(); canvas.translate(margin.toFloat(), top); l.draw(canvas); canvas.restore()
  }

  draw(layout("MY MONTH WITH THE QUR’AN", paint(34f, gold, bold = true).apply { letterSpacing = 0.12f }), 96f)
  draw(layout(month, paint(36f, 0xBFFFFFFF.toInt())), 150f)

  val arabicTypeface = runCatching { Typeface.createFromAsset(context.assets, "uthmanic_hafs_ver13.ttf") }.getOrNull()
  val arabic = layout(ayah.arabic, paint(66f, 0xFFFFFFFF.toInt(), typeface = arabicTypeface), maxLines = 6)
  val translation = ayah.translation?.let { layout(it, paint(38f, 0xD9FFFFFF.toInt()), maxLines = 6) }
  val reference = layout(ayah.reference, paint(34f, gold, bold = true))
  val blockHeight = arabic.height + 40 + (translation?.height?.plus(30) ?: 0) + reference.height
  var y = ((height - blockHeight) / 2f).coerceAtLeast(260f)
  draw(arabic, y); y += arabic.height + 40
  translation?.let { draw(it, y); y += it.height + 30 }
  draw(reference, y)

  draw(layout("The ayah that stayed with me", paint(32f, 0xB3FFFFFF.toInt())), height - 300f)
  draw(
    layout("$days day${if (days == 1) "" else "s"} with the Qur’an   ·   $surahs surah${if (surahs == 1) "" else "s"}", paint(32f, 0xD9FFFFFF.toInt(), bold = true)),
    height - 236f
  )
  draw(layout("Video Quran", paint(28f, 0x8CFFFFFF.toInt(), bold = true).apply { letterSpacing = 0.08f }), height - 150f)
  return bitmap
}

private fun shareRecapBitmap(context: Context, bitmap: Bitmap) {
  runCatching {
    val dir = File(context.cacheDir, "shared_cards").apply { mkdirs() }
    val file = File(dir, "monthly_recap.png")
    file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    val uri = FileProvider.getUriForFile(context, context.getString(R.string.file_authority), file)
    val send = Intent(Intent.ACTION_SEND).apply {
      type = "image/png"
      putExtra(Intent.EXTRA_STREAM, uri)
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, "My month with the Qur’an").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
  }
}

// endregion

// region Home row

/**
 * The quick way into My Qur'an Journey from Home: days this month and surahs so far, with this
 * week's dots when no Reading Plan card is already showing them.
 */
@Composable
internal fun JourneyHomeRow(palette: ReelsUiPalette, showWeek: Boolean, onClick: () -> Unit) {
  val context = LocalContext.current
  val revision by ReelsQuranDays.revision.collectAsState()
  val journal by RecitationMilestoneTracker.journalState.collectAsState()
  val countsToday = journal.todaySeconds >= ReelsQuranDays.JOURNAL_THRESHOLD_SECONDS
  val days = remember(revision, countsToday) { ReelsQuranDays.daysThisMonth(context) }
  val surahs = remember(revision) { ReelsQuranDays.surahsEver(context).size }
  val subtitle = if (days == 0 && surahs == 0) {
    "Your journey starts with a single ayah"
  } else {
    val daysText = "$days day${if (days == 1) "" else "s"} this month"
    if (surahs > 0) "$daysText · $surahs of 114 surahs" else daysText
  }
  val gold = reelsGoldText(palette).takeIf { !palette.isDark } ?: ReelsGold
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = palette.cardSurface,
    border = BorderStroke(0.8.dp, palette.cardStroke),
    modifier = Modifier
      .fillMaxWidth()
      .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 2.dp)
      .clip(RoundedCornerShape(14.dp))
      .clickable(onClick = onClick)
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, tint = gold, modifier = Modifier.size(20.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.reels_journal_title),
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.textPrimary,
            maxLines = 1
          )
          Text(text = subtitle, fontSize = 12.sp, color = palette.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(18.dp))
      }
      if (showWeek) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { ReelsWeekDots(palette, compact = true) }
      }
    }
  }
}

/** Below the Journey row on Today when there is no Reading Plan: the way into the plan survey. */
@Composable
internal fun PlanPromptHomeRow(palette: ReelsUiPalette, onClick: () -> Unit) {
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = palette.cardSurface,
    border = BorderStroke(0.8.dp, palette.cardStroke),
    modifier = Modifier
      .fillMaxWidth()
      .padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 2.dp)
      .clip(RoundedCornerShape(14.dp))
      .clickable(onClick = onClick)
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Icon(
        Icons.Filled.CalendarMonth,
        contentDescription = null,
        tint = if (palette.isDark) ReelsGold else palette.emeraldAccent,
        modifier = Modifier.size(20.dp)
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "Make a Reading Plan",
          fontSize = 14.sp,
          fontWeight = FontWeight.SemiBold,
          color = palette.textPrimary,
          maxLines = 1
        )
        Text(text = "4 quick questions to find your pace", fontSize = 12.sp, color = palette.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
      }
      Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(18.dp))
    }
  }
}

/** Half-width Journey tile, used on Today when Saved & Tags sits beside it. */
@Composable
internal fun JourneyHomeTile(palette: ReelsUiPalette, onClick: () -> Unit, modifier: Modifier = Modifier) {
  val context = LocalContext.current
  val revision by ReelsQuranDays.revision.collectAsState()
  val journal by RecitationMilestoneTracker.journalState.collectAsState()
  val countsToday = journal.todaySeconds >= ReelsQuranDays.JOURNAL_THRESHOLD_SECONDS
  val days = remember(revision, countsToday) { ReelsQuranDays.daysThisMonth(context) }
  val gold = reelsGoldText(palette).takeIf { !palette.isDark } ?: ReelsGold
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = palette.cardSurface,
    border = BorderStroke(0.8.dp, palette.cardStroke),
    modifier = modifier
      .clip(RoundedCornerShape(14.dp))
      .clickable(onClick = onClick)
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, tint = gold, modifier = Modifier.size(20.dp))
      Text(
        text = stringResource(R.string.reels_journal_title),
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        color = palette.textPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
      Text(
        text = if (days == 0) "Starts with a single ayah" else "$days day${if (days == 1) "" else "s"} this month",
        fontSize = 12.sp,
        color = palette.textSecondary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
      )
    }
  }
}

// endregion
