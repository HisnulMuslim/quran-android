package com.quran.mobile.feature.sharestudio

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.media.AudioManager
import androidx.compose.ui.graphics.luminance
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@Config(sdk = [33])
@RunWith(RobolectricTestRunner::class)
class ShareAyahImageSafetyTest {

  private lateinit var context: Context

  @Before
  fun setup() {
    context = ApplicationProvider.getApplicationContext()
  }

  @After
  fun cleanup() {
    RecitationMilestoneTracker.resetForTesting(context)
    ShareStudioHostProvider.setTestDependencies(null)
    File(context.cacheDir, "pending_share_card.json").delete()
    File(context.cacheDir, "outside_secret.json").delete()
  }

  @Test
  fun smallPayloadUsesInlineIntentAndRoundTrips() {
    val slides = listOf(
      AyahSlideData(
        sura = 1,
        ayah = 1,
        referenceText = "Al-Fatihah 1:1",
        arabicText = "بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ",
        translationText = "In the name of Allah, the Entirely Merciful, the Especially Merciful.",
        footnotes = listOf("Opening verse footnote")
      )
    )
    val data = AyahShareCardData(
      referenceText = "Al-Fatihah 1:1",
      arabicText = slides.first().arabicText,
      translationText = slides.first().translationText,
      footnotes = slides.first().footnotes,
      isKannada = false,
      startSura = 1,
      startAyah = 1,
      endSura = 1,
      endAyah = 1,
      ayahSlides = slides
    )

    val intent = ShareAyahImageActivity.createIntent(context, data, isVideoMode = true)
    assertThat(intent.hasExtra("extra_payload_file")).isFalse()
    assertThat(intent.getBooleanExtra("extra_is_video_mode", false)).isTrue()

    val decoded = ShareAyahImageActivity.readCardDataFromIntent(context, intent)
    assertThat(decoded).isEqualTo(data)
  }

  @Test
  fun largeMultiAyahPayloadSpoolsToCacheFileWithoutBloatingIntentExtras() {
    val longArabic = "بِسْمِ اللَّهِ ".repeat(250)
    val longTranslation = "Detailed verse translation sentence with commentary [1]. ".repeat(40)
    val slides = (1..25).map { ayahNum ->
      AyahSlideData(
        sura = 2,
        ayah = ayahNum,
        referenceText = "Al-Baqarah 2:$ayahNum",
        arabicText = longArabic,
        translationText = longTranslation,
        footnotes = listOf("Footnote for ayah $ayahNum")
      )
    }
    val data = AyahShareCardData(
      referenceText = "Al-Baqarah 2:1-25",
      arabicText = slides.joinToString(" ") { it.arabicText },
      translationText = slides.joinToString("\n") { it.translationText },
      footnotes = slides.flatMap { it.footnotes },
      isKannada = true,
      startSura = 2,
      startAyah = 1,
      endSura = 2,
      endAyah = 25,
      ayahSlides = slides
    )

    val intent = ShareAyahImageActivity.createIntent(context, data, isVideoMode = false)
    val payloadPath = intent.getStringExtra("extra_payload_file")

    assertThat(payloadPath).isNotNull()
    assertThat(File(payloadPath!!).exists()).isTrue()
    assertThat(intent.hasExtra("extra_arabic")).isFalse()
    assertThat(intent.hasExtra("extra_translation")).isFalse()
    assertThat(intent.hasExtra("extra_ayah_slides_json")).isFalse()

    val decoded = ShareAyahImageActivity.readCardDataFromIntent(context, intent)
    assertThat(decoded).isEqualTo(data)
    assertThat(decoded.ayahSlides).hasSize(25)
  }

  @Test
  fun externalPayloadPathOutsideCacheDirIsIgnored() {
    val externalFile = File(context.filesDir, "outside_secret.json").apply {
      parentFile?.mkdirs()
      writeText(
        ShareAyahImageActivity.encodeCardDataJson(
          AyahShareCardData(
            referenceText = "Should Not Load",
            arabicText = "hacked",
            translationText = "hacked",
            footnotes = emptyList()
          )
        )
      )
    }
    try {
      val intent = Intent(context, ShareAyahImageActivity::class.java).apply {
        putExtra("extra_payload_file", externalFile.absolutePath)
        putExtra("extra_reference", "Fallback Ref")
      }
      val decoded = ShareAyahImageActivity.readCardDataFromIntent(context, intent)
      assertThat(decoded.referenceText).isEqualTo("Fallback Ref")
      assertThat(decoded.arabicText).isEmpty()
    } finally {
      externalFile.delete()
    }
  }

  @Test
  fun qrBitmapCacheReusesInstancesAndRegeneratesAfterRecycle() {
    val url = AyahCardBitmapRenderer.SHARE_URL
    val first = AyahCardBitmapRenderer.getCachedQrBitmap(url, 180)
    val second = AyahCardBitmapRenderer.getCachedQrBitmap(url, 180)
    val differentSize = AyahCardBitmapRenderer.getCachedQrBitmap(url, 240)

    assertThat(first).isNotNull()
    assertThat(second).isSameInstanceAs(first)
    assertThat(differentSize).isNotNull()
    assertThat(differentSize).isNotSameInstanceAs(first)

    first!!.recycle()
    val regenerated = AyahCardBitmapRenderer.getCachedQrBitmap(url, 180)
    assertThat(regenerated).isNotNull()
    assertThat(regenerated!!.isRecycled).isFalse()
    assertThat(regenerated).isNotSameInstanceAs(first)
  }

  @Test
  fun multilineFootnotesAreCapturedWithDotMatchesAllRegex() {
    val regex = "\\[\\[(.+?)]]".toRegex(RegexOption.DOT_MATCHES_ALL)
    val input = "Some verse text [[first line\nsecond line]] and more [[single]]."
    val extracted = mutableListOf<String>()
    val cleaned = regex.replace(input) { match ->
      extracted += match.groupValues[1].trim()
      " [${extracted.size}]"
    }

    assertThat(extracted).containsExactly("first line\nsecond line", "single").inOrder()
    assertThat(cleaned).isEqualTo("Some verse text  [1] and more  [2].")
    assertThat(AyahCardBitmapRenderer.stripFootnoteMarkers("Text [1] here [2]")).isEqualTo("Text here")
  }

  @Test
  fun remoteBackgroundRepositoryCachedCatalogReadsSafelyWithEmptyCache() = runTest {
    val repo = RemoteBackgroundRepository(context)
    assertThat(repo.cachedCatalogItems()).isNotNull()
    assertThat(repo.hasCachedImage("non_existent_item")).isFalse()
  }

  @Test
  fun renderedCardsUseSquareEdgesForBothImageAndVideoModes() {
    val data = AyahShareCardData(
      referenceText = "Al-Fatihah 1:1",
      arabicText = "بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ",
      translationText = "In the name of Allah.",
      footnotes = emptyList()
    )

    val solidCard = AyahCardBitmapRenderer.render(
      context = context,
      data = data,
      theme = AyahCardTheme.EMERALD,
      aspectRatio = AyahCardAspectRatio.SQUARE,
      arabicFont = AyahCardArabicFont.SYSTEM,
      textColorScheme = AyahCardTextColorScheme.THEME_DEFAULT,
      fontSizeScale = 1.0f,
      showArabic = true,
      showTranslation = true,
      showFootnotes = false,
      transparentBackground = false,
      cardWidthPx = 360
    )
    try {
      assertThat(android.graphics.Color.alpha(solidCard.getPixel(0, 0))).isEqualTo(255)
      assertThat(android.graphics.Color.alpha(solidCard.getPixel(359, 0))).isEqualTo(255)
      assertThat(android.graphics.Color.alpha(solidCard.getPixel(0, 359))).isEqualTo(255)
      assertThat(android.graphics.Color.alpha(solidCard.getPixel(359, 359))).isEqualTo(255)
    } finally {
      solidCard.recycle()
    }

    val videoOverlay = AyahCardBitmapRenderer.render(
      context = context,
      data = data,
      theme = AyahCardTheme.EMERALD,
      aspectRatio = AyahCardAspectRatio.SQUARE,
      arabicFont = AyahCardArabicFont.SYSTEM,
      textColorScheme = AyahCardTextColorScheme.THEME_DEFAULT,
      fontSizeScale = 1.0f,
      showArabic = true,
      showTranslation = true,
      showFootnotes = false,
      transparentBackground = true,
      cardWidthPx = 360
    )
    try {
      // Inner border at x=6, y=6 must draw a sharp 90-degree corner (differing from scrim at x=2, y=6)
      assertThat(videoOverlay.getPixel(6, 6)).isNotEqualTo(videoOverlay.getPixel(2, 6))
    } finally {
      videoOverlay.recycle()
    }
  }

