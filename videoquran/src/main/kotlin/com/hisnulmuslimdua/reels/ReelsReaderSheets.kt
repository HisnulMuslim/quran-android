package com.hisnulmuslimdua.reels

import android.Manifest
import android.os.Build
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.quran.mobile.feature.sharestudio.ShareStudioHost
import com.quran.mobile.feature.sharestudio.ShareStudioQari
import com.quran.mobile.feature.sharestudio.VideoExportCoordinator
import com.quran.mobile.feature.sharestudio.VideoExportJobState
import com.quran.mobile.feature.translationview.TranslationViewStyleSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TranslationsManagerSheet(
  catalog: List<ReelsTranslationItem>,
  okHttpClient: OkHttpClient,
  onCatalogUpdated: (List<ReelsTranslationItem>) -> Unit,
  onTranslationsChanged: () -> Unit,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val palette = LocalReelsPalette.current
  val scope = rememberCoroutineScope()
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  var activeFile by remember {
    mutableStateOf(
      if (ReelsPreferences.getIsIncludeTranslation(context)) {
        ReelsPreferences.getActiveTranslationFileNames(context).firstOrNull()
      } else {
        null
      }
    )
  }
  var downloadingFile by remember { mutableStateOf<String?>(null) }
  var downloadProgress by remember { mutableFloatStateOf(0f) }
  var isRefreshingCatalog by remember { mutableStateOf(false) }
  var isUpdatingAll by remember { mutableStateOf(false) }
  var statusError by remember { mutableStateOf<String?>(null) }
  var installedRevision by remember { mutableIntStateOf(0) }

  val outdatedFiles by produceState(
    initialValue = emptySet<String>(),
    key1 = catalog,
    key2 = installedRevision,
    key3 = downloadingFile
  ) {
    value = withContext(Dispatchers.IO) {
      catalog.filter { ReelsTranslationCatalog.hasTranslationUpdate(context, it) }
        .map { it.fileName }
        .toSet()
    }
  }

  val startDownload: (ReelsTranslationItem, Boolean) -> Unit = { item, selectAfter ->
    statusError = null
    downloadingFile = item.fileName
    downloadProgress = 0.05f
    scope.launch {
      val res = withContext(Dispatchers.IO) {
        ReelsTranslationCatalog.downloadAndInstallTranslation(
          context = context,
          okHttpClient = okHttpClient,
          item = item,
          forceReplace = !selectAfter
        ) { p -> downloadProgress = p }
      }
      downloadingFile = null
      if (res.isSuccess) {
        installedRevision++
        if (selectAfter) {
          ReelsPreferences.selectSingleTranslation(context, item.fileName, item.languageCode)
          activeFile = item.fileName
        }
        onTranslationsChanged()
      } else {
        statusError = context.getString(R.string.reels_download_failed)
      }
    }
  }

  val startUpdateAll: () -> Unit = {
    if (!isUpdatingAll && downloadingFile == null && outdatedFiles.isNotEmpty()) {
      isUpdatingAll = true
      statusError = null
      val toUpdate = catalog.filter { it.fileName in outdatedFiles }
      scope.launch {
        var failed = false
        for (item in toUpdate) {
          downloadingFile = item.fileName
          downloadProgress = 0.05f
          val res = withContext(Dispatchers.IO) {
            ReelsTranslationCatalog.downloadAndInstallTranslation(
              context = context,
              okHttpClient = okHttpClient,
              item = item,
              forceReplace = true
            ) { p -> downloadProgress = p }
          }
          if (res.isSuccess) {
            installedRevision++
          } else {
            failed = true
          }
        }
        downloadingFile = null
        isUpdatingAll = false
        onTranslationsChanged()
        if (failed) {
          statusError = context.getString(R.string.reels_download_failed)
        }
      }
    }
  }

  ModalBottomSheet(
    onDismissRequest = { if (downloadingFile == null && !isUpdatingAll) onDismiss() },
    sheetState = sheetState,
    containerColor = palette.cardSurface
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp)
        .navigationBarsPadding()
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.reels_manage_translations),
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            color = palette.textPrimary
          )
          Text(
            text = stringResource(R.string.reels_manage_translations_subtitle),
            fontSize = 12.sp,
            color = palette.textSecondary
          )
        }
        IconButton(
          onClick = {
            if (isRefreshingCatalog || downloadingFile != null) return@IconButton
            isRefreshingCatalog = true
            statusError = null
            scope.launch {
              val latest = withContext(Dispatchers.IO) {
                ReelsTranslationCatalog.fetchAndCacheCatalog(
                  context = context,
                  okHttpClient = okHttpClient,
                  forceRefresh = true
                )
              }
              onCatalogUpdated(latest)
              isRefreshingCatalog = false
            }
          }
        ) {
          Icon(
            Icons.Filled.Refresh,
            contentDescription = stringResource(R.string.reels_refresh_catalog),
            tint = palette.emeraldAccent
          )
        }
      }

      if (statusError != null) {
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = statusError.orEmpty(),
          color = MaterialTheme.colorScheme.error,
          fontSize = 12.sp
        )
      }

      if (outdatedFiles.isNotEmpty()) {
        Spacer(modifier = Modifier.height(10.dp))
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = palette.badgeBg,
          border = BorderStroke(1.dp, palette.emeraldAccent.copy(alpha = 0.55f)),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Text(
              text = if (isUpdatingAll) {
                stringResource(R.string.reels_updating_translations)
              } else {
                stringResource(R.string.reels_updates_available_banner, outdatedFiles.size)
              },
              color = palette.textPrimary,
              fontSize = 12.5.sp,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = palette.emeraldAccent,
              modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable(enabled = !isUpdatingAll && downloadingFile == null) {
                  startUpdateAll()
                }
            ) {
              Text(
                text = stringResource(R.string.reels_update_all),
                color = Color.White,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
              )
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(12.dp))

      LazyColumn(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 460.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        item(key = "__arabic_only__") {
          val isSelected = activeFile == null
          Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (isSelected) palette.badgeBg else palette.surfaceElevated,
            border = BorderStroke(
              width = if (isSelected) 1.5.dp else 1.dp,
              color = if (isSelected) palette.emeraldAccent else palette.cardStroke
            ),
            modifier = Modifier
              .fillMaxWidth()
              .clickable(enabled = downloadingFile == null) {
                ReelsPreferences.selectArabicOnly(context)
                activeFile = null
                onTranslationsChanged()
              }
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Box(
                modifier = Modifier
                  .size(22.dp)
                  .clip(CircleShape)
                  .border(
                    width = if (isSelected) 2.dp else 1.5.dp,
                    color = if (isSelected) palette.emeraldAccent else palette.textSecondary.copy(alpha = 0.45f),
                    shape = CircleShape
                  ),
                contentAlignment = Alignment.Center
              ) {
                if (isSelected) {
                  Box(
                    modifier = Modifier
                      .size(11.dp)
                      .clip(CircleShape)
                      .background(palette.emeraldAccent)
                  )
                }
              }
              Spacer(modifier = Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = stringResource(R.string.reels_arabic_only_title),
                  fontSize = 14.sp,
                  fontWeight = FontWeight.Bold,
                  color = palette.textPrimary
                )
                Text(
                  text = stringResource(R.string.reels_arabic_only_subtitle),
                  fontSize = 11.5.sp,
                  color = palette.textSecondary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
              }
            }
          }
        }

        items(catalog, key = { "${it.fileName}-$installedRevision" }) { item ->
          val installed = remember(item.fileName, installedRevision, downloadingFile) {
            ReelsTranslationCatalog.isTranslationInstalled(context, item.fileName)
          }
          val isSelected = installed && activeFile == item.fileName
          val isThisDownloading = downloadingFile == item.fileName

          Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (isSelected) palette.badgeBg else palette.surfaceElevated,
            border = BorderStroke(
              width = if (isSelected) 1.5.dp else 1.dp,
              color = if (isSelected) palette.emeraldAccent else palette.cardStroke
            ),
            modifier = Modifier
              .fillMaxWidth()
              .clickable(enabled = downloadingFile == null && !isThisDownloading) {
                if (installed) {
                  ReelsPreferences.selectSingleTranslation(context, item.fileName, item.languageCode)
                  activeFile = item.fileName
                  onTranslationsChanged()
                } else {
                  startDownload(item, true)
                }
              }
          ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                if (installed) {
                  Box(
                    modifier = Modifier
                      .size(22.dp)
                      .clip(CircleShape)
                      .border(
                        width = if (isSelected) 2.dp else 1.5.dp,
                        color = if (isSelected) palette.emeraldAccent else palette.textSecondary.copy(alpha = 0.45f),
                        shape = CircleShape
                      ),
                    contentAlignment = Alignment.Center
                  ) {
                    if (isSelected) {
                      Box(
                        modifier = Modifier
                          .size(11.dp)
                          .clip(CircleShape)
                          .background(palette.emeraldAccent)
                      )
                    }
                  }
                  Spacer(modifier = Modifier.width(12.dp))
                }

                Column(modifier = Modifier.weight(1f)) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                  ) {
                    Text(
                      text = item.languageNative,
                      fontSize = 15.sp,
                      fontWeight = FontWeight.Bold,
                      color = palette.textPrimary
                    )
                    if (!item.languageNative.equals(item.languageEnglish, ignoreCase = true)) {
                      Text(
                        text = "• ${item.languageEnglish}",
                        fontSize = 12.sp,
                        color = palette.textSecondary
                      )
                    }
                  }
                  Text(
                    text = item.translator.ifBlank { item.displayName },
                    fontSize = 12.sp,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                }

                if (!installed) {
                  Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = palette.emeraldAccent.copy(alpha = 0.14f)
                  ) {
                    Row(
                      modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                      Icon(
                        Icons.Filled.CloudDownload,
                        contentDescription = null,
                        tint = palette.emeraldAccent,
                        modifier = Modifier.size(16.dp)
                      )
                      Text(
                        text = stringResource(R.string.reels_download_badge),
                        color = palette.emeraldAccent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                      )
                    }
                  }
                } else {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                  ) {
                    if (item.fileName in outdatedFiles) {
                      Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = palette.emeraldAccent.copy(alpha = 0.14f),
                        modifier = Modifier
                          .clip(RoundedCornerShape(10.dp))
                          .clickable(enabled = downloadingFile == null && !isThisDownloading && !isUpdatingAll) {
                            startDownload(item, false)
                          }
                      ) {
                        Row(
                          modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                          verticalAlignment = Alignment.CenterVertically,
                          horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                          Icon(
                            Icons.Filled.Refresh,
                            contentDescription = null,
                            tint = palette.emeraldAccent,
                            modifier = Modifier.size(14.dp)
                          )
                          Text(
                            text = stringResource(R.string.reels_update_badge),
                            color = palette.emeraldAccent,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold
                          )
                        }
                      }
                    }
                    if (!item.bundled && item.fileName != ReelsTranslationCatalog.BUNDLED_ENGLISH_DB) {
                      IconButton(
                        enabled = downloadingFile == null && !isUpdatingAll,
                        onClick = {
                          ReelsTranslationCatalog.deleteDownloadedTranslation(context, item)
                          activeFile = if (ReelsPreferences.getIsIncludeTranslation(context)) {
                            ReelsPreferences.getActiveTranslationFileNames(context).firstOrNull()
                          } else {
                            null
                          }
                          installedRevision++
                          onTranslationsChanged()
                        }
                      ) {
                        Icon(
                          Icons.Filled.DeleteOutline,
                          contentDescription = stringResource(R.string.reels_delete_pack),
                          tint = MaterialTheme.colorScheme.error
                        )
                      }
                    }
                  }
                }
              }

              if (isThisDownloading) {
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                  progress = { downloadProgress.coerceIn(0f, 1f) },
                  modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(CircleShape),
                  color = palette.emeraldAccent
                )
              }
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(14.dp))
    }
  }
}

