package com.hisnulmuslimdua.reels

import android.Manifest
import android.os.Build
import android.text.format.DateFormat
import android.widget.Toast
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.quran.mobile.feature.sharestudio.RecitationMilestoneTracker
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
  var statusError by remember { mutableStateOf<String?>(null) }
  var installedRevision by remember { mutableIntStateOf(0) }

  val startDownload: (ReelsTranslationItem) -> Unit = { item ->
    statusError = null
    downloadingFile = item.fileName
    downloadProgress = 0.05f
    scope.launch {
      val res = withContext(Dispatchers.IO) {
        ReelsTranslationCatalog.downloadAndInstallTranslation(
          context = context,
          okHttpClient = okHttpClient,
          item = item
        ) { p -> downloadProgress = p }
      }
      downloadingFile = null
      if (res.isSuccess) {
        installedRevision++
        ReelsPreferences.selectSingleTranslation(context, item.fileName, item.languageCode)
        activeFile = item.fileName
        onTranslationsChanged()
      } else {
        statusError = context.getString(R.string.reels_download_failed)
      }
    }
  }

  ModalBottomSheet(
    onDismissRequest = { if (downloadingFile == null) onDismiss() },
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
                ReelsTranslationCatalog.fetchAndCacheCatalog(context, okHttpClient)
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
                  startDownload(item)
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
                } else if (!item.bundled && item.fileName != ReelsTranslationCatalog.BUNDLED_ENGLISH_DB) {
                  IconButton(
                    enabled = downloadingFile == null,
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DisplaySettingsSheet(
  openedFromHome: Boolean = false,
  onStyleChanged: () -> Unit,
  onContentModeChanged: () -> Unit = onStyleChanged,
  onDailyNotificationChanged: () -> Unit = {},
  onOpenAudioManager: () -> Unit = {},
  onOpenReadingJournal: () -> Unit = {},
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val palette = LocalReelsPalette.current
  val scope = rememberCoroutineScope()
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val qaris = remember {
    (context.applicationContext as? ShareStudioHost)?.shareStudioDependencies?.getAvailableQaris().orEmpty()
  }

  var appThemeMode by remember { mutableIntStateOf(ReelsPreferences.getAppThemeMode(context)) }
  var readingTheme by remember { mutableIntStateOf(ReelsPreferences.getReadingTheme(context)) }
  var ayahSize by remember { mutableIntStateOf(ReelsPreferences.getAyahTextSize(context)) }
  var translationSize by remember { mutableIntStateOf(ReelsPreferences.getTranslationTextSize(context)) }
  var arabicFont by remember { mutableStateOf(ReelsPreferences.getArabicFont(context)) }
  var wantArabic by remember { mutableStateOf(ReelsPreferences.getWantArabicInTranslationView(context)) }
  var includeTranslation by remember { mutableStateOf(ReelsPreferences.getIsIncludeTranslation(context)) }
  var translationBlockStyle by remember { mutableIntStateOf(ReelsPreferences.getTranslationBlockStyle(context)) }
  var selectedQariId by remember { mutableIntStateOf(ReelsPreferences.getDefaultQariId(context)) }
  var showReciterPicker by remember { mutableStateOf(false) }
  var notifEnabled by remember { mutableStateOf(ReelsPreferences.isDailyNotificationEnabled(context)) }
  var wordHighlightEnabled by remember { mutableStateOf(ReelsPreferences.isWordByWordHighlightEnabled(context)) }
  var notifHour by remember { mutableIntStateOf(ReelsPreferences.getDailyNotificationHour(context)) }
  var notifMinute by remember { mutableIntStateOf(ReelsPreferences.getDailyNotificationMinute(context)) }
  var pendingTestAfterGrant by remember { mutableStateOf(false) }
  var cacheSizeBytes by remember { mutableLongStateOf(0L) }
  var isClearingCache by remember { mutableStateOf(false) }
  val exportState by VideoExportCoordinator.state.collectAsState()
  val journalSnapshot by RecitationMilestoneTracker.journalState.collectAsState()

  LaunchedEffect(Unit) {
    RecitationMilestoneTracker.currentJournalSnapshot(context)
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
      Text(
        text = stringResource(
          if (openedFromHome) R.string.reels_home_settings_title else R.string.reels_display_settings_title
        ),
        fontSize = 19.sp,
        fontWeight = FontWeight.Bold,
        color = palette.textPrimary
      )

      // App Theme Segmented Switch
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

      if (openedFromHome) {
        ReadingJournalEntryCard(
          snapshot = journalSnapshot,
          palette = palette,
          onClick = {
            onDismiss()
            onOpenReadingJournal()
          }
        )
      }

      val renderDailyReminderCard: @Composable () -> Unit = {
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
      }

      val renderReciterSelector: @Composable () -> Unit = {
        val offlineAudioBytes by produceState(initialValue = 0L, key1 = qaris) {
          value = withContext(Dispatchers.IO) { ReelsAudioStorage.computeTotalOfflineBytes(qaris) }
        }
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
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = stringResource(R.string.reels_reciter_label),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.textSecondary
          )
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = palette.surfaceElevated,
            border = BorderStroke(1.dp, palette.cardStroke),
            modifier = Modifier
              .fillMaxWidth()
              .clickable(enabled = qaris.isNotEmpty()) { showReciterPicker = true }
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
              ) {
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
                color = palette.badgeBg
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
            shape = RoundedCornerShape(12.dp),
            color = palette.surfaceElevated,
            border = BorderStroke(1.dp, palette.cardStroke),
            modifier = Modifier
              .fillMaxWidth()
              .clickable {
                onDismiss()
                onOpenAudioManager()
              }
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
              Icon(
                imageVector = Icons.Filled.CloudDownload,
                contentDescription = null,
                tint = palette.emeraldAccent,
                modifier = Modifier.size(18.dp)
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = stringResource(R.string.reels_audio_mgr_entry_title),
                  fontSize = 13.sp,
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
      }

      val renderWordHighlightCard: @Composable () -> Unit = {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = palette.surfaceElevated,
          border = BorderStroke(
            1.dp,
            if (wordHighlightEnabled) palette.emeraldAccent.copy(alpha = 0.45f) else palette.cardStroke
          )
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
              tint = if (wordHighlightEnabled) palette.emeraldAccent else palette.textSecondary,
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
                checkedThumbColor = if (palette.isDark) Color(0xFF02241C) else Color.White,
                checkedTrackColor = palette.emeraldAccent
              )
            )
          }
        }
      }

      val renderReaderAppearance: @Composable () -> Unit = {
        ReaderDisplayControlsSection(
          readingTheme = readingTheme,
          ayahSize = ayahSize,
          translationSize = translationSize,
          arabicFont = arabicFont,
          wantArabic = wantArabic,
          includeTranslation = includeTranslation,
          translationBlockStyle = translationBlockStyle,
          palette = palette,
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

      if (openedFromHome) {
        renderDailyReminderCard()
        renderReciterSelector()
        renderWordHighlightCard()
        HorizontalDivider(color = palette.rowDivider, thickness = 0.8.dp)
        Text(
          text = stringResource(R.string.reels_reader_section_label),
          fontSize = 13.sp,
          fontWeight = FontWeight.Bold,
          color = palette.emeraldAccent
        )
        renderReaderAppearance()
      } else {
        renderReaderAppearance()
        renderReciterSelector()
        renderWordHighlightCard()
        renderDailyReminderCard()
      }

      HorizontalDivider(color = palette.rowDivider, thickness = 0.8.dp)

      Text(
        text = stringResource(R.string.reels_storage_section_label),
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        color = palette.emeraldAccent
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
            tint = palette.emeraldAccent,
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

      Spacer(modifier = Modifier.height(10.dp))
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
        onDismiss()
        onOpenAudioManager()
      },
      onDismiss = { showReciterPicker = false }
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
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
  val selectedOnAccent = if (palette.isDark) Color(0xFF02241C) else Color.White

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = palette.surfaceElevated,
    border = BorderStroke(1.dp, if (enabled) palette.emeraldAccent.copy(alpha = 0.5f) else palette.cardStroke)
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
          tint = if (enabled) palette.emeraldAccent else palette.textSecondary,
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
            checkedThumbColor = if (palette.isDark) Color(0xFF02241C) else Color.White,
            checkedTrackColor = palette.emeraldAccent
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
            color = if (isCustomSelected) palette.emeraldAccent else palette.badgeBg,
            border = BorderStroke(
              1.dp,
              if (isCustomSelected) palette.emeraldAccent else palette.emeraldAccent.copy(alpha = 0.45f)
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
                tint = if (isCustomSelected) selectedOnAccent else palette.emeraldAccent,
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
              color = if (isChosen) palette.emeraldAccent else palette.cardSurface,
              border = BorderStroke(1.dp, if (isChosen) palette.emeraldAccent else palette.cardStroke),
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
    val pickerState = rememberTimePickerState(
      initialHour = selectedHour,
      initialMinute = selectedMinute,
      is24Hour = DateFormat.is24HourFormat(context)
    )
    Dialog(onDismissRequest = { showTimePicker = false }) {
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
            text = stringResource(R.string.reels_daily_notif_picker_title),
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
              selectorColor = palette.emeraldAccent,
              containerColor = palette.surfaceElevated,
              periodSelectorBorderColor = palette.cardStroke,
              periodSelectorSelectedContainerColor = palette.emeraldAccent,
              periodSelectorUnselectedContainerColor = palette.cardSurface,
              periodSelectorSelectedContentColor = selectedOnAccent,
              periodSelectorUnselectedContentColor = palette.textSecondary,
              timeSelectorSelectedContainerColor = palette.emeraldAccent.copy(alpha = 0.22f),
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
            TextButton(onClick = { showTimePicker = false }) {
              Text(
                text = stringResource(R.string.reels_preview_cancel),
                color = palette.textSecondary,
                fontWeight = FontWeight.Medium
              )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = palette.emeraldAccent,
              modifier = Modifier.clickable {
                showTimePicker = false
                onSelectTime(pickerState.hour, pickerState.minute)
              }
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
  palette: ReelsUiPalette,
  onReadingThemeSelect: (Int) -> Unit,
  onTextModeSelect: (Boolean, Boolean) -> Unit,
  onTranslationBlockStyleSelect: (Int) -> Unit,
  onArabicFontSelect: (String) -> Unit,
  onTextSizeChange: (Int, Int) -> Unit
) {
  val context = LocalContext.current

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    // Circular Theme Swatches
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
          Triple(TranslationViewStyleSettings.THEME_NIGHT, stringResource(R.string.reels_theme_dark), Color(0xFF101010))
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
                  color = if (selected) palette.emeraldAccent else palette.cardStroke,
                  shape = CircleShape
                ),
              contentAlignment = Alignment.Center
            ) {
              if (selected) {
                Icon(
                  Icons.Filled.Check,
                  contentDescription = null,
                  tint = if (isDarkSwatch) Color.White else palette.emeraldAccent,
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

    // Text Mode Segmented Switch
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

    // Arabic Script Typeface Preview Cards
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
            color = if (selected) palette.badgeBg else palette.surfaceElevated,
            border = BorderStroke(
              width = if (selected) 1.5.dp else 1.dp,
              color = if (selected) palette.emeraldAccent else palette.cardStroke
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

    FontSizeSliderRow(
      label = stringResource(R.string.reels_arabic_size_label),
      value = ayahSize,
      range = 14f..48f,
      palette = palette,
      onValueChange = { next -> onTextSizeChange(next, translationSize) }
    )
    FontSizeSliderRow(
      label = stringResource(R.string.reels_translation_size_label),
      value = translationSize,
      range = 12f..36f,
      palette = palette,
      onValueChange = { next -> onTextSizeChange(ayahSize, next) }
    )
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
      color = palette.surfaceElevated,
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
            color = if (selected) palette.emeraldAccent else Color.Transparent,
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
                color = if (selected) {
                  if (palette.isDark) Color(0xFF02241C) else Color.White
                } else {
                  palette.textSecondary
                },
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

@Composable
private fun FontSizeSliderRow(
  label: String,
  value: Int,
  range: ClosedFloatingPointRange<Float>,
  palette: ReelsUiPalette,
  onValueChange: (Int) -> Unit
) {
  Column {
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
      Text(
        text = "${value}sp",
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        color = palette.emeraldAccent
      )
    }
    Slider(
      value = value.toFloat(),
      onValueChange = { next ->
        val rounded = next.roundToInt()
        if (rounded != value) onValueChange(rounded)
      },
      valueRange = range,
      modifier = Modifier.height(36.dp),
      colors = SliderDefaults.colors(
        thumbColor = palette.emeraldAccent,
        activeTrackColor = palette.emeraldAccent,
        inactiveTrackColor = palette.cardStroke,
        activeTickColor = Color.Transparent,
        inactiveTickColor = Color.Transparent
      )
    )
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
    else surahs.filter {
      it.number.toString() == q ||
        it.name.contains(q, ignoreCase = true) ||
        it.meaningName.contains(q, ignoreCase = true) ||
        it.arabicName.contains(q)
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
                .background(if (active) palette.emeraldAccent else palette.badgeBg),
              contentAlignment = Alignment.Center
            ) {
              Text(
                text = surah.number.toString(),
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = if (active) {
                  if (palette.isDark) Color(0xFF02241C) else Color.White
                } else {
                  palette.badgeText
                }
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