  @Test
  fun adaptiveVideoProfilesSelect1080pForCapableHighRamAndBuildFallbackChain() {
    val highCaps = AyahVideoExporter.AvcEncoderCapabilities(
      codecName = "c2.qti.avc.encoder",
      widthAlignment = 2,
      heightAlignment = 2,
      supports1080p30 = true,
      supports720p30 = true,
      maxHighProfileLevel = android.media.MediaCodecInfo.CodecProfileLevel.AVCLevel41
    )

    val flagshipChain = AyahVideoExporter.buildExportProfileChain(
      hasVideoBg = true,
      isMultiSlide = true,
      durationUs = 25_000_000L,
      totalRamBytes = 8_000_000_000L,
      isLowRamDevice = false,
      sdkInt = 34,
      capabilities = highCaps
    )
    assertThat(flagshipChain).hasSize(3)
    assertThat(flagshipChain[0].maxWidth).isEqualTo(1080)
    assertThat(flagshipChain[0].fps).isEqualTo(30)
    assertThat(flagshipChain[0].bitRate).isEqualTo(9_000_000)
    assertThat(flagshipChain[0].preferHighProfile).isTrue()
    assertThat(flagshipChain[1].maxWidth).isEqualTo(720)
    assertThat(flagshipChain[1].fps).isEqualTo(30)
    assertThat(flagshipChain[1].bitRate).isEqualTo(5_500_000)
    assertThat(flagshipChain[2].maxWidth).isEqualTo(720)
    assertThat(flagshipChain[2].fps).isEqualTo(24)
    assertThat(flagshipChain[2].preferHighProfile).isFalse()

    val cappedLevel = AyahVideoExporter.selectHighProfileLevel(
      width = 1080,
      height = 1920,
      maxSupportedLevel = android.media.MediaCodecInfo.CodecProfileLevel.AVCLevel62
    )
    assertThat(cappedLevel).isEqualTo(android.media.MediaCodecInfo.CodecProfileLevel.AVCLevel42)

    val exactSized = AyahCardBitmapRenderer.render(
      context = context,
      data = AyahShareCardData(
        referenceText = "Al-Fatihah 1:1",
        arabicText = "بِسْمِ اللَّهِ",
        translationText = "In the name of Allah."
      ),
      theme = AyahCardTheme.EMERALD,
      aspectRatio = AyahCardAspectRatio.PORTRAIT,
      arabicFont = AyahCardArabicFont.SYSTEM,
      textColorScheme = AyahCardTextColorScheme.THEME_DEFAULT,
      fontSizeScale = 1.0f,
      showArabic = true,
      showTranslation = true,
      showFootnotes = false,
      transparentBackground = true,
      cardWidthPx = 1080,
      cardHeightPxOverride = 1344
    )
    try {
      assertThat(exactSized.width).isEqualTo(1080)
      assertThat(exactSized.height).isEqualTo(1344)
    } finally {
      exactSized.recycle()
    }

    // Mid-high 6 GB phone (~5.2 GB reported after kernel carveout) qualifies for 1080p
    val sixGbChain = AyahVideoExporter.buildExportProfileChain(
      hasVideoBg = true,
      isMultiSlide = false,
      durationUs = 15_000_000L,
      totalRamBytes = 5_200_000_000L,
      isLowRamDevice = false,
      sdkInt = 34,
      capabilities = highCaps
    )
    assertThat(sixGbChain.first().maxWidth).isEqualTo(1080)

    // Mid-range 4 GB device gets 720p @ 30fps -> 720p @ 24fps fallback
    val midChain = AyahVideoExporter.buildExportProfileChain(
      hasVideoBg = true,
      isMultiSlide = false,
      durationUs = 15_000_000L,
      totalRamBytes = 3_800_000_000L,
      isLowRamDevice = false,
      sdkInt = 33,
      capabilities = highCaps
    )
    assertThat(midChain.map { it.maxWidth to it.fps }).containsExactly(720 to 30, 720 to 24).inOrder()

    // Low-RAM device gets conservative 720p @ 24fps only
    val lowRamChain = AyahVideoExporter.buildExportProfileChain(
      hasVideoBg = true,
      isMultiSlide = false,
      durationUs = 15_000_000L,
      totalRamBytes = 2_000_000_000L,
      isLowRamDevice = true,
      sdkInt = 30,
      capabilities = highCaps
    )
    assertThat(lowRamChain.map { it.maxWidth to it.fps }).containsExactly(720 to 24)

    // Ultra-long 120s clip caps bitrate safely below slow-network 55 MB guard (~3.5 Mbps -> 720p@30)
    val longClipChain = AyahVideoExporter.buildExportProfileChain(
      hasVideoBg = true,
      isMultiSlide = true,
      durationUs = 120_000_000L,
      totalRamBytes = 12_000_000_000L,
      isLowRamDevice = false,
      sdkInt = 34,
      capabilities = highCaps
    )
    assertThat(longClipChain[0].maxWidth).isEqualTo(720)
    assertThat(longClipChain[0].bitRate).isAtMost(3_600_000)

    // Strict 16px codec alignment floors cleanly
    val aligned16 = AyahVideoExporter.alignVideoDimensions(1080, 1920, 1080, 16, 16)
    assertThat(aligned16.first % 16).isEqualTo(0)
    assertThat(aligned16.second % 16).isEqualTo(0)

    // Explicit Standard 720p override skips 1080p tier on flagship phones
    val forced720p = AyahVideoExporter.buildExportProfileChain(
      hasVideoBg = true,
      isMultiSlide = false,
      durationUs = 20_000_000L,
      totalRamBytes = 12_000_000_000L,
      isLowRamDevice = false,
      sdkInt = 34,
      capabilities = highCaps,
      requestedQuality = AyahVideoExportQuality.STANDARD_720P
    )
    assertThat(forced720p.map { it.maxWidth to it.fps }).containsExactly(720 to 30, 720 to 24).inOrder()

    // Explicit High 1080p unlocks 1080p on mid-range phones whose encoder supports 1080p@30, while keeping 720p fallback
    val explicitHighMid = AyahVideoExporter.buildExportProfileChain(
      hasVideoBg = true,
      isMultiSlide = false,
      durationUs = 20_000_000L,
      totalRamBytes = 4_000_000_000L,
      isLowRamDevice = false,
      sdkInt = 33,
      capabilities = highCaps,
      requestedQuality = AyahVideoExportQuality.HIGH_1080P
    )
    assertThat(explicitHighMid.map { it.maxWidth to it.fps })
      .containsExactly(1080 to 30, 720 to 30, 720 to 24)
      .inOrder()

    // Software-only AVC encoders append a 480p@24 emergency fallback tier below 720p@24
    val softwareChain = AyahVideoExporter.buildExportProfileChain(
      hasVideoBg = true,
      isMultiSlide = false,
      durationUs = 12_000_000L,
      totalRamBytes = 4_000_000_000L,
      isLowRamDevice = false,
      sdkInt = 29,
      capabilities = highCaps.copy(
        codecName = "c2.android.avc.encoder",
        supports1080p30 = false,
        isSoftwareEncoder = true
      )
    )
    assertThat(softwareChain.map { it.maxWidth to it.fps })
      .containsExactly(720 to 30, 720 to 24, 480 to 24)
      .inOrder()
  }

  @Test
  fun remoteVideoHdAndSizeLabelsParseCleanly() {
    val hdByResolution = RemoteAyahBackgroundItem(
      id = "hd_1",
      name = "HD Skyline",
      nameKn = null,
      thumbnailUrl = "https://example.com/t.jpg",
      videoUrl = "https://example.com/hd.mp4",
      durationSec = 12.5,
      sizeBytes = 5_400_000L,
      resolution = "1080p"
    )
    val standardItem = RemoteAyahBackgroundItem(
      id = "sd_1",
      name = "Classic Clouds",
      nameKn = null,
      thumbnailUrl = "https://example.com/t2.jpg",
      videoUrl = "https://example.com/sd.mp4",
      durationSec = 12.0,
      sizeBytes = 2_650_000L
    )

    assertThat(hdByResolution.isHdVideo).isTrue()
    assertThat(hdByResolution.formattedSizeLabel()).isEqualTo("5.4 MB")
    assertThat(standardItem.isHdVideo).isFalse()
    assertThat(standardItem.formattedSizeLabel()).isEqualTo("2.7 MB")
  }

  @Test
  fun gaplessTimingResolutionIncludesBismillahAtSuraStartExceptFatihahAndTawbah() {
    val surah112RowsNoZero = listOf(
      1 to 4200L,
      2 to 7000L,
      3 to 9800L,
      4 to 12500L,
      999 to 16000L
    )
    val full112 = AyahVideoExporter.resolveGaplessAyahBounds(112, 1, 4, surah112RowsNoZero)
    assertThat(full112).containsExactly(
      1 to (0L to 7000L),
      2 to (7000L to 9800L),
      3 to (9800L to 12500L),
      4 to (12500L to 16000L)
    ).inOrder()

    val surah112RowsWithZero = listOf(0 to 150L) + surah112RowsNoZero
    val full112WithZero = AyahVideoExporter.resolveGaplessAyahBounds(112, 1, 4, surah112RowsWithZero)
    assertThat(full112WithZero?.first()).isEqualTo(1 to (150L to 7000L))

    val mid112 = AyahVideoExporter.resolveGaplessAyahBounds(112, 2, 4, surah112RowsWithZero)
    assertThat(mid112?.first()).isEqualTo(2 to (7000L to 9800L))

    val tawbahRows = listOf(1 to 3500L, 2 to 9000L, 999 to 0L)
    val tawbah = AyahVideoExporter.resolveGaplessAyahBounds(9, 1, 2, tawbahRows)
    assertThat(tawbah).containsExactly(
      1 to (3500L to 9000L),
      2 to (9000L to Long.MAX_VALUE)
    ).inOrder()

    val fatihahRows = listOf(0 to 0L, 1 to 2800L, 2 to 6500L)
    val fatihah = AyahVideoExporter.resolveGaplessAyahBounds(1, 1, 2, fatihahRows)
    assertThat(fatihah?.first()).isEqualTo(1 to (2800L to 6500L))
  }

