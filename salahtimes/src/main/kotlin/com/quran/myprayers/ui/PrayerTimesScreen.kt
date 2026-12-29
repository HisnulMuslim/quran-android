package com.quran.myprayers.ui

import android.text.format.DateFormat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quran.myprayers.R
import com.quran.myprayers.core.HijriCalendar
import com.quran.myprayers.core.PrayerPreferences
import com.quran.myprayers.core.PrayerRowCountdown
import com.quran.myprayers.core.PrayerSettings
import com.quran.myprayers.core.PrayerSlot
import com.quran.myprayers.core.PrayerTimeCalculator
import com.quran.myprayers.notifications.PrayerNotificationScheduler
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay

@Composable
fun PrayerTimesScreen(
  settings: PrayerSettings,
  onLocationClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val is24Hour = remember(context) { DateFormat.is24HourFormat(context) }
  var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
  var showExactAlarmAsk by remember { mutableStateOf(false) }
  if (showExactAlarmAsk) {
    ExactAlarmDialog(onDismiss = { showExactAlarmAsk = false })
  }

  LaunchedEffect(Unit) {
    while (true) {
      delay(15_000L)
      nowMillis = System.currentTimeMillis()
    }
  }

  val tz = remember(settings.timeZoneId) { TimeZone.getTimeZone(settings.timeZoneId) }
  val todayCal = remember(nowMillis, tz) {
    Calendar.getInstance(tz).apply { timeInMillis = nowMillis }
  }
  val yesterdayCal = remember(todayCal) {
    (todayCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
  }
  val tomorrowCal = remember(todayCal) {
    (todayCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }
  }

  val yesterdaySchedule = remember(
    yesterdayCal.get(Calendar.YEAR),
    yesterdayCal.get(Calendar.DAY_OF_YEAR),
    settings.latitude,
    settings.longitude,
    settings.timeZoneId,
    settings.calcMethod,
    settings.asrMadhab,
    settings.ramadanIshaMinutes,
    settings.hijriOffsetDays
  ) {
    PrayerTimeCalculator.calculateForDate(
      year = yesterdayCal.get(Calendar.YEAR),
      month1Based = yesterdayCal.get(Calendar.MONTH) + 1,
      dayOfMonth = yesterdayCal.get(Calendar.DAY_OF_MONTH),
      latitude = settings.latitude,
      longitude = settings.longitude,
      timeZone = tz,
      method = settings.calcMethod,
      madhab = settings.asrMadhab,
      ramadanIshaMinutes = settings.ramadanIshaMinutes,
      hijriOffsetDays = settings.hijriOffsetDays
    )
  }

  val todaySchedule = remember(
    todayCal.get(Calendar.YEAR),
    todayCal.get(Calendar.DAY_OF_YEAR),
    settings.latitude,
    settings.longitude,
    settings.timeZoneId,
    settings.calcMethod,
    settings.asrMadhab,
    settings.ramadanIshaMinutes,
    settings.hijriOffsetDays
  ) {
    PrayerTimeCalculator.calculateForDate(
      year = todayCal.get(Calendar.YEAR),
      month1Based = todayCal.get(Calendar.MONTH) + 1,
      dayOfMonth = todayCal.get(Calendar.DAY_OF_MONTH),
      latitude = settings.latitude,
      longitude = settings.longitude,
      timeZone = tz,
      method = settings.calcMethod,
      madhab = settings.asrMadhab,
      ramadanIshaMinutes = settings.ramadanIshaMinutes,
      hijriOffsetDays = settings.hijriOffsetDays
    )
  }

  val tomorrowSchedule = remember(
    tomorrowCal.get(Calendar.YEAR),
    tomorrowCal.get(Calendar.DAY_OF_YEAR),
    settings.latitude,
    settings.longitude,
    settings.timeZoneId,
    settings.calcMethod,
    settings.asrMadhab,
    settings.ramadanIshaMinutes,
    settings.hijriOffsetDays
  ) {
    PrayerTimeCalculator.calculateForDate(
      year = tomorrowCal.get(Calendar.YEAR),
      month1Based = tomorrowCal.get(Calendar.MONTH) + 1,
      dayOfMonth = tomorrowCal.get(Calendar.DAY_OF_MONTH),
      latitude = settings.latitude,
      longitude = settings.longitude,
      timeZone = tz,
      method = settings.calcMethod,
      madhab = settings.asrMadhab,
      ramadanIshaMinutes = settings.ramadanIshaMinutes,
      hijriOffsetDays = settings.hijriOffsetDays
    )
  }

  val nowMinutes = todayCal.get(Calendar.HOUR_OF_DAY) * 60 + todayCal.get(Calendar.MINUTE)
  // Today's times stay on screen until midnight (Isha's time runs to about then); only the next
  // prayer and its countdown look ahead to tomorrow's Fajr. Same rule as Video Quran.
  val nextIsTomorrow = nowMinutes >= todaySchedule.ishaMinutes
  val shownSchedule = todaySchedule
  // Yesterday's Isha counts too: its iqama window can run past midnight.
  val activeIqama = (
    listOf(PrayerSlot.ISHA to yesterdaySchedule.ishaMinutes - 1440) +
      PrayerSlot.obligatorySlots.map { it to todaySchedule.minutesFor(it) }
    ).lastOrNull { (slot, start) -> nowMinutes in start until start + settings.iqamaMinutesFor(slot) }
  val activeIqamaSlot = activeIqama?.first
  val activeIqamaRemainingMins = activeIqama?.let { (slot, start) ->
    (start + settings.iqamaMinutesFor(slot) - nowMinutes).coerceAtLeast(1)
  }
  val rows = remember(yesterdaySchedule, todaySchedule, tomorrowSchedule, nowMinutes) {
    PrayerTimeCalculator.buildRowCountdowns(
      todaySchedule, tomorrowSchedule, nowMinutes, yesterdaySchedule
    ).map { row ->
      // After Isha the next row is tomorrow's Fajr: show its time, not today's.
      if (row.isNext && todaySchedule.minutesFor(row.slot) <= nowMinutes) {
        row.copy(minutesOfDay = tomorrowSchedule.minutesFor(row.slot))
      } else {
        row
      }
    }
  }
  val nextRow = rows.firstOrNull { it.isNext } ?: rows.first()
  val locale = Locale.getDefault()

  val isAfterMaghrib = nowMinutes >= todaySchedule.maghribMinutes
  val effectiveHijriOffset = settings.hijriOffsetDays +
    if (settings.hijriStartsAtMaghrib && isAfterMaghrib) 1 else 0
  val gregorianLabel = remember(todayCal, locale) {
    HijriCalendar.formatGregorianFull(todayCal, locale)
  }
  val hijriLabel = remember(todayCal, effectiveHijriOffset, locale) {
    HijriCalendar.formatHijriFull(todayCal, effectiveHijriOffset, locale)
  }
  val (nightStartMin, nightEndMin) = if (nowMinutes < todaySchedule.fajrMinutes) {
    yesterdaySchedule.maghribMinutes to (todaySchedule.fajrMinutes + 1440)
  } else {
    todaySchedule.maghribMinutes to (tomorrowSchedule.fajrMinutes + 1440)
  }
  val lastThirdMinutes = (nightEndMin - (nightEndMin - nightStartMin) / 3) % 1440
  val lastThirdFormatted = PrayerTimeCalculator.formatMinutes(lastThirdMinutes, is24Hour)
  val bannerText = if (activeIqamaSlot != null && activeIqamaRemainingMins != null) {
    stringResource(
      R.string.iqama_in_fmt,
      stringResource(activeIqamaSlot.labelRes()),
      formatCountdown(activeIqamaRemainingMins)
    )
  } else {
    val nextAt = stringResource(
      R.string.next_prayer_at,
      stringResource(nextRow.slot.labelRes()),
      PrayerTimeCalculator.formatMinutes(nextRow.minutesOfDay, is24Hour)
    )
    if (nextIsTomorrow) stringResource(R.string.widget_tomorrow_fmt, nextAt) else nextAt
  }

  BoxWithConstraints(modifier = modifier.fillMaxSize()) {
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    val minRowHeight = (56f * fontScale).dp
    val minHeroHeight = (140f * fontScale).dp
    val footerHeight = (34f * fontScale).dp
    val minFitHeight = minHeroHeight + minRowHeight * rows.size + footerHeight + 12.dp
    val fitsViewport = maxHeight >= minFitHeight
    val extraHeight = (maxHeight - minFitHeight).coerceAtLeast(0.dp)
    val heroVPadding = (12.dp + extraHeight * 0.04f).coerceIn(10.dp, 24.dp)

    if (fitsViewport) {
      Column(modifier = Modifier.fillMaxSize()) {
        HeroBanner(
          gregorianDate = gregorianLabel,
          hijriDate = hijriLabel,
          bannerText = bannerText,
          isIqamaActive = activeIqamaSlot != null,
          cityName = settings.cityName,
          verticalPadding = heroVPadding,
          onLocationClick = onLocationClick
        )

        BoxWithConstraints(
          modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
        ) {
          val rowHeight = ((maxHeight - 5.dp) / rows.size.coerceAtLeast(1)).coerceAtLeast(minRowHeight)
          val badgeSize = (rowHeight - 18.dp).coerceIn(46.dp, 54.dp)
          Column(modifier = Modifier.fillMaxSize()) {
            rows.forEachIndexed { index, row ->
              val isNowIqama = activeIqamaSlot == row.slot
              val isPast = !row.isNext && !isNowIqama &&
                nowMinutes >= shownSchedule.minutesFor(row.slot) + settings.iqamaMinutesFor(row.slot)
              val badgeLabel = if (isNowIqama && activeIqamaRemainingMins != null) {
                formatCountdown(activeIqamaRemainingMins)
              } else {
                formatCountdown(row.minutesUntil)
              }
              PrayerTimeRow(
                row = row,
                isNowIqama = isNowIqama,
                isPast = isPast,
                formattedTime = PrayerTimeCalculator.formatMinutes(row.minutesOfDay, is24Hour),
                countdownLabel = badgeLabel,
                isAlertEnabled = settings.isPrayerAlertEnabled(row.slot),
                badgeSize = badgeSize,
                onToggleAlert = if (row.slot.isObligatory) {
                  {
                    PrayerPreferences.update(context) { current ->
                      val nextMuted = if (row.slot in current.mutedPrayers) {
                        current.mutedPrayers - row.slot
                      } else {
                        current.mutedPrayers + row.slot
                      }
                      current.copy(mutedPrayers = nextMuted)
                    }
                    PrayerNotificationScheduler.rescheduleAll(context)
                    if (row.slot in settings.mutedPrayers && settings.notificationsEnabled &&
                      ExactAlarmPrompt.shouldAsk(context)
                    ) {
                      showExactAlarmAsk = true
                    }
                  }
                } else {
                  null
                },
                modifier = Modifier
                  .fillMaxWidth()
                  .weight(1f)
              )
              if (index < rows.lastIndex) {
                HorizontalDivider(
                  modifier = Modifier.padding(horizontal = 20.dp),
                  color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                )
              }
            }
          }
        }

        LastThirdFooter(
          formattedTime = lastThirdFormatted,
          modifier = Modifier.fillMaxWidth()
        )
      }
    } else {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .verticalScroll(rememberScrollState())
      ) {
        HeroBanner(
          gregorianDate = gregorianLabel,
          hijriDate = hijriLabel,
          bannerText = bannerText,
          isIqamaActive = activeIqamaSlot != null,
          cityName = settings.cityName,
          verticalPadding = 12.dp,
          onLocationClick = onLocationClick
        )

        Spacer(modifier = Modifier.height(4.dp))

        rows.forEachIndexed { index, row ->
          val isNowIqama = activeIqamaSlot == row.slot
          val isPast = !row.isNext && !isNowIqama &&
            nowMinutes >= shownSchedule.minutesFor(row.slot) + settings.iqamaMinutesFor(row.slot)
          val badgeLabel = if (isNowIqama && activeIqamaRemainingMins != null) {
            formatCountdown(activeIqamaRemainingMins)
          } else {
            formatCountdown(row.minutesUntil)
          }
          PrayerTimeRow(
            row = row,
            isNowIqama = isNowIqama,
            isPast = isPast,
            formattedTime = PrayerTimeCalculator.formatMinutes(row.minutesOfDay, is24Hour),
            countdownLabel = badgeLabel,
            isAlertEnabled = settings.isPrayerAlertEnabled(row.slot),
            badgeSize = 50.dp,
            onToggleAlert = if (row.slot.isObligatory) {
              {
                PrayerPreferences.update(context) { current ->
                  val nextMuted = if (row.slot in current.mutedPrayers) {
                    current.mutedPrayers - row.slot
                  } else {
                    current.mutedPrayers + row.slot
                  }
                  current.copy(mutedPrayers = nextMuted)
                }
                PrayerNotificationScheduler.rescheduleAll(context)
                if (row.slot in settings.mutedPrayers && settings.notificationsEnabled &&
                  ExactAlarmPrompt.shouldAsk(context)
                ) {
                  showExactAlarmAsk = true
                }
              }
            } else {
              null
            },
            modifier = Modifier
              .fillMaxWidth()
              .padding(vertical = 4.dp)
          )
          if (index < rows.lastIndex) {
            HorizontalDivider(
              modifier = Modifier.padding(horizontal = 20.dp),
              color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            )
          }
        }

        LastThirdFooter(
          formattedTime = lastThirdFormatted,
          modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))
      }
    }
  }
}

