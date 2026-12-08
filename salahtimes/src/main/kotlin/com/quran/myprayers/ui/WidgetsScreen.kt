package com.quran.myprayers.ui

import android.text.format.DateFormat
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quran.myprayers.R
import com.quran.myprayers.core.HijriCalendar
import com.quran.myprayers.core.PrayerPreferences
import com.quran.myprayers.core.PrayerSettings
import com.quran.myprayers.core.WidgetTheme
import com.quran.myprayers.widget.SalahDateTimeWidget
import com.quran.myprayers.widget.SalahPrayerTimesWidget
import com.quran.myprayers.widget.SalahUpcomingWidget
import com.quran.myprayers.widget.SalahWidgetRowStatus
import com.quran.myprayers.widget.SalahWidgetState
import com.quran.myprayers.widget.SalahWidgets
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.delay

private data class WidgetPreviewPalette(
  val bgBrush: Brush,
  val borderColor: Color?,
  val swatchBg: Color,
  val accent: Color,
  val bandNext: Color,
  val bandNow: Color,
  val nowText: Color,
  val hijri: Color,
  val text: Color,
  val secondary: Color,
  val past: Color,
  val bandEven: Color,
  val divider: Color
)

private fun previewPaletteFor(theme: WidgetTheme): WidgetPreviewPalette = when (theme) {
  WidgetTheme.CHARCOAL -> WidgetPreviewPalette(
    bgBrush = Brush.verticalGradient(listOf(Color(0xFF1C1C1F), Color(0xFF141416))),
    borderColor = Color(0xFF2A2B32),
    swatchBg = Color(0xFF1C1C1F),
    accent = Color(0xFF6FD3B8),
    bandNext = Color(0x2E6FD3B8),
    bandNow = Color(0x33E8C987),
    nowText = Color(0xFFE8C987),
    hijri = Color(0xFFE8C987),
    text = Color(0xFFECEEF2),
    secondary = Color(0xFFA6AAB6),
    past = Color(0xB3A6AAB6),
    bandEven = Color(0x7325262B),
    divider = Color(0xFF383A44)
  )
  WidgetTheme.CHARCOAL_GOLD -> WidgetPreviewPalette(
    bgBrush = Brush.verticalGradient(listOf(Color(0xFF1C1C1F), Color(0xFF141416))),
    borderColor = Color(0xFF2A2B32),
    swatchBg = Color(0xFF1C1C1F),
    accent = Color(0xFFE8C987),
    bandNext = Color(0x2EE8C987),
    bandNow = Color(0x33E8C987),
    nowText = Color(0xFFE8C987),
    hijri = Color(0xFFE8C987),
    text = Color(0xFFECEEF2),
    secondary = Color(0xFFA6AAB6),
    past = Color(0xB3A6AAB6),
    bandEven = Color(0x7325262B),
    divider = Color(0xFF383A44)
  )
  WidgetTheme.FROSTED_GLASS -> WidgetPreviewPalette(
    bgBrush = Brush.verticalGradient(listOf(Color(0xFF181B24), Color(0xFF101218))),
    borderColor = Color(0xFF2B2F3E),
    swatchBg = Color(0xFF181B24),
    accent = Color(0xFF7D8CE0),
    bandNext = Color(0x457D8CE0),
    bandNow = Color(0x33E8C987),
    nowText = Color(0xFFE8C987),
    hijri = Color(0xFFE8C987),
    text = Color(0xFFFFFFFF),
    secondary = Color(0xB8FFFFFF),
    past = Color(0x7AFFFFFF),
    bandEven = Color(0x0DFFFFFF),
    divider = Color(0x1FFFFFFF)
  )
  WidgetTheme.MIDNIGHT_GOLD -> WidgetPreviewPalette(
    bgBrush = Brush.linearGradient(listOf(Color(0xFF0D1628), Color(0xFF16233B))),
    borderColor = null,
    swatchBg = Color(0xFF0D1628),
    accent = Color(0xFF7CC4FA),
    bandNext = Color(0x387CC4FA),
    bandNow = Color(0x33E8C987),
    nowText = Color(0xFFE8C987),
    hijri = Color(0xFFE8C987),
    text = Color(0xFFFFFFFF),
    secondary = Color(0xADFFFFFF),
    past = Color(0x73FFFFFF),
    bandEven = Color(0x0AFFFFFF),
    divider = Color(0x1AFFFFFF)
  )
  WidgetTheme.EMERALD -> WidgetPreviewPalette(
    bgBrush = Brush.linearGradient(listOf(Color(0xFF0F3D33), Color(0xFF07221C))),
    borderColor = null,
    swatchBg = Color(0xFF0F3D33),
    accent = Color(0xFF6FD3B8),
    bandNext = Color(0x386FD3B8),
    bandNow = Color(0x33E8C987),
    nowText = Color(0xFFE8C987),
    hijri = Color(0xFFE8C987),
    text = Color(0xFFFFFFFF),
    secondary = Color(0xADFFFFFF),
    past = Color(0x7AFFFFFF),
    bandEven = Color(0x0CFFFFFF),
    divider = Color(0x1AFFFFFF)
  )
  WidgetTheme.LIGHT -> WidgetPreviewPalette(
    bgBrush = Brush.linearGradient(listOf(Color(0xFFFFFFFF), Color(0xFFEEF1F8))),
    borderColor = Color(0x1A181A20),
    swatchBg = Color(0xFFFFFFFF),
    accent = Color(0xFF4758B8),
    bandNext = Color(0x244758B8),
    bandNow = Color(0x269A6B1E),
    nowText = Color(0xFF9A6B1E),
    hijri = Color(0xFF9A6B1E),
    text = Color(0xFF181A20),
    secondary = Color(0xFF5A5F70),
    past = Color(0xFF8F95A6),
    bandEven = Color(0x0A181A20),
    divider = Color(0x16181A20)
  )
}