  @Test
  fun shareStudioThemeProvidesHighContrastDarkAndLightPalettesAndRespectsNightConfig() {
    assertThat(LightShareStudioPalette.isDark).isFalse()
    assertThat(DarkShareStudioPalette.isDark).isTrue()
    assertThat(DarkShareStudioPalette.windowBackground.luminance()).isLessThan(0.05f)
    assertThat(DarkShareStudioPalette.surface.luminance()).isLessThan(0.08f)
    assertThat(DarkShareStudioPalette.textPrimary.luminance()).isGreaterThan(0.75f)
    assertThat(DarkShareStudioPalette.accentContent.luminance()).isGreaterThan(0.40f)

    val lightScheme = resolveShareStudioColorScheme(LightShareStudioPalette)
    val darkScheme = resolveShareStudioColorScheme(DarkShareStudioPalette)
    assertThat(darkScheme.background).isEqualTo(DarkShareStudioPalette.windowBackground)
    assertThat(darkScheme.surface).isEqualTo(DarkShareStudioPalette.surface)
    assertThat(lightScheme.background).isEqualTo(LightShareStudioPalette.windowBackground)

    val fallbackDeps = ShareStudioHostProvider.resolve(context)
    val nightConfig = Configuration(context.resources.configuration).apply {
      uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or Configuration.UI_MODE_NIGHT_YES
    }
    val dayConfig = Configuration(context.resources.configuration).apply {
      uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or Configuration.UI_MODE_NIGHT_NO
    }
    assertThat(fallbackDeps.isDarkTheme(context.createConfigurationContext(nightConfig))).isTrue()
    assertThat(fallbackDeps.isDarkTheme(context.createConfigurationContext(dayConfig))).isFalse()
  }

  @Test
  fun standardizedExportFileNameProducesUnifiedCrossPlatformFormat() {
    assertThat(
      AyahCardBitmapRenderer.buildExportFileName(
        extension = "png",
        startSura = 3,
        startAyah = 173,
        endSura = 3,
        endAyah = 173,
        timestampMs = 1795451234567L
      )
    ).isEqualTo("AlQuranStudio_3_173_1795451234567.png")

    assertThat(
      AyahCardBitmapRenderer.buildExportFileName(
        extension = ".MP4",
        startSura = 110,
        startAyah = 1,
        endSura = 110,
        endAyah = 3,
        timestampMs = 1795451234567L
      )
    ).isEqualTo("AlQuranStudio_110_1-3_1795451234567.mp4")

    assertThat(
      AyahCardBitmapRenderer.buildExportFileName(
        extension = "png",
        startSura = 2,
        startAyah = 285,
        endSura = 3,
        endAyah = 2,
        timestampMs = 1795451234567L
      )
    ).isEqualTo("AlQuranStudio_2_285-3_2_1795451234567.png")

    assertThat(
      AyahCardBitmapRenderer.buildExportFileName(
        extension = "mp4",
        timestampMs = 1795451234567L
      )
    ).isEqualTo("AlQuranStudio_Ayah_1795451234567.mp4")
  }

  @Test
  fun longAyahRenderScalesDownToFitWithinStoryCardWithoutClipping() {
    val longArabic = "إِنَّ رَبَّكَ يَعْلَمُ أَنَّكَ تَقُومُ أَدْنَىٰ مِن ثُلُثَيِ ٱلَّيْلِ وَنِصْفَهُۥ ".repeat(8).trim()
    val longTranslation = "Indeed, your Lord knows that you stand nearly two-thirds of the night and half of it and a third of it. ".repeat(10).trim()
    val data = AyahShareCardData(
      referenceText = "Surah Al-Muzzammil : 20",
      arabicText = longArabic,
      translationText = longTranslation,
      footnotes = emptyList(),
      startSura = 73,
      startAyah = 20,
      endSura = 73,
      endAyah = 20
    )
    val bitmap = AyahCardBitmapRenderer.render(
      context = context,
      data = data,
      theme = AyahCardTheme.EMERALD,
      aspectRatio = AyahCardAspectRatio.STORY,
      arabicFont = AyahCardArabicFont.UTHMANIC,
      textColorScheme = AyahCardTextColorScheme.THEME_DEFAULT,
      fontSizeScale = 1.0f,
      showArabic = true,
      showTranslation = true,
      showFootnotes = false,
      transparentBackground = true,
      cardWidthPx = 720,
      cardHeightPxOverride = 1280
    )
    assertThat(bitmap.width).isEqualTo(720)
    assertThat(bitmap.height).isEqualTo(1280)
    assertThat(bitmap.isRecycled).isFalse()
    bitmap.recycle()

    val (fittedHeight, chosenScale) = AyahCardBitmapRenderer.fitContentWithinHeight(
      maxHeight = 900f,
      requestedScale = 1.0f
    ) { candidateScale ->
      (1600f * candidateScale) to candidateScale
    }
    assertThat(fittedHeight).isAtMost(900f)
    assertThat(chosenScale).isLessThan(1.0f)
    assertThat(chosenScale).isGreaterThan(0.50f)
  }

  @Test
  fun backgroundTintScalesContrastScrimBetweenClearDefaultAndDeepDark() {
    val light = AyahCardBitmapRenderer.resolveBackgroundScrimAlphas(0.0f)
    val soft = AyahCardBitmapRenderer.resolveBackgroundScrimAlphas(0.2f)
    val mid = AyahCardBitmapRenderer.resolveBackgroundScrimAlphas(0.5f)
    val strong = AyahCardBitmapRenderer.resolveBackgroundScrimAlphas(0.8f)
    val dark = AyahCardBitmapRenderer.resolveBackgroundScrimAlphas(1.0f)

    assertThat(light.second).isEqualTo(0)
    assertThat(soft.second).isGreaterThan(light.second)
    assertThat(mid.second).isGreaterThan(soft.second)
    assertThat(strong.second).isGreaterThan(mid.second)
    assertThat(dark.second).isGreaterThan(strong.second)
    assertThat(dark.second).isAtLeast(220)
    assertThat(AyahCardBitmapRenderer.resolveBackgroundScrimAlphas(-0.4f)).isEqualTo(light)
    assertThat(AyahCardBitmapRenderer.resolveBackgroundScrimAlphas(1.6f)).isEqualTo(dark)

    val whiteBg = android.graphics.Bitmap.createBitmap(100, 100, android.graphics.Bitmap.Config.ARGB_8888)
    val data = AyahShareCardData(
      referenceText = "1:1",
      arabicText = "بِسْمِ اللَّهِ",
      translationText = "In the name of Allah.",
      startSura = 1,
      startAyah = 1,
      endSura = 1,
      endAyah = 1
    )
    val lightCard = AyahCardBitmapRenderer.render(
      context = context,
      data = data,
      theme = AyahCardTheme.EMERALD,
      aspectRatio = AyahCardAspectRatio.SQUARE,
      arabicFont = AyahCardArabicFont.UTHMANIC,
      textColorScheme = AyahCardTextColorScheme.THEME_DEFAULT,
      fontSizeScale = 1.0f,
      showArabic = true,
      showTranslation = true,
      showFootnotes = false,
      photoBackground = whiteBg,
      backgroundTint = 0.0f,
      cardWidthPx = 330
    )
    val darkOverlay = AyahCardBitmapRenderer.render(
      context = context,
      data = data,
      theme = AyahCardTheme.EMERALD,
      aspectRatio = AyahCardAspectRatio.STORY,
      arabicFont = AyahCardArabicFont.UTHMANIC,
      textColorScheme = AyahCardTextColorScheme.THEME_DEFAULT,
      fontSizeScale = 1.0f,
      showArabic = true,
      showTranslation = true,
      showFootnotes = false,
      transparentBackground = true,
      backgroundTint = 1.0f,
      cardWidthPx = 330
    )

    assertThat(lightCard.isRecycled).isFalse()
    assertThat(darkOverlay.isRecycled).isFalse()

    whiteBg.recycle()
    lightCard.recycle()
    darkOverlay.recycle()
  }

