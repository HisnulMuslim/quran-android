package com.hisnulmuslimdua.reels

import android.text.format.DateFormat
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material.icons.filled.MyLocation
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import android.widget.Toast
import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

/**
 * Today's prayer times, each with the reading that follows it: the plan block after each Salah and
 * Before Sleep under Isha. City, method and the Hijri adjustment sit at the bottom with the note
 * that times are calculated. Opened from both widgets, Home and Settings. iOS: VQPrayerTimesSheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReelsPrayerTimesSheet(
  onOpenBlock: (KhatmahBlock) -> Unit,
  onReciteNight: () -> Unit,
  onOpenPlan: () -> Unit,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val palette = LocalReelsPalette.current
  val planState by ReelsKhatmahStore.observe(context).collectAsState()
  var hijriOffset by remember { mutableIntStateOf(ReelsHijriAdjustment.get(context)) }
  var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
  var showCityPicker by remember { mutableStateOf(false) }
  var showMethodPicker by remember { mutableStateOf(false) }
  // "Use my location": exact coordinates for wherever the user is (desert, on the road).
  var detecting by remember { mutableStateOf(false) }
  var fromDevice by remember { mutableStateOf(ReelsPrayerLocation.isFromDevice(context)) }
  val detectNow: () -> Unit = {
    detecting = true
    ReelsPrayerLocation.detectAsync(context) { label ->
      detecting = false
      fromDevice = ReelsPrayerLocation.isFromDevice(context)
      Toast.makeText(
        context,
        if (label != null) context.getString(R.string.reels_prayer_location_updated, label)
        else context.getString(R.string.reels_prayer_location_failed),
        Toast.LENGTH_SHORT
      ).show()
    }
  }
  val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
    if (granted) detectNow()
    else Toast.makeText(context, R.string.reels_prayer_location_denied, Toast.LENGTH_LONG).show()
  }
  val useMyLocation: () -> Unit = {
    if (ReelsPrayerLocation.hasPermission(context)) detectNow()
    else permissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
  }
  LaunchedEffect(Unit) {
    while (true) {
      delay(1_000)
      now = System.currentTimeMillis()
    }
  }
  // Recomputed at most once a minute (and when settings change); the countdown text ticks each second.
  val minute = now / 60_000L
  val state = remember(minute, planState, hijriOffset) {
    ReelsPrayerTimesWidget.computeState(context, Calendar.getInstance().apply { timeInMillis = now })
  }
  val snapshot = remember(minute, planState) {
    if (planState.isActive && !planState.isPaused && !state.isTomorrow) {
      ReelsKhatmahStore.buildSnapshot(context, { ReelsTodayWidget.surahNameForPage(context, it) })
    } else null
  }
  val nightOn = ReelsNightRecitation.isEnabled(context)
  // The night open now (after Isha, or after midnight until Fajr) and the shown day's evening.
  val currentNightKey = remember(minute) { ReelsNightRecitation.currentNightKey(context) }
  val nightDone = currentNightKey?.let { ReelsNightRecitation.isCompleted(context, it) } == true
  val shownEveningKey = remember(state.dayMillis) {
    ReelsKhatmahPlanEngine.formatDateKey(Calendar.getInstance().apply { timeInMillis = state.dayMillis })
  }
  val eveningDone = remember(minute, shownEveningKey) { ReelsNightRecitation.isCompleted(context, shownEveningKey) }
  // After midnight last night's Before Sleep can still be recited (until Fajr), above today's list.
  val lastNightOpen = !state.isTomorrow && currentNightKey != null && currentNightKey != shownEveningKey && !nightDone
  val nightOpensAt = remember(minute) { ReelsNightRecitation.windowFor(context, Calendar.getInstance()).first }

  BackHandler(onBack = onDismiss)
  // A full page (not a sheet): it is a destination of its own, opened from widgets, notifications,
  // Home and Settings. Surface keeps taps from reaching whatever is underneath.
  Surface(modifier = Modifier.fillMaxSize(), color = palette.background, contentColor = palette.textPrimary) {
    Column(modifier = Modifier.fillMaxSize()) {
    Surface(color = palette.toolbarBg) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .statusBarsPadding()
          .height(56.dp)
          .padding(start = 6.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        IconButton(onClick = onDismiss, modifier = Modifier.size(40.dp)) {
          Icon(
            Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.reels_about_close),
            tint = palette.textPrimary
          )
        }
        Spacer(modifier = Modifier.width(4.dp))
        Text(
          text = stringResource(R.string.reels_prayer_sheet_title),
          fontSize = 18.sp,
          fontWeight = FontWeight.Bold,
          color = palette.textPrimary
        )
      }
    }
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .weight(1f)
        .navigationBarsPadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 18.dp)
        .padding(top = 14.dp, bottom = 18.dp)
    ) {
      Text(
        text = ReelsHijriAdjustment.label(state.hijri),
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold,
        color = palette.gold(),
        modifier = Modifier.padding(top = 4.dp)
      )
      val gregorian = DateFormat.format(
        DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEdMMMM"), Date(state.dayMillis)
      ).toString()
      Text(
        text = (if (state.isTomorrow) context.getString(R.string.reels_prayer_widget_tomorrow_fmt, gregorian) else gregorian) +
          " · " + planState.cityName,
        fontSize = 13.sp,
        color = palette.textSecondary
      )

      // Next prayer with a live countdown.
      val remaining = (state.next.atMillis - now).coerceAtLeast(0L) / 1000
      Text(
        text = stringResource(
          R.string.reels_prayer_sheet_next_fmt,
          rowName(context, state.next.kind),
          String.format(Locale.US, "%d:%02d:%02d", remaining / 3600, (remaining / 60) % 60, remaining % 60)
        ),
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        color = palette.mint(),
        modifier = Modifier.padding(top = 10.dp, bottom = 8.dp)
      )

      // After Isha the list shows tomorrow; tonight's Before Sleep still leads (also after midnight).
      if ((state.isTomorrow || lastNightOpen) && nightOn) {
        ReadingLine(
          icon = Icons.Filled.Bedtime,
          text = context.getString(if (nightDone) R.string.reels_prayer_sheet_night_done else R.string.reels_prayer_sheet_night_tonight),
          action = if (nightDone) null else stringResource(R.string.reels_widget_action_recite),
          palette = palette,
          gold = true,
          indent = false,
          onAction = onReciteNight
        )
      }

      state.rows.forEach { row ->
        PrayerRow(row = row, palette = palette)
        val block = snapshot?.blocks?.firstOrNull { it.prayerSlot != null && it.prayerSlot == row.kind.slot }
        if (block != null) {
          ReadingLine(
            icon = if (block.isCompleted) Icons.Filled.CheckCircle else null,
            text = blockLabel(context, block),
            action = if (block.isCompleted) null else stringResource(R.string.reels_widget_action_read),
            palette = palette,
            onAction = { onOpenBlock(block) }
          )
        }
        if (row.kind == PrayerTimesRowKind.ISHA && nightOn && !state.isTomorrow) {
          ReadingLine(
            icon = Icons.Filled.Bedtime,
            text = if (eveningDone) {
              context.getString(R.string.reels_prayer_sheet_night_done)
            } else {
              context.getString(R.string.reels_prayer_sheet_night_fmt, ReelsPrayerTimeCalculator.formatMinutes12h(nightOpensAt))
            },
            action = if (eveningDone) null else stringResource(R.string.reels_widget_action_recite),
            palette = palette,
            gold = true,
            onAction = onReciteNight
          )
        }
      }
      // A one-session plan (no Salah slots): its block under the list.
      snapshot?.blocks?.filter { it.prayerSlot == null }?.forEach { block ->
        ReadingLine(
          icon = if (block.isCompleted) Icons.Filled.CheckCircle else null,
          text = blockLabel(context, block),
          action = if (block.isCompleted) null else stringResource(R.string.reels_widget_action_read),
          palette = palette,
          onAction = { onOpenBlock(block) }
        )
      }
      if (snapshot == null && !state.isTomorrow) {
        ReadingLine(
          icon = null,
          text = context.getString(R.string.reels_widget_start_detail),
          action = stringResource(R.string.reels_widget_action_start),
          palette = palette,
          onAction = onOpenPlan
        )
      }

      HorizontalDivider(modifier = Modifier.padding(vertical = 14.dp), color = palette.rowDivider)

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(10.dp))
          .clickable(enabled = !detecting, onClick = useMyLocation)
          .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Icon(Icons.Filled.MyLocation, contentDescription = null, tint = palette.mint(), modifier = Modifier.size(20.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(stringResource(R.string.reels_prayer_location_use), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = palette.mint())
          Text(
            text = if (fromDevice) context.getString(R.string.reels_prayer_location_using, planState.cityName)
            else stringResource(R.string.reels_prayer_location_use_desc),
            fontSize = 11.5.sp,
            color = palette.textSecondary
          )
        }
        if (detecting) {
          CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = palette.mint())
        }
      }
      SettingLink(stringResource(R.string.reels_prayer_sheet_city), planState.cityName, palette) { showCityPicker = true }
      SettingLink(stringResource(R.string.reels_prayer_sheet_method), planState.calcMethod.displayName, palette) { showMethodPicker = true }
      Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
        Column(modifier = Modifier.weight(1f)) {
          Text(stringResource(R.string.reels_hijri_adjust_title), fontSize = 14.sp, color = palette.textPrimary)
          Text(
            text = when {
              hijriOffset == 0 -> stringResource(R.string.reels_hijri_adjust_desc)
              else -> (if (hijriOffset > 0) "+" else "−") + kotlin.math.abs(hijriOffset) + " · " +
                context.getString(R.string.reels_hijri_adjust_desc)
            },
            fontSize = 11.5.sp,
            lineHeight = 15.sp,
            color = palette.textSecondary
          )
        }
        IconButton(
          onClick = {
            hijriOffset = (hijriOffset - 1).coerceIn(ReelsHijriAdjustment.RANGE)
            ReelsHijriAdjustment.set(context, hijriOffset)
          },
          enabled = hijriOffset > ReelsHijriAdjustment.RANGE.first
        ) { Icon(Icons.Filled.Remove, contentDescription = stringResource(R.string.reels_hijri_adjust_earlier)) }
        IconButton(
          onClick = {
            hijriOffset = (hijriOffset + 1).coerceIn(ReelsHijriAdjustment.RANGE)
            ReelsHijriAdjustment.set(context, hijriOffset)
          },
          enabled = hijriOffset < ReelsHijriAdjustment.RANGE.last
        ) { Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.reels_hijri_adjust_later)) }
      }
      Text(
        text = stringResource(R.string.reels_prayer_sheet_note),
        fontSize = 11.5.sp,
        lineHeight = 15.sp,
        color = palette.textSecondary,
        modifier = Modifier.padding(top = 10.dp)
      )
    }
    }
  }

  if (showCityPicker) {
    PrayerCityPickerDialog(
      currentCity = planState.cityName,
      palette = palette,
      onSelectCity = { preset ->
        ReelsKhatmahStore.updatePrayerSettings(
          context = context,
          prayerTimesEnabled = true,
          cityName = preset.name,
          latitude = preset.latitude,
          longitude = preset.longitude,
          calcMethod = preset.defaultMethod,
          asrMadhab = preset.defaultMadhab
        )
        ReelsPrayerLocation.onCityChosenManually(context)
        fromDevice = false
        showCityPicker = false
      },
      onDismiss = { showCityPicker = false }
    )
  }
  if (showMethodPicker) {
    PrayerMethodPickerDialog(
      selected = planState.calcMethod,
      palette = palette,
      onSelect = { method ->
        ReelsKhatmahStore.updatePrayerSettings(context, calcMethod = method)
        ReelsTodayWidget.requestUpdate(context)
        showMethodPicker = false
      },
      onDismiss = { showMethodPicker = false }
    )
  }
}

@Composable
private fun PrayerRow(row: PrayerTimesRow, palette: ReelsUiPalette) {
  val context = LocalContext.current
  val highlight = when (row.status) {
    PrayerRowStatus.NEXT -> palette.mint()
    PrayerRowStatus.NOW -> palette.gold()
    else -> null
  }
  val textColor = when (row.status) {
    PrayerRowStatus.PAST -> palette.textSecondary.copy(alpha = 0.7f)
    else -> highlight ?: palette.textPrimary
  }
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(top = 6.dp)
      .clip(RoundedCornerShape(12.dp))
      .background(highlight?.copy(alpha = 0.14f) ?: Color.Transparent)
      .padding(horizontal = 12.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Text(
      text = rowName(context, row.kind),
      fontSize = 16.sp,
      fontWeight = FontWeight.SemiBold,
      color = textColor,
      modifier = Modifier.weight(1f)
    )
    val tag = when (row.status) {
      PrayerRowStatus.NOW -> stringResource(R.string.reels_prayer_widget_now)
      PrayerRowStatus.NEXT -> stringResource(R.string.reels_prayer_widget_next)
      else -> null
    }
    if (tag != null) {
      Text(tag, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = textColor, modifier = Modifier.padding(end = 10.dp))
    }
    Text(
      text = DateFormat.getTimeFormat(context).format(Date(row.atMillis)),
      fontSize = 16.sp,
      color = textColor
    )
  }
}

/** The reading tied to a prayer: indented under it, with Read / Recite. */
@Composable
private fun ReadingLine(
  icon: androidx.compose.ui.graphics.vector.ImageVector?,
  text: String,
  action: String?,
  palette: ReelsUiPalette,
  gold: Boolean = false,
  indent: Boolean = true,
  onAction: () -> Unit
) {
  val tint = if (gold) palette.gold() else palette.mint()
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(start = if (indent) 24.dp else 0.dp, top = 2.dp, bottom = if (indent) 0.dp else 6.dp, end = 4.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    if (icon != null) {
      Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(15.dp))
      Spacer(Modifier.width(6.dp))
    }
    Text(text, fontSize = 13.sp, color = palette.textSecondary, modifier = Modifier.weight(1f))
    if (action != null) {
      Surface(
        shape = RoundedCornerShape(50),
        color = tint.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.45f)),
        modifier = Modifier
          .clip(RoundedCornerShape(50))
          .clickable(onClick = onAction)
      ) {
        Text(
          action,
          fontSize = 12.sp,
          fontWeight = FontWeight.Bold,
          color = tint,
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
        )
      }
    }
  }
}