private enum class SettingsSheetTab {
  GENERAL,
  READING,
  AUDIO
}

@Composable
private fun SettingsTabStrip(
  tabs: List<SettingsSheetTab>,
  selectedTab: SettingsSheetTab,
  palette: ReelsUiPalette,
  onSelect: (SettingsSheetTab) -> Unit
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp)
  ) {
    tabs.forEach { tab ->
      val selected = tab == selectedTab
      val (labelRes, tabIcon) = when (tab) {
        SettingsSheetTab.GENERAL -> R.string.reels_settings_tab_general to Icons.Filled.Tune
        SettingsSheetTab.READING -> R.string.reels_settings_tab_reading to Icons.Filled.MenuBook
        SettingsSheetTab.AUDIO -> R.string.reels_settings_tab_audio to Icons.Filled.GraphicEq
      }
      Box(
        modifier = Modifier
          .weight(1f)
          .clip(RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp))
          .background(if (selected) palette.textPrimary.copy(alpha = 0.05f) else Color.Transparent)
          .clickable { onSelect(tab) }
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 11.dp, start = 6.dp, end = 6.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Icon(
            imageVector = tabIcon,
            contentDescription = null,
            tint = if (selected) palette.textPrimary else palette.textSecondary,
            modifier = Modifier.size(15.dp)
          )
          Text(
            text = stringResource(labelRes),
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) palette.textPrimary else palette.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
        Box(
          modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth(0.76f)
            .height(3.dp)
            .clip(RoundedCornerShape(topStart = 999.dp, topEnd = 999.dp))
            .background(
              if (selected) {
                if (palette.isDark) palette.tabIndicator else palette.accentFill
              } else {
                Color.Transparent
              }
            )
        )
      }
    }
  }
}

/**
 * Full-page Home Settings: General (theme, daily verse, routines, prayer times, Hijri date, cache),
 * Reading (with live preview), and Audio. Sub-flows open over it so Back returns to Settings.
 */