  @Test
  fun sharePreviewPlaybackPolicy_respectsCacheRingerHeadsetAndPersistsUserMute() {
    assertThat(
      SharePreviewPlaybackPolicy.shouldAutoPlayShareVideo(
        isCachedLocally = true,
        isGapless = true,
        suras = listOf(2),
        ayahCount = 1
      )
    ).isTrue()
    assertThat(
      SharePreviewPlaybackPolicy.shouldAutoPlayShareVideo(
        isCachedLocally = false,
        isGapless = true,
        suras = listOf(2),
        ayahCount = 1
      )
    ).isFalse()
    assertThat(
      SharePreviewPlaybackPolicy.shouldAutoPlayShareVideo(
        isCachedLocally = false,
        isGapless = true,
        suras = listOf(1),
        ayahCount = 7
      )
    ).isTrue()
    assertThat(
      SharePreviewPlaybackPolicy.shouldAutoPlayShareVideo(
        isCachedLocally = false,
        isGapless = true,
        suras = listOf(112),
        ayahCount = 4
      )
    ).isTrue()
    assertThat(
      SharePreviewPlaybackPolicy.shouldAutoPlayShareVideo(
        isCachedLocally = false,
        isGapless = false,
        suras = listOf(2),
        ayahCount = 3
      )
    ).isTrue()
    assertThat(
      SharePreviewPlaybackPolicy.shouldAutoPlayShareVideo(
        isCachedLocally = false,
        isGapless = false,
        suras = listOf(2),
        ayahCount = 5
      )
    ).isFalse()

    // Crowded place protection: true Silent without private headphones auto-mutes,
    // whereas daily RINGER_MODE_VIBRATE stays audible so media preview plays normally.
    assertThat(
      SharePreviewPlaybackPolicy.shouldStartPreviewMuted(
        savedUserMuted = false,
        ringerMode = AudioManager.RINGER_MODE_SILENT,
        hasPrivateAudioRoute = false
      )
    ).isTrue()
    assertThat(
      SharePreviewPlaybackPolicy.shouldStartPreviewMuted(
        savedUserMuted = false,
        ringerMode = AudioManager.RINGER_MODE_SILENT,
        hasPrivateAudioRoute = true
      )
    ).isFalse()
    assertThat(
      SharePreviewPlaybackPolicy.shouldStartPreviewMuted(
        savedUserMuted = false,
        ringerMode = AudioManager.RINGER_MODE_VIBRATE,
        hasPrivateAudioRoute = false
      )
    ).isFalse()
    assertThat(
      SharePreviewPlaybackPolicy.shouldStartPreviewMuted(
        savedUserMuted = false,
        ringerMode = AudioManager.RINGER_MODE_VIBRATE,
        hasPrivateAudioRoute = true
      )
    ).isFalse()
    assertThat(
      SharePreviewPlaybackPolicy.shouldStartPreviewMuted(
        savedUserMuted = true,
        ringerMode = AudioManager.RINGER_MODE_NORMAL,
        hasPrivateAudioRoute = true
      )
    ).isTrue()

    assertThat(SharePreviewPlaybackPolicy.isSharePreviewMuted(context)).isFalse()
    SharePreviewPlaybackPolicy.setSharePreviewMuted(context, true)
    assertThat(SharePreviewPlaybackPolicy.isSharePreviewMuted(context)).isTrue()
    SharePreviewPlaybackPolicy.setSharePreviewMuted(context, false)
    assertThat(SharePreviewPlaybackPolicy.isSharePreviewMuted(context)).isFalse()

    val qariDir = File(context.cacheDir, "test_share_cache_qari").apply {
      deleteRecursively()
      mkdirs()
    }
    try {
      val dbFile = File(qariDir, "zahrani.db").apply { writeBytes(ByteArray(32) { 1 }) }
      ShareStudioHostProvider.setTestDependencies(object : ShareStudioDependencies {
        override val okHttpClient = okhttp3.OkHttpClient()
        override val fileProviderAuthority = "com.test.fp"
        override val useDebugBackgroundCatalog = false
        override fun getAvailableQaris(): List<ShareStudioQari> = listOf(
          ShareStudioQari(
            id = 9,
            name = "Az-Zahrani",
            url = "https://example.com/%03d.mp3",
            localDirPath = qariDir.absolutePath,
            isGapless = true,
            databaseName = "zahrani",
            databasePath = dbFile.absolutePath,
            gaplessDatabaseZipUrl = "https://example.com/zahrani.zip"
          )
        )
        override fun getDefaultQariId(): Int = 9
        override fun clearTimingDatabaseCache(dbPath: String) {}
        override fun queryGaplessAyahTimings(dbPath: String, sura: Int): List<Pair<Int, Long>>? = null
      })

      val exporter = AyahVideoExporter(context)
      val uncached = exporter.checkPreviewAudioEligibility(sura = 2, startAyah = 255, qariId = 9)
      assertThat(uncached.isCachedLocally).isFalse()
      assertThat(uncached.canAutoPlay).isFalse()

      File(qariDir, "002.mp3").writeBytes(ByteArray(64) { 2 })
      val cached = exporter.checkPreviewAudioEligibility(sura = 2, startAyah = 255, qariId = 9)
      assertThat(cached.isCachedLocally).isTrue()
      assertThat(cached.canAutoPlay).isTrue()
    } finally {
      qariDir.deleteRecursively()
    }
  }

  @Test
  fun shareStudioDependenciesDefaultAyahRangeHooksAreSafeNoOps() = runTest {
    val resolved = ShareStudioHostProvider.resolve(context)
    assertThat(resolved.getSurahAyahCount(2)).isEqualTo(0)
    assertThat(resolved.loadAyahRangeCardData(context, sura = 2, startAyah = 1, endAyah = 3)).isNull()
    assertThat(resolved.supportsWordHighlight(1)).isFalse()
    assertThat(resolved.queryAyahWordHighlightSpans(1, 1, 1, "بِسْمِ")).isEmpty()
  }

  @Test
  fun buildWordHighlightSegmentsHandlesLeadingSilenceShortHoldAndLongGap() {
    val spans = listOf(
      StudioWordTimingSpan(wordNumber = 1, startMs = 1200L, endMs = 1400L, charRanges = listOf(0..3)),
      StudioWordTimingSpan(wordNumber = 2, startMs = 1550L, endMs = 2000L, charRanges = listOf(4..7)),
      StudioWordTimingSpan(wordNumber = 3, startMs = 2500L, endMs = 3000L, charRanges = listOf(8..12))
    )

    val segments = AyahVideoExporter.buildWordHighlightSegments(
      cueStartMs = 500L,
      cueEndMs = 3800L,
      audioStartMs = 1000L,
      spans = spans,
      charOffset = 10
    )

    assertThat(segments).containsExactly(
      AyahVideoExporter.WordHighlightSegment(500L, 700L, emptyList()),
      AyahVideoExporter.WordHighlightSegment(700L, 1050L, listOf(10..13)),
      AyahVideoExporter.WordHighlightSegment(1050L, 1500L, listOf(14..17)),
      AyahVideoExporter.WordHighlightSegment(1500L, 2000L, emptyList()),
      AyahVideoExporter.WordHighlightSegment(2000L, 2500L, listOf(18..22)),
      AyahVideoExporter.WordHighlightSegment(2500L, 3800L, emptyList())
    ).inOrder()
  }

  @Test
  fun buildExportSlidePlansHandlesPerAyahStackedAndHighlightToggle() {
    val s1Text = "بِسْمِ ٱللَّهِ\u00A0١"
    val s2Text = "ٱلْحَمْدُ لِلَّهِ\u00A0٢"
    val s1 = AyahSlideData(1, 1, "Al-Fatihah 1:1", s1Text, "t1", emptyList())
    val s2 = AyahSlideData(1, 2, "Al-Fatihah 1:2", s2Text, "t2", emptyList())
    val stackedText = "$s1Text $s2Text"
    val stackedCard = AyahShareCardData(
      referenceText = "Al-Fatihah 1:1-2",
      arabicText = stackedText,
      translationText = "t1\nt2",
      footnotes = emptyList(),
      isKannada = false,
      startSura = 1,
      startAyah = 1,
      endSura = 1,
      endAyah = 2,
      ayahSlides = listOf(s1, s2)
    )

    ShareStudioHostProvider.setTestDependencies(object : ShareStudioDependencies {
      override val okHttpClient = okhttp3.OkHttpClient()
      override val fileProviderAuthority = "com.test.fp"
      override val useDebugBackgroundCatalog = false
      override fun getAvailableQaris(): List<ShareStudioQari> = emptyList()
      override fun getDefaultQariId(): Int = 7
      override fun clearTimingDatabaseCache(dbPath: String) {}
      override fun queryGaplessAyahTimings(dbPath: String, sura: Int): List<Pair<Int, Long>>? = null
      override fun supportsWordHighlight(qariId: Int): Boolean = qariId == 7
      override fun queryAyahWordHighlightSpans(
        qariId: Int,
        sura: Int,
        ayah: Int,
        arabicText: String
      ): List<StudioWordTimingSpan> {
        if (qariId != 7) return emptyList()
        return when (ayah) {
          1 -> listOf(
            StudioWordTimingSpan(1, 1000L, 1500L, listOf(0..5)),
            StudioWordTimingSpan(2, 1550L, 2000L, listOf(7..13))
          )
          2 -> listOf(
            StudioWordTimingSpan(1, 3000L, 3800L, listOf(0..8))
          )
          else -> emptyList()
        }
      }
    })

    val cues = listOf(
      AyahVideoExporter.AyahAudioCue(1, 1, 0L, 1000L, partIndex = 0, audioStartMs = 1000L),
      AyahVideoExporter.AyahAudioCue(1, 2, 1000L, 2000L, partIndex = 0, audioStartMs = 3000L)
    )
    val exporter = AyahVideoExporter(context)

    val disabledPlans = exporter.buildExportSlidePlans(
      resolvedCues = cues,
      cardData = stackedCard,
      isKannada = false,
      syncMultiAyahSlides = false,
      highlightWords = false,
      qariId = 7
    )
    assertThat(disabledPlans).hasSize(1)
    assertThat(disabledPlans.single().highlightCharRanges).isEmpty()
    assertThat(disabledPlans.single().slideCardData).isSameInstanceAs(stackedCard)

    val unsupportedQariPlans = exporter.buildExportSlidePlans(
      resolvedCues = cues,
      cardData = stackedCard,
      isKannada = false,
      syncMultiAyahSlides = false,
      highlightWords = true,
      qariId = 8
    )
    assertThat(unsupportedQariPlans).hasSize(1)
    assertThat(unsupportedQariPlans.single().highlightCharRanges).isEmpty()

    val stackedHighlightPlans = exporter.buildExportSlidePlans(
      resolvedCues = cues,
      cardData = stackedCard,
      isKannada = false,
      syncMultiAyahSlides = false,
      highlightWords = true,
      qariId = 7
    )
    val secondAyahOffset = stackedText.indexOf(s2Text)
    assertThat(stackedHighlightPlans.first().highlightCharRanges).containsExactly(0..5)
    assertThat(stackedHighlightPlans.last().slideCardData).isSameInstanceAs(stackedCard)
    assertThat(stackedHighlightPlans.any {
      it.highlightCharRanges == listOf(secondAyahOffset..(secondAyahOffset + 8))
    }).isTrue()

    val perAyahPlans = exporter.buildExportSlidePlans(
      resolvedCues = cues,
      cardData = stackedCard,
      isKannada = false,
      syncMultiAyahSlides = true,
      highlightWords = true,
      qariId = 7
    )
    assertThat(perAyahPlans.first().slideCardData.startAyah).isEqualTo(1)
    assertThat(perAyahPlans.first().highlightCharRanges).containsExactly(0..5)
    assertThat(perAyahPlans.first { it.slideCardData.startAyah == 2 }.highlightCharRanges)
      .containsExactly(0..8)

    // Word updates inside the same ayah share transitionGroupId so word highlight does not blink,
    // while moving from Ayah 1 -> Ayah 2 increments transitionGroupId for smooth crossfade
    assertThat(perAyahPlans.filter { it.slideCardData.startAyah == 1 }.map { it.transitionGroupId }.distinct())
      .containsExactly(0)
    assertThat(perAyahPlans.filter { it.slideCardData.startAyah == 2 }.map { it.transitionGroupId }.distinct())
      .containsExactly(1)
    assertThat(stackedHighlightPlans.map { it.transitionGroupId }.distinct()).containsExactly(0)

    assertThat(exporter.computeSlideCrossfadeAlpha(1000L, 1000L, 1280L)).isWithin(0.001f).of(0f)
    assertThat(exporter.computeSlideCrossfadeAlpha(1140L, 1000L, 1280L)).isWithin(0.001f).of(0.5f)
    assertThat(exporter.computeSlideCrossfadeAlpha(1280L, 1000L, 1280L)).isWithin(0.001f).of(1f)
  }