private fun WidgetTheme.labelRes(): Int = when (this) {
  WidgetTheme.CHARCOAL -> R.string.widget_style_charcoal
  WidgetTheme.CHARCOAL_GOLD -> R.string.widget_style_charcoal_gold
  WidgetTheme.FROSTED_GLASS -> R.string.widget_style_frosted_glass
  WidgetTheme.MIDNIGHT_GOLD -> R.string.widget_style_midnight_gold
  WidgetTheme.EMERALD -> R.string.widget_style_emerald
  WidgetTheme.LIGHT -> R.string.widget_style_light
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WidgetsScreen(
  settings: PrayerSettings,
  onBack: () -> Unit
) {
  val context = LocalContext.current
  var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

  LaunchedEffect(Unit) {
    while (true) {
      delay(15_000L)
      nowMillis = System.currentTimeMillis()
    }
  }

  val locale = remember(settings.language) { SalahWidgets.effectiveLocale(settings) }
  val palette = remember(settings.widgetTheme) { previewPaletteFor(settings.widgetTheme) }
  val state = remember(nowMillis, settings) {
    val now = Calendar.getInstance(TimeZone.getTimeZone(settings.timeZoneId)).apply {
      timeInMillis = nowMillis
    }
    SalahWidgets.computeState(context, now, settings)
  }

  val pin: (() -> Boolean) -> Unit = { request ->
    if (!request()) {
      Toast.makeText(context, R.string.widgets_pin_manual, Toast.LENGTH_LONG).show()
    }
  }

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text(stringResource(R.string.widgets_screen_title)) },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = null
            )
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = MaterialTheme.colorScheme.surface,
          titleContentColor = MaterialTheme.colorScheme.onSurface
        )
      )
    },
    containerColor = MaterialTheme.colorScheme.background
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 16.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
      // Style Switcher
      WidgetStyleSwitcherCard(
        selected = settings.widgetTheme,
        onSelect = { theme ->
          PrayerPreferences.update(context) { it.copy(widgetTheme = theme) }
        }
      )

      // 1. Full Prayer Times Widget with Bands (3:4 portrait)
      WidgetShowcaseCard(
        title = stringResource(R.string.widget_prayer_name),
        description = stringResource(R.string.widget_prayer_desc),
        onAdd = { pin { SalahPrayerTimesWidget.requestPin(context) } }
      ) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
          PrayerTimesWidgetPreview(
            state = state,
            locale = locale,
            palette = palette,
            modifier = Modifier.widthIn(max = 264.dp)
          )
        }
      }

      // 2. Small Upcoming Salah Widget
      WidgetShowcaseCard(
        title = stringResource(R.string.widget_upcoming_name),
        description = stringResource(R.string.widget_upcoming_desc),
        onAdd = { pin { SalahUpcomingWidget.requestPin(context) } }
      ) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
          UpcomingSalahWidgetPreview(
            state = state,
            locale = locale,
            palette = palette,
            modifier = Modifier.width(176.dp)
          )
        }
      }

      // 3. Small Hijri & Gregorian Date + Big Time Widget
      WidgetShowcaseCard(
        title = stringResource(R.string.widget_datetime_name),
        description = stringResource(R.string.widget_datetime_desc),
        onAdd = { pin { SalahDateTimeWidget.requestPin(context) } }
      ) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
          DateTimeWidgetPreview(
            nowMillis = nowMillis,
            settings = settings,
            locale = locale,
            palette = palette,
            modifier = Modifier.width(176.dp)
          )
        }
      }

      Spacer(modifier = Modifier.height(12.dp))
    }
  }
}

