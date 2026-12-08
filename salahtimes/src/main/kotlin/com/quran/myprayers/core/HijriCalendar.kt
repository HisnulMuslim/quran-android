package com.quran.myprayers.core

import android.annotation.SuppressLint
import android.icu.util.IslamicCalendar
import android.os.Build
import java.time.LocalDate
import java.time.chrono.HijrahChronology
import java.time.temporal.ChronoField
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale

data class HijriDate(
  val year: Int,
  val month1Based: Int,
  val day: Int
)

/**
 * Umm Al-Qura Hijri calendar conversion with optional manual day offset (-2..+2),
 * plus English & Arabic month/weekday formatting.
 */
object HijriCalendar {

  val OFFSET_RANGE: IntRange = -2..2

  private val HIJRI_MONTHS_EN = arrayOf(
    "Muharram", "Safar", "Rabi' I", "Rabi' II",
    "Jumada I", "Jumada II", "Rajab", "Sha'ban",
    "Ramadan", "Shawwal", "Dhul Qi'dah", "Dhul Hijjah"
  )

  private val HIJRI_MONTHS_SHORT_EN = arrayOf(
    "Muharram", "Safar", "Rabi' I", "Rabi' II",
    "Jumada I", "Jumada II", "Rajab", "Sha'ban",
    "Ramadan", "Shawwal", "Dhul Q.", "Dhul H."
  )

  private val HIJRI_MONTHS_AR = arrayOf(
    "محرم", "صفر", "ربيع الأول", "ربيع الآخر",
    "جمادى الأولى", "جمادى الآخرة", "رجب", "شعبان",
    "رمضان", "شوال", "ذو القعدة", "ذو الحجة"
  )

  private val HIJRI_MONTHS_SHORT_AR = arrayOf(
    "محرم", "صفر", "ربيع١", "ربيع٢",
    "جماد١", "جماد٢", "رجب", "شعبان",
    "رمضان", "شوال", "قعدة", "حجة"
  )

  private val GREGORIAN_MONTHS_EN = arrayOf(
    "January", "February", "March", "April", "May", "June",
    "July", "August", "September", "October", "November", "December"
  )

  private val GREGORIAN_MONTHS_AR = arrayOf(
    "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
    "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
  )

  private val WEEKDAYS_EN = arrayOf(
    "Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"
  )

  private val WEEKDAYS_AR = arrayOf(
    "الأحد", "الإثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت"
  )

  private fun canUseJavaTimeHijrah(): Boolean =
    Build.VERSION.SDK_INT == 0 || Build.VERSION.SDK_INT >= Build.VERSION_CODES.O

  fun gregorianToHijri(
    year: Int,
    month1Based: Int,
    day: Int,
    offsetDays: Int = 0
  ): HijriDate {
    val shifted = if (offsetDays == 0) {
      Triple(year, month1Based, day)
    } else {
      val cal = GregorianCalendar(year, month1Based - 1, day).apply {
        add(Calendar.DAY_OF_MONTH, offsetDays)
      }
      Triple(
        cal.get(Calendar.YEAR),
        cal.get(Calendar.MONTH) + 1,
        cal.get(Calendar.DAY_OF_MONTH)
      )
    }
    return rawGregorianToHijri(shifted.first, shifted.second, shifted.third)
  }

  @SuppressLint("NewApi")
  private fun rawGregorianToHijri(year: Int, month1Based: Int, day: Int): HijriDate {
    if (canUseJavaTimeHijrah()) {
      try {
        val gDate = LocalDate.of(year, month1Based, day)
        val hDate = HijrahChronology.INSTANCE.date(gDate)
        return HijriDate(
          year = hDate.get(ChronoField.YEAR),
          month1Based = hDate.get(ChronoField.MONTH_OF_YEAR).coerceIn(1, 12),
          day = hDate.get(ChronoField.DAY_OF_MONTH).coerceIn(1, 30)
        )
      } catch (_: Throwable) {
        // Fall through
      }
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
      try {
        val cal = IslamicCalendar().apply {
          calculationType = IslamicCalendar.CalculationType.ISLAMIC_UMALQURA
        }
        val gCal = GregorianCalendar(year, month1Based - 1, day, 12, 0, 0)
        cal.timeInMillis = gCal.timeInMillis
        return HijriDate(
          year = cal.get(android.icu.util.Calendar.YEAR),
          month1Based = (cal.get(android.icu.util.Calendar.MONTH) + 1).coerceIn(1, 12),
          day = cal.get(android.icu.util.Calendar.DAY_OF_MONTH).coerceIn(1, 30)
        )
      } catch (_: Throwable) {
        // Fall through
      }
    }
    return tabularGregorianToHijri(year, month1Based, day)
  }

