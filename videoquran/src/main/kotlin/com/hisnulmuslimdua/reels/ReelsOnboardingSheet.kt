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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient

private const val ARABIC_ONLY_KEY = "__arabic_only__"

private data class LanguageGridTile(
  val key: String,
  val nativeTitle: String,
  val englishSubtitle: String,
  val isOfflineReady: Boolean,
  val item: ReelsTranslationItem?
)

@Composable
fun ReelsOnboardingDialog(
  catalog: List<ReelsTranslationItem>,
  okHttpClient: OkHttpClient,
  dismissible: Boolean,
  onCompleted: () -> Unit,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  var selectedThemeMode by remember { mutableIntStateOf(ReelsPreferences.getAppThemeMode(context)) }
  val darkStyle = remember { ReelsPreferences.getDarkThemeStyle(context) }
  val effectiveDark = when (selectedThemeMode) {
    ReelsPreferences.APP_THEME_DARK -> true
    ReelsPreferences.APP_THEME_LIGHT -> false
    else -> ReelsPreferences.isSystemInDarkMode(context)
  }
  val palette = if (effectiveDark) resolveDarkReelsPalette(darkStyle) else LightReelsPalette
  var selectedKey by remember(catalog) {
    val currentActive = ReelsPreferences.getActiveTranslationFileNames(context).firstOrNull()
    val currentLang = ReelsPreferences.getSelectedLanguageCode(context)
    val initialKey = when {
      currentLang == "ar" && currentActive == null -> ARABIC_ONLY_KEY
      currentActive != null -> currentActive
      else -> ReelsTranslationCatalog.BUNDLED_ENGLISH_DB
    }
    mutableStateOf(initialKey)
  }
  var isDownloading by remember { mutableStateOf(false) }
  var downloadProgress by remember { mutableFloatStateOf(0f) }
  var errorMessage by remember { mutableStateOf<String?>(null) }

  val tiles = remember(catalog, isDownloading) {
    val arabicOnlySubtitle = context.getString(R.string.reels_arabic_only_short)
    val translationTiles = catalog.map { item ->
      val isDuplicateEnglishName = item.languageNative.equals(item.languageEnglish, ignoreCase = true)
      val subtitle = if (isDuplicateEnglishName) {
        item.translator.ifBlank { context.getString(R.string.reels_bundled_badge) }
      } else {
        item.languageEnglish
      }
      LanguageGridTile(
        key = item.fileName,
        nativeTitle = item.languageNative,
        englishSubtitle = subtitle,
        isOfflineReady = item.bundled ||
          ReelsTranslationCatalog.isTranslationInstalled(context, item.fileName),
        item = item
      )
    }
    translationTiles + LanguageGridTile(
      key = ARABIC_ONLY_KEY,
      nativeTitle = "العربية فقط",
      englishSubtitle = arabicOnlySubtitle,
      isOfflineReady = true,
      item = null
    )
  }

  val selectedTile = remember(tiles, selectedKey) {
    tiles.firstOrNull { it.key == selectedKey }
  }
  val selectedItem = selectedTile?.item
  val isSelectedOfflineReady = selectedTile?.isOfflineReady == true

  Dialog(
    onDismissRequest = {
      if (dismissible && !isDownloading) onDismiss()
    },
    properties = DialogProperties(
      usePlatformDefaultWidth = false,
      dismissOnBackPress = dismissible && !isDownloading,
      dismissOnClickOutside = dismissible && !isDownloading
    )
  ) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 14.dp),
      contentAlignment = Alignment.Center
    ) {
      Surface(
        shape = RoundedCornerShape(26.dp),
        color = palette.background,
        border = BorderStroke(1.dp, palette.cardStroke),
        shadowElevation = 18.dp,
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 648.dp)
          .navigationBarsPadding()
      ) {
        Column(
          modifier = Modifier.padding(16.dp)
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
          ) {
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = palette.accentFill,
              border = if (palette.isDark) BorderStroke(0.8.dp, palette.activeBorder) else null,
              modifier = Modifier.size(42.dp)
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  Icons.Filled.AutoAwesome,
                  contentDescription = null,
                  tint = palette.onAccentFill,
                  modifier = Modifier.size(20.dp)
                )
              }
            }
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = stringResource(R.string.reels_onboarding_title),
                color = palette.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
              )
              Spacer(modifier = Modifier.height(2.dp))
              Text(
                text = stringResource(R.string.reels_onboarding_subtitle),
                color = palette.textSecondary,
                fontSize = 11.5.sp,
                lineHeight = 15.5.sp
              )
            }
          }

          Spacer(modifier = Modifier.height(12.dp))

          // Modern segmented appearance bar
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = palette.cardSurface,
            border = BorderStroke(1.dp, palette.cardStroke)
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
              horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
              listOf(
                ReelsPreferences.APP_THEME_SYSTEM to R.string.reels_theme_system,
                ReelsPreferences.APP_THEME_LIGHT to R.string.reels_theme_light,
                ReelsPreferences.APP_THEME_DARK to R.string.reels_theme_dark
              ).forEach { (mode, labelRes) ->
                val active = selectedThemeMode == mode
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = if (active) palette.accentFill else Color.Transparent,
                  border = if (active && palette.isDark) {
                    BorderStroke(0.8.dp, palette.activeBorder)
                  } else {
                    null
                  },
                  modifier = Modifier
                    .weight(1f)
                    .clickable(enabled = !isDownloading) {
                      selectedThemeMode = mode
                      ReelsPreferences.setAppThemeMode(context, mode, syncReadingTheme = true)
                    }
                ) {
                  Box(
                    modifier = Modifier.padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                  ) {
                    Text(
                      text = stringResource(labelRes),
                      color = if (active) palette.onAccentFill else palette.textSecondary,
                      fontSize = 12.sp,
                      fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                    )
                  }
                }
              }
            }
          }

          Spacer(modifier = Modifier.height(10.dp))

          // 2-column compact language grid
          LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier
              .weight(1f, fill = false)
              .fillMaxWidth(),
            contentPadding = PaddingValues(top = 2.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            items(tiles, key = { it.key }) { tile ->
              val isSelected = selectedKey == tile.key
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (isSelected) palette.accentFill else palette.cardSurface,
                border = BorderStroke(
                  width = if (isSelected) 1.2.dp else 1.dp,
                  color = if (isSelected) palette.activeBorder else palette.cardStroke
                ),
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable(enabled = !isDownloading) {
                    errorMessage = null
                    selectedKey = tile.key
                  }
              ) {
                Column(
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                  verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Text(
                      text = tile.nativeTitle,
                      color = if (isSelected) palette.onAccentFill else palette.textPrimary,
                      fontSize = 13.5.sp,
                      letterSpacing = (-0.2).sp,
                      fontWeight = FontWeight.Bold,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    if (isSelected) {
                      Box(
                        modifier = Modifier
                          .size(18.dp)
                          .background(palette.onAccentFill, CircleShape),
                        contentAlignment = Alignment.Center
                      ) {
                        Icon(
                          Icons.Filled.Check,
                          contentDescription = null,
                          tint = palette.accentFill,
                          modifier = Modifier.size(12.dp)
                        )
                      }
                    } else if (!tile.isOfflineReady) {
                      Icon(
                        Icons.Filled.CloudDownload,
                        contentDescription = null,
                        tint = palette.iconNeutral,
                        modifier = Modifier.size(15.dp)
                      )
                    } else {
                      Box(
                        modifier = Modifier
                          .size(7.dp)
                          .background(palette.sliderTrackActive, CircleShape)
                      )
                    }
                  }

                  Text(
                    text = tile.englishSubtitle,
                    color = if (isSelected) {
                      palette.onAccentFill.copy(alpha = 0.78f)
                    } else {
                      palette.textSecondary
                    },
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                }
              }
            }
          }

          if (isDownloading) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
              text = stringResource(
                R.string.reels_downloading_pack,
                selectedItem?.languageEnglish ?: ""
              ),
              color = palette.textSecondary,
              fontSize = 12.sp,
              fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(6.dp))
            val dlProgress = downloadProgress.coerceIn(0f, 1f)
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape)
                .background(palette.surfaceElevated)
            ) {
              if (dlProgress > 0f) {
                Box(
                  modifier = Modifier
                    .fillMaxWidth(dlProgress)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(palette.sliderTrackActive)
                )
              }
            }
          }

          val currentError = errorMessage
          if (currentError != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
              text = currentError,
              color = if (palette.isDark) Color(0xFFFFB4AB) else Color(0xFFB3261E),
              fontSize = 12.sp
            )
            TextButton(
              onClick = {
                applyOfflineEnglishFallback(context)
                onCompleted()
              }
            ) {
              Text(
                text = stringResource(R.string.reels_onboarding_use_english),
                color = palette.emeraldAccent,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
              )
            }
          }

          Spacer(modifier = Modifier.height(16.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            if (dismissible) {
              OutlinedButton(
                onClick = onDismiss,
                enabled = !isDownloading,
                border = BorderStroke(1.dp, palette.cardStroke),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.textPrimary),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.height(48.dp)
              ) {
                Text(stringResource(android.R.string.cancel))
              }
            }

            Button(
              onClick = {
                errorMessage = null
                ReelsPreferences.setAppThemeMode(context, selectedThemeMode, syncReadingTheme = true)
                if (selectedKey == ARABIC_ONLY_KEY) {
                  ReelsPreferences.selectArabicOnly(context)
                  ReelsPreferences.setOnboardingCompleted(context, true)
                  onCompleted()
                  return@Button
                }
                val item = selectedItem ?: return@Button
                if (isSelectedOfflineReady) {
                  ReelsTranslationCatalog.ensureBundledTranslationExtracted(context)
                  ReelsPreferences.selectSingleTranslation(context, item.fileName, item.languageCode)
                  ReelsPreferences.setOnboardingCompleted(context, true)
                  onCompleted()
                } else {
                  isDownloading = true
                  downloadProgress = 0.04f
                  scope.launch {
                    val result = withContext(Dispatchers.IO) {
                      ReelsTranslationCatalog.downloadAndInstallTranslation(
                        context = context,
                        okHttpClient = okHttpClient,
                        item = item
                      ) { progress ->
                        downloadProgress = progress
                      }
                    }
                    isDownloading = false
                    if (result.isSuccess) {
                      ReelsPreferences.selectSingleTranslation(context, item.fileName, item.languageCode)
                      ReelsPreferences.setOnboardingCompleted(context, true)
                      onCompleted()
                    } else {
                      errorMessage = context.getString(R.string.reels_download_failed)
                    }
                  }
                }
              },
              enabled = !isDownloading && (selectedKey == ARABIC_ONLY_KEY || selectedItem != null),
              modifier = Modifier
                .weight(1f)
                .height(48.dp),
              colors = ButtonDefaults.buttonColors(
                containerColor = palette.accentFill,
                contentColor = palette.onAccentFill
              ),
              shape = RoundedCornerShape(14.dp)
            ) {
              val ctaText = if (isSelectedOfflineReady) {
                stringResource(R.string.reels_onboarding_continue)
              } else {
                stringResource(R.string.reels_onboarding_download_continue)
              }
              Text(ctaText, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
          }
        }
      }
    }
  }
}

private fun applyOfflineEnglishFallback(context: android.content.Context) {
  ReelsTranslationCatalog.ensureBundledTranslationExtracted(context)
  ReelsPreferences.selectSingleTranslation(
    context,
    ReelsTranslationCatalog.BUNDLED_ENGLISH_DB,
    "en"
  )
  ReelsPreferences.setOnboardingCompleted(context, true)
}