@Composable
private fun LastThirdFooter(
  formattedTime: String,
  modifier: Modifier = Modifier
) {
  Column(modifier = modifier) {
    HorizontalDivider(
      modifier = Modifier.padding(horizontal = 20.dp),
      color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    )
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp, vertical = 8.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically
    ) {
      Text(
        text = stringResource(R.string.last_third_label),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.secondary,
        fontWeight = FontWeight.Medium
      )
      Text(
        text = formattedTime,
        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
        color = MaterialTheme.colorScheme.secondary,
        fontWeight = FontWeight.SemiBold
      )
    }
  }
}

@Composable
private fun HeroBanner(
  gregorianDate: String,
  hijriDate: String,
  bannerText: String,
  isIqamaActive: Boolean,
  cityName: String,
  verticalPadding: Dp,
  onLocationClick: () -> Unit
) {
  val colors = MaterialTheme.colorScheme
  val patternColor = colors.onSurface.copy(alpha = 0.06f)
  val silhouetteColor = colors.onSurface.copy(alpha = 0.09f)

  Box(
    modifier = Modifier
      .fillMaxWidth()
      .background(
        Brush.verticalGradient(
          colors = listOf(
            colors.surfaceVariant.copy(alpha = 0.55f),
            colors.background
          )
        )
      )
      .padding(horizontal = 20.dp, vertical = verticalPadding)
  ) {
    // Subtle minimalist crescent silhouette behind the date & next prayer
    Canvas(modifier = Modifier.matchParentSize()) {
      val cx = size.width / 2f
      val cy = size.height / 2f
      val radius = size.minDimension * 0.42f
      drawCircle(
        color = silhouetteColor,
        radius = radius,
        center = Offset(cx, cy)
      )
      drawCircle(
        color = colors.background.copy(alpha = 0.72f),
        radius = radius * 0.84f,
        center = Offset(cx + radius * 0.34f, cy - radius * 0.14f)
      )
      // Subtle geometric diamond grid accents
      val step = 36.dp.toPx()
      var x = 0f
      while (x < size.width) {
        drawLine(
          color = patternColor,
          start = Offset(x, 0f),
          end = Offset(x + size.height * 0.35f, size.height),
          strokeWidth = 1f
        )
        x += step
      }
    }

    Column(
      modifier = Modifier.fillMaxWidth(),
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      Text(
        text = gregorianDate,
        style = MaterialTheme.typography.bodyMedium,
        color = colors.onSurfaceVariant
      )
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = hijriDate,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Medium,
        color = colors.onBackground,
        textAlign = TextAlign.Center
      )
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = bannerText,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold,
        color = if (isIqamaActive) colors.secondary else colors.primary,
        textAlign = TextAlign.Center
      )
      Spacer(modifier = Modifier.height(8.dp))
      Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.surfaceVariant.copy(alpha = 0.7f),
        modifier = Modifier.clickable(onClick = onLocationClick)
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Icon(
            imageVector = Icons.Outlined.LocationOn,
            contentDescription = null,
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(16.dp)
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = cityName,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }
    }
  }
}