@Composable
private fun WidgetStyleSwitcherCard(
  selected: WidgetTheme,
  onSelect: (WidgetTheme) -> Unit
) {
  Surface(
    shape = RoundedCornerShape(18.dp),
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 1.dp,
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(modifier = Modifier.padding(vertical = 14.dp)) {
      Text(
        text = stringResource(R.string.widget_style_title),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(horizontal = 16.dp)
      )
      Spacer(modifier = Modifier.height(10.dp))
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState())
          .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        WidgetTheme.entries.forEach { theme ->
          val itemPalette = previewPaletteFor(theme)
          val isSelected = theme == selected
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = if (isSelected) {
              MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
            } else {
              MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            },
            border = BorderStroke(
              width = if (isSelected) 1.5.dp else 1.dp,
              color = if (isSelected) {
                MaterialTheme.colorScheme.primary
              } else {
                MaterialTheme.colorScheme.outlineVariant
              }
            ),
            modifier = Modifier
              .clip(RoundedCornerShape(999.dp))
              .clickable { onSelect(theme) }
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
              val rimColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
              Canvas(modifier = Modifier.size(16.dp)) {
                drawArc(
                  color = itemPalette.swatchBg,
                  startAngle = 90f,
                  sweepAngle = 180f,
                  useCenter = true
                )
                drawArc(
                  color = itemPalette.accent,
                  startAngle = 270f,
                  sweepAngle = 180f,
                  useCenter = true
                )
                drawCircle(
                  color = rimColor,
                  style = Stroke(width = 1.dp.toPx())
                )
              }
              Text(
                text = stringResource(theme.labelRes()),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = if (isSelected) {
                  MaterialTheme.colorScheme.primary
                } else {
                  MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun WidgetShowcaseCard(
  title: String,
  description: String,
  onAdd: () -> Unit,
  preview: @Composable () -> Unit
) {
  Surface(
    shape = RoundedCornerShape(18.dp),
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 1.dp,
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface
      )
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = description,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
      Spacer(modifier = Modifier.height(14.dp))
      preview()
      Spacer(modifier = Modifier.height(14.dp))
      Button(
        onClick = onAdd,
        modifier = Modifier.fillMaxWidth()
      ) {
        Icon(
          imageVector = Icons.Default.Add,
          contentDescription = null,
          modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(stringResource(R.string.widgets_add_button))
      }
    }
  }
}

@Composable
private fun PrayerTimesWidgetPreview(
  state: SalahWidgetState,
  locale: Locale,
  palette: WidgetPreviewPalette,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val hijriLabel = "${state.hijri.day} ${HijriCalendar.hijriMonthName(state.hijri.month1Based, locale)} ${state.hijri.year}"
  val gregorianRaw = SalahWidgets.formatPattern("EEEdMMM", state.dayMillis, state.timeZoneId, locale)
  val gregorianLabel = gregorianRaw

  val shape = RoundedCornerShape(22.dp)
  Column(
    modifier = modifier
      .fillMaxWidth()
      .clip(shape)
      .background(palette.bgBrush)
      .then(if (palette.borderColor != null) Modifier.border(1.dp, palette.borderColor, shape) else Modifier)
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(start = 12.dp, top = 12.dp, end = 12.dp, bottom = 8.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          text = hijriLabel,
          color = palette.hijri,
          fontSize = 15.sp,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = state.cityName.uppercase(locale),
          color = palette.secondary,
          fontSize = 11.sp,
          fontWeight = FontWeight.Bold,
          maxLines = 1
        )
      }
      Text(
        text = gregorianLabel,
        color = palette.secondary,
        fontSize = 12.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
      Spacer(modifier = Modifier.height(6.dp))
      val activeIqama = state.activeIqama
      val countdown = if (activeIqama != null) {
        stringResource(R.string.iqama_short_fmt, formatLiveCountdown(activeIqama.iqamaEndMillis - state.nowMillis))
      } else {
        formatLiveCountdown(state.next.atMillis - state.nowMillis)
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Bottom
      ) {
        Text(
          text = stringResource((activeIqama?.slot ?: state.next.slot).labelRes()),
          color = if (activeIqama != null) palette.nowText else palette.text,
          fontSize = 19.sp,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = countdown,
          color = if (activeIqama != null) palette.nowText else palette.accent,
          fontSize = 17.sp,
          fontWeight = FontWeight.Bold,
          style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
          maxLines = 1
        )
      }
    }

    HorizontalDivider(color = palette.divider, thickness = 1.dp)

    state.rows.forEachIndexed { index, row ->
      val bg = when (row.status) {
        SalahWidgetRowStatus.NEXT -> palette.bandNext
        SalahWidgetRowStatus.NOW -> palette.bandNow
        else -> if (index % 2 == 0) palette.bandEven else Color.Transparent
      }
      val textColor = when (row.status) {
        SalahWidgetRowStatus.NEXT -> palette.accent
        SalahWidgetRowStatus.NOW -> palette.nowText
        SalahWidgetRowStatus.PAST -> palette.past
        SalahWidgetRowStatus.UPCOMING -> palette.text
      }
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .background(bg)
          .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          text = stringResource(row.slot.labelRes()),
          color = textColor,
          fontSize = 14.sp,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.weight(1f)
        )
        when (row.status) {
          SalahWidgetRowStatus.NEXT -> Text(
            text = stringResource(R.string.widget_next),
            color = textColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(end = 10.dp)
          )
          SalahWidgetRowStatus.NOW -> Text(
            text = stringResource(R.string.widget_now),
            color = textColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(end = 10.dp)
          )
          else -> Unit
        }
        Text(
          text = SalahWidgets.formatTime(context, row.atMillis, state.timeZoneId, locale),
          color = textColor,
          fontSize = 14.sp,
          style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
          maxLines = 1
        )
      }
      if (index < state.rows.lastIndex) {
        HorizontalDivider(color = palette.divider, thickness = 1.dp)
      }
    }

    HorizontalDivider(color = palette.divider, thickness = 1.dp)
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Text(
        text = stringResource(R.string.last_third_short),
        color = palette.secondary,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.weight(1f)
      )
      Text(
        text = SalahWidgets.formatTime(context, state.lastThirdMillis, state.timeZoneId, locale),
        color = palette.secondary,
        fontSize = 11.sp,
        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
        maxLines = 1
      )
    }
  }
}

