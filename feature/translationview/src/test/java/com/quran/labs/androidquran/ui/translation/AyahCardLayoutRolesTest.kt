package com.quran.labs.androidquran.ui.translation

import com.google.common.truth.Truth.assertThat
import com.quran.labs.androidquran.common.QuranAyahInfo
import com.quran.labs.androidquran.view.CardSliceRole
import com.quran.mobile.feature.translationview.TranslationViewStyleSettings
import org.junit.Test

class AyahCardLayoutRolesTest {

  private fun ayahInfo(ayah: Int): QuranAyahInfo {
    return QuranAyahInfo(
      2,
      ayah,
      "Arabic $ayah",
      emptyList(),
      7 + ayah
    )
  }

  @Test
  fun disabledLayoutReturnsNoneForEveryRow() {
    val rows = listOf(
      TranslationViewRow(TranslationViewRow.Type.QURAN_TEXT, ayahInfo(1)),
      TranslationViewRow(TranslationViewRow.Type.TRANSLATION_TEXT, ayahInfo(1), data = "Trans 1"),
      TranslationViewRow(TranslationViewRow.Type.SPACER, ayahInfo(1))
    )
    assertThat(computeAyahCardRoles(rows, enabled = false)).containsExactly(
      CardSliceRole.NONE,
      CardSliceRole.NONE,
      CardSliceRole.NONE
    ).inOrder()
  }

  @Test
  fun groupsContiguousAyahRowsAndExcludesChromeOrContinuousBlocks() {
    val a1 = ayahInfo(1)
    val a2 = ayahInfo(2)
    val a3 = ayahInfo(3)
    val rows = listOf(
      TranslationViewRow(TranslationViewRow.Type.SURA_HEADER, a1, data = "Al-Baqara"),
      TranslationViewRow(TranslationViewRow.Type.BASMALLAH, a1),
      TranslationViewRow(TranslationViewRow.Type.QURAN_TEXT, a1),
      TranslationViewRow(TranslationViewRow.Type.TRANSLATOR, a1, data = "Sahih"),
      TranslationViewRow(TranslationViewRow.Type.TRANSLATION_TEXT, a1, data = "Alif Lam Meem"),
      TranslationViewRow(TranslationViewRow.Type.SPACER, a1),
      TranslationViewRow(TranslationViewRow.Type.TRANSLATION_TEXT, a2, data = "Translation only"),
      TranslationViewRow(TranslationViewRow.Type.SPACER, a2),
      TranslationViewRow(TranslationViewRow.Type.QURAN_TEXT, a3, data = "Continuous block"),
      TranslationViewRow(TranslationViewRow.Type.FOOTER_ORNAMENT, a3)
    )

    assertThat(computeAyahCardRoles(rows, enabled = true)).containsExactly(
      CardSliceRole.NONE,
      CardSliceRole.NONE,
      CardSliceRole.TOP,
      CardSliceRole.MIDDLE,
      CardSliceRole.BOTTOM,
      CardSliceRole.NONE,
      CardSliceRole.SINGLE,
      CardSliceRole.NONE,
      CardSliceRole.NONE,
      CardSliceRole.NONE
    ).inOrder()
  }

  @Test
  fun bandsLayoutStrictlyAlternatesBandParityAcrossEligibleAyahs() {
    val a1 = ayahInfo(1)
    val a2 = ayahInfo(2)
    val a3 = ayahInfo(3)
    val rows = listOf(
      TranslationViewRow(TranslationViewRow.Type.SURA_HEADER, a1, data = "Header"),
      TranslationViewRow(TranslationViewRow.Type.QURAN_TEXT, a1),
      TranslationViewRow(TranslationViewRow.Type.TRANSLATION_TEXT, a1, data = "T1"),
      TranslationViewRow(TranslationViewRow.Type.SPACER, a1),
      TranslationViewRow(TranslationViewRow.Type.QURAN_TEXT, a2),
      TranslationViewRow(TranslationViewRow.Type.TRANSLATION_TEXT, a2, data = "T2"),
      TranslationViewRow(TranslationViewRow.Type.SPACER, a2),
      TranslationViewRow(TranslationViewRow.Type.QURAN_TEXT, a3),
      TranslationViewRow(TranslationViewRow.Type.TRANSLATION_TEXT, a3, data = "T3")
    )

    val slices = computeAyahBlockSlices(rows, TranslationViewStyleSettings.BLOCK_STYLE_BANDS)
    assertThat(slices).containsExactly(
      AyahBlockSlice(CardSliceRole.NONE, 0),
      AyahBlockSlice(CardSliceRole.TOP, 0),
      AyahBlockSlice(CardSliceRole.BOTTOM, 0),
      AyahBlockSlice(CardSliceRole.NONE, 0),
      AyahBlockSlice(CardSliceRole.TOP, 1),
      AyahBlockSlice(CardSliceRole.BOTTOM, 1),
      AyahBlockSlice(CardSliceRole.NONE, 0),
      AyahBlockSlice(CardSliceRole.TOP, 0),
      AyahBlockSlice(CardSliceRole.BOTTOM, 0)
    ).inOrder()
  }

