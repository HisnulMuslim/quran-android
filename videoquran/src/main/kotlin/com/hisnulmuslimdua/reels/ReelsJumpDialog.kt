package com.hisnulmuslimdua.reels

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReelsJumpDialog(
  surahs: List<ReelsSurahInfo>,
  initialSura: Int,
  initialAyah: Int,
  onJumpToAyah: (ReelsSurahInfo, Int) -> Unit,
  onMakeReelFromAyah: (ReelsSurahInfo, Int) -> Unit,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val palette = LocalReelsPalette.current
  val arabicFont = remember { ReelsComposeFonts.arabicFontFamily(context) }
  val quranInfo = ReelsQuranRepository.quranInfo
  val totalPages = quranInfo.numberOfPages

  val startSura = initialSura.coerceIn(1, 114)
  val startMaxAyah = surahs.getOrNull(startSura - 1)?.ayahCount ?: 7
  val startAyah = initialAyah.coerceIn(1, startMaxAyah)
  val startPage = quranInfo.getPageFromSuraAyah(startSura, startAyah).coerceIn(1, totalPages)

  var pageNumber by remember { mutableIntStateOf(startPage) }
  var pageText by remember { mutableStateOf(startPage.toString()) }
  var selectedSuraNum by remember { mutableIntStateOf(startSura) }
  var selectedAyah by remember { mutableIntStateOf(startAyah) }
  var ayahText by remember { mutableStateOf(startAyah.toString()) }
  var showingSurahChooser by remember { mutableStateOf(false) }

  val currentSurah = surahs.getOrElse(selectedSuraNum - 1) { surahs.first() }

  fun syncFromPage(targetPage: Int, updatePageText: Boolean = true) {
    val clamped = targetPage.coerceIn(1, totalPages)
    pageNumber = clamped
    if (updatePageText) pageText = clamped.toString()
    val suraOnPage = quranInfo.getSuraOnPage(clamped).coerceIn(1, 114)
    val maxAyahOnSura = surahs.getOrNull(suraOnPage - 1)?.ayahCount ?: 1
    val ayahOnPage = quranInfo.getFirstAyahOnPage(clamped).coerceIn(1, maxAyahOnSura)
    selectedSuraNum = suraOnPage
    selectedAyah = ayahOnPage
    ayahText = ayahOnPage.toString()
  }

  fun syncFromSuraAyah(suraNum: Int, ayahNum: Int, updateAyahText: Boolean = true) {
    val clampedSura = suraNum.coerceIn(1, 114)
    val maxAyah = surahs.getOrNull(clampedSura - 1)?.ayahCount ?: 1
    val clampedAyah = ayahNum.coerceIn(1, maxAyah)
    selectedSuraNum = clampedSura
    selectedAyah = clampedAyah
    if (updateAyahText) ayahText = clampedAyah.toString()
    val resolvedPage = quranInfo.getPageFromSuraAyah(clampedSura, clampedAyah).coerceIn(1, totalPages)
    pageNumber = resolvedPage
    pageText = resolvedPage.toString()
  }

  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = palette.cardSurface
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp)
        .navigationBarsPadding(),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      // Header Bar matching Studio bottom sheets with live destination subtitle
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.reels_jump_title),
            color = palette.textPrimary,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold
          )
          Text(
            text = "${currentSurah.name} : $selectedAyah • Page $pageNumber",
            color = palette.emeraldAccent,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold
          )
        }
        Icon(
          painter = painterResource(id = R.drawable.ic_jump_ayah_filled),
          contentDescription = null,
          tint = palette.emeraldAccent,
          modifier = Modifier.size(22.dp)
        )
      }

        // 1. Page Number Card
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = palette.surfaceElevated,
          border = BorderStroke(1.dp, palette.cardStroke)
        ) {
          Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text(
                text = stringResource(R.string.reels_jump_page_label),
                color = palette.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
              )
              Text(
                text = "1 – $totalPages",
                color = palette.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
              )
            }

            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
              JumpStepperButton(
                icon = Icons.Filled.Remove,
                enabled = pageNumber > 1,
                palette = palette,
                onClick = { syncFromPage(pageNumber - 1) }
              )

              JumpNumericInputBox(
                value = pageText,
                onValueChange = { raw ->
                  val digits = raw.filter { it.isDigit() }.take(3)
                  pageText = digits
                  digits.toIntOrNull()?.let { num ->
                    syncFromPage(num, updatePageText = false)
                  }
                },
                textSizeSp = 21,
                palette = palette,
                modifier = Modifier
                  .weight(1f)
                  .height(46.dp)
              )

              JumpStepperButton(
                icon = Icons.Filled.Add,
                enabled = pageNumber < totalPages,
                palette = palette,
                onClick = { syncFromPage(pageNumber + 1) }
              )
            }
          }
        }

        // OR Divider
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          Box(
            modifier = Modifier
              .weight(1f)
              .height(1.dp)
              .background(palette.rowDivider)
          )
          Text(
            text = stringResource(R.string.reels_jump_or),
            color = palette.textSecondary.copy(alpha = 0.78f),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
          )
          Box(
            modifier = Modifier
              .weight(1f)
              .height(1.dp)
              .background(palette.rowDivider)
          )
        }

        // 2. Surah & Ayah Card
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = palette.surfaceElevated,
          border = BorderStroke(1.dp, palette.cardStroke)
        ) {
          Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
          ) {
            Text(
              text = stringResource(R.string.reels_jump_surah_ayah),
              color = palette.textPrimary,
              fontSize = 14.sp,
              fontWeight = FontWeight.SemiBold
            )

            // Surah Row with - / Chooser / +
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              JumpStepperButton(
                icon = Icons.Filled.Remove,
                enabled = selectedSuraNum > 1,
                palette = palette,
                size = 44.dp,
                onClick = { syncFromSuraAyah(selectedSuraNum - 1, 1) }
              )

              Surface(
                shape = RoundedCornerShape(12.dp),
                color = palette.cardSurface,
                border = BorderStroke(1.dp, palette.cardStroke),
                modifier = Modifier
                  .weight(1f)
                  .height(50.dp)
                  .clickable { showingSurahChooser = true }
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 10.dp),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Box(
                    modifier = Modifier
                      .size(28.dp)
                      .clip(CircleShape)
                      .background(palette.badgeBg),
                    contentAlignment = Alignment.Center
                  ) {
                    Text(
                      text = "${currentSurah.number}",
                      color = palette.badgeText,
                      fontSize = 12.sp,
                      fontWeight = FontWeight.Bold
                    )
                  }
                  Spacer(modifier = Modifier.width(8.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = currentSurah.name,
                      color = palette.textPrimary,
                      fontSize = 14.sp,
                      fontWeight = FontWeight.Bold,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis
                    )
                    if (currentSurah.arabicName.isNotBlank()) {
                      Text(
                        text = currentSurah.arabicName,
                        fontFamily = arabicFont,
                        color = palette.textSecondary,
                        fontSize = 14.sp,
                        maxLines = 1
                      )
                    }
                  }
                  Icon(
                    Icons.Filled.ChevronRight,
                    contentDescription = null,
                    tint = palette.textSecondary,
                    modifier = Modifier.size(18.dp)
                  )
                }
              }

              JumpStepperButton(
                icon = Icons.Filled.Add,
                enabled = selectedSuraNum < 114,
                palette = palette,
                size = 44.dp,
                onClick = { syncFromSuraAyah(selectedSuraNum + 1, 1) }
              )
            }

            // Ayah Row with range label + - / numeric / +
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = stringResource(R.string.reels_jump_ayah_label),
                  color = palette.textSecondary,
                  fontSize = 13.sp,
                  fontWeight = FontWeight.SemiBold
                )
                Text(
                  text = "1 – ${currentSurah.ayahCount}",
                  color = palette.textSecondary.copy(alpha = 0.78f),
                  fontSize = 12.sp
                )
              }

              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                JumpStepperButton(
                  icon = Icons.Filled.Remove,
                  enabled = selectedSuraNum > 1 || selectedAyah > 1,
                  palette = palette,
                  size = 42.dp,
                  onClick = {
                    if (selectedAyah > 1) {
                      syncFromSuraAyah(selectedSuraNum, selectedAyah - 1)
                    } else if (selectedSuraNum > 1) {
                      val prevSura = selectedSuraNum - 1
                      val prevLastAyah = surahs[prevSura - 1].ayahCount
                      syncFromSuraAyah(prevSura, prevLastAyah)
                    }
                  }
                )

                JumpNumericInputBox(
                  value = ayahText,
                  onValueChange = { raw ->
                    val digits = raw.filter { it.isDigit() }.take(3)
                    ayahText = digits
                    digits.toIntOrNull()?.let { num ->
                      syncFromSuraAyah(selectedSuraNum, num, updateAyahText = false)
                    }
                  },
                  textSizeSp = 17,
                  palette = palette,
                  modifier = Modifier
                    .width(72.dp)
                    .height(42.dp)
                )

                JumpStepperButton(
                  icon = Icons.Filled.Add,
                  enabled = selectedSuraNum < 114 || selectedAyah < currentSurah.ayahCount,
                  palette = palette,
                  size = 42.dp,
                  onClick = {
                    if (selectedAyah < currentSurah.ayahCount) {
                      syncFromSuraAyah(selectedSuraNum, selectedAyah + 1)
                    } else if (selectedSuraNum < 114) {
                      syncFromSuraAyah(selectedSuraNum + 1, 1)
                    }
                  }
                )
              }
            }
          }
        }

        // 3. Bottom Action Buttons (Share as Video + Luxury Go CTA)
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          OutlinedButton(
            onClick = {
              onMakeReelFromAyah(currentSurah, selectedAyah)
              onDismiss()
            },
            border = BorderStroke(1.dp, palette.cardStroke),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
              .weight(1.15f)
              .height(48.dp),
            contentPadding = PaddingValues(horizontal = 10.dp)
          ) {
            Icon(
              Icons.Filled.MovieCreation,
              contentDescription = null,
              tint = palette.textPrimary,
              modifier = Modifier.size(17.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = stringResource(R.string.reels_remix_video),
              color = palette.textPrimary,
              fontSize = 12.5.sp,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
              softWrap = false,
              overflow = TextOverflow.Ellipsis
            )
          }

          Button(
            onClick = {
              onJumpToAyah(currentSurah, selectedAyah)
              onDismiss()
            },
            colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
            contentPadding = PaddingValues(0.dp),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
              .weight(0.85f)
              .height(48.dp)
              .clip(RoundedCornerShape(14.dp))
              .background(
                Brush.verticalGradient(listOf(palette.emeraldMid, palette.emeraldDeep))
              )
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              Text(
                text = stringResource(R.string.reels_jump_go),
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
              )
              Icon(
                Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp)
              )
            }
          }
        }
        Spacer(modifier = Modifier.height(10.dp))
      }
    }

  if (showingSurahChooser) {
    SurahPickerSheet(
      surahs = surahs,
      currentSurahNumber = selectedSuraNum,
      onSurahSelected = { next ->
        syncFromSuraAyah(next.number, 1)
      },
      onDismiss = { showingSurahChooser = false }
    )
  }
}