  private fun tabularGregorianToHijri(year: Int, month1Based: Int, day: Int): HijriDate {
    val jd = gregorianToJulianDay(year, month1Based, day)
    var l = jd - 1948440 + 10632
    val n = (l - 1) / 10631
    l = l - 10631 * n + 354
    val j = ((10985 - l) / 5316) * ((50 * l) / 17719) + (l / 5670) * ((43 * l) / 15238)
    l = l - ((30 - j) / 15) * ((17719 * j) / 50) - (j / 16) * ((15238 * j) / 43) + 29
    val hMonth = ((24 * l) / 709).coerceIn(1, 12)
    val hDay = (l - (709 * hMonth) / 24).coerceIn(1, 30)
    val hYear = 30 * n + j - 30
    return HijriDate(hYear, hMonth, hDay)
  }

  private fun gregorianToJulianDay(year: Int, month1Based: Int, day: Int): Int {
    val a = (14 - month1Based) / 12
    val y = year + 4800 - a
    val m = month1Based + 12 * a - 3
    return day + (153 * m + 2) / 5 + 365 * y + y / 4 - y / 100 + y / 400 - 32045
  }

  fun hijriMonthName(month1Based: Int, locale: Locale = Locale.getDefault()): String {
    val arr = if (locale.language == "ar") HIJRI_MONTHS_AR else HIJRI_MONTHS_EN
    return arr.getOrElse(month1Based - 1) { "" }
  }

  fun hijriMonthShortName(month1Based: Int, locale: Locale = Locale.getDefault()): String {
    val arr = if (locale.language == "ar") HIJRI_MONTHS_SHORT_AR else HIJRI_MONTHS_SHORT_EN
    return arr.getOrElse(month1Based - 1) { "" }
  }

  fun gregorianMonthName(month1Based: Int, locale: Locale = Locale.getDefault()): String {
    val arr = if (locale.language == "ar") GREGORIAN_MONTHS_AR else GREGORIAN_MONTHS_EN
    return arr.getOrElse(month1Based - 1) { "" }
  }

  fun weekdayName(dayOfWeek: Int, locale: Locale = Locale.getDefault()): String {
    val arr = if (locale.language == "ar") WEEKDAYS_AR else WEEKDAYS_EN
    return arr.getOrElse(dayOfWeek - 1) { "" }
  }

  fun formatGregorianFull(cal: Calendar, locale: Locale = Locale.getDefault()): String {
    val weekday = weekdayName(cal.get(Calendar.DAY_OF_WEEK), locale)
    val day = cal.get(Calendar.DAY_OF_MONTH)
    val month = gregorianMonthName(cal.get(Calendar.MONTH) + 1, locale)
    val year = cal.get(Calendar.YEAR)
    return String.format(locale, "%s, %02d %s %d", weekday, day, month, year)
  }

  fun formatHijriFull(cal: Calendar, offsetDays: Int = 0, locale: Locale = Locale.getDefault()): String {
    val hijri = gregorianToHijri(
      cal.get(Calendar.YEAR),
      cal.get(Calendar.MONTH) + 1,
      cal.get(Calendar.DAY_OF_MONTH),
      offsetDays
    )
    val month = hijriMonthName(hijri.month1Based, locale)
    return "${hijri.day} $month ${hijri.year}"
  }

  fun formatHijriMonthSpan(
    year: Int,
    month1Based: Int,
    offsetDays: Int = 0,
    locale: Locale = Locale.getDefault()
  ): String {
    val cal = GregorianCalendar(year, month1Based - 1, 1)
    val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val first = gregorianToHijri(year, month1Based, 1, offsetDays)
    val last = gregorianToHijri(year, month1Based, daysInMonth, offsetDays)
    val firstMonth = hijriMonthName(first.month1Based, locale)
    val lastMonth = hijriMonthName(last.month1Based, locale)
    return when {
      first.month1Based == last.month1Based && first.year == last.year ->
        "$firstMonth ${first.year}"
      first.year == last.year ->
        "$firstMonth - $lastMonth ${first.year}"
      else ->
        "$firstMonth ${first.year} - $lastMonth ${last.year}"
    }
  }
}