@Composable
fun HomeSettingsScreen(
  catalog: List<ReelsTranslationItem>,
  dataRevision: Int,
  onOpenTranslations: () -> Unit,
  onStyleChanged: () -> Unit,
  onContentModeChanged: () -> Unit = onStyleChanged,
  onDailyNotificationChanged: () -> Unit = {},
  onOpenAudioManager: () -> Unit = {},
  nightRevision: Int = 0,
  onNightChanged: () -> Unit = {},
  onOpenNightCustomize: () -> Unit = {},
  onOpenProtectionCustomize: () -> Unit = {},
  onDismiss: () -> Unit
) {
  BackHandler(onBack = onDismiss)
  val context = LocalContext.current
  val palette = LocalReelsPalette.current
  val scope = rememberCoroutineScope()

  var appThemeMode by remember { mutableIntStateOf(ReelsPreferences.getAppThemeMode(context)) }
  var darkThemeStyle by remember { mutableIntStateOf(ReelsPreferences.getDarkThemeStyle(context)) }
  var readingTheme by remember { mutableIntStateOf(ReelsPreferences.getReadingTheme(context)) }
  var ayahSize by remember { mutableIntStateOf(ReelsPreferences.getAyahTextSize(context)) }
  var translationSize by remember { mutableIntStateOf(ReelsPreferences.getTranslationTextSize(context)) }
  var arabicFont by remember { mutableStateOf(ReelsPreferences.getArabicFont(context)) }
  var wantArabic by remember { mutableStateOf(ReelsPreferences.getWantArabicInTranslationView(context)) }
  var includeTranslation by remember { mutableStateOf(ReelsPreferences.getIsIncludeTranslation(context)) }
  var translationBlockStyle by remember { mutableIntStateOf(ReelsPreferences.getTranslationBlockStyle(context)) }
  var notifEnabled by remember { mutableStateOf(ReelsPreferences.isDailyNotificationEnabled(context)) }
  var notifHour by remember { mutableIntStateOf(ReelsPreferences.getDailyNotificationHour(context)) }
  var notifMinute by remember { mutableIntStateOf(ReelsPreferences.getDailyNotificationMinute(context)) }
  var pendingTestAfterGrant by remember { mutableStateOf(false) }
  var cacheSizeBytes by remember { mutableLongStateOf(0L) }
  var isClearingCache by remember { mutableStateOf(false) }
  val exportState by VideoExportCoordinator.state.collectAsState()

  LaunchedEffect(dataRevision) {
    wantArabic = ReelsPreferences.getWantArabicInTranslationView(context)
    includeTranslation = ReelsPreferences.getIsIncludeTranslation(context)
  }

  LaunchedEffect(Unit) {
    cacheSizeBytes = withContext(Dispatchers.IO) {
      ReelsCacheManager.calculateCacheSizeBytes(context)
    }
  }

  val enableAndScheduleReminder: (Int, Int) -> Unit = { h, m ->
    notifHour = h
    notifMinute = m
    notifEnabled = true
    ReelsPreferences.setDailyNotificationTime(context, h, m)
    ReelsPreferences.setDailyNotificationEnabled(context, true)
    ReelsDailyNotificationManager.scheduleDailyReminder(context)
    ReelsAnalytics.logDailyReminderToggled(context, true)
    onDailyNotificationChanged()
    val formatted = ReelsDailyNotificationManager.formatReminderTime(h, m)
    Toast.makeText(
      context,
      context.getString(R.string.reels_daily_notif_enabled_toast, formatted),
      Toast.LENGTH_SHORT
    ).show()
  }

  val sendTestNotification: () -> Unit = {
    scope.launch {
      val shown = withContext(Dispatchers.IO) {
        ReelsDailyNotificationManager.showDailyVerseNotificationNow(
          context = context,
          refreshRemoteFeed = false
        )
      }
      if (shown) {
        Toast.makeText(context, R.string.reels_daily_notif_sent_toast, Toast.LENGTH_SHORT).show()
      }
    }
  }

  val permissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission()
  ) { granted ->
    if (granted || ReelsDailyNotificationManager.hasNotificationPermission(context)) {
      val sendNow = pendingTestAfterGrant
      pendingTestAfterGrant = false
      enableAndScheduleReminder(notifHour, notifMinute)
      if (sendNow) {
        sendTestNotification()
      }
    } else {
      pendingTestAfterGrant = false
      notifEnabled = false
      ReelsPreferences.setDailyNotificationEnabled(context, false)
      ReelsDailyNotificationManager.cancelDailyReminder(context)
      onDailyNotificationChanged()
      Toast.makeText(context, R.string.reels_daily_notif_permission_needed, Toast.LENGTH_SHORT).show()
    }
  }

  val requestOrRunWithNotifPermission: (Boolean, () -> Unit) -> Unit = { sendAfterGrant, grantedBlock ->
    if (ReelsDailyNotificationManager.hasNotificationPermission(context)) {
      grantedBlock()
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      pendingTestAfterGrant = sendAfterGrant
      permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    } else {
      grantedBlock()
    }
  }

  val tabOrder = remember {
    listOf(SettingsSheetTab.GENERAL, SettingsSheetTab.READING, SettingsSheetTab.AUDIO)
  }
  var selectedTab by remember { mutableStateOf(SettingsSheetTab.GENERAL) }

  Surface(
    modifier = Modifier.fillMaxSize(),
    color = palette.background,
    contentColor = palette.textPrimary
  ) {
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
            text = stringResource(R.string.reels_home_settings_title),
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = palette.textPrimary
          )
        }
      }

      Surface(color = palette.toolbarBg) {
        SettingsTabStrip(
          tabs = tabOrder,
          selectedTab = selectedTab,
          palette = palette,
          onSelect = { selectedTab = it }
        )
      }

      HorizontalDivider(color = palette.rowDivider, thickness = 0.8.dp)

      if (selectedTab == SettingsSheetTab.READING) {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
          ReaderLivePreviewCard(
            readingTheme = readingTheme,
            darkStyle = darkThemeStyle,
            arabicFont = arabicFont,
            wantArabic = wantArabic,
            includeTranslation = includeTranslation,
            ayahSize = ayahSize,
            translationSize = translationSize,
            palette = palette
          )
        }
        HorizontalDivider(color = palette.rowDivider, thickness = 0.8.dp)
      }

      key(selectedTab) {
        Column(
          modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 14.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          when (selectedTab) {
            SettingsSheetTab.GENERAL -> {
              SegmentedSettingRow(
                label = stringResource(R.string.reels_app_theme_label),
                options = listOf(
                  ReelsPreferences.APP_THEME_SYSTEM to stringResource(R.string.reels_theme_system),
                  ReelsPreferences.APP_THEME_LIGHT to stringResource(R.string.reels_theme_light),
                  ReelsPreferences.APP_THEME_DARK to stringResource(R.string.reels_theme_dark)
                ),
                selectedOption = appThemeMode,
                palette = palette,
                onSelect = { mode ->
                  appThemeMode = mode
                  ReelsPreferences.setAppThemeMode(context, mode, syncReadingTheme = true)
                  readingTheme = ReelsPreferences.getReadingTheme(context)
                  onStyleChanged()
                }
              )

              if (palette.isDark) {
                DarkStyleSelectorRow(
                  selectedStyle = darkThemeStyle,
                  palette = palette,
                  onSelect = { style ->
                    darkThemeStyle = style
                    ReelsPreferences.setDarkThemeStyle(context, style)
                    onStyleChanged()
                  }
                )
              }

              Text(
                text = stringResource(R.string.reels_reminders_section_label),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = if (palette.isDark) palette.textSecondary else palette.emeraldAccent
              )

              DailyNotificationSettingsCard(
                enabled = notifEnabled,
                selectedHour = notifHour,
                selectedMinute = notifMinute,
                palette = palette,
                onToggle = { nextEnabled ->
                  if (nextEnabled) {
                    requestOrRunWithNotifPermission(false) {
                      enableAndScheduleReminder(notifHour, notifMinute)
                    }
                  } else {
                    notifEnabled = false
                    ReelsPreferences.setDailyNotificationEnabled(context, false)
                    ReelsDailyNotificationManager.cancelDailyReminder(context)
                    ReelsAnalytics.logDailyReminderToggled(context, false)
                    onDailyNotificationChanged()
                    Toast.makeText(context, R.string.reels_daily_notif_disabled_toast, Toast.LENGTH_SHORT).show()
                  }
                },
                onSelectTime = { h, m ->
                  notifHour = h
                  notifMinute = m
                  ReelsPreferences.setDailyNotificationTime(context, h, m)
                  requestOrRunWithNotifPermission(false) {
                    enableAndScheduleReminder(h, m)
                  }
                },
                onTestNow = {
                  requestOrRunWithNotifPermission(true) {
                    sendTestNotification()
                  }
                }
              )

              RoutineRemindersSettings(
                nightRevision = nightRevision,
                palette = palette,
                onNightChanged = onNightChanged,
                onOpenNightCustomize = onOpenNightCustomize,
                onOpenProtectionCustomize = onOpenProtectionCustomize
              )

              HorizontalDivider(color = palette.rowDivider, thickness = 0.8.dp)

              Text(
                text = stringResource(R.string.reels_storage_section_label),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = if (palette.isDark) palette.textSecondary else palette.emeraldAccent
              )

              Surface(
                shape = RoundedCornerShape(14.dp),
                color = palette.surfaceElevated,
                border = BorderStroke(1.dp, palette.cardStroke)
              ) {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                  Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = null,
                    tint = palette.iconNeutral,
                    modifier = Modifier.size(19.dp)
                  )
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = stringResource(R.string.reels_clear_cache_title),
                      fontSize = 13.5.sp,
                      fontWeight = FontWeight.SemiBold,
                      color = palette.textPrimary
                    )
                    Text(
                      text = if (cacheSizeBytes > 0L) {
                        stringResource(
                          R.string.reels_clear_cache_subtitle,
                          ReelsCacheManager.formatCacheSize(cacheSizeBytes)
                        )
                      } else {
                        stringResource(R.string.reels_clear_cache_empty)
                      },
                      fontSize = 11.sp,
                      lineHeight = 14.5.sp,
                      color = palette.textSecondary
                    )
                  }
                  TextButton(
                    enabled = !isClearingCache && cacheSizeBytes > 0L,
                    onClick = {
                      if (exportState is VideoExportJobState.Running) {
                        Toast.makeText(
                          context,
                          R.string.reels_clear_cache_export_running,
                          Toast.LENGTH_SHORT
                        ).show()
                        return@TextButton
                      }
                      isClearingCache = true
                      scope.launch {
                        val freed = withContext(Dispatchers.IO) {
                          ReelsCacheManager.clearAppCache(context)
                        }
                        cacheSizeBytes = withContext(Dispatchers.IO) {
                          ReelsCacheManager.calculateCacheSizeBytes(context)
                        }
                        isClearingCache = false
                        if (freed > 0L) {
                          Toast.makeText(
                            context,
                            context.getString(
                              R.string.reels_clear_cache_done,
                              ReelsCacheManager.formatCacheSize(freed)
                            ),
                            Toast.LENGTH_SHORT
                          ).show()
                        } else {
                          Toast.makeText(context, R.string.reels_clear_cache_already_empty, Toast.LENGTH_SHORT).show()
                        }
                      }
                    }
                  ) {
                    Text(
                      text = stringResource(R.string.reels_clear_cache_action),
                      fontSize = 12.5.sp,
                      fontWeight = FontWeight.SemiBold,
                      color = if (cacheSizeBytes > 0L && !isClearingCache) {
                        palette.emeraldAccent
                      } else {
                        palette.textSecondary
                      }
                    )
                  }
                }
              }
            }

            SettingsSheetTab.READING -> {
              ReaderDisplayControlsSection(
                readingTheme = readingTheme,
                ayahSize = ayahSize,
                translationSize = translationSize,
                arabicFont = arabicFont,
                wantArabic = wantArabic,
                includeTranslation = includeTranslation,
                translationBlockStyle = translationBlockStyle,
                catalog = catalog,
                dataRevision = dataRevision,
                palette = palette,
                onOpenTranslations = onOpenTranslations,
                onReadingThemeSelect = { themeId ->
                  readingTheme = themeId
                  ReelsPreferences.setReadingTheme(context, themeId)
                  onStyleChanged()
                },
                onTextModeSelect = { nextWantArabic, nextIncludeTranslation ->
                  wantArabic = nextWantArabic
                  includeTranslation = nextIncludeTranslation
                  ReelsPreferences.setWantArabicInTranslationView(context, nextWantArabic)
                  ReelsPreferences.setIsIncludeTranslation(context, nextIncludeTranslation)
                  onContentModeChanged()
                },
                onTranslationBlockStyleSelect = { nextStyle ->
                  translationBlockStyle = nextStyle
                  ReelsPreferences.setTranslationBlockStyle(context, nextStyle)
                  onStyleChanged()
                },
                onArabicFontSelect = { fontAsset ->
                  arabicFont = fontAsset
                  ReelsPreferences.setArabicFont(context, fontAsset)
                  onStyleChanged()
                },
                onTextSizeChange = { nextAyah, nextTrans ->
                  ayahSize = nextAyah
                  translationSize = nextTrans
                  ReelsPreferences.setTextSizes(context, nextAyah, nextTrans)
                  onStyleChanged()
                }
              )
            }

            SettingsSheetTab.AUDIO -> {
              AudioSettingsTabContent(
                palette = palette,
                onStyleChanged = onStyleChanged,
                onOpenAudioManager = onOpenAudioManager
              )
            }
          }

          Spacer(modifier = Modifier.height(8.dp))
        }
      }
    }
  }
}

/**
 * Before Sleep and Morning & Evening reminders in Home Settings > General (iOS VQSettingsForm).
 * Switching one on also turns its card on, since a reminder only fires while the card is on;
 * switching it off leaves the card alone. Tapping the row opens the routine's own page.
 */
