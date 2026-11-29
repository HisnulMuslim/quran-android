package com.hisnulmuslimdua.reels

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.quran.mobile.feature.sharestudio.RecitationMilestoneTracker
import com.quran.mobile.feature.sharestudio.ShareStudioHost
import com.quran.mobile.feature.sharestudio.VideoExportAction
import com.quran.mobile.feature.sharestudio.VideoExportEvent
import com.quran.mobile.feature.translationview.TranslationHighlightTypes
import com.quran.mobile.feature.translationview.TranslationViewHost
import com.quran.mobile.feature.translationview.TranslationViewStyleSettings
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream
import java.util.Calendar
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@Config(application = ReelsApplication::class, sdk = [33])
@RunWith(RobolectricTestRunner::class)
class ReelsPhase2Test {

  @get:Rule
  val tempFolder = TemporaryFolder()

  private lateinit var context: Context

  @Before
  fun setup() {
    context = ApplicationProvider.getApplicationContext()
    context.getSharedPreferences(ReelsPreferences.PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .clear()
      .commit()
  }

  @Test
  fun reelsApplicationImplementsShareStudioAndTranslationViewHosts() {
    assertThat(context).isInstanceOf(ShareStudioHost::class.java)
    assertThat(context).isInstanceOf(TranslationViewHost::class.java)

    val host = context as TranslationViewHost
    val deps = host.translationViewDependencies
    val style = deps.currentStyleSettings(context)

    assertThat(style.ayahTextSize).isEqualTo(24)
    assertThat(style.translationTextSize).isEqualTo(16)
    assertThat(deps.getSuraName(context, 1, wantPrefix = true)).contains("F")
    assertThat(deps.getSuraListMetaString(context, 112)).contains("4 Ayahs")
    assertThat(deps.getPageFromSuraAyah(2, 255)).isEqualTo(42)
    assertThat(deps.isSelectionHighlight(TranslationHighlightTypes.SELECTION)).isTrue()
    assertThat(deps.isAudioHighlight(TranslationHighlightTypes.AUDIO)).isTrue()
  }

  @Test
  fun preferencesSupportOnboardingThemeSyncMultiTranslationOrderAndArabicOnly() {
    assertThat(ReelsPreferences.hasCompletedOnboarding(context)).isFalse()
    assertThat(ReelsPreferences.getActiveTranslationFileNames(context))
      .containsExactly(ReelsTranslationCatalog.BUNDLED_ENGLISH_DB)

    ReelsPreferences.setAppThemeMode(context, ReelsPreferences.APP_THEME_DARK, syncReadingTheme = true)
    assertThat(ReelsPreferences.isAppDarkTheme(context)).isTrue()
    assertThat(ReelsPreferences.getReadingTheme(context))
      .isEqualTo(TranslationViewStyleSettings.THEME_NIGHT)

    ReelsPreferences.selectSingleTranslation(context, "quran.ur.junagarhi.db", "ur")
    assertThat(ReelsPreferences.getActiveTranslationFileNames(context))
      .containsExactly("quran.ur.junagarhi.db")
    assertThat(ReelsPreferences.getSelectedLanguageCode(context)).isEqualTo("ur")
    assertThat(ReelsPreferences.getIsIncludeTranslation(context)).isTrue()

    ReelsPreferences.selectSingleTranslation(context, "quran.ml.kunhi.db", "ml")
    assertThat(ReelsPreferences.getActiveTranslationFileNames(context))
      .containsExactly("quran.ml.kunhi.db")
    assertThat(ReelsPreferences.getSelectedLanguageCode(context)).isEqualTo("ml")

    ReelsPreferences.selectArabicOnly(context)
    assertThat(ReelsPreferences.getActiveTranslationFileNames(context)).isEmpty()
    assertThat(ReelsPreferences.getIsIncludeTranslation(context)).isFalse()
    assertThat(ReelsPreferences.getSelectedLanguageCode(context)).isEqualTo("ar")

    ReelsPreferences.setTextSizes(context, ayahTextSize = 99, translationTextSize = 4)
    assertThat(ReelsPreferences.getAyahTextSize(context)).isEqualTo(48)
    assertThat(ReelsPreferences.getTranslationTextSize(context)).isEqualTo(12)
  }

  @Test
  fun catalogParsingAndDefaultLanguagesCoverAllNineTranslations() {
    val defaults = ReelsTranslationCatalog.defaultCatalog()
    assertThat(defaults.map { it.languageCode })
      .containsExactly("en", "ur", "ml", "ta", "hi", "kn", "bn", "id", "tr")
    assertThat(defaults.first { it.languageCode == "en" }.bundled).isTrue()

    val sampleJson = """
      {
        "version": 1,
        "data": [
          {
            "id": 4,
            "displayName": "മലയാളം (അബ്ദുൽ ഹമീദ് & കുഞ്ഞി മുഹമ്മദ്)",
            "translator": "ചെറിയമുണ്ടം അബ്ദുൽ ഹമീദ് & കുഞ്ഞി മുഹമ്മദ്",
            "languageCode": "ml",
            "languageNative": "മലയാളം",
            "languageEnglish": "Malayalam",
            "fileUrl": "https://quran-files.hisnulmuslimdua.com/data/databases/quran.ml.kunhi.db.zip",
            "fileName": "quran.ml.kunhi.db",
            "currentVersion": 1,
            "minimumVersion": 5,
            "bundled": false
          }
        ]
      }
    """.trimIndent()
    val parsed = ReelsTranslationCatalog.parseCatalogJson(sampleJson)
    assertThat(parsed).hasSize(1)
    assertThat(parsed.first().languageCode).isEqualTo("ml")
    assertThat(parsed.first().bundled).isFalse()
    assertThat(parsed.first().toLocalTranslation(1).filename).isEqualTo("quran.ml.kunhi.db")
  }

  @Test
  fun extractTranslationZipInstallsValidDbAndBlocksZipSlip() {
    val dbFile = tempFolder.newFile("source.db")
    SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { db ->
      db.execSQL("CREATE TABLE verses (sura INTEGER, ayah INTEGER, text TEXT)")
      db.execSQL("INSERT INTO verses VALUES (1, 1, 'In the name of Allah')")
    }

    val validZip = tempFolder.newFile("valid.zip")
    ZipOutputStream(FileOutputStream(validZip)).use { zos ->
      zos.putNextEntry(ZipEntry("quran.ml.kunhi.db"))
      zos.write(dbFile.readBytes())
      zos.closeEntry()
    }

    val destDir = tempFolder.newFolder("dbs")
    val installed = ReelsTranslationCatalog.extractAndVerifyTranslationZip(
      zipFile = validZip,
      destinationDir = destDir,
      expectedFileName = "quran.ml.kunhi.db"
    )
    assertThat(installed.exists()).isTrue()
    assertThat(ReelsTranslationCatalog.hasValidVersesTable(installed)).isTrue()

    val evilZip = tempFolder.newFile("evil.zip")
    ZipOutputStream(FileOutputStream(evilZip)).use { zos ->
      zos.putNextEntry(ZipEntry("../../evil.db"))
      zos.write(dbFile.readBytes())
      zos.closeEntry()
    }

    assertThrows(SecurityException::class.java) {
      ReelsTranslationCatalog.extractAndVerifyTranslationZip(
        zipFile = evilZip,
        destinationDir = File(destDir, "nested"),
        expectedFileName = "quran.ml.kunhi.db"
      )
    }
  }

  @Test
  fun bundledOfflineDatabasesLoadSurahVersesAndFootnotesIntoShareCard() {
    val result = ReelsQuranRepository.loadSurahVerses(context, sura = 112)
    assertThat(result.translations).hasLength(1)
    assertThat(result.translations.first().filename).isEqualTo(ReelsTranslationCatalog.BUNDLED_ENGLISH_DB)
    assertThat(result.verses).hasSize(4)
    assertThat(result.verses.first().arabicText).isNotEmpty()
    assertThat(result.verses.first().texts.first().text).isNotEmpty()
    assertThat(result.verses.first().ayahId).isEqualTo(6222)

    val shareCard = ReelsQuranRepository.buildShareCardDataForRange(
      context = context,
      sura = 112,
      startAyah = 1,
      endAyah = 4
    )
    assertThat(shareCard.arabicText).contains("١")
    assertThat(shareCard.translationText).isNotEmpty()
    assertThat(shareCard.ayahSlides).hasSize(4)
    assertThat(shareCard.ayahSlides.first().translationText).isNotEmpty()

    val meta = ReelsQuranRepository.parseTranslationMetadata(
      sura = 1,
      ayah = 1,
      rawText = "In the name of Allah[[This is a footnote]] the Most Merciful."
    )
    assertThat(meta.footnotes).hasSize(1)
    val extractedSlice = meta.text.substring(meta.footnotes.first().first, meta.footnotes.first().last + 1)
    assertThat(extractedSlice).isEqualTo("[[This is a footnote]]")

    val surahs = ReelsQuranRepository.loadSurahList(context)
    assertThat(surahs.first().arabicName).isNotEmpty()
    assertThat(ReelsQuranRepository.quickPicks.first().arabicSnippet).isNotEmpty()
    ReelsPreferences.saveLastRead(context, 18, 10)
    assertThat(ReelsPreferences.getLastRead(context)).isEqualTo(18 to 10)

    val cleaned = ReelsQuranRepository.stripInlineFootnoteMarkers(
      "[All] praise is [due] to Allāh.[1] Indeed, He forgives all sins.[2][[extra note]]"
    )
    assertThat(cleaned).isEqualTo("[All] praise is [due] to Allāh. Indeed, He forgives all sins.")
  }

  @Test
  fun searchEngineFindsDirectReferencesEnglishFts3AndArabicMatches() {
    val surahs = ReelsQuranRepository.loadSurahList(context)
    val catalog = ReelsTranslationCatalog.defaultCatalog()

    assertThat(ReelsSearchEngine.parseDirectReference("2:255")).isEqualTo(2 to 255)
    assertThat(ReelsSearchEngine.parseDirectReference("94.5")).isEqualTo(94 to 5)
    assertThat(ReelsSearchEngine.parseDirectReference("114:99")).isNull()
    assertThat(ReelsSearchEngine.cleanSnippetText("Indeed[[footnote detail]] with ease"))
      .isEqualTo("Indeed with ease")

    val directHits = ReelsSearchEngine.search(context, "2:255", catalog, surahs)
    assertThat(directHits).hasSize(1)
    assertThat(directHits.first().sura).isEqualTo(2)
    assertThat(directHits.first().ayah).isEqualTo(255)
    assertThat(directHits.first().arabicPreview).isNotEmpty()
    assertThat(directHits.first().snippet).isNotEmpty()

    val englishHits = ReelsSearchEngine.search(context, "hardship", catalog, surahs)
    assertThat(englishHits.any { it.sura == 94 && (it.ayah == 5 || it.ayah == 6) }).isTrue()
    assertThat(englishHits.first().arabicPreview).isNotEmpty()

    val arabicHits = ReelsSearchEngine.search(context, "الصمد", catalog, surahs)
    assertThat(arabicHits.any { it.sura == 112 && it.ayah == 2 }).isTrue()
  }

  @Test
  fun dailyVerseCatalogValidatesBoundsSchedulesAndAdminPinOverrides() {
    val bundled = ReelsDailyVerseCatalog.loadCachedOrBundledFeed(context)
    assertThat(bundled.verses.size).isAtLeast(50)
    assertThat(bundled.fridayEntry?.sura).isEqualTo(18)

    // Verify every single verse entry in bundled assets/daily_verses.json resolves valid Arabic & English text.
    bundled.verses.forEach { entry ->
      val card = ReelsQuranRepository.buildShareCardDataForRange(
        context = context,
        sura = entry.sura,
        startAyah = entry.startAyah,
        endAyah = entry.endAyah
      )
      assertThat(card.arabicText).isNotEmpty()
      assertThat(card.translationText).isNotEmpty()
    }

    // Active admin pin overrides everything until expiresAt (inclusive of local date).
    val jsonActivePin = """
      {
        "version": 1,
        "pinned": { "sura": 39, "startAyah": 53, "endAyah": 53, "tag": "featured", "expiresAt": "2026-11-28" },
        "schedule": {
          "friday": { "sura": 18, "startAyah": 10, "endAyah": 10, "tag": "friday" },
          "2026-11-21": { "sura": 2, "startAyah": 255, "endAyah": 255, "tag": "ramadan" }
        },
        "verses": [
          { "sura": 1, "startAyah": 99, "endAyah": 99 },
          { "sura": 94, "startAyah": 5, "endAyah": 6 }
        ]
      }
    """.trimIndent()
    val parsed = ReelsDailyVerseCatalog.parseFeedJson(jsonActivePin)!!
    assertThat(parsed.verses).hasSize(1) // 1:99 cleanly rejected out-of-bounds

    val nov21 = Calendar.getInstance(Locale.US).apply { set(2026, Calendar.NOVEMBER, 21, 10, 0, 0) }
    val primaryPinned = ReelsDailyVerseCatalog.resolvePrimaryEntry(parsed, nov21)
    assertThat(primaryPinned.sura).isEqualTo(39)
    assertThat(primaryPinned.tag).isEqualTo("featured")

    // Expired pin falls through to dateSchedule match (2026-11-21 -> 2:255)
    val expiredFeed = parsed.copy(pinnedExpiresAt = "2026-11-20")
    val primaryScheduled = ReelsDailyVerseCatalog.resolvePrimaryEntry(expiredFeed, nov21)
    assertThat(primaryScheduled.sura).isEqualTo(2)
    assertThat(primaryScheduled.startAyah).isEqualTo(255)
    assertThat(primaryScheduled.tag).isEqualTo("ramadan")

    // Friday schedule activates on Friday when no pin or exact date entry exists
    val nov27Friday = Calendar.getInstance(Locale.US).apply { set(2026, Calendar.NOVEMBER, 27, 10, 0, 0) }
    val primaryFriday = ReelsDailyVerseCatalog.resolvePrimaryEntry(expiredFeed, nov27Friday)
    assertThat(primaryFriday.sura).isEqualTo(18)
    assertThat(primaryFriday.tag).isEqualTo("friday")
  }

  @Test
  fun cleanSearchSnippetStripsFootnotesAndRejectsFootnoteOnlyHits() {
    val footnoteOnly =
      "In the name of Allāh, the Entirely Merciful, the Especially Merciful. [[Mercy here explains Ar-Rahman...]]"
    assertThat(ReelsSearchEngine.buildCleanSearchSnippet(footnoteOnly, "mercy")).isNull()

    val verseMatch =
      "And We have not sent you, [O Muḥammad], except as a mercy to the worlds. [[Meaning universal guidance and mercy.]]"
    val snippet = ReelsSearchEngine.buildCleanSearchSnippet(verseMatch, "mercy")!!
    assertThat(snippet).doesNotContain("Meaning universal")
    assertThat(snippet).contains(
      "${ReelsSearchEngine.MATCH_START_TOKEN}mercy${ReelsSearchEngine.MATCH_END_TOKEN}"
    )
  }

  @Test
  fun audioControlsCycleRepeatSleepTimerAndAdvanceRangesCorrectly() {
    assertThat(ReelsAudioControls.nextRepeatValue(0)).isEqualTo(1)
    assertThat(ReelsAudioControls.nextRepeatValue(3)).isEqualTo(-1)
    assertThat(ReelsAudioControls.nextRepeatValue(-1)).isEqualTo(0)
    assertThat(ReelsAudioControls.formatRepeatBadge(-1)).isEqualTo("∞")
    assertThat(ReelsAudioControls.formatRepeatBadge(2)).isEqualTo("2")
    assertThat(ReelsAudioControls.formatRepeatBadge(0)).isEmpty()

    assertThat(ReelsAudioControls.nextSleepTimerMinutes(0)).isEqualTo(5)
    assertThat(ReelsAudioControls.nextSleepTimerMinutes(60)).isEqualTo(0)
    assertThat(ReelsAudioControls.formatSleepBadge(61, 15)).isEqualTo("2m")
    assertThat(ReelsAudioControls.formatSleepBadge(0, 0)).isEmpty()

    assertThat(ReelsAudioControls.resolveSkipTarget(1, 1, 7, forward = false)).isEqualTo(1)
    assertThat(ReelsAudioControls.resolveSkipTarget(3, 1, 7, forward = true)).isEqualTo(4)

    // Finite range 5..6 with 1 extra repeat replays from ayah 5 before stopping
    val step1 = ReelsAudioControls.computeNextAdvance(5, 5, 6, isContinuous = false, repeatSetting = 1, itemRepeatsDone = 0, rangeRepeatsDone = 0)
    assertThat(step1).isEqualTo(ReelsAudioControls.AdvanceAction.PlayAyah(6, 0, 0))
    val replay = ReelsAudioControls.computeNextAdvance(6, 5, 6, isContinuous = false, repeatSetting = 1, itemRepeatsDone = 0, rangeRepeatsDone = 0)
    assertThat(replay).isEqualTo(ReelsAudioControls.AdvanceAction.PlayAyah(5, 0, 1))
    val finish = ReelsAudioControls.computeNextAdvance(6, 5, 6, isContinuous = false, repeatSetting = 1, itemRepeatsDone = 0, rangeRepeatsDone = 1)
    assertThat(finish).isEqualTo(ReelsAudioControls.AdvanceAction.Stop)

    // Continuous playback with repeat=1 repeats each ayah once before advancing
    val contRepeat = ReelsAudioControls.computeNextAdvance(2, 1, 7, isContinuous = true, repeatSetting = 1, itemRepeatsDone = 0, rangeRepeatsDone = 0)
    assertThat(contRepeat).isEqualTo(ReelsAudioControls.AdvanceAction.PlayAyah(2, 1, 0))
    val contAdvance = ReelsAudioControls.computeNextAdvance(2, 1, 7, isContinuous = true, repeatSetting = 1, itemRepeatsDone = 1, rangeRepeatsDone = 0)
    assertThat(contAdvance).isEqualTo(ReelsAudioControls.AdvanceAction.PlayAyah(3, 0, 0))
  }

  @Test
  fun dailyNotificationScheduleCalculatesFutureDelayAndPersistsPrefs() {
    assertThat(ReelsPreferences.isDailyNotificationEnabled(context)).isFalse()
    assertThat(ReelsPreferences.getDailyNotificationHour(context))
      .isEqualTo(ReelsPreferences.DEFAULT_DAILY_NOTIF_HOUR)
    assertThat(ReelsPreferences.getDailyNotificationMinute(context))
      .isEqualTo(ReelsPreferences.DEFAULT_DAILY_NOTIF_MINUTE)

    ReelsPreferences.setDailyNotificationEnabled(context, true)
    ReelsPreferences.setDailyNotificationTime(context, 20, 30)
    assertThat(ReelsPreferences.isDailyNotificationEnabled(context)).isTrue()
    assertThat(ReelsPreferences.getDailyNotificationHour(context)).isEqualTo(20)
    assertThat(ReelsPreferences.getDailyNotificationMinute(context)).isEqualTo(30)
    assertThat(ReelsDailyNotificationManager.formatReminderTime(8, 0)).isEqualTo("8:00 AM")
    assertThat(ReelsDailyNotificationManager.formatReminderTime(20, 0)).isEqualTo("8:00 PM")

    val morningNow = Calendar.getInstance(Locale.US).apply {
      set(2026, Calendar.NOVEMBER, 21, 7, 30, 0)
      set(Calendar.MILLISECOND, 0)
    }
    // 8:00 AM same day -> 30 minutes away
    assertThat(ReelsDailyNotificationManager.computeInitialDelayMillis(8, 0, morningNow))
      .isEqualTo(30L * 60L * 1000L)
    // 7:00 AM already passed -> tomorrow at 7:00 AM (23h 30m)
    assertThat(ReelsDailyNotificationManager.computeInitialDelayMillis(7, 0, morningNow))
      .isEqualTo((23L * 60L + 30L) * 60L * 1000L)

    // Scheduling registers an AlarmManager wakeup alarm (not WorkManager-only) and restores on reboot
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val shadowAlarmManager = Shadows.shadowOf(alarmManager)
    assertThat(shadowAlarmManager.scheduledAlarms).isEmpty()

    ReelsDailyNotificationManager.scheduleDailyReminder(context, morningNow.timeInMillis)
    assertThat(shadowAlarmManager.scheduledAlarms).hasSize(1)
    val scheduled = shadowAlarmManager.nextScheduledAlarm!!
    assertThat(scheduled.type).isEqualTo(AlarmManager.RTC_WAKEUP)
    val expectedNextTriggerMs = ReelsPreferences.getDailyNotificationNextTriggerMs(context)
    assertThat(scheduled.triggerAtTime).isEqualTo(expectedNextTriggerMs)

    // Executing scheduled trigger deduplicates Alarm vs WorkManager backup and advances next alarm cleanly
    runBlocking {
      ReelsDailyNotificationManager.executeScheduledReminder(context, expectedNextTriggerMs)
    }
    assertThat(ReelsPreferences.getDailyNotificationNextTriggerMs(context))
      .isGreaterThan(expectedNextTriggerMs)
    // Re-running with identical handled trigger ID must be a no-op
    val savedNext = ReelsPreferences.getDailyNotificationNextTriggerMs(context)
    runBlocking {
      assertThat(ReelsDailyNotificationManager.executeScheduledReminder(context, expectedNextTriggerMs))
        .isFalse()
    }
    assertThat(ReelsPreferences.getDailyNotificationNextTriggerMs(context)).isEqualTo(savedNext)

    // Cancelling clears both preferences trigger timestamp and AlarmManager pending alarm
    ReelsDailyNotificationManager.cancelDailyReminder(context)
    assertThat(shadowAlarmManager.scheduledAlarms).isEmpty()
    assertThat(ReelsPreferences.getDailyNotificationNextTriggerMs(context)).isEqualTo(0L)

    // Boot receiver restores alarm if enabled
    ReelsDailyNotificationReceiver().onReceive(context, Intent(Intent.ACTION_BOOT_COMPLETED))
    assertThat(shadowAlarmManager.scheduledAlarms).hasSize(1)

    // Notification shows only Share as Video & Share as Image action buttons (body tap opens Preview)
    Shadows.shadowOf(context as ReelsApplication).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    assertThat(ReelsDailyNotificationManager.showDailyVerseNotificationNow(context, refreshRemoteFeed = false))
      .isTrue()
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    val posted = Shadows.shadowOf(nm).allNotifications
    assertThat(posted).hasSize(1)
    val actionTitles = posted.first().actions.map { it.title.toString() }
    assertThat(actionTitles).containsExactly("Share as Video", "Share as Image").inOrder()
    assertThat(posted.first().contentIntent).isNotNull()
    val contentIntent = Shadows.shadowOf(posted.first().contentIntent).savedIntent
    assertThat(contentIntent.getStringExtra(ReelsDailyNotificationManager.EXTRA_NOTIFICATION_ACTION))
      .isEqualTo(ReelsDailyNotificationManager.ACTION_PREVIEW)

    val customEntry = ReelsDailyVerseEntry(
      sura = 18,
      startAyah = 10,
      endAyah = 10,
      tag = "friday",
      backgroundId = "bg_moss",
      qariId = 8
    )
    val previewIntent = ReelsDailyNotificationManager.buildActionIntent(
      context = context,
      action = ReelsDailyNotificationManager.ACTION_PREVIEW,
      entry = customEntry
    )
    assertThat(previewIntent.getStringExtra(ReelsDailyNotificationManager.EXTRA_NOTIFICATION_ACTION))
      .isEqualTo(ReelsDailyNotificationManager.ACTION_PREVIEW)
    assertThat(previewIntent.getIntExtra(ReelsDailyNotificationManager.EXTRA_SURA, -1)).isEqualTo(18)
    assertThat(previewIntent.getIntExtra(ReelsDailyNotificationManager.EXTRA_QARI_ID, -1)).isEqualTo(8)
    assertThat(previewIntent.getStringExtra(ReelsDailyNotificationManager.EXTRA_TAG)).isEqualTo("friday")
    assertThat(previewIntent.getStringExtra(ReelsDailyNotificationManager.EXTRA_BACKGROUND_ID)).isEqualTo("bg_moss")
  }

  @Test
  fun searchSummaryReportsHasMoreAndGaplessQarisDoNotSayGapped() {
    ReelsTranslationCatalog.ensureBundledTranslationExtracted(context)
    val surahs = ReelsQuranRepository.loadSurahList(context)
    val catalog = ReelsTranslationCatalog.defaultCatalog()

    val capped = ReelsSearchEngine.searchWithSummary(
      context = context,
      query = "mercy",
      catalog = catalog,
      surahs = surahs,
      limit = 5
    )
    assertThat(capped.hits).hasSize(5)
    assertThat(capped.hasMore).isTrue()

    val direct = ReelsSearchEngine.searchWithSummary(
      context = context,
      query = "2:255",
      catalog = catalog,
      surahs = surahs,
      limit = 50
    )
    assertThat(direct.hits).hasSize(1)
    assertThat(direct.hasMore).isFalse()

    val qaris = (context as ReelsApplication).shareStudioDependencies.getAvailableQaris()
    assertThat(qaris).isNotEmpty()
    qaris.filter { it.isGapless }.forEach { qari ->
      assertThat(qari.name.lowercase(Locale.US)).doesNotContain("(gapped)")
    }
  }

  @Test
  fun defaultQariIsZahraniOnFreshInstall_andAudioPlayerReportsDownloadFields() {
    assertThat(ReelsPreferences.DEFAULT_QARI_ID).isEqualTo(9)
    assertThat(ReelsPreferences.getDefaultQariId(context)).isEqualTo(9)

    val deps = (context as ReelsApplication).shareStudioDependencies
    assertThat(deps.getDefaultQariId()).isEqualTo(9)
    val qaris = deps.getAvailableQaris()
    val defaultQari = qaris.firstOrNull { it.id == deps.getDefaultQariId() }
    assertThat(defaultQari).isNotNull()
    assertThat(defaultQari!!.name.lowercase(Locale.US)).contains("zahrani")

    assertThat(ReelsDailyNotificationManager.formatReminderTime(5, 30)).isEqualTo("5:30 AM")
    assertThat(ReelsDailyNotificationManager.formatReminderTime(0, 5)).isEqualTo("12:05 AM")
    assertThat(ReelsDailyNotificationManager.formatReminderTime(12, 15)).isEqualTo("12:15 PM")

    val testScope = kotlinx.coroutines.CoroutineScope(
      kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Unconfined
    )
    val player = ReelsAudioPlayer(context, testScope)
    assertThat(player.currentQariId()).isEqualTo(9)
    assertThat(player.state.value.downloadPercent).isNull()
    assertThat(player.state.value.downloadStatus).isNull()
    val progressState = ReelsPlaybackUiState(
      phase = ReelsPlaybackPhase.LOADING,
      downloadPercent = 42,
      downloadStatus = "Downloading audio… 42%"
    )
    assertThat(progressState.phase).isEqualTo(ReelsPlaybackPhase.LOADING)
    assertThat(progressState.downloadPercent).isEqualTo(42)
    assertThat(progressState.downloadStatus).isEqualTo("Downloading audio… 42%")
    player.stop(notify = false)
    testScope.cancel()
  }

  @Test
  fun juzInterleavedIndexOrdersAll30JuzHeadersAnd114Surahs() {
    assertThat(ReelsQuranRepository.buildJuzInterleavedIndex(emptyList())).isEmpty()

    val surahs = ReelsQuranRepository.loadSurahList(context)
    val entries = ReelsQuranRepository.buildJuzInterleavedIndex(surahs)

    assertThat(entries).hasSize(30 + 114)

    val headers = entries.filterIsInstance<ReelsIndexEntry.JuzHeader>()
    val surahItems = entries.filterIsInstance<ReelsIndexEntry.SurahItem>()
    assertThat(headers.map { it.juzNumber }).containsExactlyElementsIn((1..30).toList()).inOrder()
    assertThat(surahItems.map { it.surah.number }).containsExactlyElementsIn((1..114).toList()).inOrder()

    // Keys must be unique for Compose LazyColumn stability.
    assertThat(entries.map { it.key }.toSet()).hasSize(entries.size)

    // Verify canonical Juz boundaries matching Madani mushaf pages & start ayahs.
    assertThat(headers[0].startPage).isEqualTo(1)
    assertThat(headers[0].startSura).isEqualTo(1)
    assertThat(headers[0].startAyah).isEqualTo(1)

    assertThat(headers[1].startPage).isEqualTo(22)
    assertThat(headers[1].startSura).isEqualTo(2)
    assertThat(headers[1].startAyah).isEqualTo(142)

    assertThat(headers[2].startPage).isEqualTo(42)
    assertThat(headers[2].startSura).isEqualTo(2)
    assertThat(headers[2].startAyah).isEqualTo(253)

    // Juz' 2 header sits directly before Juz' 3 header because Surah 3 starts at page 50.
    val juz2Index = entries.indexOf(headers[1])
    assertThat(entries[juz2Index + 1]).isEqualTo(headers[2])
    val surah3Item = entries[juz2Index + 2] as ReelsIndexEntry.SurahItem
    assertThat(surah3Item.surah.number).isEqualTo(3)
    assertThat(surah3Item.startPage).isEqualTo(50)
    assertThat(surah3Item.startJuz).isEqualTo(3)

    assertThat(headers[29].startPage).isEqualTo(582)
    assertThat(headers[29].startSura).isEqualTo(78)
    assertThat(headers[29].startAyah).isEqualTo(1)

    // Continue Reading Juz display lookup matches canonical boundaries.
    assertThat(ReelsQuranRepository.getJuzDisplayFromSuraAyah(1, 1)).isEqualTo(1)
    assertThat(ReelsQuranRepository.getJuzDisplayFromSuraAyah(2, 142)).isEqualTo(2)
    assertThat(ReelsQuranRepository.getJuzDisplayFromSuraAyah(2, 255)).isEqualTo(3)
    assertThat(ReelsQuranRepository.getJuzDisplayFromSuraAyah(114, 6)).isEqualTo(30)
  }

  @Test
  fun clearUiCallbacksDetachesClosuresWithoutStoppingPlayer() {
    val testScope = kotlinx.coroutines.CoroutineScope(
      kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Unconfined
    )
    val player = ReelsAudioPlayer(context, testScope)
    val initialQari = player.currentQariId()
    val callbackFieldNames = listOf(
      "onActiveAyahCallback",
      "onLoadingCallback",
      "onFinishedCallback",
      "onErrorCallback"
    )
    val fields = callbackFieldNames.map { name ->
      ReelsAudioPlayer::class.java.getDeclaredField(name).apply { isAccessible = true }
    }
    // Simulate UI closures attached to the singleton player
    fields[0].set(player, { _: Int, _: Int -> })
    fields[1].set(player, { _: Boolean -> })
    fields[2].set(player, { })
    fields[3].set(player, { })

    player.clearUiCallbacks()

    fields.forEach { field ->
      assertThat(field.get(player)).isNull()
    }
    assertThat(player.currentQariId()).isEqualTo(initialQari)
    player.stop(notify = false)
    testScope.cancel()
  }

  @Test
  fun previewAudioControllerStopAndReleaseClearsMilestoneTickerAndState() {
    val deps = (context as ReelsApplication).shareStudioDependencies
    RecitationMilestoneTracker.setAudioPlaying(context, "preview_feed", true)
    val controller = PreviewAudioController(context, deps)

    controller.stopAndRelease()

    val sourcesField = RecitationMilestoneTracker::class.java.getDeclaredField("activeAudioSources")
      .apply { isAccessible = true }
    val tickerField = RecitationMilestoneTracker::class.java.getDeclaredField("tickerJob")
      .apply { isAccessible = true }
    @Suppress("UNCHECKED_CAST")
    val activeSources = sourcesField.get(RecitationMilestoneTracker) as Set<String>
    assertThat(activeSources).doesNotContain("preview_feed")
    assertThat(tickerField.get(RecitationMilestoneTracker)).isNull()
    assertThat(controller.state.value.isPlaying).isFalse()
    assertThat(controller.state.value.isBuffering).isFalse()
    assertThat(controller.state.value.activeWord).isNull()
  }

  @Test
  fun reelsAnalyticsCallsAreSafeNoOpsInDebugAndRobolectric() {
    ReelsAnalytics.initialize(context)
    ReelsAnalytics.logTabSelected(context, "quran")
    ReelsAnalytics.logDailyReminderToggled(context, true)
    ReelsAnalytics.logNotificationOpened(context, "preview")
    ReelsAnalytics.logVideoExportEvent(
      context,
      VideoExportEvent.Failed(
        jobId = "job_1",
        sourceTag = "studio",
        action = VideoExportAction.SAVE_TO_PHOTOS_AND_ARCHIVE,
        title = "Al-Fatihah: 1",
        message = "Encoder failed",
        wasBackgrounded = false
      )
    )
    ReelsAnalytics.logVideoExportEvent(
      context,
      VideoExportEvent.Cancelled(
        jobId = "job_2",
        sourceTag = "preview",
        wasBackgrounded = true
      )
    )
  }
}