/** "Iqama" above the minutes left. Sized in dp because the circle does not grow with the font. */
@Composable
private fun IqamaBadgeText(countdownLabel: String, color: Color) {
  val (titleSize, minutesSize) = with(LocalDensity.current) { 9.dp.toSp() to 13.dp.toSp() }
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center
  ) {
    Text(
      text = stringResource(R.string.iqama_badge_title),
      fontSize = titleSize,
      lineHeight = titleSize * 1.25f,
      letterSpacing = 0.sp,
      fontWeight = FontWeight.Medium,
      color = color,
      maxLines = 1,
      softWrap = false
    )
    Text(
      text = countdownLabel,
      fontSize = minutesSize,
      lineHeight = minutesSize * 1.15f,
      letterSpacing = (-0.2).sp,
      fontWeight = FontWeight.Bold,
      color = color,
      maxLines = 1,
      softWrap = false
    )
  }
}

@Composable
private fun PrayerTimeRow(
  row: PrayerRowCountdown,
  isNowIqama: Boolean,
  isPast: Boolean,
  formattedTime: String,
  countdownLabel: String,
  isAlertEnabled: Boolean,
  badgeSize: Dp,
  onToggleAlert: (() -> Unit)?,
  modifier: Modifier = Modifier
) {
  val colors = MaterialTheme.colorScheme
  val highlightBg = when {
    isNowIqama -> colors.secondary.copy(alpha = 0.14f)
    row.isNext -> colors.primaryContainer.copy(alpha = 0.28f)
    else -> Color.Transparent
  }
  val primaryTextColor = when {
    isNowIqama -> colors.secondary
    row.isNext -> colors.primary
    isPast -> colors.onBackground.copy(alpha = 0.52f)
    else -> colors.onBackground
  }
  val badgeBorderColor = when {
    isNowIqama -> colors.secondary
    row.isNext -> colors.primary
    else -> colors.onSurfaceVariant.copy(alpha = 0.45f)
  }

  Row(
    modifier = modifier
      .background(highlightBg)
      .padding(horizontal = 18.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    PrayerSlotIcon(
      slot = row.slot,
      tint = when {
        isNowIqama -> colors.secondary
        row.isNext -> colors.primary
        isPast -> colors.onSurfaceVariant.copy(alpha = 0.52f)
        else -> colors.onSurfaceVariant
      },
      modifier = Modifier.size(28.dp)
    )

    Spacer(modifier = Modifier.width(14.dp))

    Text(
      text = stringResource(row.slot.labelRes()),
      style = MaterialTheme.typography.titleMedium,
      fontWeight = if (row.isNext || isNowIqama) FontWeight.SemiBold else FontWeight.Normal,
      color = primaryTextColor,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f)
    )

    if (onToggleAlert != null) {
      IconButton(
        onClick = onToggleAlert,
        modifier = Modifier.size(36.dp)
      ) {
        Icon(
          imageVector = if (isAlertEnabled) {
            Icons.Outlined.NotificationsActive
          } else {
            Icons.Outlined.NotificationsOff
          },
          contentDescription = stringResource(
            R.string.cd_toggle_prayer_alert,
            stringResource(row.slot.labelRes())
          ),
          tint = if (isAlertEnabled) {
            colors.onSurfaceVariant.copy(alpha = 0.85f)
          } else {
            colors.onSurfaceVariant.copy(alpha = 0.35f)
          },
          modifier = Modifier.size(19.dp)
        )
      }
      Spacer(modifier = Modifier.width(4.dp))
    }

    Text(
      text = formattedTime,
      style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
      fontWeight = if (row.isNext) FontWeight.SemiBold else FontWeight.Normal,
      color = primaryTextColor,
      maxLines = 1,
      softWrap = false
    )

    Spacer(modifier = Modifier.width(14.dp))

    Surface(
      shape = CircleShape,
      color = when {
        isNowIqama -> colors.secondary.copy(alpha = 0.18f)
        row.isNext -> colors.primaryContainer.copy(alpha = 0.55f)
        else -> Color.Transparent
      },
      border = BorderStroke(1.5.dp, badgeBorderColor),
      modifier = Modifier.size(badgeSize)
    ) {
      if (isNowIqama) {
        IqamaBadgeText(countdownLabel, colors.secondary)
      } else Box(contentAlignment = Alignment.Center) {
        Text(
          text = countdownLabel,
          fontSize = with(LocalDensity.current) { 10.dp.toSp() }, // the circle does not grow with the font
          letterSpacing = (-0.2).sp,
          fontWeight = if (row.isNext || isNowIqama) FontWeight.SemiBold else FontWeight.Medium,
          color = when {
            isNowIqama -> colors.secondary
            row.isNext -> colors.primary
            isPast -> colors.onSurfaceVariant.copy(alpha = 0.52f)
            else -> colors.onSurfaceVariant
          },
          textAlign = TextAlign.Center,
          maxLines = 1,
          softWrap = false,
          modifier = Modifier.padding(horizontal = 4.dp)
        )
      }
    }
  }
}

