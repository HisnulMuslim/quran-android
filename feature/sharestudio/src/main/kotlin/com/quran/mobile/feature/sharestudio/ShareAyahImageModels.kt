package com.quran.mobile.feature.sharestudio

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface

data class AyahSlideData(
  val sura: Int,
  val ayah: Int,
  val referenceText: String,
  val arabicText: String,
  val translationText: String,
  val footnotes: List<String> = emptyList()
) {
  fun toCardData(isKannada: Boolean): AyahShareCardData {
    return AyahShareCardData(
      referenceText = referenceText,
      arabicText = arabicText,
      translationText = translationText,
      footnotes = footnotes,
      isKannada = isKannada,
      startSura = sura,
      startAyah = ayah,
      endSura = sura,
      endAyah = ayah
    )
  }
}

data class AyahShareCardData(
  val referenceText: String,
  val arabicText: String,
  val translationText: String,
  val footnotes: List<String> = emptyList(),
  val isKannada: Boolean = false,
  val startSura: Int = 0,
  val startAyah: Int = 0,
  val endSura: Int = 0,
  val endAyah: Int = 0,
  val ayahSlides: List<AyahSlideData> = emptyList()
)

private fun currentLanguage(context: Context): String {
  return context.resources.configuration.locales[0]?.language?.lowercase().orEmpty()
}

internal fun pickLocalizedLabel(
  context: Context,
  labelEn: String,
  labelKn: String,
  labelAr: String
): String {
  return when (currentLanguage(context)) {
    "kn" -> labelKn
    "ar" -> labelAr
    else -> labelEn
  }
}

enum class AyahCardAspectRatio(
  val id: String,
  val shortLabel: String,
  val labelEn: String,
  val labelKn: String,
  val labelAr: String,
  val heightRatio: Float
) {
  SQUARE("1:1", "1:1", "1:1 Square", "ಚೌಕ (1:1)", "مربع 1:1", 1.0f),
  PORTRAIT("4:5", "4:5", "4:5 Portrait", "ಭಾವಚಿತ್ರ (4:5)", "عمودي 4:5", 1.25f),
  STORY("9:16", "9:16", "9:16 Story", "ಕಥೆ (9:16)", "قصة 9:16", 16f / 9f);

  fun displayName(isKannada: Boolean): String = if (isKannada) labelKn else labelEn

  fun displayName(context: Context): String = pickLocalizedLabel(context, labelEn, labelKn, labelAr)

  fun heightFor(width: Float): Float = width * heightRatio
}

enum class AyahShareCaptionMode(
  val id: String,
  val labelEn: String,
  val labelKn: String,
  val labelAr: String
) {
  IMAGE_ONLY("image_only", "Media Only", "ಮಾಧ್ಯಮ ಮಾತ್ರ", "الوسائط فقط"),
  LINK_ONLY("link_only", "Link Only", "ಲಿಂಕ್ ಮಾತ್ರ", "الرابط فقط"),
  FULL_TEXT("full_text", "Full Text", "ಸಂಪೂರ್ಣ ಪಠ್ಯ", "النص الكامل");

  fun displayName(isKannada: Boolean): String = if (isKannada) labelKn else labelEn

  fun displayName(context: Context): String = pickLocalizedLabel(context, labelEn, labelKn, labelAr)
}

enum class AyahCardTextColorTarget(
  val id: String,
  val labelEn: String,
  val labelKn: String,
  val labelAr: String
) {
  ARABIC("arabic", "Arabic", "ಅರೇಬಿಕ್", "العربية"),
  TRANSLATION("translation", "Translation", "ಅನುವಾದ", "الترجمة");

  fun displayName(isKannada: Boolean): String = if (isKannada) labelKn else labelEn

  fun displayName(context: Context): String = pickLocalizedLabel(context, labelEn, labelKn, labelAr)
}

enum class AyahCardTranslationFont(
  val id: String,
  val labelEn: String,
  val labelKn: String,
  val labelAr: String
) {
  SERIF("noto_serif", "Serif", "ಸೀರಿಫ್", "سيريف"),
  SANS("noto_sans", "Sans", "ಸಾನ್ಸ್", "سانس"),
  BOLD("bold", "Bold", "ದಪ್ಪ", "عريض"),
  SYSTEM("system", "System", "ಸಿಸ್ಟಮ್", "النظام");

  fun displayName(isKannada: Boolean): String = if (isKannada) labelKn else labelEn

  fun displayName(context: Context): String = pickLocalizedLabel(context, labelEn, labelKn, labelAr)

  fun typeface(): Typeface {
    return when (this) {
      SERIF -> Typeface.SERIF
      SANS -> Typeface.SANS_SERIF
      BOLD -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      SYSTEM -> Typeface.DEFAULT
    }
  }
}