@Composable
private fun RoutineRemindersSettings(
  nightRevision: Int,
  palette: ReelsUiPalette,
  onNightChanged: () -> Unit,
  onOpenNightCustomize: () -> Unit,
  onOpenProtectionCustomize: () -> Unit
) {
  val context = LocalContext.current
  val protectionRevision by ReelsProtection.revision.collectAsState()
  var localRevision by remember { mutableIntStateOf(0) }
  val nightOn = remember(nightRevision, localRevision) {
    ReelsNightRecitation.isEnabled(context) && ReelsNightRecitation.isReminderEnabled(context)
  }
  val nightSummary = remember(nightRevision, localRevision) { ReelsNightRecitation.scheduleSummary(context) }
  val protectionOn = remember(protectionRevision, localRevision) {
    ReelsProtection.isEnabled(context) && ReelsProtection.isReminderEnabled(context)
  }

  fun enableNight() {
    ReelsNightRecitation.setEnabled(context, true)
    ReelsNightRecitation.setReminderEnabled(context, true)
    localRevision++
    onNightChanged()
  }

  fun enableProtection() {
    ReelsProtection.setEnabled(context, true)
    ReelsProtection.setReminderEnabled(context, true)
    localRevision++
  }

  var pendingGrant by remember { mutableStateOf<(() -> Unit)?>(null) }
  var deniedMessage by remember { mutableIntStateOf(0) }
  val permissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission()
  ) { granted ->
    val action = pendingGrant
    pendingGrant = null
    if (granted || ReelsDailyNotificationManager.hasNotificationPermission(context)) {
      action?.invoke()
    } else if (deniedMessage != 0) {
      Toast.makeText(context, deniedMessage, Toast.LENGTH_LONG).show()
    }
  }

  fun turnOn(denied: Int, enable: () -> Unit) {
    if (ReelsDailyNotificationManager.hasNotificationPermission(context) ||
      Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
    ) {
      enable()
    } else {
      pendingGrant = enable
      deniedMessage = denied
      permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
  }

  RoutineReminderRow(
    icon = Icons.Filled.Bedtime,
    title = stringResource(R.string.reels_night_reminder_settings_title),
    subtitle = nightSummary,
    checked = nightOn,
    palette = palette,
    onClick = onOpenNightCustomize,
    onCheckedChange = { next ->
      if (next) {
        turnOn(R.string.reels_night_reminder_denied) { enableNight() }
      } else {
        ReelsNightRecitation.setReminderEnabled(context, false)
        localRevision++
        onNightChanged()
      }
    }
  )

  RoutineReminderRow(
    icon = Icons.Filled.WbSunny,
    title = stringResource(R.string.reels_protection_reminder_settings_title),
    subtitle = stringResource(R.string.reels_protection_reminder_settings_subtitle),
    checked = protectionOn,
    palette = palette,
    onClick = onOpenProtectionCustomize,
    onCheckedChange = { next ->
      if (next) {
        turnOn(R.string.reels_protection_reminder_denied) { enableProtection() }
      } else {
        ReelsProtection.setReminderEnabled(context, false)
        localRevision++
      }
    }
  )
}

@Composable
private fun RoutineReminderRow(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  title: String,
  subtitle: String,
  checked: Boolean,
  palette: ReelsUiPalette,
  onClick: () -> Unit,
  onCheckedChange: (Boolean) -> Unit
) {
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = palette.surfaceElevated,
    border = BorderStroke(1.dp, if (checked) palette.activeBorder.copy(alpha = 0.65f) else palette.cardStroke),
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(16.dp))
      .clickable(onClick = onClick)
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = if (checked) palette.iconNeutral else palette.textSecondary,
        modifier = Modifier.size(20.dp)
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = title,
          fontSize = 14.sp,
          fontWeight = FontWeight.Bold,
          color = palette.textPrimary
        )
        Text(
          text = subtitle,
          fontSize = 11.5.sp,
          lineHeight = 15.sp,
          color = palette.textSecondary
        )
      }
      Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        colors = SwitchDefaults.colors(
          checkedThumbColor = palette.onAccentFill,
          checkedTrackColor = palette.accentFill,
          checkedBorderColor = palette.activeBorder,
          uncheckedThumbColor = palette.textSecondary,
          uncheckedTrackColor = if (palette.isDark) palette.background else palette.cardSurface,
          uncheckedBorderColor = palette.cardStroke
        )
      )
    }
  }
}