  @Test
  fun bandsAndCardColorsHarmonizeAcrossAllFiveThemes() {
    val light = resolveTranslationThemeColors(TranslationViewStyleSettings.THEME_LIGHT, isNightMode = false)
    val cream = resolveTranslationThemeColors(TranslationViewStyleSettings.THEME_SEPIA, isNightMode = false)
    val sage = resolveTranslationThemeColors(TranslationViewStyleSettings.THEME_SAGE, isNightMode = false)
    val slate = resolveTranslationThemeColors(TranslationViewStyleSettings.THEME_SLATE, isNightMode = false)
    val night = resolveTranslationThemeColors(TranslationViewStyleSettings.THEME_NIGHT, isNightMode = true)

    assertThat(light.bandTintColor).isNotEqualTo(0xFFFFFFFF.toInt())
    assertThat(cream.bandTintColor).isNotEqualTo(0xFFFFFDF9.toInt())
    assertThat(sage.bandTintColor).isNotEqualTo(0xFFEEF5F0.toInt())
    assertThat(slate.bandTintColor).isNotEqualTo(0xFF1E242B.toInt())
    assertThat(night.bandTintColor).isNotEqualTo(0xFF101010.toInt())

    // Dark/Slate translator & footnote accents stay crisp light-teal instead of dark green
    assertThat(night.inlineAyahColor).isEqualTo(0xFF80CBC4.toInt())
    assertThat(slate.inlineAyahColor).isEqualTo(0xFF80CBC4.toInt())
    // Night band uses obsidian-emerald family rather than cool navy gray
    assertThat(night.bandTintColor).isEqualTo(0xFF1A201D.toInt())
    // Every theme defines an opaque muted divider color for classic & bands ayah dividers
    assertThat(light.dividerColor ushr 24).isEqualTo(0xFF)
    assertThat(cream.dividerColor ushr 24).isEqualTo(0xFF)
    assertThat(sage.dividerColor ushr 24).isEqualTo(0xFF)
    assertThat(slate.dividerColor ushr 24).isEqualTo(0xFF)
    assertThat(night.dividerColor ushr 24).isEqualTo(0xFF)
  }

  @Test
  fun popupAnchorKeepsShortVisibleAyahAtOriginalAnchor() {
    val anchor = computeAyahPopupAnchor(
      visibleTop = 100,
      visibleBottom = 2100,
      viewportWidth = 1080,
      ayahTop = 200,
      ayahBottom = 420,
      anchorX = 540,
      anchorY = 310,
      longPressY = 380,
      pressedOnTranslationRow = true,
      toolbarHeightPx = 162
    )
    assertThat(anchor).isEqualTo(AyahPopupAnchor(x = 540, y = 310, centerOnScreen = false))
  }

  @Test
  fun popupAnchorCentersOnScreenWhenTallTafseerExtendsOffscreen() {
    val anchor = computeAyahPopupAnchor(
      visibleTop = 100,
      visibleBottom = 2100,
      viewportWidth = 1080,
      ayahTop = -800,
      ayahBottom = 1900,
      anchorX = 540,
      anchorY = -200,
      longPressY = 1750,
      pressedOnTranslationRow = true,
      toolbarHeightPx = 162
    )
    assertThat(anchor).isEqualTo(AyahPopupAnchor(x = 540, y = 1100, centerOnScreen = true))
  }

  @Test
  fun popupAnchorCentersOnScreenWhenLongPressingBottomOfTallTafseerInViewport() {
    val anchor = computeAyahPopupAnchor(
      visibleTop = 100,
      visibleBottom = 2100,
      viewportWidth = 1080,
      ayahTop = 200,
      ayahBottom = 1800,
      anchorX = 540,
      anchorY = 1000,
      longPressY = 1650,
      pressedOnTranslationRow = true,
      toolbarHeightPx = 162
    )
    assertThat(anchor).isEqualTo(AyahPopupAnchor(x = 540, y = 1100, centerOnScreen = true))
  }
}