enum class AyahCardArabicFont(
  val id: String,
  val labelEn: String,
  val labelKn: String,
  val labelAr: String
) {
  UTHMANIC("uthmanic", "Hafs Bold", "ಉಸ್ಮಾನಿ", "حفص عريض"),
  CLASSIC("classic", "Hafs Classic", "ಕ್ಲಾಸಿಕ್", "حفص كلاسيك"),
  KITAB("kitab", "Kitab", "ಕಿತಾಬ್", "كتاب"),
  NASKH("naskh", "Naskh", "ನಸ್ಖ್", "النسخ"),
  SYSTEM("system", "System", "ಸಿಸ್ಟಮ್", "النظام");

  fun displayName(isKannada: Boolean): String = if (isKannada) labelKn else labelEn

  fun displayName(context: Context): String = pickLocalizedLabel(context, labelEn, labelKn, labelAr)

  fun formatArabicSpannable(context: Context, text: String): CharSequence {
    if (this == UTHMANIC || this == CLASSIC) return text
    val builder = android.text.SpannableStringBuilder(text)
    for (match in Regex("\u00A0([٠-٩]+)").findAll(text)) {
      val group = match.groups[1] ?: continue
      builder.setSpan(
        StudioHafsAyahNumberSpan(context),
        group.range.first,
        group.range.last + 1,
        android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
      )
    }
    return builder
  }

  fun typeface(context: Context): Typeface {
    val hostDeps by lazy { ShareStudioHostProvider.resolve(context) }
    return when (this) {
      UTHMANIC -> try {
        Typeface.createFromAsset(context.assets, "uthmanic_hafs_ver13.ttf")
      } catch (_: Exception) {
        hostDeps.loadUthmaniFallbackTypeface(context)
      }
      CLASSIC -> try {
        Typeface.createFromAsset(context.assets, "uthmanic_hafs_ver12.otf")
      } catch (_: Exception) {
        hostDeps.loadUthmaniFallbackTypeface(context)
      }
      KITAB -> hostDeps.loadTafseerFallbackTypeface(context)
      NASKH -> try {
        Typeface.createFromAsset(context.assets, "UthmanTN1Ver10.otf")
      } catch (_: Exception) {
        hostDeps.loadTafseerFallbackTypeface(context)
      }
      SYSTEM -> Typeface.DEFAULT
    }
  }
}

enum class AyahCardTextColorScheme(
  val id: String,
  val labelEn: String,
  val labelKn: String,
  val labelAr: String,
  val colorInt: Int?
) {
  THEME_DEFAULT("theme_default", "Theme", "ಥೀಮ್", "المظهر", null),
  CLASSIC_GOLD("classic_gold", "Gold", "ಚಿನ್ನ", "ذهبي", Color.rgb(255, 235, 179)),
  PURE_WHITE("pure_white", "White", "ಬಿಳಿ", "أبيض", Color.WHITE),
  ICE_CYAN("ice_cyan", "Cyan", "ನೀಲಿ", "سماوي", Color.rgb(166, 235, 255)),
  EMERALD_MINT("emerald_mint", "Mint", "ಪಚ್ಚೆ", "نعناعي", Color.rgb(153, 245, 204)),
  SUNSET_AMBER("sunset_amber", "Amber", "ಕಿತ್ತಳೆ", "كهرماني", Color.rgb(255, 204, 122)),
  ROSE_GOLD("rose_gold", "Rose", "ಗುಲಾಬಿ", "وردي", Color.rgb(255, 199, 209)),
  ROYAL_LAVENDER("royal_lavender", "Lavender", "ನೇರಳೆ", "أرجواني", Color.rgb(224, 214, 255)),
  CUSTOM("custom", "Custom", "ಕಸ್ಟಮ್", "مخصص", null);

  fun displayName(isKannada: Boolean): String = if (isKannada) labelKn else labelEn

  fun displayName(context: Context): String = pickLocalizedLabel(context, labelEn, labelKn, labelAr)

  companion object {
    val presets: List<AyahCardTextColorScheme> = listOf(
      THEME_DEFAULT,
      CLASSIC_GOLD,
      PURE_WHITE,
      ICE_CYAN,
      EMERALD_MINT,
      SUNSET_AMBER,
      ROSE_GOLD,
      ROYAL_LAVENDER
    )
  }
}