  @Test
  fun footerSupportsAllWatermarkModesWithSymmetricBottomPadding() {
    val storyScale = 1080f / 360f
    assertThat(AyahCardBitmapRenderer.resolveBottomPaddingPx(AyahCardAspectRatio.STORY, storyScale))
      .isWithin(0.01f)
      .of(48f)
    assertThat(AyahCardBitmapRenderer.resolveBottomPaddingPx(AyahCardAspectRatio.PORTRAIT, storyScale))
      .isWithin(0.01f)
      .of(39f)
    assertThat(AyahCardBitmapRenderer.resolveBottomPaddingPx(AyahCardAspectRatio.SQUARE, storyScale))
      .isWithin(0.01f)
      .of(30f)

    val sample = AyahShareCardData(
      referenceText = "Al-Baqarah 2:255",
      arabicText = "ٱللَّهُ لَآ إِلَٰهَ إِلَّا هُوَ ٱلۡحَيُّ ٱلۡقَيُّومُ",
      translationText = "Allah - there is no deity except Him, the Ever-Living.",
      startSura = 2,
      startAyah = 255,
      endSura = 2,
      endAyah = 255
    )

    for (mode in AyahCardWatermarkMode.entries) {
      val rendered = AyahCardBitmapRenderer.render(
        context = context,
        data = sample,
        theme = AyahCardTheme.EMERALD,
        aspectRatio = AyahCardAspectRatio.STORY,
        arabicFont = AyahCardArabicFont.SYSTEM,
        textColorScheme = AyahCardTextColorScheme.THEME_DEFAULT,
        fontSizeScale = 1.0f,
        showArabic = true,
        showTranslation = true,
        showFootnotes = false,
        transparentBackground = false,
        cardWidthPx = 540,
        watermarkMode = mode
      )
      try {
        assertThat(rendered.width).isEqualTo(540)
        assertThat(rendered.height).isEqualTo(960)
      } finally {
        rendered.recycle()
      }
    }
  }

  @Test
  fun closingDuaConfigSanitizesInputHandlesBidiSafelyAndRendersEndFrames() {
    val messy = "  https://evil.site  Abdul   Rahman 🚀\n123  "
    val sanitized = ClosingDuaConfig.sanitizeDeceasedName(messy)
    assertThat(sanitized).isEqualTo("Abdul Rahman")
    assertThat(sanitized).doesNotContain("https")
    assertThat(ClosingDuaConfig.sanitizeDeceasedName("A".repeat(45)).length).isEqualTo(30)

    val invalidCustom = ClosingDuaConfig(mode = ClosingDuaMode.CUSTOM_DECEASED, deceasedName = "   123!  ")
    assertThat(invalidCustom.isValid).isFalse()
    assertThat(invalidCustom.isEnabledAndValid).isFalse()

    // Latin name keeps Arabic supplication pure RTL (avoiding bidi mixing) while inserting name into localized text
    val latinMale = ClosingDuaConfig(ClosingDuaMode.CUSTOM_DECEASED, "Ibrahim", DeceasedGender.MALE)
    val latinLines = latinMale.buildLines(context, isKannada = false)!!
    assertThat(latinLines.arabicText).isEqualTo("اللَّهُمَّ اغْفِرْ لَهُ وَارْحَمْهُ")
    assertThat(latinLines.translationText).contains("Ibrahim")
    assertThat(latinLines.translationText).contains("him")

    val latinFemaleKn = ClosingDuaConfig(ClosingDuaMode.CUSTOM_DECEASED, "Amina", DeceasedGender.FEMALE)
      .buildLines(context, isKannada = true)!!
    assertThat(latinFemaleKn.arabicText).isEqualTo("اللَّهُمَّ اغْفِرْ لَهَا وَارْحَمْهَا")
    assertThat(latinFemaleKn.translationText).contains("Amina")

    // Pure Arabic name embeds cleanly inside the Arabic supplication
    val arabicMale = ClosingDuaConfig(ClosingDuaMode.CUSTOM_DECEASED, "عبد الله", DeceasedGender.MALE)
      .buildLines(context, isKannada = false)!!
    assertThat(arabicMale.arabicText).contains("عبد الله")

    // Multiple curated Closing Du'a presets (Quranic & general) render with adaptive duration & EN/KN copy
    assertThat(ClosingDuaPreset.entries.size).isAtLeast(8)
    for (preset in ClosingDuaPreset.entries) {
      val cfg = ClosingDuaConfig(
        mode = ClosingDuaMode.PARENTS_AND_ALL,
        preset = preset
      )
      assertThat(cfg.isEnabledAndValid).isTrue()
      assertThat(cfg.resolvedDurationMs).isEqualTo(preset.durationMs)
      val enLines = cfg.buildLines(context, isKannada = false)!!
      val knLines = cfg.buildLines(context, isKannada = true)!!
      assertThat(enLines.arabicText).isNotEmpty()
      assertThat(enLines.composeArabicText).isNotEmpty()
      assertThat(enLines.translationText).isNotEmpty()
      assertThat(knLines.translationText).isNotEmpty()
      assertThat(enLines.isQuranicScript).isEqualTo(preset.isQuranic)
      if (preset.ayahRef != null) {
        assertThat(enLines.headerLabel).contains(preset.ayahRef!!)
      }
    }

    val bothWorldsRendered = AyahCardBitmapRenderer.renderClosingDuaFrame(
      context = context,
      config = ClosingDuaConfig(
        mode = ClosingDuaMode.PARENTS_AND_ALL,
        preset = ClosingDuaPreset.GOOD_IN_BOTH_WORLDS
      ),
      isKannada = true,
      theme = AyahCardTheme.EMERALD,
      aspectRatio = AyahCardAspectRatio.STORY,
      arabicFont = AyahCardArabicFont.SYSTEM,
      translationFont = AyahCardTranslationFont.SANS,
      cardWidthPx = 540,
      watermarkMode = AyahCardWatermarkMode.FULL_BADGE
    )
    try {
      assertThat(bothWorldsRendered.width).isEqualTo(540)
      assertThat(bothWorldsRendered.height).isEqualTo(960)
    } finally {
      bothWorldsRendered.recycle()
    }

    // Deceased templates handle paradise & light-in-grave variants safely across genders
    val paradiseFemale = ClosingDuaConfig(
      mode = ClosingDuaMode.CUSTOM_DECEASED,
      deceasedName = "Khadija",
      gender = DeceasedGender.FEMALE,
      deceasedTemplate = DeceasedDuaTemplate.GRANT_PARADISE
    )
    val paradiseLines = paradiseFemale.buildLines(context, isKannada = false)!!
    assertThat(paradiseFemale.resolvedDurationMs).isEqualTo(3000L)
    assertThat(paradiseLines.arabicText).contains("وَأَسْكِنْهَا")
    assertThat(paradiseLines.translationText).contains("Khadija")

    val frame = AyahCardBitmapRenderer.renderClosingDuaFrame(
      context = context,
      config = ClosingDuaConfig(ClosingDuaMode.PARENTS_AND_ALL),
      isKannada = true,
      theme = AyahCardTheme.EMERALD,
      aspectRatio = AyahCardAspectRatio.STORY,
      arabicFont = AyahCardArabicFont.SYSTEM,
      translationFont = AyahCardTranslationFont.SANS,
      cardWidthPx = 540,
      watermarkMode = AyahCardWatermarkMode.MINIMAL_TEXT
    )
    try {
      assertThat(frame.width).isEqualTo(540)
      assertThat(frame.height).isEqualTo(960)
    } finally {
      frame.recycle()
    }
  }