/**
 * Reader-only bottom sheet ("Reader & Reciter Settings"): Reading & Audio tabs.
 * Keeps a light scrim and ~half-height cap on Reading so the page stays visible behind it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DisplaySettingsSheet(
  catalog: List<ReelsTranslationItem>,
  dataRevision: Int,
  onOpenTranslations: () -> Unit = {},
  onStyleChanged: () -> Unit,
  onContentModeChanged: () -> Unit = onStyleChanged,
  onOpenAudioManager: () -> Unit = {},
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val palette = LocalReelsPalette.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  var readingTheme by remember { mutableIntStateOf(ReelsPreferences.getReadingTheme(context)) }
  var ayahSize by remember { mutableIntStateOf(ReelsPreferences.getAyahTextSize(context)) }
  var translationSize by remember { mutableIntStateOf(ReelsPreferences.getTranslationTextSize(context)) }
  var arabicFont by remember { mutableStateOf(ReelsPreferences.getArabicFont(context)) }
  var wantArabic by remember { mutableStateOf(ReelsPreferences.getWantArabicInTranslationView(context)) }
  var includeTranslation by remember { mutableStateOf(ReelsPreferences.getIsIncludeTranslation(context)) }
  var translationBlockStyle by remember { mutableIntStateOf(ReelsPreferences.getTranslationBlockStyle(context)) }

  LaunchedEffect(dataRevision) {
    wantArabic = ReelsPreferences.getWantArabicInTranslationView(context)
    includeTranslation = ReelsPreferences.getIsIncludeTranslation(context)
  }

  val tabOrder = remember { listOf(SettingsSheetTab.READING, SettingsSheetTab.AUDIO) }
  var selectedTab by remember { mutableStateOf(SettingsSheetTab.READING) }
  val isReadingOverlay = selectedTab == SettingsSheetTab.READING

  val sheetShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    shape = sheetShape,
    containerColor = palette.cardSurface,
    scrimColor = when {
      isReadingOverlay -> Color.Black.copy(alpha = 0.12f)
      palette.isDark -> Color.Black.copy(alpha = 0.68f)
      else -> BottomSheetDefaults.ScrimColor
    },
    dragHandle = null
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .clip(sheetShape)
        .drawWithContent {
          drawContent()
          val strokePx = 1.dp.toPx()
          val radiusPx = 24.dp.toPx().coerceAtMost(size.width / 2f)
          val inset = strokePx / 2f
          val path = Path().apply {
            moveTo(inset, radiusPx)
            arcTo(
              rect = Rect(inset, inset, radiusPx * 2f - inset, radiusPx * 2f - inset),
              startAngleDegrees = 180f,
              sweepAngleDegrees = 90f,
              forceMoveTo = false
            )
            lineTo(size.width - radiusPx, inset)
            arcTo(
              rect = Rect(size.width - radiusPx * 2f + inset, inset, size.width - inset, radiusPx * 2f - inset),
              startAngleDegrees = 270f,
              sweepAngleDegrees = 90f,
              forceMoveTo = false
            )
          }
          drawPath(
            path = path,
            color = palette.sheetTopRim,
            style = Stroke(width = strokePx)
          )
        }
        .heightIn(
          min = if (isReadingOverlay) 0.dp else 430.dp,
          max = if (isReadingOverlay) 430.dp else 640.dp
        )
        .navigationBarsPadding()
    ) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .padding(top = 10.dp, bottom = 6.dp),
        contentAlignment = Alignment.Center
      ) {
        Box(
          modifier = Modifier
            .size(width = 36.dp, height = 4.dp)
            .clip(CircleShape)
            .background(palette.textSecondary.copy(alpha = 0.45f))
        )
      }

      Text(
        text = stringResource(R.string.reels_display_settings_title),
        fontSize = 19.sp,
        fontWeight = FontWeight.Bold,
        color = palette.textPrimary,
        modifier = Modifier.padding(horizontal = 20.dp)
      )

      Spacer(modifier = Modifier.height(8.dp))

      SettingsTabStrip(
        tabs = tabOrder,
        selectedTab = selectedTab,
        palette = palette,
        onSelect = { selectedTab = it }
      )

      HorizontalDivider(color = palette.rowDivider, thickness = 0.8.dp)

      key(selectedTab) {
        Column(
          modifier = Modifier
            .weight(1f, fill = false)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          when (selectedTab) {
            SettingsSheetTab.READING -> {
              ReaderDisplayControlsSection(
                readingTheme = readingTheme,
                ayahSize = ayahSize,
                translationSize = translationSize,
                arabicFont = arabicFont,
                wantArabic = wantArabic,
                includeTranslation = includeTranslation,
                translationBlockStyle = translationBlockStyle,
                catalog = catalog,
                dataRevision = dataRevision,
                palette = palette,
                onOpenTranslations = {
                  onDismiss()
                  onOpenTranslations()
                },
                onReadingThemeSelect = { themeId ->
                  readingTheme = themeId
                  ReelsPreferences.setReadingTheme(context, themeId)
                  onStyleChanged()
                },
                onTextModeSelect = { nextWantArabic, nextIncludeTranslation ->
                  wantArabic = nextWantArabic
                  includeTranslation = nextIncludeTranslation
                  ReelsPreferences.setWantArabicInTranslationView(context, nextWantArabic)
                  ReelsPreferences.setIsIncludeTranslation(context, nextIncludeTranslation)
                  onContentModeChanged()
                },
                onTranslationBlockStyleSelect = { nextStyle ->
                  translationBlockStyle = nextStyle
                  ReelsPreferences.setTranslationBlockStyle(context, nextStyle)
                  onStyleChanged()
                },
                onArabicFontSelect = { fontAsset ->
                  arabicFont = fontAsset
                  ReelsPreferences.setArabicFont(context, fontAsset)
                  onStyleChanged()
                },
                onTextSizeChange = { nextAyah, nextTrans ->
                  ayahSize = nextAyah
                  translationSize = nextTrans
                  ReelsPreferences.setTextSizes(context, nextAyah, nextTrans)
                  onStyleChanged()
                }
              )
            }

            SettingsSheetTab.AUDIO -> {
              AudioSettingsTabContent(
                palette = palette,
                onStyleChanged = onStyleChanged,
                onOpenAudioManager = {
                  onDismiss()
                  onOpenAudioManager()
                }
              )
            }

            SettingsSheetTab.GENERAL -> Unit
          }

          Spacer(modifier = Modifier.height(8.dp))
        }
      }
    }
  }
}

@Composable
private fun AudioSettingsTabContent(
  palette: ReelsUiPalette,
  onStyleChanged: () -> Unit,
  onOpenAudioManager: () -> Unit
) {
  val context = LocalContext.current
  val qaris = remember {
    (context.applicationContext as? ShareStudioHost)?.shareStudioDependencies?.getAvailableQaris().orEmpty()
  }
  var selectedQariId by remember { mutableIntStateOf(ReelsPreferences.getDefaultQariId(context)) }
  var showReciterPicker by remember { mutableStateOf(false) }
  var wordHighlightEnabled by remember { mutableStateOf(ReelsPreferences.isWordByWordHighlightEnabled(context)) }
  var playbackSpeed by remember { mutableFloatStateOf(ReelsPreferences.getPlaybackSpeed(context)) }

  val activeQari = remember(qaris, selectedQariId) {
    qaris.firstOrNull { it.id == selectedQariId } ?: qaris.firstOrNull()
  }
  val activeSupportsWordSync by produceState(
    initialValue = false,
    key1 = activeQari?.id,
    key2 = activeQari?.databasePath
  ) {
    value = withContext(Dispatchers.IO) {
      activeQari != null && ReelsWordTimingEngine.supportsWordSync(context, activeQari)
    }
  }
  val offlineAudioBytes by produceState(initialValue = 0L, key1 = qaris) {
    value = withContext(Dispatchers.IO) { ReelsAudioStorage.computeTotalOfflineBytes(qaris) }
  }

  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Text(
      text = stringResource(R.string.reels_audio_section_recitation),
      fontSize = 12.sp,
      fontWeight = FontWeight.SemiBold,
      color = palette.textSecondary
    )
    Surface(
      shape = RoundedCornerShape(14.dp),
      color = palette.surfaceElevated,
      border = BorderStroke(1.dp, palette.cardStroke),
      modifier = Modifier
        .fillMaxWidth()
        .clickable(enabled = qaris.isNotEmpty()) { showReciterPicker = true }
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Row(
          modifier = Modifier.weight(1f),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Icon(
            imageVector = Icons.Filled.GraphicEq,
            contentDescription = null,
            tint = palette.iconNeutral,
            modifier = Modifier.size(19.dp)
          )
          Text(
            text = activeQari?.name ?: stringResource(R.string.reels_audio_select_reciter),
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
          )
          if (activeSupportsWordSync) {
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = palette.goldAccent.copy(alpha = 0.14f),
              border = BorderStroke(0.75.dp, palette.goldAccent.copy(alpha = 0.4f))
            ) {
              Text(
                text = stringResource(R.string.reels_video_mode_word_sync),
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.goldAccent,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
              )
            }
          }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = palette.pillActionBg,
          border = BorderStroke(1.dp, palette.pillActionBorder)
        ) {
          Text(
            text = stringResource(com.quran.mobile.feature.sharestudio.R.string.share_range_change),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.emeraldAccent,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
          )
        }
      }
    }

    Surface(
      shape = RoundedCornerShape(14.dp),
      color = palette.surfaceElevated,
      border = BorderStroke(1.dp, palette.cardStroke)
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Icon(
          imageVector = Icons.Filled.AutoAwesome,
          contentDescription = null,
          tint = if (wordHighlightEnabled) palette.iconNeutral else palette.textSecondary,
          modifier = Modifier.size(19.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.reels_word_highlight_title),
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.textPrimary
          )
          Text(
            text = stringResource(R.string.reels_word_highlight_subtitle),
            fontSize = 11.sp,
            lineHeight = 14.5.sp,
            color = palette.textSecondary
          )
        }
        Switch(
          checked = wordHighlightEnabled,
          onCheckedChange = { nextEnabled ->
            wordHighlightEnabled = nextEnabled
            ReelsPreferences.setWordByWordHighlightEnabled(context, nextEnabled)
            onStyleChanged()
          },
          colors = SwitchDefaults.colors(
            checkedThumbColor = palette.onAccentFill,
            checkedTrackColor = palette.accentFill,
            checkedBorderColor = palette.activeBorder,
            uncheckedThumbColor = palette.textSecondary,
            uncheckedTrackColor = if (palette.isDark) palette.background else palette.cardSurface,
            uncheckedBorderColor = palette.cardStroke
          )
        )
      }
    }

    SegmentedSettingRow(
      label = stringResource(R.string.reels_audio_playback_speed_label),
      options = ReelsPreferences.SUPPORTED_PLAYBACK_SPEEDS.map { speedOption ->
        speedOption to ReelsAudioControls.formatPlaybackSpeedLabel(speedOption)
      },
      selectedOption = playbackSpeed,
      palette = palette,
      onSelect = { nextSpeed ->
        playbackSpeed = nextSpeed
        val audioPlayer = (context.applicationContext as? ReelsApplication)?.reelsAudioPlayer
        if (audioPlayer != null) {
          audioPlayer.setPlaybackSpeed(nextSpeed)
        } else {
          ReelsPreferences.setPlaybackSpeed(context, nextSpeed)
        }
        onStyleChanged()
      }
    )
  }

  HorizontalDivider(color = palette.rowDivider, thickness = 0.8.dp)

  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(
      text = stringResource(R.string.reels_audio_section_offline_storage),
      fontSize = 12.sp,
      fontWeight = FontWeight.SemiBold,
      color = palette.textSecondary
    )
    Surface(
      shape = RoundedCornerShape(14.dp),
      color = palette.surfaceElevated,
      border = BorderStroke(1.dp, palette.cardStroke),
      modifier = Modifier
        .fillMaxWidth()
        .clickable(onClick = onOpenAudioManager)
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Icon(
          imageVector = Icons.Filled.CloudDownload,
          contentDescription = null,
          tint = palette.iconNeutral,
          modifier = Modifier.size(19.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.reels_audio_mgr_entry_title),
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.textPrimary
          )
          Text(
            text = if (offlineAudioBytes > 0L) {
              ReelsAudioStorage.formatStorageSize(offlineAudioBytes)
            } else {
              stringResource(R.string.reels_audio_mgr_entry_empty)
            },
            fontSize = 11.sp,
            color = if (offlineAudioBytes > 0L) palette.emeraldAccent else palette.textSecondary
          )
        }
        Icon(
          imageVector = Icons.Filled.ChevronRight,
          contentDescription = null,
          tint = palette.textSecondary,
          modifier = Modifier.size(18.dp)
        )
      }
    }
  }

  if (showReciterPicker) {
    ReciterPickerSheet(
      selectedQariId = selectedQariId,
      onQariSelected = { qari ->
        selectedQariId = qari.id
        ReelsPreferences.setDefaultQariId(context, qari.id)
        onStyleChanged()
      },
      onOpenAudioManager = {
        showReciterPicker = false
        onOpenAudioManager()
      },
      onDismiss = { showReciterPicker = false }
    )
  }
}

@Composable
private fun DailyNotificationSettingsCard(
  enabled: Boolean,
  selectedHour: Int,
  selectedMinute: Int,
  palette: ReelsUiPalette,
  onToggle: (Boolean) -> Unit,
  onSelectTime: (Int, Int) -> Unit,
  onTestNow: () -> Unit
) {
  var showTimePicker by remember { mutableStateOf(false) }
  val context = LocalContext.current
  val presetTimes = listOf(7 to 0, 8 to 0, 13 to 0, 20 to 0)
  val isCustomSelected = enabled && presetTimes.none { (h, m) -> h == selectedHour && m == selectedMinute }
  val selectedOnAccent = palette.onAccentFill

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = palette.surfaceElevated,
    border = BorderStroke(1.dp, if (enabled) palette.activeBorder.copy(alpha = 0.65f) else palette.cardStroke)
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Icon(
          Icons.Filled.NotificationsActive,
          contentDescription = null,
          tint = if (enabled) palette.iconNeutral else palette.textSecondary,
          modifier = Modifier.size(20.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.reels_daily_notif_title),
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = palette.textPrimary
          )
          Text(
            text = stringResource(R.string.reels_daily_notif_subtitle),
            fontSize = 11.5.sp,
            lineHeight = 15.sp,
            color = palette.textSecondary
          )
        }
        Switch(
          checked = enabled,
          onCheckedChange = onToggle,
          colors = SwitchDefaults.colors(
            checkedThumbColor = palette.onAccentFill,
            checkedTrackColor = palette.accentFill,
            checkedBorderColor = palette.activeBorder,
            uncheckedThumbColor = palette.textSecondary,
            uncheckedTrackColor = if (palette.isDark) palette.background else palette.cardSurface,
            uncheckedBorderColor = palette.cardStroke
          )
        )
      }

      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text(
            text = stringResource(R.string.reels_daily_notif_time_label),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.textSecondary
          )
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (isCustomSelected) palette.accentFill else palette.badgeBg,
            border = BorderStroke(
              1.dp,
              if (isCustomSelected) palette.activeBorder else palette.cardStroke
            ),
            modifier = Modifier.clickable { showTimePicker = true }
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
              Icon(
                imageVector = Icons.Filled.Schedule,
                contentDescription = stringResource(R.string.reels_daily_notif_custom_time_desc),
                tint = if (isCustomSelected) selectedOnAccent else palette.iconNeutral,
                modifier = Modifier.size(13.5.dp)
              )
              Text(
                text = ReelsDailyNotificationManager.formatReminderTime(selectedHour, selectedMinute),
                color = if (isCustomSelected) selectedOnAccent else palette.textPrimary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
              )
            }
          }
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          presetTimes.forEach { (hour, minute) ->
            val isChosen = enabled && selectedHour == hour && selectedMinute == minute
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = if (isChosen) palette.accentFill else palette.cardSurface,
              border = BorderStroke(
                1.dp,
                if (isChosen) palette.activeBorder else palette.cardStroke
              ),
              modifier = Modifier
                .weight(1f)
                .clickable { onSelectTime(hour, minute) }
            ) {
              Box(
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center
              ) {
                Text(
                  text = ReelsDailyNotificationManager.formatReminderTime(hour, minute),
                  color = if (isChosen) selectedOnAccent else palette.textPrimary,
                  fontSize = 11.sp,
                  fontWeight = FontWeight.SemiBold,
                  maxLines = 1,
                  softWrap = false
                )
              }
            }
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End
      ) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = palette.badgeBg,
          border = BorderStroke(1.dp, palette.cardStroke),
          modifier = Modifier.clickable(onClick = onTestNow)
        ) {
          Text(
            text = stringResource(R.string.reels_daily_notif_test_action),
            color = palette.badgeText,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
          )
        }
      }
    }
  }

  if (showTimePicker) {
    ReelsTimePickerDialog(
      title = stringResource(R.string.reels_daily_notif_picker_title),
      initialHour = selectedHour,
      initialMinute = selectedMinute,
      palette = palette,
      onDismiss = { showTimePicker = false },
      onSet = { hour, minute ->
        showTimePicker = false
        onSelectTime(hour, minute)
      }
    )
  }
}

/** The app's time picker dialog (Daily Verse reminder, Before Sleep start time). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReelsTimePickerDialog(
  title: String,
  initialHour: Int,
  initialMinute: Int,
  palette: ReelsUiPalette,
  onDismiss: () -> Unit,
  onSet: (hour: Int, minute: Int) -> Unit
) {
  val context = LocalContext.current
  val selectedOnAccent = palette.onAccentFill
  val pickerState = rememberTimePickerState(
    initialHour = initialHour,
    initialMinute = initialMinute,
    is24Hour = DateFormat.is24HourFormat(context)
  )
  Dialog(onDismissRequest = onDismiss) {
    Surface(
      shape = RoundedCornerShape(22.dp),
      color = palette.surfaceElevated,
      border = BorderStroke(1.dp, palette.cardStroke)
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 20.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
      ) {
        Text(
          text = title,
          fontSize = 16.sp,
          fontWeight = FontWeight.Bold,
          color = palette.textPrimary,
          modifier = Modifier.fillMaxWidth()
        )
        TimePicker(
          state = pickerState,
          colors = TimePickerDefaults.colors(
            clockDialColor = palette.cardSurface,
            clockDialSelectedContentColor = selectedOnAccent,
            clockDialUnselectedContentColor = palette.textPrimary,
            selectorColor = palette.accentFill,
            containerColor = palette.surfaceElevated,
            periodSelectorBorderColor = palette.cardStroke,
            periodSelectorSelectedContainerColor = palette.accentFill,
            periodSelectorUnselectedContainerColor = palette.cardSurface,
            periodSelectorSelectedContentColor = selectedOnAccent,
            periodSelectorUnselectedContentColor = palette.textSecondary,
            timeSelectorSelectedContainerColor = palette.accentFill.copy(
              alpha = if (palette.isDark) 0.45f else 0.16f
            ),
            timeSelectorUnselectedContainerColor = palette.cardSurface,
            timeSelectorSelectedContentColor = palette.textPrimary,
            timeSelectorUnselectedContentColor = palette.textSecondary
          )
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.End,
          verticalAlignment = Alignment.CenterVertically
        ) {
          TextButton(onClick = onDismiss) {
            Text(
              text = stringResource(R.string.reels_preview_cancel),
              color = palette.textSecondary,
              fontWeight = FontWeight.Medium
            )
          }
          Spacer(modifier = Modifier.width(6.dp))
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = palette.accentFill,
            modifier = Modifier.clickable { onSet(pickerState.hour, pickerState.minute) }
          ) {
            Text(
              text = stringResource(R.string.reels_daily_notif_picker_set),
              color = selectedOnAccent,
              fontSize = 13.sp,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
          }
        }
      }
    }
  }
}

@Composable
private fun DarkStyleSelectorRow(
  selectedStyle: Int,
  palette: ReelsUiPalette,
  onSelect: (Int) -> Unit
) {
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(
      text = stringResource(R.string.reels_dark_style_label),
      fontSize = 12.sp,
      fontWeight = FontWeight.SemiBold,
      color = palette.textSecondary
    )
    Surface(
      shape = RoundedCornerShape(14.dp),
      color = if (palette.isDark) palette.background else palette.surfaceElevated,
      border = BorderStroke(1.dp, palette.cardStroke)
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
      ) {
        val options = listOf(
          Triple(
            ReelsPreferences.DARK_STYLE_OBSIDIAN_EMERALD,
            R.string.reels_dark_style_obsidian,
            Color(0xFF1A1B1B) to Color(0xFF0E5A47)
          ),
          Triple(
            ReelsPreferences.DARK_STYLE_SMOKED_ESPRESSO,
            R.string.reels_dark_style_espresso,
            Color(0xFF191614) to Color(0xFF0E5A47)
          )
        )
        options.forEach { (style, labelRes, swatchPair) ->
          val selected = selectedStyle == style
          val (swatchSurface, swatchAccent) = swatchPair
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (selected) palette.accentFill else Color.Transparent,
            border = if (selected) BorderStroke(0.8.dp, palette.activeBorder) else null,
            modifier = Modifier
              .weight(1f)
              .clickable { onSelect(style) }
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
              horizontalArrangement = Arrangement.Center,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Box(
                modifier = Modifier
                  .size(14.dp)
                  .clip(CircleShape)
                  .background(swatchSurface)
                  .border(2.dp, swatchAccent, CircleShape)
              )
              Spacer(modifier = Modifier.width(7.dp))
              Text(
                text = stringResource(labelRes),
                color = if (selected) palette.onAccentFill else palette.textSecondary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ReaderLivePreviewCard(
  readingTheme: Int,
  darkStyle: Int = ReelsPreferences.DARK_STYLE_OBSIDIAN_EMERALD,
  arabicFont: String,
  wantArabic: Boolean,
  includeTranslation: Boolean,
  ayahSize: Int,
  translationSize: Int,
  palette: ReelsUiPalette
) {
  val context = LocalContext.current
  val previewChrome = remember(readingTheme, darkStyle) {
    resolveReaderChromeColors(readingTheme, darkStyle)
  }
  val previewArabicFont = remember(arabicFont) {
    ReelsComposeFonts.arabicFontFamily(context, arabicFont)
  }
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = previewChrome.canvasBg,
    border = BorderStroke(1.dp, palette.cardStroke),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      if (wantArabic) {
        Text(
          text = "بِسْمِ ٱللَّهِ ٱلرَّحْمَـٰنِ ٱلرَّحِيمِ",
          fontFamily = previewArabicFont,
          fontSize = ayahSize.coerceIn(16, 36).sp,
          lineHeight = (ayahSize.coerceIn(16, 36) * 1.45f).sp,
          color = previewChrome.onBarText,
          textAlign = TextAlign.End,
          style = TextStyle(textDirection = TextDirection.Rtl),
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.fillMaxWidth()
        )
      }
      if (includeTranslation) {
        Text(
          text = stringResource(R.string.reels_preview_sample_translation),
          fontSize = translationSize.coerceIn(12, 24).sp,
          lineHeight = (translationSize.coerceIn(12, 24) * 1.35f).sp,
          color = previewChrome.onBarSecondary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.fillMaxWidth()
        )
      }
    }
  }
}

@Composable
private fun ReaderDisplayControlsSection(
  readingTheme: Int,
  ayahSize: Int,
  translationSize: Int,
  arabicFont: String,
  wantArabic: Boolean,
  includeTranslation: Boolean,
  translationBlockStyle: Int,
  catalog: List<ReelsTranslationItem>,
  dataRevision: Int,
  palette: ReelsUiPalette,
  onOpenTranslations: () -> Unit,
  onReadingThemeSelect: (Int) -> Unit,
  onTextModeSelect: (Boolean, Boolean) -> Unit,
  onTranslationBlockStyleSelect: (Int) -> Unit,
  onArabicFontSelect: (String) -> Unit,
  onTextSizeChange: (Int, Int) -> Unit
) {
  val context = LocalContext.current

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    // 1. Circular Theme Swatches
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(
        text = stringResource(R.string.reels_reading_theme_label),
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        color = palette.textSecondary
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        val themes = listOf(
          Triple(TranslationViewStyleSettings.THEME_LIGHT, stringResource(R.string.reels_theme_light), Color(0xFFFFFFFF)),
          Triple(TranslationViewStyleSettings.THEME_SEPIA, stringResource(R.string.reels_reading_cream), Color(0xFFFFF8E8)),
          Triple(TranslationViewStyleSettings.THEME_SAGE, stringResource(R.string.reels_reading_sage), Color(0xFFE0EDE4)),
          Triple(TranslationViewStyleSettings.THEME_SLATE, stringResource(R.string.reels_reading_slate), Color(0xFF1E242B)),
          Triple(TranslationViewStyleSettings.THEME_NIGHT, stringResource(R.string.reels_theme_dark), Color(0xFF101211))
        )
        themes.forEach { (themeId, label, swatchColor) ->
          val selected = readingTheme == themeId
          val isDarkSwatch = themeId == TranslationViewStyleSettings.THEME_SLATE ||
            themeId == TranslationViewStyleSettings.THEME_NIGHT
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
              .clip(RoundedCornerShape(12.dp))
              .clickable { onReadingThemeSelect(themeId) }
              .padding(4.dp)
          ) {
            Box(
              modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(swatchColor)
                .border(
                  width = if (selected) 2.5.dp else 1.dp,
                  color = if (selected) {
                    if (palette.isDark && !isDarkSwatch) palette.activeBorder else palette.emeraldAccent
                  } else {
                    palette.cardStroke
                  },
                  shape = CircleShape
                ),
              contentAlignment = Alignment.Center
            ) {
              if (selected) {
                Icon(
                  Icons.Filled.Check,
                  contentDescription = null,
                  tint = if (isDarkSwatch) Color.White else Color(0xFF0E634B),
                  modifier = Modifier.size(18.dp)
                )
              }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = label,
              fontSize = 11.sp,
              fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
              color = if (selected) palette.emeraldAccent else palette.textSecondary
            )
          }
        }
      }
    }

    // 2. Unified Text Sizes Card (custom sliders + Reset)
    Surface(
      shape = RoundedCornerShape(14.dp),
      color = palette.surfaceElevated,
      border = BorderStroke(1.dp, palette.cardStroke),
      modifier = Modifier.fillMaxWidth()
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text(
            text = stringResource(R.string.reels_text_size_section_label),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.textSecondary
          )
          if (ayahSize != 24 || translationSize != 16) {
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = palette.badgeBg,
              modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .clickable { onTextSizeChange(24, 16) }
            ) {
              Text(
                text = stringResource(R.string.reels_text_size_reset),
                color = palette.emeraldAccent,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
              )
            }
          }
        }
        FontSizeSliderRow(
          label = stringResource(R.string.reels_arabic_size_label),
          value = ayahSize,
          range = 14f..48f,
          palette = palette,
          onValueChange = { next -> onTextSizeChange(next, translationSize) }
        )
        HorizontalDivider(color = palette.rowDivider, thickness = 0.7.dp)
        FontSizeSliderRow(
          label = stringResource(R.string.reels_translation_size_label),
          value = translationSize,
          range = 12f..36f,
          palette = palette,
          onValueChange = { next -> onTextSizeChange(ayahSize, next) }
        )
      }
    }

    // 3. Arabic Script Typeface Preview Cards
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(
        text = stringResource(R.string.reels_arabic_font_label),
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        color = palette.textSecondary
      )
      Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        listOf(
          TranslationViewStyleSettings.FONT_HAFS_BOLD to "Hafs Bold",
          TranslationViewStyleSettings.FONT_KITAB to "Kitab",
          TranslationViewStyleSettings.FONT_NASKH to "Naskh",
          TranslationViewStyleSettings.FONT_SYSTEM to "System"
        ).forEach { (fontAsset, label) ->
          val selected = arabicFont == fontAsset
          val fontFamily = remember(fontAsset) {
            ReelsComposeFonts.arabicFontFamily(context, fontAsset)
          }
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = if (selected) {
              if (palette.isDark) palette.accentFill else palette.badgeBg
            } else {
              palette.surfaceElevated
            },
            border = BorderStroke(
              width = if (selected) 1.5.dp else 1.dp,
              color = if (selected) palette.activeBorder else palette.cardStroke
            ),
            modifier = Modifier.clickable { onArabicFontSelect(fontAsset) }
          ) {
            Column(
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
              horizontalAlignment = Alignment.CenterHorizontally
            ) {
              Text(
                text = "بِسۡمِ ٱللَّهِ",
                fontFamily = fontFamily,
                fontSize = 16.sp,
                color = palette.textPrimary
              )
              Text(
                text = label,
                color = if (selected) palette.emeraldAccent else palette.textSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
              )
            }
          }
        }
      }
    }

    // 4. Active Translation Picker Row
    val activeTranslationFile = remember(includeTranslation, dataRevision) {
      if (includeTranslation) {
        ReelsPreferences.getActiveTranslationFileNames(context).firstOrNull()
      } else {
        null
      }
    }
    val activeTranslationLabel = remember(activeTranslationFile, catalog) {
      if (activeTranslationFile == null) {
        null
      } else {
        catalog.firstOrNull { it.fileName == activeTranslationFile }?.let { item ->
          val translator = item.translator.ifBlank { item.displayName }
          if (translator.isNotBlank()) "${item.languageNative} · $translator" else item.languageNative
        } ?: activeTranslationFile
      }
    }
    Surface(
      shape = RoundedCornerShape(14.dp),
      color = palette.surfaceElevated,
      border = BorderStroke(1.dp, palette.cardStroke),
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(14.dp))
        .clickable(onClick = onOpenTranslations)
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Icon(
          imageVector = Icons.Filled.Translate,
          contentDescription = null,
          tint = palette.iconNeutral,
          modifier = Modifier.size(19.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.reels_reading_translation_label),
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.textPrimary
          )
          Text(
            text = activeTranslationLabel ?: stringResource(R.string.reels_mode_arabic),
            fontSize = 11.5.sp,
            color = if (activeTranslationLabel != null) palette.emeraldAccent else palette.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
        Icon(
          imageVector = Icons.Filled.ChevronRight,
          contentDescription = null,
          tint = palette.textSecondary,
          modifier = Modifier.size(18.dp)
        )
      }
    }

    // 5. Text Mode Segmented Switch
    val modeIndex = when {
      wantArabic && includeTranslation -> 0
      !wantArabic && includeTranslation -> 1
      else -> 2
    }
    SegmentedSettingRow(
      label = stringResource(R.string.reels_display_mode_label),
      options = listOf(
        0 to stringResource(R.string.reels_mode_both),
        1 to stringResource(R.string.reels_mode_translation),
        2 to stringResource(R.string.reels_mode_arabic)
      ),
      selectedOption = modeIndex,
      palette = palette,
      onSelect = { idx ->
        when (idx) {
          0 -> onTextModeSelect(true, true)
          1 -> onTextModeSelect(false, true)
          2 -> onTextModeSelect(true, false)
        }
      }
    )

    // 5. Translation Layout Segmented Switch
    if (includeTranslation) {
      SegmentedSettingRow(
        label = stringResource(R.string.reels_translation_layout_label),
        options = listOf(
          TranslationViewStyleSettings.BLOCK_STYLE_CLASSIC to stringResource(R.string.reels_layout_divider),
          TranslationViewStyleSettings.BLOCK_STYLE_BANDS to stringResource(R.string.reels_layout_bands),
          TranslationViewStyleSettings.BLOCK_STYLE_CARDS to stringResource(R.string.reels_layout_cards),
          TranslationViewStyleSettings.BLOCK_STYLE_LEFT_ACCENT to stringResource(R.string.reels_layout_left_bar)
        ),
        selectedOption = translationBlockStyle,
        palette = palette,
        onSelect = onTranslationBlockStyleSelect
      )
    }
  }
}

@Composable
private fun <T> SegmentedSettingRow(
  label: String,
  options: List<Pair<T, String>>,
  selectedOption: T,
  palette: ReelsUiPalette,
  onSelect: (T) -> Unit
) {
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(
      text = label,
      fontSize = 12.sp,
      fontWeight = FontWeight.SemiBold,
      color = palette.textSecondary
    )
    Surface(
      shape = RoundedCornerShape(14.dp),
      color = if (palette.isDark) palette.background else palette.surfaceElevated,
      border = BorderStroke(1.dp, palette.cardStroke)
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
      ) {
        options.forEach { (value, optionLabel) ->
          val selected = selectedOption == value
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (selected) palette.accentFill else Color.Transparent,
            border = if (selected && palette.isDark) {
              BorderStroke(0.8.dp, palette.activeBorder)
            } else {
              null
            },
            modifier = Modifier
              .weight(1f)
              .clickable { onSelect(value) }
          ) {
            Box(
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 9.dp),
              contentAlignment = Alignment.Center
            ) {
              Text(
                text = optionLabel,
                color = if (selected) palette.onAccentFill else palette.textSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FontSizeSliderRow(
  label: String,
  value: Int,
  range: ClosedFloatingPointRange<Float>,
  palette: ReelsUiPalette,
  onValueChange: (Int) -> Unit
) {
  val minInt = range.start.roundToInt()
  val maxInt = range.endInclusive.roundToInt()
  val canDec = value > minInt
  val canInc = value < maxInt

  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically
    ) {
      Text(
        text = label,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = palette.textPrimary
      )
      Surface(
        shape = RoundedCornerShape(999.dp),
        color = palette.badgeBg
      ) {
        Text(
          text = "${value}sp",
          fontSize = 11.5.sp,
          fontWeight = FontWeight.Bold,
          color = palette.emeraldAccent,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )
      }
    }
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Surface(
        shape = CircleShape,
        color = palette.cardSurface,
        border = BorderStroke(0.8.dp, palette.cardStroke),
        modifier = Modifier
          .size(28.dp)
          .clip(CircleShape)
          .clickable(enabled = canDec) {
            onValueChange((value - 1).coerceAtLeast(minInt))
          }
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            Icons.Filled.Remove,
            contentDescription = null,
            tint = palette.textPrimary.copy(alpha = if (canDec) 1f else 0.32f),
            modifier = Modifier.size(14.dp)
          )
        }
      }
      Slider(
        value = value.toFloat(),
        onValueChange = { next ->
          val rounded = next.roundToInt().coerceIn(minInt, maxInt)
          if (rounded != value) onValueChange(rounded)
        },
        valueRange = range,
        modifier = Modifier
          .weight(1f)
          .height(28.dp),
        thumb = {
          Box(
            modifier = Modifier
              .size(18.dp)
              .clip(CircleShape)
              .background(palette.sliderThumb)
              .border(
                2.dp,
                if (palette.isDark) palette.sliderTrackActive else palette.surfaceElevated,
                CircleShape
              )
          )
        },
        track = { sliderState ->
          val span = (sliderState.valueRange.endInclusive - sliderState.valueRange.start)
            .coerceAtLeast(1f)
          val fraction = ((sliderState.value - sliderState.valueRange.start) / span)
            .coerceIn(0f, 1f)
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .height(4.dp)
              .clip(RoundedCornerShape(999.dp))
              .background(palette.cardStroke)
          ) {
            Box(
              modifier = Modifier
                .fillMaxWidth(fraction)
                .fillMaxHeight()
                .background(palette.sliderTrackActive)
            )
          }
        }
      )
      Surface(
        shape = CircleShape,
        color = palette.cardSurface,
        border = BorderStroke(0.8.dp, palette.cardStroke),
        modifier = Modifier
          .size(28.dp)
          .clip(CircleShape)
          .clickable(enabled = canInc) {
            onValueChange((value + 1).coerceAtMost(maxInt))
          }
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            Icons.Filled.Add,
            contentDescription = null,
            tint = palette.textPrimary.copy(alpha = if (canInc) 1f else 0.32f),
            modifier = Modifier.size(14.dp)
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SurahPickerSheet(
  surahs: List<ReelsSurahInfo>,
  currentSurahNumber: Int,
  onSurahSelected: (ReelsSurahInfo) -> Unit,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val palette = LocalReelsPalette.current
  val arabicFont = remember { ReelsComposeFonts.arabicFontFamily(context) }
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var query by remember { mutableStateOf("") }
  val filtered = remember(surahs, query) {
    val q = query.trim()
    if (q.isEmpty()) surahs
    else surahs.filter { info ->
      ReelsQuranRepository.matchesSurahQuery(info, q)
    }
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = palette.cardSurface
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp)
        .navigationBarsPadding()
    ) {
      Text(
        text = stringResource(R.string.reels_surah_picker_title),
        fontSize = 18.sp,
        fontWeight = FontWeight.Bold,
        color = palette.textPrimary
      )
      Spacer(modifier = Modifier.height(10.dp))
      TextField(
        value = query,
        onValueChange = { query = it },
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(14.dp)),
        placeholder = { Text(stringResource(R.string.reels_search_hint), fontSize = 14.sp) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        singleLine = true,
        colors = TextFieldDefaults.colors(
          focusedContainerColor = palette.surfaceElevated,
          unfocusedContainerColor = palette.surfaceElevated,
          focusedIndicatorColor = Color.Transparent,
          unfocusedIndicatorColor = Color.Transparent
        )
      )
      Spacer(modifier = Modifier.height(10.dp))
      LazyColumn(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 460.dp)
      ) {
        items(filtered, key = { it.number }) { surah ->
          val active = surah.number == currentSurahNumber
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .background(if (active) palette.badgeBg else Color.Transparent)
              .clickable {
                onSurahSelected(surah)
                onDismiss()
              }
              .padding(vertical = 11.dp, horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Box(
              modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (active) palette.accentFill else palette.badgeBg),
              contentAlignment = Alignment.Center
            ) {
              Text(
                text = surah.number.toString(),
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = if (active) palette.onAccentFill else palette.badgeText
              )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = surah.name,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                color = palette.textPrimary
              )
              Text(
                text = "${if (surah.isMakki) stringResource(R.string.reels_makki) else stringResource(R.string.reels_madani)} • ${stringResource(R.string.reels_ayahs_count, surah.ayahCount)}",
                fontSize = 12.sp,
                color = palette.textSecondary
              )
            }
            if (surah.arabicName.isNotBlank()) {
              Text(
                text = surah.arabicName,
                fontFamily = arabicFont,
                fontSize = 19.sp,
                color = palette.emeraldAccent
              )
            }
          }
          HorizontalDivider(color = palette.cardStroke.copy(alpha = 0.5f))
        }
      }
      Spacer(modifier = Modifier.height(10.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReciterPickerSheet(
  selectedQariId: Int,
  onQariSelected: (ShareStudioQari) -> Unit,
  isAutoModeSelected: Boolean = false,
  onAutoSelected: (() -> Unit)? = null,
  autoActiveQariName: String? = null,
  onOpenAudioManager: (() -> Unit)? = null,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val palette = LocalReelsPalette.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val qaris = remember {
    (context.applicationContext as? ShareStudioHost)?.shareStudioDependencies?.getAvailableQaris().orEmpty()
  }
  val surahs = remember(context) { ReelsQuranRepository.loadSurahList(context) }
  val inventoriesByQariId = remember(qaris, surahs) {
    qaris.associate { it.id to ReelsAudioStorage.inspectQariInventory(it, surahs) }
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = palette.cardSurface
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp)
        .navigationBarsPadding()
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          text = stringResource(R.string.reels_audio_select_reciter),
          fontSize = 19.sp,
          fontWeight = FontWeight.Bold,
          color = palette.textPrimary,
          modifier = Modifier.weight(1f)
        )
        if (onOpenAudioManager != null) {
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = palette.badgeBg,
            border = BorderStroke(1.dp, palette.emeraldAccent.copy(alpha = 0.45f)),
            modifier = Modifier.clickable {
              onDismiss()
              onOpenAudioManager()
            }
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
              Icon(
                imageVector = Icons.Filled.CloudDownload,
                contentDescription = null,
                tint = palette.emeraldAccent,
                modifier = Modifier.size(14.dp)
              )
              Text(
                text = stringResource(R.string.reels_audio_mgr_manage_pill),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.emeraldAccent
              )
            }
          }
        }
      }
      Spacer(modifier = Modifier.height(10.dp))
      val orderedQaris = remember(qaris) {
        qaris.sortedByDescending { ReelsWordTimingEngine.supportsWordSync(context, it) }
      }
      LazyColumn(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 440.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        if (onAutoSelected != null) {
          item(key = "auto_curated") {
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = if (isAutoModeSelected) palette.badgeBg else palette.surfaceElevated,
              border = BorderStroke(
                1.dp,
                if (isAutoModeSelected) palette.emeraldAccent else palette.cardStroke
              ),
              modifier = Modifier
                .fillMaxWidth()
                .clickable {
                  onAutoSelected()
                  onDismiss()
                }
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                Icon(
                  imageVector = Icons.Filled.AutoAwesome,
                  contentDescription = null,
                  tint = palette.emeraldAccent,
                  modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = stringResource(R.string.reels_audio_auto_curated),
                    fontSize = 14.5.sp,
                    fontWeight = if (isAutoModeSelected) FontWeight.Bold else FontWeight.SemiBold,
                    color = palette.textPrimary
                  )
                  val subtitleText = if (!autoActiveQariName.isNullOrBlank()) {
                    stringResource(R.string.reels_audio_auto_curated_desc_with_qari, autoActiveQariName)
                  } else {
                    stringResource(R.string.reels_audio_auto_curated_desc)
                  }
                  Text(
                    text = subtitleText,
                    fontSize = 11.5.sp,
                    color = if (isAutoModeSelected) palette.emeraldAccent else palette.textSecondary
                  )
                }
                if (isAutoModeSelected) {
                  Icon(
                    Icons.Filled.Check,
                    contentDescription = null,
                    tint = palette.emeraldAccent,
                    modifier = Modifier.size(18.dp)
                  )
                }
              }
            }
          }
        }
        items(orderedQaris, key = { it.id }) { qari ->
          val active = !isAutoModeSelected && qari.id == selectedQariId
          val inv = inventoriesByQariId[qari.id]
          val supportsWordSync = remember(qari.id, qari.databasePath) {
            ReelsWordTimingEngine.supportsWordSync(context, qari)
          }
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (active) palette.badgeBg else palette.surfaceElevated,
            border = BorderStroke(1.dp, if (active) palette.emeraldAccent else palette.cardStroke),
            modifier = Modifier
              .fillMaxWidth()
              .clickable {
                onQariSelected(qari)
                onDismiss()
              }
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                  Text(
                    text = qari.name,
                    fontSize = 14.5.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                  )
                  if (supportsWordSync) {
                    Surface(
                      shape = RoundedCornerShape(999.dp),
                      color = palette.goldAccent.copy(alpha = 0.16f),
                      border = BorderStroke(0.6.dp, palette.goldAccent.copy(alpha = 0.55f))
                    ) {
                      Text(
                        text = stringResource(R.string.reels_video_mode_word_sync),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.goldAccent,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                      )
                    }
                  }
                }
                val typeLabel = stringResource(
                  if (qari.isGapless) R.string.reels_audio_gapless else R.string.reels_audio_ayah_by_ayah
                )
                val subtitleText = if (inv != null && inv.downloadedCount > 0) {
                  val sizeLabel = ReelsAudioStorage.formatStorageSize(inv.totalBytes)
                  val stat = if (inv.downloadedCount == 1) {
                    stringResource(R.string.reels_audio_mgr_reciter_stats_one, sizeLabel)
                  } else {
                    stringResource(R.string.reels_audio_mgr_reciter_stats, inv.downloadedCount, sizeLabel)
                  }
                  "$typeLabel • $stat"
                } else {
                  typeLabel
                }
                Text(
                  text = subtitleText,
                  fontSize = 11.5.sp,
                  color = if (inv != null && inv.totalBytes > 0L) palette.emeraldAccent else palette.textSecondary
                )
              }
              if (active) {
                Icon(
                  Icons.Filled.Check,
                  contentDescription = null,
                  tint = palette.emeraldAccent,
                  modifier = Modifier.size(18.dp)
                )
              }
            }
          }
        }
      }
      Spacer(modifier = Modifier.height(14.dp))
    }
  }
}