enum class AyahCardTheme(
  val id: String,
  val labelEn: String,
  val labelKn: String,
  val iconColor: Int,
  val gradientStart: Int,
  val gradientEnd: Int,
  val borderColor: Int,
  val innerBorderColor: Int,
  val badgeBackground: Int,
  val badgeTextColor: Int,
  val arabicTextColor: Int,
  val translationTextColor: Int,
  val dividerColor: Int,
  val footerTextColor: Int,
  val isLight: Boolean = false
) {
  EMERALD(
    id = "emerald",
    labelEn = "Emerald",
    labelKn = "ಪಚ್ಚೆ ಹಸಿರು",
    iconColor = Color.rgb(5, 89, 64),
    gradientStart = Color.rgb(8, 71, 51),
    gradientEnd = Color.rgb(3, 38, 28),
    borderColor = Color.argb(102, 217, 179, 89),
    innerBorderColor = Color.argb(64, 217, 179, 89),
    badgeBackground = Color.argb(46, 255, 255, 255),
    badgeTextColor = Color.rgb(245, 226, 173),
    arabicTextColor = Color.WHITE,
    translationTextColor = Color.argb(235, 255, 255, 255),
    dividerColor = Color.argb(140, 217, 179, 89),
    footerTextColor = Color.argb(220, 245, 232, 195)
  ),
  MIDNIGHT(
    id = "midnight",
    labelEn = "Midnight",
    labelKn = "ಮಧ್ಯರಾತ್ರಿ",
    iconColor = Color.rgb(20, 31, 56),
    gradientStart = Color.rgb(18, 26, 46),
    gradientEnd = Color.rgb(5, 8, 18),
    borderColor = Color.argb(40, 255, 255, 255),
    innerBorderColor = Color.argb(30, 255, 255, 255),
    badgeBackground = Color.argb(38, 255, 255, 255),
    badgeTextColor = Color.rgb(190, 215, 255),
    arabicTextColor = Color.WHITE,
    translationTextColor = Color.argb(230, 235, 240, 255),
    dividerColor = Color.argb(120, 160, 195, 255),
    footerTextColor = Color.argb(215, 200, 220, 255)
  ),
  ROYAL(
    id = "royal",
    labelEn = "Royal Blue",
    labelKn = "ರಾಜ ನೀಲಿ",
    iconColor = Color.rgb(20, 51, 115),
    gradientStart = Color.rgb(15, 41, 92),
    gradientEnd = Color.rgb(5, 15, 46),
    borderColor = Color.argb(90, 166, 204, 250),
    innerBorderColor = Color.argb(60, 166, 204, 250),
    badgeBackground = Color.argb(40, 255, 255, 255),
    badgeTextColor = Color.rgb(195, 225, 255),
    arabicTextColor = Color.WHITE,
    translationTextColor = Color.argb(235, 240, 248, 255),
    dividerColor = Color.argb(130, 166, 204, 250),
    footerTextColor = Color.argb(220, 205, 230, 255)
  ),
  SUNSET(
    id = "sunset",
    labelEn = "Sunset",
    labelKn = "ಸಂಧ್ಯಾ ಕೆಂಪು",
    iconColor = Color.rgb(115, 31, 46),
    gradientStart = Color.rgb(102, 26, 46),
    gradientEnd = Color.rgb(46, 10, 20),
    borderColor = Color.argb(115, 242, 191, 102),
    innerBorderColor = Color.argb(75, 242, 191, 102),
    badgeBackground = Color.argb(40, 255, 255, 255),
    badgeTextColor = Color.rgb(255, 222, 166),
    arabicTextColor = Color.WHITE,
    translationTextColor = Color.argb(235, 255, 242, 242),
    dividerColor = Color.argb(140, 242, 191, 102),
    footerTextColor = Color.argb(225, 255, 224, 178)
  ),
  OLIVE(
    id = "olive",
    labelEn = "Olive",
    labelKn = "ಆಲಿವ್ ಹಸಿರು",
    iconColor = Color.rgb(56, 77, 46),
    gradientStart = Color.rgb(51, 71, 46),
    gradientEnd = Color.rgb(23, 36, 20),
    borderColor = Color.argb(90, 209, 191, 115),
    innerBorderColor = Color.argb(60, 209, 191, 115),
    badgeBackground = Color.argb(40, 255, 255, 255),
    badgeTextColor = Color.rgb(236, 224, 176),
    arabicTextColor = Color.WHITE,
    translationTextColor = Color.argb(235, 245, 248, 240),
    dividerColor = Color.argb(130, 209, 191, 115),
    footerTextColor = Color.argb(220, 236, 228, 185)
  ),
  PARCHMENT(
    id = "parchment",
    labelEn = "Parchment",
    labelKn = "ಕಾಗದ",
    iconColor = Color.rgb(242, 232, 209),
    gradientStart = Color.rgb(250, 245, 230),
    gradientEnd = Color.rgb(237, 227, 201),
    borderColor = Color.argb(77, 153, 115, 64),
    innerBorderColor = Color.argb(55, 153, 115, 64),
    badgeBackground = Color.argb(28, 140, 95, 45),
    badgeTextColor = Color.rgb(102, 68, 28),
    arabicTextColor = Color.rgb(42, 28, 16),
    translationTextColor = Color.rgb(74, 52, 32),
    dividerColor = Color.argb(120, 153, 115, 64),
    footerTextColor = Color.rgb(112, 78, 38),
    isLight = true
  ),
  MINIMAL(
    id = "minimal",
    labelEn = "Minimal",
    labelKn = "ಶುಭ್ರ ಬಿಳಿ",
    iconColor = Color.WHITE,
    gradientStart = Color.WHITE,
    gradientEnd = Color.rgb(247, 247, 250),
    borderColor = Color.argb(35, 0, 0, 0),
    innerBorderColor = Color.argb(25, 0, 0, 0),
    badgeBackground = Color.argb(16, 0, 122, 94),
    badgeTextColor = Color.rgb(0, 105, 82),
    arabicTextColor = Color.rgb(18, 24, 30),
    translationTextColor = Color.rgb(55, 65, 81),
    dividerColor = Color.argb(90, 0, 122, 94),
    footerTextColor = Color.rgb(75, 85, 99),
    isLight = true
  );

  fun displayName(isKannada: Boolean): String = if (isKannada) labelKn else labelEn

  fun displayName(context: Context): String =
    pickLocalizedLabel(
      context,
      labelEn,
      labelKn,
      when (this) {
        EMERALD -> "زمردي"
        MIDNIGHT -> "منتصف الليل"
        ROYAL -> "أزرق ملكي"
        SUNSET -> "الغروب"
        OLIVE -> "زيتوني"
        PARCHMENT -> "ورقي"
        MINIMAL -> "أبيض نقي"
      }
    )
}