  @Test
  fun buildFullCaptionTextIncludesArabicStrippedTranslationCitationAndShareUrl() {
    val caption = AyahCardBitmapRenderer.buildFullCaptionText(
      AyahShareCardData(
        referenceText = "Surah Al-Kahf · 18:10",
        arabicText = "رَبَّنَا آتِنَا مِن لَّدُنكَ رَحْمَةً",
        translationText = "Our Lord, grant us from Yourself mercy [1].",
        footnotes = listOf("Tafsir note")
      ),
      showArabic = true,
      showTranslation = true,
      showFootnotes = false
    )
    assertThat(caption).contains("رَبَّنَا آتِنَا مِن لَّدُنكَ رَحْمَةً")
    assertThat(caption).contains("Our Lord, grant us from Yourself mercy.")
    assertThat(caption).doesNotContain("[1]")
    assertThat(caption).contains("[Surah Al-Kahf · 18:10]")
    assertThat(caption).endsWith(AyahCardBitmapRenderer.SHARE_URL)
  }

  @Test
  fun recitationMilestoneTrackerEnforcesAntiIdleFridayMultiplierAndTierUnlocks() {
    // Active ticker: idle > 60s without audio returns 0; active audio/foreground returns 1 (or 2 on Friday)
    assertThat(
      RecitationMilestoneTracker.computeIncrementForTick(
        isForeground = true,
        nowElapsedMs = 100_000L,
        lastInteractionElapsedMs = 30_000L, // 70s ago > 60s idle timeout
        activeAudioSourceCount = 0,
        isFriday = false
      )
    ).isEqualTo(0)

    assertThat(
      RecitationMilestoneTracker.computeIncrementForTick(
        isForeground = false, // screen locked / backgrounded while audio plays
        nowElapsedMs = 100_000L,
        lastInteractionElapsedMs = 0L,
        activeAudioSourceCount = 1,
        isFriday = false
      )
    ).isEqualTo(1)

    assertThat(
      RecitationMilestoneTracker.computeIncrementForTick(
        isForeground = true,
        nowElapsedMs = 100_000L,
        lastInteractionElapsedMs = 90_000L,
        activeAudioSourceCount = 0,
        isFriday = true
      )
    ).isEqualTo(2)

    RecitationMilestoneTracker.resetForTesting(context)
    val initial = RecitationMilestoneTracker.currentSnapshot(context)
    assertThat(initial.isMinimalUnlocked).isFalse()
    assertThat(initial.isCleanUnlocked).isFalse()
    assertThat(initial.effectiveWatermarkMode).isEqualTo(AyahCardWatermarkMode.FULL_BADGE)

    // Locked watermark tiers reject premature selection
    assertThat(
      RecitationMilestoneTracker.selectWatermarkMode(context, AyahCardWatermarkMode.MINIMAL_TEXT)
    ).isFalse()

    // Cross Tier 1 (45m = 2,700s)
    RecitationMilestoneTracker.addDebugBonusPoints(context, RecitationMilestoneTracker.MINIMAL_UNLOCK_POINTS)
    val afterMinimal = RecitationMilestoneTracker.currentSnapshot(context)
    assertThat(afterMinimal.isMinimalUnlocked).isTrue()
    assertThat(afterMinimal.isCleanUnlocked).isFalse()
    assertThat(afterMinimal.newlyUnlockedMinimal).isTrue()
    assertThat(
      RecitationMilestoneTracker.selectWatermarkMode(context, AyahCardWatermarkMode.MINIMAL_TEXT)
    ).isTrue()
    assertThat(
      RecitationMilestoneTracker.selectWatermarkMode(context, AyahCardWatermarkMode.NONE)
    ).isFalse()

    RecitationMilestoneTracker.consumePendingCelebrations(context)
    assertThat(RecitationMilestoneTracker.currentSnapshot(context).newlyUnlockedMinimal).isFalse()

    // Cross Tier 2 (3h = 10,800s) + closing Du'a persistence check
    RecitationMilestoneTracker.addDebugBonusPoints(
      context,
      RecitationMilestoneTracker.CLEAN_UNLOCK_POINTS - RecitationMilestoneTracker.MINIMAL_UNLOCK_POINTS
    )
    assertThat(
      RecitationMilestoneTracker.selectWatermarkMode(context, AyahCardWatermarkMode.NONE)
    ).isTrue()
    RecitationMilestoneTracker.updateClosingDuaConfig(
      context,
      ClosingDuaConfig(
        mode = ClosingDuaMode.CUSTOM_DECEASED,
        deceasedName = "  Maryam  ",
        gender = DeceasedGender.FEMALE,
        preset = ClosingDuaPreset.STEADFAST_HEART,
        deceasedTemplate = DeceasedDuaTemplate.LIGHT_GRAVE
      )
    )
    val finalSnap = RecitationMilestoneTracker.currentSnapshot(context)
    assertThat(finalSnap.isCleanUnlocked).isTrue()
    assertThat(finalSnap.effectiveWatermarkMode).isEqualTo(AyahCardWatermarkMode.NONE)
    assertThat(finalSnap.closingDuaConfig.sanitizedName).isEqualTo("Maryam")
    assertThat(finalSnap.closingDuaConfig.gender).isEqualTo(DeceasedGender.FEMALE)
    assertThat(finalSnap.closingDuaConfig.preset).isEqualTo(ClosingDuaPreset.STEADFAST_HEART)
    assertThat(finalSnap.closingDuaConfig.deceasedTemplate).isEqualTo(DeceasedDuaTemplate.LIGHT_GRAVE)
  }

  @Test
  fun outroCrossfadeTimestampsGenerateDenseIntermediateAnimationFrames() {
    val exporter = AyahVideoExporter(context)
    val dummyBmp = { _: Int, _: Int ->
      android.graphics.Bitmap.createBitmap(4, 4, android.graphics.Bitmap.Config.ARGB_8888)
    }
    val slides = listOf(
      AyahVideoExporter.TimedSlideSource(
        startMs = 0L,
        endMs = 3000L,
        transitionGroupId = 0,
        renderBitmap = dummyBmp
      ),
      AyahVideoExporter.TimedSlideSource(
        startMs = 3000L,
        endMs = Long.MAX_VALUE,
        transitionGroupId = 1,
        transitionDurationMs = AyahVideoExporter.OUTRO_CROSSFADE_MS,
        renderBitmap = dummyBmp
      )
    )

    val timestampsUs = exporter.buildFrameTimestampsUs(
      durationUs = 6_000_000L,
      fps = 12,
      slides = slides,
      hasVideoBg = false
    )
    val fadeWindowFrames = timestampsUs.count { it in 3_000_000L..3_520_000L }
    assertThat(fadeWindowFrames).isAtLeast(12)
  }

  @Test
  fun progressiveBitmapDownscalingResizesCleanlyWithoutMutatingSource() {
    val source = android.graphics.Bitmap.createBitmap(192, 192, android.graphics.Bitmap.Config.ARGB_8888)
    val scaled = AyahCardBitmapRenderer.scaleBitmapProgressive(source, 54, 54)
    try {
      assertThat(source.isRecycled).isFalse()
      assertThat(scaled).isNotSameInstanceAs(source)
      assertThat(scaled.width).isEqualTo(54)
      assertThat(scaled.height).isEqualTo(54)
    } finally {
      if (!scaled.isRecycled && scaled !== source) scaled.recycle()
      if (!source.isRecycled) source.recycle()
    }
  }