@Composable
private fun UpcomingSalahWidgetPreview(
  state: SalahWidgetState,
  locale: Locale,
  palette: WidgetPreviewPalette,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val countdown = formatLiveCountdown(state.next.atMillis - state.nowMillis)

  val shape = RoundedCornerShape(22.dp)
  Column(
    modifier = modifier
      .height(176.dp)
      .clip(shape)
      .background(palette.bgBrush)
      .then(if (palette.borderColor != null) Modifier.border(1.dp, palette.borderColor, shape) else Modifier)
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .weight(1f)
        .padding(start = 14.dp, top = 12.dp, end = 14.dp, bottom = 8.dp),
      verticalArrangement = Arrangement.SpaceBetween
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          text = stringResource(R.string.widget_next_salah_label),
          color = palette.hijri,
          fontSize = 10.sp,
          fontWeight = FontWeight.Bold,
          maxLines = 1
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = state.cityName.uppercase(locale),
          color = palette.secondary,
          fontSize = 10.sp,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }

      Column(
        modifier = Modifier
          .fillMaxWidth()
          .weight(1f),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
      ) {
        Text(
          text = stringResource(state.next.slot.labelRes()),
          color = palette.text,
          fontSize = 26.sp,
          fontWeight = FontWeight.Bold,
          textAlign = TextAlign.Center,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        Text(
          text = SalahWidgets.formatTime(context, state.next.atMillis, state.timeZoneId, locale),
          color = palette.secondary,
          fontSize = 14.sp,
          textAlign = TextAlign.Center,
          style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
          maxLines = 1
        )
      }
    }

    HorizontalDivider(color = palette.divider, thickness = 1.dp)

    Box(
      modifier = Modifier
        .fillMaxWidth()
        .background(palette.bandNext)
        .padding(horizontal = 12.dp, vertical = 9.dp),
      contentAlignment = Alignment.Center
    ) {
      Text(
        text = countdown,
        color = palette.accent,
        fontSize = 17.sp,
        fontWeight = FontWeight.Bold,
        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
        maxLines = 1
      )
    }
  }
}