enum class AyahVideoExportQuality(
  val id: String,
  val labelEn: String,
  val labelKn: String,
  val labelAr: String,
  val maxWidthPx: Int
) {
  STANDARD_720P("720p", "Standard · 720p", "ಸ್ಟ್ಯಾಂಡರ್ಡ್ · 720p", "قياسي · 720p", 720),
  HIGH_1080P("1080p", "High · 1080p", "ಹೈ · 1080p", "عالي · 1080p", 1080);

  fun displayName(context: Context): String = pickLocalizedLabel(context, labelEn, labelKn, labelAr)
}

enum class RemoteVideoResolutionFilter(
  val labelEn: String,
  val labelKn: String,
  val labelAr: String
) {
  ALL("All", "ಎಲ್ಲಾ", "الكل"),
  HD_1080P("HD 1080p", "HD 1080p", "HD 1080p"),
  STANDARD_720P("720p", "720p", "720p");

  fun displayName(context: Context): String = pickLocalizedLabel(context, labelEn, labelKn, labelAr)
}

data class RemoteAyahBackgroundItem(
  val id: String,
  val name: String,
  val nameKn: String?,
  val thumbnailUrl: String,
  val imageUrl: String = "",
  val videoUrl: String? = null,
  val durationSec: Double? = null,
  val sizeBytes: Long? = null,
  val resolution: String? = null,
  val isHd: Boolean = false
) {
  val isVideo: Boolean
    get() = !videoUrl.isNullOrBlank()

  val isHdVideo: Boolean
    get() = isHd ||
      resolution.equals("1080p", ignoreCase = true) ||
      resolution.equals("hd", ignoreCase = true)

  fun formattedSizeLabel(): String? {
    val bytes = sizeBytes ?: return null
    if (bytes <= 0L) return null
    return String.format(java.util.Locale.US, "%.1f MB", bytes / 1_000_000.0)
  }

  fun localizedName(isKannada: Boolean): String {
    return if (isKannada && !nameKn.isNullOrBlank()) nameKn else name
  }
}

enum class StudioCustomizationTab(
  val id: String,
  val labelEn: String,
  val labelKn: String,
  val labelAr: String
) {
  STYLE("style", "Style", "ಶೈಲಿ", "التصميم"),
  TEXT("text", "Text", "ಪಠ್ಯ", "النص"),
  AUDIO_AND_RANGE("audio_range", "Audio", "ಆಡಿಯೋ", "الصوت"),

  /** Video: "Ending" (closing du'a, App End Card, badge). Image: "Credit" (badge only). */
  ATTRIBUTION("attribution", "Ending", "ಅಂತ್ಯ", "الختام");

  fun displayName(context: Context, isVideoMode: Boolean = true): String =
    if (this == ATTRIBUTION && !isVideoMode) {
      pickLocalizedLabel(context, "Credit", "ಕ್ರೆಡಿಟ್", "النسب")
    } else {
      pickLocalizedLabel(context, labelEn, labelKn, labelAr)
    }

  companion object {
    /** Video: Style | Text | Audio | Ending. Image: Style | Text | Credit. */
    fun tabs(isVideoMode: Boolean): List<StudioCustomizationTab> =
      if (isVideoMode) listOf(STYLE, TEXT, AUDIO_AND_RANGE, ATTRIBUTION) else listOf(STYLE, TEXT, ATTRIBUTION)
  }
}

enum class AyahCardWatermarkMode(
  val id: String,
  val labelEn: String,
  val labelKn: String,
  val labelAr: String
) {
  FULL_BADGE("full_badge", "Full Badge (QR)", "ಪೂರ್ಣ ಬ್ಯಾಡ್ಜ್", "الشارة الكاملة"),
  MINIMAL_TEXT("minimal_text", "Minimal Credit", "ಸರಳ ಕ್ರೆಡಿಟ್", "نص مختصر"),
  NONE("none", "No Badge", "ಬ್ಯಾಡ್ಜ್ ರಹಿತ", "بدون شارة");

  fun displayName(context: Context): String = pickLocalizedLabel(context, labelEn, labelKn, labelAr)

  companion object {
    fun fromId(id: String?): AyahCardWatermarkMode {
      return entries.firstOrNull { it.id == id } ?: FULL_BADGE
    }
  }
}

data class StudioReciterOption(
  val id: Int,
  val name: String,
  val isGapless: Boolean,
  val supportsWordSync: Boolean,
  val isCachedForActiveRange: Boolean
)

enum class ClosingDuaMode(
  val id: String,
  val labelEn: String,
  val labelKn: String,
  val labelAr: String
) {
  OFF("off", "Off", "ಆಫ್", "إيقاف"),
  PARENTS_AND_ALL("parents_all", "Preset Du'a", "ಆಯ್ದ ದುಆ", "أدعية مختارة"),
  CUSTOM_DECEASED("custom_deceased", "For Deceased", "ಮರಣಹೊಂದಿದವರಿಗಾಗಿ", "دعاء لمتوفى");

  fun displayName(context: Context): String = pickLocalizedLabel(context, labelEn, labelKn, labelAr)

  companion object {
    fun fromId(id: String?): ClosingDuaMode {
      return entries.firstOrNull { it.id == id } ?: OFF
    }
  }
}