@Composable
private fun SettingLink(title: String, value: String, palette: ReelsUiPalette, onClick: () -> Unit) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(10.dp))
      .clickable(onClick = onClick)
      .padding(vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    Text(title, fontSize = 14.sp, color = palette.textPrimary, modifier = Modifier.weight(1f))
    Text(value, fontSize = 13.sp, color = palette.textSecondary, maxLines = 1)
    Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = palette.iconNeutral, modifier = Modifier.size(18.dp))
  }
}

/** Brand mint / gold (the palette's accents are neutral in some dark styles). */
private fun ReelsUiPalette.mint(): Color = if (isDark) Color(0xFF6FD3B8) else Color(0xFF0E7A5F)
private fun ReelsUiPalette.gold(): Color = if (isDark) Color(0xFFE8C987) else Color(0xFF8A6A1F)

private fun blockLabel(context: android.content.Context, block: KhatmahBlock): String {
  val pages = if (block.startPage == block.endPage) {
    context.getString(R.string.reels_widget_page_fmt, block.startPage)
  } else {
    context.getString(R.string.reels_widget_pages_fmt, block.startPage, block.endPage)
  }
  return if (block.surahSpanLabel.isBlank()) pages else "$pages · ${block.surahSpanLabel}"
}

private fun rowName(context: android.content.Context, kind: PrayerTimesRowKind): String = context.getString(
  when (kind) {
    PrayerTimesRowKind.FAJR -> R.string.reels_khatmah_slot_fajr
    PrayerTimesRowKind.SUNRISE -> R.string.reels_prayer_widget_sunrise
    PrayerTimesRowKind.DHUHR -> R.string.reels_khatmah_slot_dhuhr
    PrayerTimesRowKind.ASR -> R.string.reels_khatmah_slot_asr
    PrayerTimesRowKind.MAGHRIB -> R.string.reels_khatmah_slot_maghrib
    PrayerTimesRowKind.ISHA -> R.string.reels_khatmah_slot_isha
  }
)