  @Test
  fun bottomUpRgbaToYuv420FlipsRowsCorrectlyAndCalculatesPlanarVsSemiPlanarSize() {
    val width = 4
    val height = 4
    // Bottom-up buffer: row 0 (bottom) is pure white, row height-1 (top) is pure black
    val rgbaBottomUp = ByteArray(width * height * 4)
    for (x in 0 until width) {
      val off = x * 4
      rgbaBottomUp[off] = 0xFF.toByte()
      rgbaBottomUp[off + 1] = 0xFF.toByte()
      rgbaBottomUp[off + 2] = 0xFF.toByte()
      rgbaBottomUp[off + 3] = 0xFF.toByte()
    }

    val yBuf = java.nio.ByteBuffer.allocate(width * height)
    val uBuf = java.nio.ByteBuffer.allocate((width / 2) * (height / 2))
    val vBuf = java.nio.ByteBuffer.allocate((width / 2) * (height / 2))
    AyahVideoExporter.writeRgbaBottomUpToYuv420Planes(
      rgbaBottomUp = rgbaBottomUp,
      width = width,
      height = height,
      yBuf = yBuf,
      yRowStride = width,
      yPixelStride = 1,
      uBuf = uBuf,
      uRowStride = width / 2,
      uPixelStride = 1,
      vBuf = vBuf,
      vRowStride = width / 2,
      vPixelStride = 1
    )

    // Top visual row (y=0) came from black row index (height-1), so Y ~ 16
    assertThat(yBuf.get(0).toInt() and 0xFF).isEqualTo(16)
    // Bottom visual row (y=height-1) came from white row index 0, so Y ~ 235
    assertThat(yBuf.get((height - 1) * width).toInt() and 0xFF).isEqualTo(235)

    assertThat(
      AyahVideoExporter.calculateYuv420InputByteCount(
        height = 848,
        yRowStride = 480,
        uRowStride = 240,
        vRowStride = 240,
        uPixelStride = 1
      )
    ).isEqualTo(480 * 848 * 3 / 2)

    assertThat(
      AyahVideoExporter.calculateYuv420InputByteCount(
        height = 848,
        yRowStride = 480,
        uRowStride = 480,
        vRowStride = 480,
        uPixelStride = 2
      )
    ).isEqualTo(480 * 848 * 3 / 2)
  }

  @Test
  fun qrBitmapUsesUniformIntegerModulesWithoutAntiAliasedGrays() {
    val matrix = com.google.zxing.qrcode.QRCodeWriter().encode(
      AyahCardBitmapRenderer.SHARE_URL,
      com.google.zxing.BarcodeFormat.QR_CODE,
      0,
      0,
      mapOf(com.google.zxing.EncodeHintType.MARGIN to 0)
    )
    val bmp = AyahCardBitmapRenderer.generateQrBitmap(AyahCardBitmapRenderer.SHARE_URL, 89)
    assertThat(bmp).isNotNull()
    try {
      val nonNullBmp = bmp!!
      val modCount = matrix.width
      val expectedModulePx = (89 / modCount).coerceAtLeast(1)
      assertThat(nonNullBmp.width).isEqualTo(modCount * expectedModulePx)
      assertThat(nonNullBmp.height).isEqualTo(modCount * expectedModulePx)

      // Every modulePx x modulePx block must be uniformly solid black or solid white.
      for (my in 0 until modCount) {
        for (mx in 0 until modCount) {
          val expectedColor = if (matrix.get(mx, my)) android.graphics.Color.BLACK else android.graphics.Color.WHITE
          for (dy in 0 until expectedModulePx) {
            for (dx in 0 until expectedModulePx) {
              assertThat(nonNullBmp.getPixel(mx * expectedModulePx + dx, my * expectedModulePx + dy))
                .isEqualTo(expectedColor)
            }
          }
        }
      }
    } finally {
      bmp?.recycle()
    }
  }

  @Test
  fun staticBitrateProfileAndOverlayContrastMaximizeSharpness() {
    val caps = AyahVideoExporter.AvcEncoderCapabilities(
      codecName = "c2.qti.avc.encoder",
      widthAlignment = 2,
      heightAlignment = 2,
      supports1080p30 = true,
      supports720p30 = true,
      maxHighProfileLevel = android.media.MediaCodecInfo.CodecProfileLevel.AVCLevel42
    )
    val staticChain = AyahVideoExporter.buildExportProfileChain(
      hasVideoBg = false,
      isMultiSlide = false,
      durationUs = 20_000_000L,
      totalRamBytes = 12_000_000_000L,
      isLowRamDevice = false,
      sdkInt = 34,
      capabilities = caps
    )
    assertThat(staticChain.map { it.maxWidth to it.bitRate })
      .containsExactly(1080 to 7_500_000, 720 to 4_500_000)
      .inOrder()

    val card = AyahCardBitmapRenderer.render(
      context = context,
      data = AyahShareCardData(
        referenceText = "Al-Isra 17:24",
        arabicText = "وَٱخْفِضْ لَهُمَا",
        translationText = "And lower to them"
      ),
      theme = AyahCardTheme.MIDNIGHT,
      aspectRatio = AyahCardAspectRatio.STORY,
      arabicFont = AyahCardArabicFont.SYSTEM,
      textColorScheme = AyahCardTextColorScheme.PURE_WHITE,
      fontSizeScale = 1.0f,
      showArabic = true,
      showTranslation = true,
      showFootnotes = false,
      transparentBackground = true,
      cardWidthPx = 1080,
      highlightCharRanges = listOf(0..6)
    )
    try {
      assertThat(card.width).isEqualTo(1080)
      assertThat(card.height).isEqualTo(1920)
    } finally {
      card.recycle()
    }
  }

  @Test
  fun milestoneTickerStopsWhenForegroundIdlePastTimeoutWithoutAudio() {
    val timeout = RecitationMilestoneTracker.IDLE_TIMEOUT_MS
    // Active foreground reading stays alive within timeout
    assertThat(
      RecitationMilestoneTracker.shouldKeepTickerRunning(
        isForeground = true,
        nowElapsedMs = 10_000L + timeout,
        lastInteractionElapsedMs = 10_000L,
        activeAudioSourceCount = 0
      )
    ).isTrue()

    // Idle reading past timeout without active audio stops 1 Hz wakeups to save battery
    assertThat(
      RecitationMilestoneTracker.shouldKeepTickerRunning(
        isForeground = true,
        nowElapsedMs = 10_000L + timeout + 1L,
        lastInteractionElapsedMs = 10_000L,
        activeAudioSourceCount = 0
      )
    ).isFalse()

    // Background audio playback keeps ticker running while listening
    assertThat(
      RecitationMilestoneTracker.shouldKeepTickerRunning(
        isForeground = false,
        nowElapsedMs = 500_000L,
        lastInteractionElapsedMs = 10_000L,
        activeAudioSourceCount = 1
      )
    ).isTrue()
  }

  @Test
  fun remotePhotoDecodesFullResolutionAsArgb8888AndThumbnailAsRgb565() {
    val repo = RemoteBackgroundRepository(context)
    val src = android.graphics.Bitmap.createBitmap(64, 64, android.graphics.Bitmap.Config.ARGB_8888)
    val pngBytes = java.io.ByteArrayOutputStream().use { out ->
      src.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
      out.toByteArray()
    }
    src.recycle()

    val thumb = repo.decodeBitmap(bytes = pngBytes, maxDimensionPx = 320)
    val full = repo.decodeBitmap(bytes = pngBytes, maxDimensionPx = 1440)
    assertThat(thumb).isNotNull()
    assertThat(full).isNotNull()
    try {
      assertThat(thumb!!.config).isEqualTo(android.graphics.Bitmap.Config.RGB_565)
      assertThat(full!!.config).isEqualTo(android.graphics.Bitmap.Config.ARGB_8888)
    } finally {
      thumb?.recycle()
      full?.recycle()
    }
  }

  @Test
  fun minimalCreditLabelIncludesHttpsScheme() {
    val label = AyahCardBitmapRenderer.formatMinimalCreditLabel(context)
    assertThat(label).contains("https://")
    assertThat(label).endsWith(AyahCardBitmapRenderer.DISPLAY_URL)
  }