enum class ClosingDuaPreset(
  val id: String,
  val labelEn: String,
  val labelKn: String,
  val labelAr: String,
  val ayahRef: String?,
  val uthmaniArabic: String,
  val standardArabic: String,
  val translationEn: String,
  val translationKn: String,
  val durationMs: Long = 2500L
) {
  PARENTS_AND_ALL(
    id = "parents_all",
    labelEn = "Parents & Muslims",
    labelKn = "ತಂದೆ-ತಾಯಿ ಮತ್ತು ಮುಸ್ಲಿಮರು",
    labelAr = "للوالدين والمسلمين",
    ayahRef = null,
    uthmaniArabic = "اللَّهُمَّ اغْفِرْ لِوَالِدَيْنَا وَلِجَمِيعِ مَوْتَى الْمُسْلِمِينَ",
    standardArabic = "اللَّهُمَّ اغْفِرْ لِوَالِدَيْنَا وَلِجَمِيعِ مَوْتَى الْمُسْلِمِينَ",
    translationEn = "O Allah, forgive our parents and all deceased Muslims.",
    translationKn = "ಅಲ್ಲಾಹನೇ, ನಮ್ಮ ತಂದೆ-ತಾಯಿಗಳನ್ನು ಮತ್ತು ಮರಣಹೊಂದಿದ ಎಲ್ಲಾ ಮುಸ್ಲಿಮರನ್ನು ಕ್ಷಮಿಸು.",
    durationMs = 2500L
  ),
  FOR_PARENTS(
    id = "for_parents",
    labelEn = "For Parents",
    labelKn = "ಮಾತಾಪಿತರಿಗೆ ದಯೆ",
    labelAr = "بر الوالدين",
    ayahRef = "17:24",
    uthmaniArabic = "رَّبِّ ٱرۡحَمۡهُمَا كَمَا رَبَّيَانِي صَغِيرٗا",
    standardArabic = "رَّبِّ ارْحَمْهُمَا كَمَا رَبَّيَانِي صَغِيرًا",
    translationEn = "My Lord, have mercy upon them as they brought me up [when I was] small.",
    translationKn = "ಓ ನನ್ನ ರಬ್ಬ್! ಚಿಕ್ಕಂದಿನಲ್ಲಿ ಅವರಿಬ್ಬರೂ ನನ್ನನ್ನು ಸಾಕಿಸಲಹಿದಂತೆ ಅವರಿಗೆ ದಯೆ ತೋರು.",
    durationMs = 2500L
  ),
  GOOD_IN_BOTH_WORLDS(
    id = "both_worlds",
    labelEn = "Both Worlds",
    labelKn = "ಇಹ-ಪರದ ಒಳಿತು",
    labelAr = "خير الدنيا والآخرة",
    ayahRef = "2:201",
    uthmaniArabic = "رَبَّنَآ ءَاتِنَا فِي ٱلدُّنۡيَا حَسَنَةٗ وَفِي ٱلۡأٓخِرَةِ حَسَنَةٗ وَقِنَا عَذَابَ ٱلنَّارِ",
    standardArabic = "رَبَّنَا آتِنَا فِي الدُّنْيَا حَسَنَةً وَفِي الْآخِرَةِ حَسَنَةً وَقِنَا عَذَابَ النَّارِ",
    translationEn = "Our Lord, give us in this world good and in the Hereafter good and protect us from the punishment of the Fire.",
    translationKn = "ಓ ನಮ್ಮ ರಬ್ಬ್! ನಮಗೆ ಇಹಲೋಕದಲ್ಲಿ ಒಳಿತನ್ನು ಮತ್ತು ಪರಲೋಕದಲ್ಲೂ ಒಳಿತನ್ನು ದಯಪಾಲಿಸು ಹಾಗೂ ನರಕ ಶಿಕ್ಷೆಯಿಂದ ಪಾರುಮಾಡು.",
    durationMs = 3200L
  ),
  STEADFAST_HEART(
    id = "steadfast_heart",
    labelEn = "Steadfast Heart",
    labelKn = "ದೃಢ ಹೃದಯ",
    labelAr = "ثبات القلب",
    ayahRef = "3:8",
    uthmaniArabic = "رَبَّنَا لَا تُزِغۡ قُلُوبَنَا بَعۡدَ إِذۡ هَدَيۡتَنَا وَهَبۡ لَنَا مِن لَّدُنكَ رَحۡمَةًۚ إِنَّكَ أَنتَ ٱلۡوَهَّابُ",
    standardArabic = "رَبَّنَا لَا تُزِغْ قُلُوبَنَا بَعْدَ إِذْ هَدَيْتَنَا وَهَبْ لَنَا مِن لَّدُنكَ رَحْمَةً ۚ إِنَّكَ أَنتَ الْوَهَّابُ",
    translationEn = "Our Lord, let not our hearts deviate after You have guided us and grant us from Yourself mercy.",
    translationKn = "ಓ ನಮ್ಮ ರಬ್ಬ್! ನಮ್ಮನ್ನು ಸನ್ಮಾರ್ಗಕ್ಕೆ ಸೇರಿಸಿದ ಬಳಿಕ ನಮ್ಮ ಹೃದಯಗಳನ್ನು ವಕ್ರಗೊಳಿಸದಿರು, ನಿನ್ನ ವತಿಯ ದಯೆಯನ್ನು ನೀಡು.",
    durationMs = 3200L
  ),
  MERCY_AND_GUIDANCE(
    id = "mercy_guidance",
    labelEn = "Mercy & Guidance",
    labelKn = "ಕಾರುಣ್ಯ ಮತ್ತು ಮಾರ್ಗದರ್ಶನ",
    labelAr = "الرحمة والرشد",
    ayahRef = "18:10",
    uthmaniArabic = "رَبَّنَآ ءَاتِنَا مِن لَّدُنكَ رَحۡمَةٗ وَهَيِّئۡ لَنَا مِنۡ أَمۡرِنَا رَشَدٗا",
    standardArabic = "رَبَّنَا آتِنَا مِن لَّدُنكَ رَحْمَةً وَهَيِّئْ لَنَا مِنْ أَمْرِنَا رَشَدًا",
    translationEn = "Our Lord, grant us from Yourself mercy and prepare for us from our affair right guidance.",
    translationKn = "ಓ ನಮ್ಮ ರಬ್ಬ್! ನಿನ್ನ ವತಿಯ ಕಾರುಣ್ಯವನ್ನು ದಯಪಾಲಿಸು ಮತ್ತು ನಮ್ಮ ಕಾರ್ಯವನ್ನು ಸರಿಯಾದ ವಿಧದಲ್ಲಿ ನಿರ್ವಹಿಸಲು ಅನುಕೂಲ ಮಾಡಿಕೊಡು.",
    durationMs = 2800L
  ),
  RIGHTEOUS_FAMILY(
    id = "family_offspring",
    labelEn = "Righteous Family",
    labelKn = "ಕುಟುಂಬದ ಒಳಿತು",
    labelAr = "الذرية الصالحة",
    ayahRef = "25:74",
    uthmaniArabic = "رَبَّنَا هَبۡ لَنَا مِنۡ أَزۡوَٰجِنَا وَذُرِّيَّٰتِنَا قُرَّةَ أَعۡيُنٖ وَٱجۡعَلۡنَا لِلۡمُتَّقِينَ إِمَامًا",
    standardArabic = "رَبَّنَا هَبْ لَنَا مِنْ أَزْوَاجِنَا وَذُرِّيَّاتِنَا قُرَّةَ أَعْيُنٍ وَاجْعَلْنَا لِلْمُتَّقِينَ إِمَامًا",
    translationEn = "Our Lord, grant us from among our wives and offspring comfort to our eyes and make us a leader for the righteous.",
    translationKn = "ಓ ನಮ್ಮ ರಬ್ಬ್! ನಮ್ಮ ಪತ್ನಿಯರಲ್ಲಿ ಮತ್ತು ಸಂತತಿಗಳಲ್ಲಿ ಕಣ್ಮನ ತಣಿಸುವಿಕೆಯನ್ನು ದಯಪಾಲಿಸು, ಭಯಭಕ್ತರಿಗೆ ಮಾದರಿಯನ್ನಾಗಿ ಮಾಡು.",
    durationMs = 3200L
  ),
  LIGHT_OF_QURAN(
    id = "light_of_quran",
    labelEn = "Light of Qur'an",
    labelKn = "ಕುರ್‌ಆನ್ ಬೆಳಕು",
    labelAr = "ربيع القلوب",
    ayahRef = null,
    uthmaniArabic = "اللَّهُمَّ اجْعَلِ الْقُرْآنَ رَبِيعَ قُلُوبِنَا وَنُورَ صُدُورِنَا",
    standardArabic = "اللَّهُمَّ اجْعَلِ الْقُرْآنَ رَبِيعَ قُلُوبِنَا وَنُورَ صُدُورِنَا",
    translationEn = "O Allah, make the Qur'an the spring of our hearts and the light of our chests.",
    translationKn = "ಅಲ್ಲಾಹನೇ, ಕುರ್‌ಆನ್ ಅನ್ನು ನಮ್ಮ ಹೃದಯಗಳ ವಸಂತವನ್ನಾಗಿಯೂ ನಮ್ಮ ಎದೆಗಳ ಬೆಳಕನ್ನಾಗಿಯೂ ಮಾಡು.",
    durationMs = 2800L
  ),
  SALAWAT_PROPHET(
    id = "salawat_prophet",
    labelEn = "Salawat ﷺ",
    labelKn = "ಪ್ರವಾದಿ ಸಲವಾತ್",
    labelAr = "الصلاة على النبي ﷺ",
    ayahRef = null,
    uthmaniArabic = "اللَّهُمَّ صَلِّ وَسَلِّمْ وَبَارِكْ عَلَى نَبِيِّنَا مُحَمَّدٍ",
    standardArabic = "اللَّهُمَّ صَلِّ وَسَلِّمْ وَبَارِكْ عَلَى نَبِيِّنَا مُحَمَّدٍ",
    translationEn = "O Allah, send peace, blessings, and grace upon our Prophet Muhammad.",
    translationKn = "ಅಲ್ಲಾಹನೇ, ನಮ್ಮ ಪ್ರವಾದಿ ಮುಹಮ್ಮದ್(ಸ) ಅವರ ಮೇಲೆ ಶಾಂತಿ ಮತ್ತು ಅನುಗ್ರಹವನ್ನು ಸುರಿಸು.",
    durationMs = 2500L
  );

  val isQuranic: Boolean
    get() = ayahRef != null

  fun displayName(context: Context): String = pickLocalizedLabel(context, labelEn, labelKn, labelAr)

  companion object {
    fun fromId(id: String?): ClosingDuaPreset {
      return entries.firstOrNull { it.id == id } ?: PARENTS_AND_ALL
    }
  }
}