/**
 * Today's header: the weekday with the Hijri date and city, and the next prayer with its countdown.
 * Plain text, no card; tapping opens the Prayer Times page. Recomputed each minute.
 */
@Composable
internal fun TodayHeaderLine(palette: ReelsUiPalette, onClick: () -> Unit) {
  val context = LocalContext.current
  val planState by ReelsKhatmahStore.observe(context).collectAsState()
  var minute by remember { mutableLongStateOf(System.currentTimeMillis() / 60_000L) }
  LaunchedEffect(Unit) {
    while (true) {
      delay(60_000L - System.currentTimeMillis() % 60_000L)
      minute = System.currentTimeMillis() / 60_000L
    }
  }
  val state = remember(minute, planState) { ReelsPrayerTimesWidget.computeState(context) }
  val mint = palette.mint()
  val nowRow = state.rows.firstOrNull { it.status == PrayerRowStatus.NOW }
  val shown = nowRow ?: state.next
  val name = ReelsPrayerTimesWidget.rowName(context, shown.kind)
  val time = DateFormat.getTimeFormat(context).format(Date(shown.atMillis))
  val mins = ((shown.atMillis - state.nowMillis) / 60_000L).coerceAtLeast(0L)
  val whenText = when {
    nowRow != null -> stringResource(R.string.reels_prayer_widget_now)
    mins < 60 -> stringResource(R.string.reels_prayer_home_in_min, mins.toInt().coerceAtLeast(1))
    else -> stringResource(R.string.reels_prayer_home_in_hm, (mins / 60).toInt(), (mins % 60).toInt())
  }
  val weekday = remember(minute) {
    java.text.SimpleDateFormat("EEEE", java.util.Locale.getDefault()).format(Date(state.nowMillis))
  }
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onClick)
      .padding(start = 18.dp, end = 14.dp, top = 10.dp, bottom = 4.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = "$weekday · " + ReelsHijriAdjustment.label(state.hijri) + " · " + planState.cityName,
        fontSize = 12.sp,
        color = palette.textSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
      Text(
        text = "$name · $time · $whenText",
        fontSize = 16.sp,
        fontWeight = FontWeight.Bold,
        color = palette.textPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
    }
    Icon(Icons.Filled.Schedule, contentDescription = stringResource(R.string.reels_prayer_sheet_title), tint = mint, modifier = Modifier.size(20.dp))
    Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = mint, modifier = Modifier.size(18.dp))
  }
}