  @Test
  fun watermarkAndClosingDuaStaySessionScopedAndDefaultToFullBadgeAndOff() {
    RecitationMilestoneTracker.resetForTesting(context)
    RecitationMilestoneTracker.addDebugBonusPoints(context, RecitationMilestoneTracker.CLEAN_UNLOCK_POINTS)

    // Defaults start at Full Badge (QR) and Closing Du'a OFF even when unlocked.
    val initial = RecitationMilestoneTracker.currentSnapshot(context)
    assertThat(initial.effectiveWatermarkMode).isEqualTo(AyahCardWatermarkMode.FULL_BADGE)
    assertThat(initial.closingDuaConfig.mode).isEqualTo(ClosingDuaMode.OFF)

    // Session selections apply in memory immediately without persisting across sessions.
    assertThat(RecitationMilestoneTracker.selectWatermarkMode(context, AyahCardWatermarkMode.MINIMAL_TEXT))
      .isTrue()
    assertThat(RecitationMilestoneTracker.selectWatermarkMode(context, AyahCardWatermarkMode.NONE))
      .isTrue()
    RecitationMilestoneTracker.updateClosingDuaConfig(
      context,
      ClosingDuaConfig(
        mode = ClosingDuaMode.CUSTOM_DECEASED,
        deceasedName = "Maryam",
        gender = DeceasedGender.FEMALE,
        preset = ClosingDuaPreset.STEADFAST_HEART,
        deceasedTemplate = DeceasedDuaTemplate.LIGHT_GRAVE
      )
    )
    val inSession = RecitationMilestoneTracker.currentSnapshot(context)
    assertThat(inSession.effectiveWatermarkMode).isEqualTo(AyahCardWatermarkMode.NONE)
    assertThat(inSession.closingDuaConfig.mode).isEqualTo(ClosingDuaMode.CUSTOM_DECEASED)
    assertThat(inSession.closingDuaConfig.sanitizedName).isEqualTo("Maryam")

    val prefs = context.getSharedPreferences(
      RecitationMilestoneTracker.PREFS_NAME,
      android.content.Context.MODE_PRIVATE
    )
    assertThat(prefs.contains("selected_watermark_mode")).isFalse()
    assertThat(prefs.contains("closing_dua_mode")).isFalse()
    assertThat(prefs.contains("closing_dua_name")).isFalse()

    // Exiting / reopening Studio resets watermark back to Full Badge and Closing Du'a to Off.
    RecitationMilestoneTracker.resetSessionStudioChoices(context)
    val reopened = RecitationMilestoneTracker.currentSnapshot(context)
    assertThat(reopened.effectiveWatermarkMode).isEqualTo(AyahCardWatermarkMode.FULL_BADGE)
    assertThat(reopened.closingDuaConfig.mode).isEqualTo(ClosingDuaMode.OFF)
    assertThat(reopened.isCleanUnlocked).isTrue()

    // Even if legacy preferences had saved watermark / Closing Du'a values, cold-start clears them.
    prefs.edit()
      .putString("selected_watermark_mode", AyahCardWatermarkMode.MINIMAL_TEXT.id)
      .putString("closing_dua_mode", ClosingDuaMode.CUSTOM_DECEASED.id)
      .putString("closing_dua_name", "legacy")
      .commit()
    RecitationMilestoneTracker.toggleDebugFridayForced(context)
    val debugField = RecitationMilestoneTracker::class.java.getDeclaredField("initialized")
    debugField.isAccessible = true
    debugField.setBoolean(RecitationMilestoneTracker, false)

    val coldStart = RecitationMilestoneTracker.currentSnapshot(context)
    assertThat(coldStart.effectiveWatermarkMode).isEqualTo(AyahCardWatermarkMode.FULL_BADGE)
    assertThat(coldStart.closingDuaConfig.mode).isEqualTo(ClosingDuaMode.OFF)
    assertThat(prefs.contains("selected_watermark_mode")).isFalse()
    assertThat(prefs.contains("closing_dua_mode")).isFalse()
    val isAppDebuggable =
      (context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
    assertThat(coldStart.isDebugFridayForced).isEqualTo(isAppDebuggable)
  }

  @Test
  fun readingJournalTracksRealTimeDailyHistoryGoalAndPreservesMilestonesOnClear() {
    RecitationMilestoneTracker.resetForTesting(context)
    RecitationMilestoneTracker.addDebugBonusPoints(context, RecitationMilestoneTracker.MINIMAL_UNLOCK_POINTS)

    // Friday 2026-11-27 (2 days ago relative to Sunday 2026-11-29) + Today Sunday 2026-11-29
    val friday = java.util.Calendar.getInstance(java.util.Locale.US).apply {
      set(2026, java.util.Calendar.NOVEMBER, 27, 13, 0, 0)
      set(java.util.Calendar.MILLISECOND, 0)
    }
    val sunday = java.util.Calendar.getInstance(java.util.Locale.US).apply {
      set(2026, java.util.Calendar.NOVEMBER, 29, 21, 0, 0)
      set(java.util.Calendar.MILLISECOND, 0)
    }

    RecitationMilestoneTracker.recordActiveJournalSecondsForTesting(context, 420, friday) // 7m on Friday
    RecitationMilestoneTracker.recordActiveJournalSecondsForTesting(context, 660, sunday) // 11m today

    val snap = RecitationMilestoneTracker.currentJournalSnapshot(context, sunday)
    assertThat(snap.todaySeconds).isEqualTo(660)
    assertThat(snap.totalActiveSeconds).isEqualTo(1080)
    assertThat(snap.totalActiveDays).isEqualTo(2)
    assertThat(snap.fridayActiveSeconds).isEqualTo(420)
    assertThat(snap.dailyGoalMinutes).isEqualTo(RecitationMilestoneTracker.DEFAULT_DAILY_GOAL_MINUTES)
    assertThat(snap.isTodayGoalMet).isTrue()
    assertThat(snap.todayGoalProgress).isEqualTo(1f)
    assertThat(snap.last7Days).hasSize(7)
    assertThat(snap.last7Days.last().dateKey).isEqualTo("2026-11-29")
    assertThat(snap.last7Days.last().isToday).isTrue()
    assertThat(snap.last7Days.last().activeSeconds).isEqualTo(660)
    assertThat(snap.last7Days[4].dateKey).isEqualTo("2026-11-27")
    assertThat(snap.last7Days[4].activeSeconds).isEqualTo(420)

    // Raising goal to 30m updates goal progress cleanly
    RecitationMilestoneTracker.setDailyGoalMinutes(context, 30)
    val higherGoal = RecitationMilestoneTracker.currentJournalSnapshot(context, sunday)
    assertThat(higherGoal.dailyGoalMinutes).isEqualTo(30)
    assertThat(higherGoal.isTodayGoalMet).isFalse()
    assertThat(higherGoal.todayGoalProgress).isWithin(0.01f).of(660f / 1800f)

    // Cold-start reload preserves journal data
    val initField = RecitationMilestoneTracker::class.java.getDeclaredField("initialized")
    initField.isAccessible = true
    initField.setBoolean(RecitationMilestoneTracker, false)
    val reloaded = RecitationMilestoneTracker.currentJournalSnapshot(context, sunday)
    assertThat(reloaded.totalActiveSeconds).isEqualTo(1080)
    assertThat(reloaded.fridayActiveSeconds).isEqualTo(420)
    assertThat(reloaded.dailyGoalMinutes).isEqualTo(30)

    // Clearing the private journal resets journal metrics while keeping unlocked watermark milestones
    RecitationMilestoneTracker.clearReadingJournal(context)
    val cleared = RecitationMilestoneTracker.currentJournalSnapshot(context, sunday)
    assertThat(cleared.totalActiveSeconds).isEqualTo(0)
    assertThat(cleared.totalActiveDays).isEqualTo(0)
    assertThat(cleared.fridayActiveSeconds).isEqualTo(0)
    assertThat(cleared.todaySeconds).isEqualTo(0)

    val milestoneAfterClear = RecitationMilestoneTracker.currentSnapshot(context)
    assertThat(milestoneAfterClear.milestonePoints)
      .isEqualTo(RecitationMilestoneTracker.MINIMAL_UNLOCK_POINTS)
    assertThat(milestoneAfterClear.isMinimalUnlocked).isTrue()
  }

  @Test
  fun remoteBackgroundRepository_honorsCacheTtlHoursAndForceRefresh() = runTest {
    val bgCacheDir = File(context.cacheDir, "remote_ayah_backgrounds")
    bgCacheDir.deleteRecursively()
    RemoteBackgroundRepository.resetCacheMetadataForTesting(context)

    var requests = 0
    val json = """
      {
        "version": 13,
        "cacheTtlHours": 3,
        "backgrounds": [
          {
            "id": "bg_test",
            "name": "Test Background",
            "thumbnailUrl": "https://example.com/thumb.jpg",
            "imageUrl": "https://example.com/full.jpg"
          }
        ],
        "videos": []
      }
    """.trimIndent()
    val client = OkHttpClient.Builder()
      .addInterceptor { chain ->
        requests++
        Response.Builder()
          .request(chain.request())
          .protocol(Protocol.HTTP_1_1)
          .code(200)
          .message("OK")
          .body(json.toResponseBody("application/json".toMediaType()))
          .build()
      }
      .build()

    try {
      val repo = RemoteBackgroundRepository(context, client)
      val urls = listOf("https://example.com/data/api/backgrounds.json")
      val t0 = 1_700_000_000_000L

      val items1 = repo.fetchCatalog(forceRefresh = false, nowMs = t0, urlsOverride = urls)
      assertThat(items1).hasSize(1)
      assertThat(requests).isEqualTo(1)
      assertThat(repo.shouldAutoFetch(t0 + 3_600_000L)).isFalse()

      // Within 3h TTL -> skips network
      val items2 = repo.fetchCatalog(forceRefresh = false, nowMs = t0 + 2L * 3_600_000L, urlsOverride = urls)
      assertThat(items2).hasSize(1)
      assertThat(requests).isEqualTo(1)

      // After 3h TTL -> refreshes automatically
      val items3 = repo.fetchCatalog(forceRefresh = false, nowMs = t0 + 3L * 3_600_000L + 1L, urlsOverride = urls)
      assertThat(items3).hasSize(1)
      assertThat(requests).isEqualTo(2)

      // Manual forceRefresh bypasses TTL immediately
      repo.fetchCatalog(forceRefresh = true, nowMs = t0 + 3L * 3_600_000L + 2L, urlsOverride = urls)
      assertThat(requests).isEqualTo(3)

      // Clamping checks
      assertThat(RemoteBackgroundRepository.parseCacheTtlHours("""{"cacheTtlHours":0}""")).isEqualTo(1)
      assertThat(RemoteBackgroundRepository.parseCacheTtlHours("""{"cacheTtlHours":999}""")).isEqualTo(168)
      assertThat(RemoteBackgroundRepository.parseCacheTtlHours("""{}""")).isEqualTo(24)
    } finally {
      RemoteBackgroundRepository.resetCacheMetadataForTesting(context)
      bgCacheDir.deleteRecursively()
    }
  }
}