enum class DeceasedDuaTemplate(
  val id: String,
  val labelEn: String,
  val labelKn: String,
  val labelAr: String,
  val durationMs: Long
) {
  FORGIVE_AND_MERCY("forgive_mercy", "Forgive & Mercy", "ಕ್ಷಮೆ ಮತ್ತು ಕರುಣೆ", "المغفرة والرحمة", 2500L),
  GRANT_PARADISE("grant_paradise", "Grant Paradise", "ಸ್ವರ್ಗ ಪ್ರದಾನ", "الفردوس الأعلى", 3000L),
  LIGHT_GRAVE("light_grave", "Light in Grave", "ಸಮಾಧಿಯ ಬೆಳಕು", "نور القبر", 3000L);

  fun displayName(context: Context): String = pickLocalizedLabel(context, labelEn, labelKn, labelAr)

  companion object {
    fun fromId(id: String?): DeceasedDuaTemplate {
      return entries.firstOrNull { it.id == id } ?: FORGIVE_AND_MERCY
    }
  }
}

enum class DeceasedGender(
  val id: String,
  val labelEn: String,
  val labelKn: String,
  val labelAr: String
) {
  MALE("male", "Male (اغفر له)", "ಪುರುಷ (اغفر له)", "ذكر (اغفر له)"),
  FEMALE("female", "Female (اغفر لها)", "ಮಹಿಳೆ (اغفر لها)", "أنثى (اغفر لها)");

  fun displayName(context: Context): String = pickLocalizedLabel(context, labelEn, labelKn, labelAr)

  companion object {
    fun fromId(id: String?): DeceasedGender {
      return entries.firstOrNull { it.id == id } ?: MALE
    }
  }
}