/**
 * Home's way in: the next prayer and today's Hijri date on one line. Tapping opens the Prayer Times
 * page. Recomputed each minute. iOS: VQPrayerTimesHomeRow.
 */
@Composable
internal fun PrayerTimesHomeRow(palette: ReelsUiPalette, onClick: () -> Unit) {
  val context = LocalContext.current
  val planState by ReelsKhatmahStore.observe(context).collectAsState()
  var minute by remember { mutableLongStateOf(System.currentTimeMillis() / 60_000L) }
  LaunchedEffect(Unit) {
    while (true) {
      delay(60_000L - System.currentTimeMillis() % 60_000L)
      minute = System.currentTimeMillis() / 60_000L
    }
  }
  val state = remember(minute, planState) { ReelsPrayerTimesWidget.computeState(context) }
  val mint = palette.mint()
  val nowRow = state.rows.firstOrNull { it.status == PrayerRowStatus.NOW }
  val shown = nowRow ?: state.next
  val name = ReelsPrayerTimesWidget.rowName(context, shown.kind)
  val time = DateFormat.getTimeFormat(context).format(Date(shown.atMillis))
  val mins = ((shown.atMillis - state.nowMillis) / 60_000L).coerceAtLeast(0L)
  val whenText = when {
    nowRow != null -> stringResource(R.string.reels_prayer_widget_now)
    mins < 60 -> stringResource(R.string.reels_prayer_home_in_min, mins.toInt().coerceAtLeast(1))
    else -> stringResource(R.string.reels_prayer_home_in_hm, (mins / 60).toInt(), (mins % 60).toInt())
  }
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
    Row(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Icon(Icons.Filled.Schedule, contentDescription = null, tint = mint, modifier = Modifier.size(20.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "$name · $time · $whenText",
          fontSize = 14.sp,
          fontWeight = FontWeight.SemiBold,
          color = palette.textPrimary,
          maxLines = 1
        )
        Text(
          text = ReelsHijriAdjustment.label(state.hijri) + " · " + planState.cityName,
          fontSize = 12.sp,
          color = palette.textSecondary,
          maxLines = 1
        )
      }
      Text(
        text = stringResource(R.string.reels_prayer_sheet_title),
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        color = mint
      )
      Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = mint, modifier = Modifier.size(18.dp))
    }
  }
}