@Composable
fun PrayerSlotIcon(
  slot: PrayerSlot,
  tint: Color,
  modifier: Modifier = Modifier
) {
  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height
    val cx = w / 2f
    val cy = h / 2f
    val stroke = Stroke(width = w * 0.065f, cap = StrokeCap.Round)

    when (slot) {
      PrayerSlot.FAJR -> {
        // Horizontal dawn lines
        val ys = listOf(0.32f, 0.48f, 0.64f)
        val widths = listOf(0.70f, 0.85f, 0.50f)
        ys.zip(widths).forEach { (yf, wf) ->
          val half = w * wf / 2f
          drawLine(tint, Offset(cx - half, h * yf), Offset(cx + half, h * yf), strokeWidth = w * 0.06f, cap = StrokeCap.Round)
        }
      }
      PrayerSlot.SUNRISE -> {
        // Horizon line + rising half-sun
        drawLine(tint, Offset(w * 0.14f, h * 0.68f), Offset(w * 0.86f, h * 0.68f), strokeWidth = w * 0.065f, cap = StrokeCap.Round)
        drawArc(
          color = tint,
          startAngle = 180f,
          sweepAngle = 180f,
          useCenter = false,
          topLeft = Offset(cx - w * 0.24f, h * 0.68f - w * 0.24f),
          size = androidx.compose.ui.geometry.Size(w * 0.48f, w * 0.48f),
          style = stroke
        )
        drawLine(tint, Offset(cx, h * 0.18f), Offset(cx, h * 0.30f), strokeWidth = w * 0.06f, cap = StrokeCap.Round)
      }
      PrayerSlot.DHUHR -> {
        // Full sun with rays
        val r = w * 0.20f
        drawCircle(tint, radius = r, center = Offset(cx, cy), style = stroke)
        for (i in 0 until 8) {
          val rad = i * PI / 4.0
          val inner = r * 1.45f
          val outer = w * 0.44f
          drawLine(
            tint,
            Offset(cx + (cos(rad) * inner).toFloat(), cy + (sin(rad) * inner).toFloat()),
            Offset(cx + (cos(rad) * outer).toFloat(), cy + (sin(rad) * outer).toFloat()),
            strokeWidth = w * 0.06f,
            cap = StrokeCap.Round
          )
        }
      }
      PrayerSlot.ASR -> {
        // Afternoon sun with diagonal ray
        val r = w * 0.19f
        drawCircle(tint, radius = r, center = Offset(cx - w * 0.04f, cy - h * 0.04f), style = stroke)
        drawLine(tint, Offset(w * 0.24f, h * 0.80f), Offset(w * 0.80f, h * 0.24f), strokeWidth = w * 0.06f, cap = StrokeCap.Round)
      }
      PrayerSlot.MAGHRIB -> {
        // Setting half-sun with dusk lines below horizon
        drawLine(tint, Offset(w * 0.14f, h * 0.58f), Offset(w * 0.86f, h * 0.58f), strokeWidth = w * 0.065f, cap = StrokeCap.Round)
        drawArc(
          color = tint,
          startAngle = 180f,
          sweepAngle = 180f,
          useCenter = false,
          topLeft = Offset(cx - w * 0.22f, h * 0.58f - w * 0.22f),
          size = androidx.compose.ui.geometry.Size(w * 0.44f, w * 0.44f),
          style = stroke
        )
        drawLine(tint, Offset(w * 0.26f, h * 0.74f), Offset(w * 0.74f, h * 0.74f), strokeWidth = w * 0.055f, cap = StrokeCap.Round)
      }
      PrayerSlot.ISHA -> {
        // Crescent moon
        val path = Path().apply {
          moveTo(cx + w * 0.12f, h * 0.18f)
          cubicTo(
            cx - w * 0.28f, h * 0.22f,
            cx - w * 0.28f, h * 0.78f,
            cx + w * 0.16f, h * 0.80f
          )
          cubicTo(
            cx - w * 0.04f, h * 0.68f,
            cx - w * 0.04f, h * 0.30f,
            cx + w * 0.12f, h * 0.18f
          )
          close()
        }
        drawPath(path, color = tint, style = stroke)
      }
    }
  }
}

@Composable
private fun formatCountdown(minutesUntil: Int): String {
  if (minutesUntil <= 0) return stringResource(R.string.countdown_now)
  val hours = minutesUntil / 60
  val mins = minutesUntil % 60
  return if (hours > 0) {
    stringResource(R.string.countdown_hours_minutes, hours, mins)
  } else {
    stringResource(R.string.countdown_minutes_only, mins)
  }
}

fun PrayerSlot.labelRes(): Int = when (this) {
  PrayerSlot.FAJR -> R.string.prayer_fajr
  PrayerSlot.SUNRISE -> R.string.prayer_sunrise
  PrayerSlot.DHUHR -> R.string.prayer_dhuhr
  PrayerSlot.ASR -> R.string.prayer_asr
  PrayerSlot.MAGHRIB -> R.string.prayer_maghrib
  PrayerSlot.ISHA -> R.string.prayer_isha
}