data class ClosingDuaRenderedLines(
  val headerLabel: String,
  val arabicText: String,
  val translationText: String,
  val ameenLabel: String,
  val composeArabicText: String = arabicText,
  val isQuranicScript: Boolean = false
)

data class ClosingDuaConfig(
  val mode: ClosingDuaMode = ClosingDuaMode.OFF,
  val deceasedName: String = "",
  val gender: DeceasedGender = DeceasedGender.MALE,
  val preset: ClosingDuaPreset = ClosingDuaPreset.PARENTS_AND_ALL,
  val deceasedTemplate: DeceasedDuaTemplate = DeceasedDuaTemplate.FORGIVE_AND_MERCY
) {
  val sanitizedName: String
    get() = sanitizeDeceasedName(deceasedName)

  val isValid: Boolean
    get() = mode != ClosingDuaMode.CUSTOM_DECEASED || sanitizedName.isNotEmpty()

  val isEnabledAndValid: Boolean
    get() = mode != ClosingDuaMode.OFF && isValid

  val resolvedDurationMs: Long
    get() = when {
      !isEnabledAndValid -> 0L
      mode == ClosingDuaMode.PARENTS_AND_ALL -> preset.durationMs
      mode == ClosingDuaMode.CUSTOM_DECEASED -> deceasedTemplate.durationMs
      else -> 0L
    }

  fun buildLines(context: Context, isKannada: Boolean): ClosingDuaRenderedLines? {
    if (!isEnabledAndValid) return null
    val appLang = currentLanguage(context)
    val useKannada = isKannada || appLang == "kn"
    val useArabicUi = !useKannada && appLang == "ar"
    val baseHeader = pickLocalizedLabel(context, "CLOSING DU'A", "ಸಮಾಪನ ದುಆ", "دعاء ختامي")
    val ameen = if (useArabicUi) "آمين" else "Ameen • آمين"

    return when (mode) {
      ClosingDuaMode.OFF -> null
      ClosingDuaMode.PARENTS_AND_ALL -> {
        val header = preset.ayahRef?.let { "$baseHeader • $it" } ?: baseHeader
        val translation = when {
          useKannada -> preset.translationKn
          useArabicUi -> ""
          else -> preset.translationEn
        }
        ClosingDuaRenderedLines(
          headerLabel = header,
          arabicText = preset.uthmaniArabic,
          composeArabicText = preset.standardArabic,
          translationText = translation,
          ameenLabel = ameen,
          isQuranicScript = preset.isQuranic
        )
      }
      ClosingDuaMode.CUSTOM_DECEASED -> {
        val name = sanitizedName
        val isArabicName = isPureArabicName(name)
        val arabic = when (deceasedTemplate) {
          DeceasedDuaTemplate.FORGIVE_AND_MERCY -> when (gender) {
            DeceasedGender.MALE -> if (isArabicName) {
              "اللَّهُمَّ اغْفِرْ لِـ $name وَارْحَمْهُ"
            } else {
              "اللَّهُمَّ اغْفِرْ لَهُ وَارْحَمْهُ"
            }
            DeceasedGender.FEMALE -> if (isArabicName) {
              "اللَّهُمَّ اغْفِرْ لِـ $name وَارْحَمْهَا"
            } else {
              "اللَّهُمَّ اغْفِرْ لَهَا وَارْحَمْهَا"
            }
          }
          DeceasedDuaTemplate.GRANT_PARADISE -> when (gender) {
            DeceasedGender.MALE -> if (isArabicName) {
              "اللَّهُمَّ اغْفِرْ لِـ $name وَأَسْكِنْهُ فَسِيحَ جَنَّاتِكَ"
            } else {
              "اللَّهُمَّ اغْفِرْ لَهُ وَأَسْكِنْهُ فَسِيحَ جَنَّاتِكَ"
            }
            DeceasedGender.FEMALE -> if (isArabicName) {
              "اللَّهُمَّ اغْفِرْ لِـ $name وَأَسْكِنْهَا فَسِيحَ جَنَّاتِكَ"
            } else {
              "اللَّهُمَّ اغْفِرْ لَهَا وَأَسْكِنْهَا فَسِيحَ جَنَّاتِكَ"
            }
          }
          DeceasedDuaTemplate.LIGHT_GRAVE -> when (gender) {
            DeceasedGender.MALE -> if (isArabicName) {
              "اللَّهُمَّ نَوِّرْ لِـ $name قَبْرَهُ"
            } else {
              "اللَّهُمَّ نَوِّرْ لَهُ قَبْرَهُ"
            }
            DeceasedGender.FEMALE -> if (isArabicName) {
              "اللَّهُمَّ نَوِّرْ لِـ $name قَبْرَهَا"
            } else {
              "اللَّهُمَّ نَوِّرْ لَهَا قَبْرَهَا"
            }
          }
        }
        val translation = when {
          useKannada -> when (deceasedTemplate) {
            DeceasedDuaTemplate.FORGIVE_AND_MERCY ->
              "ಅಲ್ಲಾಹನೇ, $name ಅವರನ್ನು ಕ್ಷಮಿಸು ಮತ್ತು ಅವರ ಮೇಲೆ ಕರುಣೆ ತೋರು."
            DeceasedDuaTemplate.GRANT_PARADISE ->
              "ಅಲ್ಲಾಹನೇ, $name ಅವರನ್ನು ಕ್ಷಮಿಸಿ, ವಿಶಾಲವಾದ ಸ್ವರ್ಗದಲ್ಲಿ ನೆಲೆ ನೀಡು."
            DeceasedDuaTemplate.LIGHT_GRAVE ->
              "ಅಲ್ಲಾಹನೇ, $name ಅವರ ಸಮಾಧಿಯನ್ನು ಪ್ರಕಾಶಗೊಳಿಸು ಮತ್ತು ಶಾಂತಿ ನೀಡು."
          }
          useArabicUi -> if (isArabicName) "" else "الدعاء لـ $name — رحمه الله"
          else -> when (deceasedTemplate) {
            DeceasedDuaTemplate.FORGIVE_AND_MERCY -> if (gender == DeceasedGender.MALE) {
              "O Allah, forgive $name and have mercy on him."
            } else {
              "O Allah, forgive $name and have mercy on her."
            }
            DeceasedDuaTemplate.GRANT_PARADISE -> if (gender == DeceasedGender.MALE) {
              "O Allah, forgive $name and grant him the highest Paradise."
            } else {
              "O Allah, forgive $name and grant her the highest Paradise."
            }
            DeceasedDuaTemplate.LIGHT_GRAVE -> if (gender == DeceasedGender.MALE) {
              "O Allah, illuminate $name's grave with light and peace."
            } else {
              "O Allah, illuminate $name's grave with light and peace."
            }
          }
        }
        ClosingDuaRenderedLines(
          headerLabel = baseHeader,
          arabicText = arabic,
          translationText = translation,
          ameenLabel = ameen,
          isQuranicScript = false
        )
      }
    }
  }

  companion object {
    const val MAX_NAME_LENGTH = 30
    const val DURATION_MS = 2500L
    const val AUDIO_FADE_OUT_MS = 400L

    private val URL_REGEX = Regex("(https?://\\S+|www\\.\\S+)", RegexOption.IGNORE_CASE)
    private val MULTI_SPACE_REGEX = Regex("\\s+")

    fun sanitizeDeceasedName(raw: String): String {
      if (raw.isBlank()) return ""
      val noUrls = URL_REGEX.replace(raw, " ")
      val filtered = buildString(noUrls.length) {
        for (ch in noUrls) {
          if (Character.isLetter(ch) || ch == ' ' || ch == '.' || ch == '-' || ch == '\'') {
            append(ch)
          }
        }
      }
      val collapsed = MULTI_SPACE_REGEX.replace(filtered, " ").trim()
      return if (collapsed.length <= MAX_NAME_LENGTH) {
        collapsed
      } else {
        collapsed.substring(0, MAX_NAME_LENGTH).trimEnd()
      }
    }

    internal fun isPureArabicName(name: String): Boolean {
      if (name.isBlank()) return false
      var hasArabicLetter = false
      for (ch in name) {
        if (ch == ' ') continue
        if (ch in '\u0621'..'\u064A' || ch == '\u0671') {
          hasArabicLetter = true
        } else {
          return false
        }
      }
      return hasArabicLetter
    }
  }
}