@Composable
private fun JumpStepperButton(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  enabled: Boolean,
  palette: ReelsUiPalette,
  size: androidx.compose.ui.unit.Dp = 44.dp,
  onClick: () -> Unit
) {
  Surface(
    shape = RoundedCornerShape(11.dp),
    color = palette.cardSurface,
    border = BorderStroke(1.dp, palette.cardStroke),
    modifier = Modifier
      .size(size)
      .clickable(enabled = enabled, onClick = onClick)
  ) {
    Box(contentAlignment = Alignment.Center) {
      Icon(
        icon,
        contentDescription = null,
        tint = palette.textPrimary.copy(alpha = if (enabled) 1f else 0.32f),
        modifier = Modifier.size(18.dp)
      )
    }
  }
}

@Composable
private fun JumpNumericInputBox(
  value: String,
  onValueChange: (String) -> Unit,
  textSizeSp: Int,
  palette: ReelsUiPalette,
  modifier: Modifier = Modifier
) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = palette.cardSurface,
    border = BorderStroke(1.dp, palette.cardStroke),
    modifier = modifier
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier.padding(horizontal = 8.dp)
    ) {
      BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        textStyle = TextStyle(
          color = palette.textPrimary,
          fontSize = textSizeSp.sp,
          fontWeight = FontWeight.Bold,
          textAlign = TextAlign.Center
        ),
        cursorBrush = SolidColor(palette.emeraldAccent),
        modifier = Modifier.fillMaxWidth()
      )
    }
  }
}
