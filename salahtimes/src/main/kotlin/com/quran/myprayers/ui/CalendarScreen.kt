package com.quran.myprayers.ui

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quran.myprayers.R
import com.quran.myprayers.core.HijriCalendar
import com.quran.myprayers.core.PrayerSettings
import com.quran.myprayers.core.PrayerSlot
import com.quran.myprayers.core.PrayerTimeCalculator
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone

private data class CalendarDayCell(
  val dayOfMonth: Int,
  val hijriDay: Int,
  val hijriMonth1Based: Int,
  val isToday: Boolean
)

@Composable
fun CalendarScreen(
  settings: PrayerSettings,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val is24Hour = remember(context) { DateFormat.is24HourFormat(context) }
  val tz = remember(settings.timeZoneId) { TimeZone.getTimeZone(settings.timeZoneId) }
  val today = remember(tz) { Calendar.getInstance(tz) }
  val todayYear = today.get(Calendar.YEAR)
  val todayMonth1 = today.get(Calendar.MONTH) + 1
  val todayDay = today.get(Calendar.DAY_OF_MONTH)

  var displayedYear by remember { mutableIntStateOf(todayYear) }
  var displayedMonth1 by remember { mutableIntStateOf(todayMonth1) }
  var selectedDate by remember { mutableStateOf(Triple(todayYear, todayMonth1, todayDay)) }

  val locale = Locale.getDefault()
  val monthTitle = remember(displayedYear, displayedMonth1, locale) {
    "${HijriCalendar.gregorianMonthName(displayedMonth1, locale)} $displayedYear"
  }
  val hijriSpan = remember(displayedYear, displayedMonth1, settings.hijriOffsetDays, locale) {
    HijriCalendar.formatHijriMonthSpan(displayedYear, displayedMonth1, settings.hijriOffsetDays, locale)
  }

  val cells = remember(displayedYear, displayedMonth1, settings.hijriOffsetDays) {
    val firstOfMonth = GregorianCalendar(displayedYear, displayedMonth1 - 1, 1)
    val leadingBlanks = firstOfMonth.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY
    val daysInMonth = firstOfMonth.getActualMaximum(Calendar.DAY_OF_MONTH)
    buildList<CalendarDayCell?> {
      repeat(leadingBlanks) { add(null) }
      for (day in 1..daysInMonth) {
        val h = HijriCalendar.gregorianToHijri(
          displayedYear, displayedMonth1, day, settings.hijriOffsetDays
        )
        add(
          CalendarDayCell(
            dayOfMonth = day,
            hijriDay = h.day,
            hijriMonth1Based = h.month1Based,
            isToday = (displayedYear == todayYear && displayedMonth1 == todayMonth1 && day == todayDay)
          )
        )
      }
      while (size % 7 != 0) add(null)
    }
  }

  val selectedSchedule = remember(selectedDate, settings) {
    PrayerTimeCalculator.calculateForDate(
      year = selectedDate.first,
      month1Based = selectedDate.second,
      dayOfMonth = selectedDate.third,
      latitude = settings.latitude,
      longitude = settings.longitude,
      timeZone = tz,
      method = settings.calcMethod,
      madhab = settings.asrMadhab,
      ramadanIshaMinutes = settings.ramadanIshaMinutes,
      hijriOffsetDays = settings.hijriOffsetDays
    )
  }

  val selectedCal = remember(selectedDate, tz) {
    Calendar.getInstance(tz).apply {
      set(Calendar.YEAR, selectedDate.first)
      set(Calendar.MONTH, selectedDate.second - 1)
      set(Calendar.DAY_OF_MONTH, selectedDate.third)
    }
  }

  val weekdays = listOf(
    stringResource(R.string.weekday_sun),
    stringResource(R.string.weekday_mon),
    stringResource(R.string.weekday_tue),
    stringResource(R.string.weekday_wed),
    stringResource(R.string.weekday_thu),
    stringResource(R.string.weekday_fri),
    stringResource(R.string.weekday_sat)
  )

  val weeks = cells.chunked(7)
  val weekCount = weeks.size.coerceAtLeast(1)

  BoxWithConstraints(modifier = modifier.fillMaxSize()) {
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    val minRowHeight = (40f * fontScale).dp
    val minCardHeight = (195f * fontScale).dp
    val minChromeHeight = (74f * fontScale).dp
    val minFitHeight = minChromeHeight + minCardHeight + minRowHeight * weekCount
    val fitsViewport = maxHeight >= minFitHeight
    val extraHeight = (maxHeight - minFitHeight).coerceAtLeast(0.dp)

    val horizontalPadding = 12.dp
    val outerVPadding = (6.dp + extraHeight * 0.02f).coerceIn(6.dp, 12.dp)
    val headerToWeekdayGap = (4.dp + extraHeight * 0.02f).coerceIn(4.dp, 10.dp)
    val weekdayToGridGap = (4.dp + extraHeight * 0.015f).coerceIn(4.dp, 8.dp)
    val gridToCardGap = (10.dp + extraHeight * 0.03f).coerceIn(10.dp, 18.dp)
    val cardPadding = (12.dp + extraHeight * 0.02f).coerceIn(12.dp, 18.dp)
    val cardDividerTopGap = (8.dp + extraHeight * 0.015f).coerceIn(8.dp, 12.dp)
    val tileVerticalPadding = (9.dp + extraHeight * 0.03f).coerceIn(9.dp, 16.dp)
    val tileSpacing = (7.dp + extraHeight * 0.015f).coerceIn(7.dp, 10.dp)

    val rootModifier = if (fitsViewport) {
      Modifier
        .fillMaxSize()
        .padding(horizontal = horizontalPadding, vertical = outerVPadding)
    } else {
      Modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = horizontalPadding, vertical = outerVPadding)
    }

    Column(modifier = rootModifier) {
      // Month Navigation Header
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        IconButton(
          onClick = {
            if (displayedMonth1 == 1) {
              displayedMonth1 = 12
              displayedYear -= 1
            } else {
              displayedMonth1 -= 1
            }
          },
          modifier = Modifier.size(40.dp)
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
            contentDescription = stringResource(R.string.cd_previous_month)
          )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Text(
            text = monthTitle,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground
          )
          Text(
            text = hijriSpan,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }

        IconButton(
          onClick = {
            if (displayedMonth1 == 12) {
              displayedMonth1 = 1
              displayedYear += 1
            } else {
              displayedMonth1 += 1
            }
          },
          modifier = Modifier.size(40.dp)
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = stringResource(R.string.cd_next_month)
          )
        }
      }

      Spacer(modifier = Modifier.height(headerToWeekdayGap))

      // Weekday Headers
      Row(modifier = Modifier.fillMaxWidth()) {
        weekdays.forEach { dayName ->
          Text(
            text = dayName,
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }

      Spacer(modifier = Modifier.height(weekdayToGridGap))

      // 7-Column Calendar Grid
      val gridModifier = if (fitsViewport) {
        Modifier
          .fillMaxWidth()
          .weight(1f)
      } else {
        Modifier
          .fillMaxWidth()
          .height(minRowHeight * weekCount)
      }
      CalendarGrid(
        weeks = weeks,
        displayedYear = displayedYear,
        displayedMonth1 = displayedMonth1,
        selectedDate = selectedDate,
        fontScale = fontScale,
        locale = locale,
        onSelectDay = { day ->
          selectedDate = Triple(displayedYear, displayedMonth1, day)
        },
        modifier = gridModifier
      )

      Spacer(modifier = Modifier.height(gridToCardGap))

      // Selected Day Prayer Times Card
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 4.dp)
      ) {
        Column(modifier = Modifier.padding(cardPadding)) {
          Text(
            text = HijriCalendar.formatGregorianFull(selectedCal, locale),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
          )
          Text(
            text = HijriCalendar.formatHijriFull(selectedCal, settings.hijriOffsetDays, locale),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          Spacer(modifier = Modifier.height(cardDividerTopGap))
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
          Spacer(modifier = Modifier.height(8.dp))

          // 2x3 grid of distinct tiles so all 6 prayer times are unmistakably clear at a glance
          Column(verticalArrangement = Arrangement.spacedBy(tileSpacing)) {
            PrayerSlot.entries.chunked(2).forEach { pair ->
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(tileSpacing)
              ) {
                pair.forEach { slot ->
                  Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.weight(1f)
                  ) {
                    Row(
                      modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = tileVerticalPadding),
                      horizontalArrangement = Arrangement.SpaceBetween,
                      verticalAlignment = Alignment.CenterVertically
                    ) {
                      Text(
                        text = stringResource(slot.labelRes()),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                      )
                      Spacer(modifier = Modifier.width(6.dp))
                      Text(
                        text = PrayerTimeCalculator.formatMinutes(selectedSchedule.minutesFor(slot), is24Hour),
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }

      if (!fitsViewport) {
        Spacer(modifier = Modifier.height(12.dp))
      }
    }
  }
}

@Composable
private fun CalendarGrid(
  weeks: List<List<CalendarDayCell?>>,
  displayedYear: Int,
  displayedMonth1: Int,
  selectedDate: Triple<Int, Int, Int>,
  fontScale: Float,
  locale: Locale,
  onSelectDay: (Int) -> Unit,
  modifier: Modifier = Modifier
) {
  val weekCount = weeks.size.coerceAtLeast(1)
  BoxWithConstraints(modifier = modifier) {
    val rowHeight = maxHeight / weekCount
    val colWidth = maxWidth / 7f
    val circleSize = minOf(rowHeight - 4.dp, colWidth - 4.dp, 52.dp).coerceAtLeast((36f * fontScale).dp)

    Column(modifier = Modifier.fillMaxSize()) {
      weeks.forEach { week ->
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .weight(1f),
          verticalAlignment = Alignment.CenterVertically
        ) {
          week.forEach { cell ->
            Box(
              modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
              contentAlignment = Alignment.Center
            ) {
              if (cell != null) {
                val isSelected = selectedDate.first == displayedYear &&
                  selectedDate.second == displayedMonth1 &&
                  selectedDate.third == cell.dayOfMonth

                val bgColor = when {
                  isSelected -> MaterialTheme.colorScheme.primaryContainer
                  cell.isToday -> MaterialTheme.colorScheme.surfaceVariant
                  else -> Color.Transparent
                }
                val mainTextColor = when {
                  isSelected -> MaterialTheme.colorScheme.primary
                  cell.isToday -> MaterialTheme.colorScheme.primary
                  else -> MaterialTheme.colorScheme.onBackground
                }
                val subText = if (cell.hijriDay == 1) {
                  HijriCalendar.hijriMonthShortName(cell.hijriMonth1Based, locale)
                } else {
                  cell.hijriDay.toString()
                }

                Column(
                  modifier = Modifier
                    .size(circleSize)
                    .clip(CircleShape)
                    .background(bgColor)
                    .clickable { onSelectDay(cell.dayOfMonth) }
                    .padding(horizontal = 2.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.Center
                ) {
                  Text(
                    text = cell.dayOfMonth.toString(),
                    fontSize = 15.sp,
                    lineHeight = 18.sp,
                    fontWeight = if (cell.isToday || isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = mainTextColor,
                    maxLines = 1,
                    softWrap = false
                  )
                  Spacer(modifier = Modifier.height(1.dp))
                  Text(
                    text = subText,
                    fontSize = if (cell.hijriDay == 1) 8.sp else 10.sp,
                    lineHeight = if (cell.hijriDay == 1) 10.sp else 12.sp,
                    letterSpacing = if (cell.hijriDay == 1) (-0.2).sp else 0.sp,
                    fontWeight = if (cell.hijriDay == 1) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (cell.hijriDay == 1) {
                      MaterialTheme.colorScheme.primary
                    } else {
                      MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}