@Composable
private fun DateTimeWidgetPreview(
  nowMillis: Long,
  settings: PrayerSettings,
  locale: Locale,
  palette: WidgetPreviewPalette,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val is24h = remember(context) { DateFormat.is24HourFormat(context) }
  val tz = remember(settings.timeZoneId) { TimeZone.getTimeZone(settings.timeZoneId) }
  val nowDate = Date(nowMillis)
  val clockPattern = if (is24h) "HH:mm" else "h:mm"
  val clockText = SimpleDateFormat(clockPattern, locale).apply { timeZone = tz }.format(nowDate)
  val amPmText = if (is24h) "" else SimpleDateFormat("a", locale).apply { timeZone = tz }.format(nowDate)

  val localCal = Calendar.getInstance(tz).apply { timeInMillis = nowMillis }
  val hijri = SalahWidgets.hijriDateAt(settings, localCal)
  val hijriLabel = "${hijri.day} ${HijriCalendar.hijriMonthName(hijri.month1Based, locale)} ${hijri.year}"
  val gregorianLabel = SalahWidgets.formatPattern("EEEdMMMyyyy", nowMillis, settings.timeZoneId, locale)

  val shape = RoundedCornerShape(22.dp)
  Column(
    modifier = modifier
      .height(176.dp)
      .clip(shape)
      .background(palette.bgBrush)
      .then(if (palette.borderColor != null) Modifier.border(1.dp, palette.borderColor, shape) else Modifier)
      .padding(horizontal = 14.dp, vertical = 12.dp),
    horizontalAlignment = Alignment.CenterHorizontally
  ) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .weight(1f),
      contentAlignment = Alignment.Center
    ) {
      Row(verticalAlignment = Alignment.Bottom) {
        Text(
          text = clockText,
          color = palette.text,
          fontSize = 40.sp,
          fontWeight = FontWeight.Bold,
          style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"),
          maxLines = 1
        )
        if (amPmText.isNotEmpty()) {
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = amPmText,
            color = palette.secondary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 6.dp),
            maxLines = 1
          )
        }
      }
    }

    Column(
      modifier = Modifier.fillMaxWidth(),
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      HorizontalDivider(color = palette.divider, thickness = 1.dp)
      Spacer(modifier = Modifier.height(8.dp))
      Text(
        text = hijriLabel,
        color = palette.hijri,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
      )
      Spacer(modifier = Modifier.height(3.dp))
      Text(
        text = gregorianLabel,
        color = palette.secondary,
        fontSize = 12.sp,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
    }
  }
}

private fun formatLiveCountdown(remainingMillis: Long): String {
  val totalSeconds = (remainingMillis.coerceAtLeast(0L) / 1000L).toInt()
  val hours = totalSeconds / 3600
  val minutes = (totalSeconds % 3600) / 60
  val seconds = totalSeconds % 60
  return if (hours > 0) {
    String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
  } else {
    String.format(Locale.US, "%d:%02d", minutes, seconds)
  }
}
