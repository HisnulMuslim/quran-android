package com.hisnulmuslimdua.reels

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.quran.labs.androidquran.common.audio.DynamicQariCatalog
import com.quran.labs.androidquran.feature.audio.util.MD5Calculator
import com.quran.mobile.feature.sharestudio.RecitationMilestoneTracker
import com.quran.mobile.feature.sharestudio.ShareStudioHost
import com.quran.mobile.feature.sharestudio.ShareStudioQari
import com.quran.mobile.feature.sharestudio.VideoExportAction
import com.quran.mobile.feature.sharestudio.VideoExportEvent
import com.quran.mobile.feature.translationview.TranslationHighlightTypes
import com.quran.mobile.feature.translationview.TranslationViewHost
import com.quran.mobile.feature.translationview.TranslationViewStyleSettings
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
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

  @Test
  fun translationVersionTrackingDetectsUpdatesAndClearsOnDelete() {
    val fileName = "quran.test.vupdate.db"
    val dbFile = ReelsTranslationCatalog.getDatabaseFile(context, fileName)
    dbFile.parentFile?.mkdirs()
    dbFile.delete()

    fun writeSampleTranslationDb(target: File, version: Int, text: String) {
      SQLiteDatabase.openOrCreateDatabase(target, null).use { db ->
        db.execSQL("CREATE TABLE verses (sura INTEGER, ayah INTEGER, text TEXT)")
        db.execSQL("CREATE TABLE properties (property TEXT, value TEXT)")
        db.execSQL("INSERT INTO properties VALUES ('version', '$version')")
        db.execSQL("INSERT INTO verses VALUES (1, 1, '$text')")
      }
    }

    try {
      writeSampleTranslationDb(dbFile, version = 5, text = "v5 translation text")
      assertThat(ReelsTranslationCatalog.isTranslationInstalled(context, fileName)).isTrue()
      assertThat(ReelsTranslationCatalog.getInstalledTranslationVersion(context, fileName)).isEqualTo(5)

      val itemV5 = ReelsTranslationItem(
        id = 901,
        displayName = "Test Translation",
        translator = "Tester",
        languageCode = "en",
        languageNative = "English",
        languageEnglish = "English",
        fileUrl = "https://example.com/$fileName.zip",
        fileName = fileName,
        currentVersion = 5,
        minimumVersion = 1,
        bundled = false
      )
      assertThat(ReelsTranslationCatalog.hasTranslationUpdate(context, itemV5)).isFalse()

      val itemV6 = itemV5.copy(currentVersion = 6)
      assertThat(ReelsTranslationCatalog.hasTranslationUpdate(context, itemV6)).isTrue()

      // Simulate atomic replacement from a downloaded zip carrying v6 database
      val tmpSrcDb = tempFolder.newFile("incoming.db")
      writeSampleTranslationDb(tmpSrcDb, version = 6, text = "v6 translation text")
      val zipFile = tempFolder.newFile("$fileName.zip")
      ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
        zos.putNextEntry(ZipEntry(fileName))
        zos.write(tmpSrcDb.readBytes())
        zos.closeEntry()
      }
      val replaced = ReelsTranslationCatalog.extractAndVerifyTranslationZip(
        zipFile = zipFile,
        destinationDir = ReelsTranslationCatalog.getDatabasesDir(context),
        expectedFileName = fileName
      )
      ReelsPreferences.setInstalledTranslationVersion(
        context,
        fileName,
        ReelsTranslationCatalog.readDatabaseVersion(replaced)
      )
      assertThat(ReelsTranslationCatalog.getInstalledTranslationVersion(context, fileName)).isEqualTo(6)
      assertThat(ReelsTranslationCatalog.hasTranslationUpdate(context, itemV6)).isFalse()

      assertThat(ReelsTranslationCatalog.deleteDownloadedTranslation(context, itemV6)).isTrue()
      assertThat(ReelsTranslationCatalog.getInstalledTranslationVersion(context, fileName)).isEqualTo(0)
    } finally {
      dbFile.delete()
      ReelsPreferences.clearInstalledTranslationVersion(context, fileName)
    }
  }

  @Test
  fun audioUpdaterReusesSharedFeatureAudioToPurgeStaleDbAndChangedMp3Only() {
    val qariDir = File(context.filesDir, "audio/test_qari").apply { mkdirs() }
    val dbFile = File(qariDir, "test_qari.db")
    val mp3Changed = File(qariDir, "001.mp3")
    val mp3Unchanged = File(qariDir, "002.mp3")
    val previewCacheDir = File(context.cacheDir, "preview_audio_test").apply { mkdirs() }
    val previewSlice = File(previewCacheDir, "q999_s1_a1.mp3").apply { writeText("slice") }

    try {
      SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { db ->
        db.execSQL("CREATE TABLE timings (sura INTEGER, ayah INTEGER, time REAL)")
        db.execSQL("CREATE TABLE properties (property TEXT, value TEXT)")
        db.execSQL("INSERT INTO properties VALUES ('version', '1')")
      }
      mp3Changed.writeBytes("old-corrupted-audio".toByteArray())
      mp3Unchanged.writeBytes("good-unchanged-audio".toByteArray())
      val matchingMd5 = MD5Calculator.calculateHash(mp3Unchanged)

      val qari = ShareStudioQari(
        id = 999,
        name = "Test Qari",
        url = "https://example.com/audio/%03d.mp3",
        localDirPath = qariDir.absolutePath + File.separator,
        isGapless = true,
        databaseName = "test_qari",
        databasePath = dbFile.absolutePath,
        gaplessDatabaseZipUrl = "https://example.com/test_qari.zip"
      )

      val json = """
        {
          "current_revision": 7,
          "updates": [
            {
              "path": "test_qari",
              "database_version": 2,
              "files": [
                { "filename": "001.mp3", "md5": "deadbeefdeadbeefdeadbeefdeadbeef" },
                { "filename": "002.mp3", "md5": "$matchingMd5" }
              ]
            }
          ]
        }
      """.trimIndent()

      val parsed = ReelsAudioUpdater.parseAudioUpdatesJson(json)
      assertThat(parsed).isNotNull()

      val result = ReelsAudioUpdater.applyAudioUpdates(
        context = context,
        updates = parsed!!,
        qaris = listOf(qari),
        previewAudioCacheDir = previewCacheDir
      )

      assertThat(result.checked).isTrue()
      assertThat(result.newRevision).isEqualTo(7)
      assertThat(result.removedDbCount).isEqualTo(1)
      assertThat(result.removedAudioFileCount).isEqualTo(1)
      assertThat(dbFile.exists()).isFalse()
      assertThat(mp3Changed.exists()).isFalse()
      assertThat(previewSlice.exists()).isFalse()
      assertThat(mp3Unchanged.exists()).isTrue()
      assertThat(ReelsPreferences.getAudioUpdateRevision(context)).isEqualTo(7)
    } finally {
      qariDir.deleteRecursively()
      previewCacheDir.deleteRecursively()
    }
  }

  @Test
  fun audioUpdateRevision_defaultsTo40AndHandlesSpaces403AccessDeniedGracefully() {
    assertThat(ReelsPreferences.getAudioUpdateRevision(context))
      .isEqualTo(ReelsPreferences.DEFAULT_AUDIO_UPDATE_REVISION)
    assertThat(ReelsPreferences.getAudioUpdateRevision(context)).isEqualTo(40)

    val requestedUrls = mutableListOf<String>()
    val client = OkHttpClient.Builder()
      .addInterceptor { chain ->
        val req = chain.request()
        requestedUrls.add(req.url.toString())
        Response.Builder()
          .request(req)
          .protocol(Protocol.HTTP_1_1)
          .code(403)
          .message("Forbidden")
          .body(
            "<Error><Code>AccessDenied</Code><BucketName>quran-files</BucketName></Error>"
              .toResponseBody("application/xml".toMediaType())
          )
          .build()
      }
      .build()

    val res = ReelsAudioUpdater.checkAndApplyUpdates(
      context = context,
      okHttpClient = client,
      qaris = emptyList(),
      forceCheck = true,
      nowMs = 123_456L,
      audioUpdatesBaseUrl = "https://example.com/data/api/audio_updates/"
    )

    assertThat(requestedUrls).containsExactly("https://example.com/data/api/audio_updates/audio_updates_v40.json")
    assertThat(res.checked).isTrue()
    assertThat(res.hasAnyUpdates).isFalse()
    assertThat(res.errorMessage).isNull()
    assertThat(res.newRevision).isEqualTo(40)
  }

  @Test
  fun dynamicQariCatalog_supportsUrlOverrideAddNewDisableDefaultChangeAndCacheReload() {
    DynamicQariCatalog.clearMemoryCacheForTesting()
    DynamicQariCatalog.resetFetchTimestampForTesting(context)
    File(context.filesDir, DynamicQariCatalog.CACHE_FILE_NAME).delete()
    val sp = context.getSharedPreferences(ReelsPreferences.PREFS_NAME, Context.MODE_PRIVATE)
    sp.edit().remove("default_qari_id").commit()

    try {
      val deps = (context as ReelsApplication).shareStudioDependencies
      val initialQaris = deps.getAvailableQaris()
      val khalidBuiltIn = initialQaris.first { it.id == 14 }
      assertThat(khalidBuiltIn.url)
        .isEqualTo("https://mirrors.quranicaudio.com/tvquran/khalid_jalil/%03d.mp3")

      val catalogJson = """
        {
          "version": 1,
          "defaultQariId": 9,
          "videoDefaultQariId": 23,
          "qaris": [
            {
              "id": 14,
              "targets": ["video"],
              "urlPattern": "https://quran-files.hisnulmuslimdua.com/data/audio/khalid_jalil/%03d.mp3",
              "databaseZipUrl": "https://quran-files.hisnulmuslimdua.com/data/databases/audio/khalid_jalil_v2.zip"
            },
            {
              "id": 7,
              "targets": ["video"],
              "urlPattern": "http://insecure.example.com/%03d.mp3",
              "perAyahBaseUrl": "https://quran-files.hisnulmuslimdua.com/data/audio/yasser_ayah/"
            },
            {
              "id": 5,
              "enabled": false,
              "targets": ["video"]
            },
            {
              "id": 23,
              "enabled": true,
              "targets": ["video"],
              "names": {
                "en": "Dynamic Word Sync Sheikh",
                "ar": "شيخ ديناميكي"
              },
              "urlPattern": "https://cdn.example.com/qdc/new_wbw/%d.mp3",
              "path": "new_wbw",
              "db": "new_wbw",
              "databaseZipUrl": "https://cdn.example.com/db/new_wbw.zip",
              "wordTimingSupport": true
            }
          ]
        }
      """.trimIndent()

      val client = OkHttpClient.Builder()
        .addInterceptor { chain ->
          Response.Builder()
            .request(chain.request())
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body(catalogJson.toResponseBody("application/json".toMediaType()))
            .build()
        }
        .build()

      assertThat(
        DynamicQariCatalog.fetchAndCache(
          context = context,
          okHttpClient = client,
          urlsOverride = listOf("https://example.com/data/api/qaris.json")
        )
      ).isTrue()

      val qaris = deps.getAvailableQaris()
      val khalid = qaris.first { it.id == 14 }
      assertThat(khalid.url)
        .isEqualTo("https://quran-files.hisnulmuslimdua.com/data/audio/khalid_jalil/%03d.mp3")
      assertThat(khalid.gaplessDatabaseZipUrl)
        .isEqualTo("https://quran-files.hisnulmuslimdua.com/data/databases/audio/khalid_jalil_v2.zip")

      // Disabled Qari id=5 is removed from the active list
      assertThat(qaris.none { it.id == 5 }).isTrue()

      // Brand-new dynamic Qari id=23 appears with timing zip + word sync support + dynamic default
      val added = qaris.first { it.id == 23 }
      assertThat(added.name).isEqualTo("Dynamic Word Sync Sheikh")
      assertThat(added.gaplessDatabaseZipUrl).isEqualTo("https://cdn.example.com/db/new_wbw.zip")
      assertThat(deps.supportsWordHighlight(23)).isTrue()
      assertThat(deps.getDefaultQariId()).isEqualTo(23)
      assertThat(ReelsPreferences.getDefaultQariId(context)).isEqualTo(23)

      // Explicit user selection preserved if enabled, but falls back cleanly if selected Qari disabled
      ReelsPreferences.setDefaultQariId(context, 14)
      assertThat(deps.getDefaultQariId()).isEqualTo(14)
      ReelsPreferences.setDefaultQariId(context, 5)
      assertThat(deps.getDefaultQariId()).isEqualTo(23)

      // Insecure http:// urlPattern was ignored while valid https:// perAyahBaseUrl applied
      val yasser = qaris.first { it.databaseName == "yasser_dussary" }
      assertThat(yasser.url).startsWith("https://download.quranicaudio.com/")
      assertThat(PreviewAudioResolver.resolvePerAyahBaseUrl(yasser))
        .isEqualTo("https://quran-files.hisnulmuslimdua.com/data/audio/yasser_ayah/")

      // Clearing memory cache still reloads persisted JSON catalog from disk
      DynamicQariCatalog.clearMemoryCacheForTesting()
      val reloaded = deps.getAvailableQaris()
      assertThat(reloaded.first { it.id == 14 }.url).isEqualTo(khalid.url)
      assertThat(reloaded.any { it.id == 23 }).isTrue()
    } finally {
      sp.edit().remove("default_qari_id").commit()
      File(context.filesDir, DynamicQariCatalog.CACHE_FILE_NAME).delete()
      DynamicQariCatalog.clearMemoryCacheForTesting()
      DynamicQariCatalog.resetFetchTimestampForTesting(context)
    }
  }

  @Test
  fun dynamicQariCatalog_replaceBaseListScopingAndTtlForceRefresh() {
    DynamicQariCatalog.clearMemoryCacheForTesting()
    DynamicQariCatalog.resetFetchTimestampForTesting(context)
    File(context.filesDir, DynamicQariCatalog.CACHE_FILE_NAME).delete()
    val sp = context.getSharedPreferences(ReelsPreferences.PREFS_NAME, Context.MODE_PRIVATE)
    sp.edit().remove("default_qari_id").commit()

    try {
      var requestCount = 0
      val catalogJson = """
        {
          "version": 1,
          "cacheTtlHours": 24,
          "replaceBaseList": true,
          "videoDefaultQariId": 14,
          "qaris": [
            {
              "id": 9,
              "targets": ["app"]
            },
            {
              "id": 14,
              "enabled": true,
              "targets": ["video"],
              "urlPattern": "https://mirrors.quranicaudio.com/tvquran/khalid_jalil/%03d.mp3"
            },
            {
              "id": 12,
              "enabled": true,
              "targets": ["video"]
            },
            {
              "id": 5,
              "enabled": false,
              "targets": ["video"]
            }
          ]
        }
      """.trimIndent()

      val client = OkHttpClient.Builder()
        .addInterceptor { chain ->
          requestCount++
          Response.Builder()
            .request(chain.request())
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body(catalogJson.toResponseBody("application/json".toMediaType()))
            .build()
        }
        .build()

      val t0 = 1_700_000_000_000L
      assertThat(
        DynamicQariCatalog.fetchAndCache(
          context = context,
          okHttpClient = client,
          forceRefresh = false,
          nowMs = t0,
          urlsOverride = listOf("https://example.com/data/api/qaris.json")
        )
      ).isTrue()
      assertThat(requestCount).isEqualTo(1)

      // Within 24h TTL, forceRefresh = false skips network cleanly.
      assertThat(
        DynamicQariCatalog.fetchAndCache(
          context = context,
          okHttpClient = client,
          forceRefresh = false,
          nowMs = t0 + 3_600_000L,
          urlsOverride = listOf("https://example.com/data/api/qaris.json")
        )
      ).isFalse()
      assertThat(requestCount).isEqualTo(1)

      // Manual forceRefresh = true bypasses TTL cooldown immediately.
      assertThat(
        DynamicQariCatalog.fetchAndCache(
          context = context,
          okHttpClient = client,
          forceRefresh = true,
          nowMs = t0 + 3_600_000L,
          urlsOverride = listOf("https://example.com/data/api/qaris.json")
        )
      ).isTrue()
      assertThat(requestCount).isEqualTo(2)

      // replaceBaseList=true exposes only enabled "video" entries (14, 12) and excludes app-only (9) & disabled (5).
      val deps = (context as ReelsApplication).shareStudioDependencies
      val availableIds = deps.getAvailableQaris().map { it.id }
      assertThat(availableIds).containsExactly(14, 12).inOrder()
      assertThat(deps.getDefaultQariId()).isEqualTo(14)
    } finally {
      sp.edit().remove("default_qari_id").commit()
      File(context.filesDir, DynamicQariCatalog.CACHE_FILE_NAME).delete()
      DynamicQariCatalog.clearMemoryCacheForTesting()
      DynamicQariCatalog.resetFetchTimestampForTesting(context)
    }
  }

  @Test
  fun remoteApis_honorCacheTtlHoursAndForceRefreshForTranslationsDailyVersesAndAudioUpdates() {
    ReelsApiCachePolicy.resetForTesting(context)
    val translationsCache = File(context.filesDir, "translations_reels_cache.json")
    val dailyVersesCache = File(context.filesDir, "daily_verses_cache.json")
    translationsCache.delete()
    dailyVersesCache.delete()
    val prevRev = ReelsPreferences.getAudioUpdateRevision(context)
    ReelsPreferences.setAudioUpdateRevision(context, ReelsPreferences.DEFAULT_AUDIO_UPDATE_REVISION)

    try {
      var translationRequests = 0
      val translationsJson = """
        {
          "version": 1,
          "cacheTtlHours": 2,
          "data": [
            {
              "id": 2,
              "displayName": "English (Sahih)",
              "translator": "Sahih",
              "languageCode": "en",
              "fileUrl": "https://example.com/quran.ensi.db.zip",
              "fileName": "quran.ensi.db",
              "currentVersion": 6
            }
          ]
        }
      """.trimIndent()
      val translationClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
          translationRequests++
          Response.Builder()
            .request(chain.request())
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body(translationsJson.toResponseBody("application/json".toMediaType()))
            .build()
        }
        .build()

      val t0 = 1_700_000_000_000L
      val trUrls = listOf("https://example.com/data/api/translations_reels.json")
      val firstTr = ReelsTranslationCatalog.fetchAndCacheCatalog(
        context = context,
        okHttpClient = translationClient,
        forceRefresh = false,
        nowMs = t0,
        urlsOverride = trUrls
      )
      assertThat(firstTr).hasSize(1)
      assertThat(translationRequests).isEqualTo(1)

      ReelsTranslationCatalog.fetchAndCacheCatalog(
        context = context,
        okHttpClient = translationClient,
        forceRefresh = false,
        nowMs = t0 + 3_600_000L,
        urlsOverride = trUrls
      )
      assertThat(translationRequests).isEqualTo(1)

      ReelsTranslationCatalog.fetchAndCacheCatalog(
        context = context,
        okHttpClient = translationClient,
        forceRefresh = false,
        nowMs = t0 + 2L * 3_600_000L + 1L,
        urlsOverride = trUrls
      )
      assertThat(translationRequests).isEqualTo(2)

      ReelsTranslationCatalog.fetchAndCacheCatalog(
        context = context,
        okHttpClient = translationClient,
        forceRefresh = true,
        nowMs = t0 + 2L * 3_600_000L + 2L,
        urlsOverride = trUrls
      )
      assertThat(translationRequests).isEqualTo(3)

      // daily_verses.json with cacheTtlHours = 3
      var dailyRequests = 0
      val dailyJson = """
        {
          "version": 2,
          "cacheTtlHours": 3,
          "verses": [
            { "sura": 1, "startAyah": 1, "endAyah": 7 }
          ]
        }
      """.trimIndent()
      val dailyClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
          dailyRequests++
          Response.Builder()
            .request(chain.request())
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body(dailyJson.toResponseBody("application/json".toMediaType()))
            .build()
        }
        .build()

      val dailyUrls = listOf("https://example.com/data/api/daily_verses.json")
      val feed1 = ReelsDailyVerseCatalog.fetchAndCacheFeed(
        context = context,
        okHttpClient = dailyClient,
        forceRefresh = false,
        nowMs = t0,
        urlsOverride = dailyUrls
      )
      assertThat(feed1.cacheTtlHours).isEqualTo(3)
      assertThat(dailyRequests).isEqualTo(1)

      ReelsDailyVerseCatalog.fetchAndCacheFeed(
        context = context,
        okHttpClient = dailyClient,
        forceRefresh = false,
        nowMs = t0 + 2L * 3_600_000L,
        urlsOverride = dailyUrls
      )
      assertThat(dailyRequests).isEqualTo(1)

      ReelsDailyVerseCatalog.fetchAndCacheFeed(
        context = context,
        okHttpClient = dailyClient,
        forceRefresh = false,
        nowMs = t0 + 3L * 3_600_000L + 1L,
        urlsOverride = dailyUrls
      )
      assertThat(dailyRequests).isEqualTo(2)

      // audio_updates_v*.json with cacheTtlHours = 2 (preserved across 404/403)
      var audioRequests = 0
      val audioClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
          audioRequests++
          val code = if (audioRequests == 1) 200 else 404
          val body = if (code == 200) {
            """{"current_revision":40,"cacheTtlHours":2,"updates":[]}"""
          } else {
            "Not Found"
          }
          Response.Builder()
            .request(chain.request())
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code == 200) "OK" else "Not Found")
            .body(body.toResponseBody("application/json".toMediaType()))
            .build()
        }
        .build()

      ReelsAudioUpdater.checkAndApplyUpdates(
        context = context,
        okHttpClient = audioClient,
        qaris = emptyList(),
        forceCheck = false,
        nowMs = t0,
        audioUpdatesBaseUrl = "https://example.com/data/api/audio_updates/"
      )
      assertThat(audioRequests).isEqualTo(1)

      ReelsAudioUpdater.checkAndApplyUpdates(
        context = context,
        okHttpClient = audioClient,
        qaris = emptyList(),
        forceCheck = false,
        nowMs = t0 + 3_600_000L,
        audioUpdatesBaseUrl = "https://example.com/data/api/audio_updates/"
      )
      assertThat(audioRequests).isEqualTo(1)

      // After 2h passes, fetches again (returns 404), and preserves the custom 2h TTL!
      ReelsAudioUpdater.checkAndApplyUpdates(
        context = context,
        okHttpClient = audioClient,
        qaris = emptyList(),
        forceCheck = false,
        nowMs = t0 + 2L * 3_600_000L + 1L,
        audioUpdatesBaseUrl = "https://example.com/data/api/audio_updates/"
      )
      assertThat(audioRequests).isEqualTo(2)
      assertThat(
        ReelsApiCachePolicy.effectiveTtlMs(
          context = context,
          apiKey = ReelsApiCachePolicy.KEY_AUDIO_UPDATES,
          maxHours = ReelsApiCachePolicy.MAX_AUDIO_UPDATES_TTL_HOURS
        )
      ).isEqualTo(2L * 3_600_000L)
    } finally {
      ReelsApiCachePolicy.resetForTesting(context)
      translationsCache.delete()
      dailyVersesCache.delete()
      ReelsPreferences.setAudioUpdateRevision(context, prevRev)
    }
  }

  @Test
  fun reelsAudioUpdater_debugFallbackAndSpaces403Handling() = runBlocking {
    val prevRev = ReelsPreferences.getAudioUpdateRevision(context)
    ReelsApiCachePolicy.resetForTesting(context)
    try {
      ReelsPreferences.setAudioUpdateRevision(context, 40)

      val requestedUrls = mutableListOf<String>()
      val fallbackClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
          val url = chain.request().url.toString()
          requestedUrls.add(url)
          if ("/data/api-test/" in url) {
            Response.Builder()
              .request(chain.request())
              .protocol(Protocol.HTTP_1_1)
              .code(404)
              .message("Not Found")
              .body("Not Found".toResponseBody("text/plain".toMediaType()))
              .build()
          } else {
            Response.Builder()
              .request(chain.request())
              .protocol(Protocol.HTTP_1_1)
              .code(200)
              .message("OK")
              .body(
                """{"current_revision":41,"cacheTtlHours":6,"updates":[]}"""
                  .toResponseBody("application/json".toMediaType())
              )
              .build()
          }
        }
        .build()

      val fallbackResult = ReelsAudioUpdater.checkAndApplyUpdates(
        context = context,
        okHttpClient = fallbackClient,
        qaris = emptyList(),
        forceCheck = true,
        nowMs = 1_700_000_000_000L
      )
      assertThat(fallbackResult.checked).isTrue()
      assertThat(fallbackResult.newRevision).isEqualTo(41)
      assertThat(requestedUrls.any { "/data/api-test/audio_updates/" in it }).isTrue()
      assertThat(requestedUrls.any { "/data/api/audio_updates/" in it }).isTrue()

      // Subsequent Spaces XML 403 (unpublished audio_updates_v41.json) completes cleanly & keeps 6h TTL.
      val spaces403Client = OkHttpClient.Builder()
        .addInterceptor { chain ->
          Response.Builder()
            .request(chain.request())
            .protocol(Protocol.HTTP_1_1)
            .code(403)
            .message("Forbidden")
            .body("<Error><Code>AccessDenied</Code></Error>".toResponseBody("application/xml".toMediaType()))
            .build()
        }
        .build()

      val missingResult = ReelsAudioUpdater.checkAndApplyUpdates(
        context = context,
        okHttpClient = spaces403Client,
        qaris = emptyList(),
        forceCheck = true,
        nowMs = 1_700_000_100_000L
      )
      assertThat(missingResult.checked).isTrue()
      assertThat(missingResult.errorMessage).isNull()
      assertThat(missingResult.newRevision).isEqualTo(41)
      assertThat(
        ReelsApiCachePolicy.effectiveTtlMs(
          context = context,
          apiKey = ReelsApiCachePolicy.KEY_AUDIO_UPDATES,
          maxHours = ReelsApiCachePolicy.MAX_AUDIO_UPDATES_TTL_HOURS
        )
      ).isEqualTo(6L * 3_600_000L)
    } finally {
      ReelsApiCachePolicy.resetForTesting(context)
      ReelsPreferences.setAudioUpdateRevision(context, prevRev)
    }
  }

  @Test
  fun translationCatalog_rejectsUnsafeFileNamesAndHttpUrls() {
    val json = """
      {
        "data": [
          {
            "id": 1,
            "displayName": "Valid",
            "translator": "T1",
            "languageCode": "en",
            "fileName": "quran.valid.db",
            "fileUrl": "https://cdn.example.com/quran.valid.db.zip"
          },
          {
            "id": 2,
            "displayName": "Traversal",
            "translator": "T2",
            "languageCode": "en",
            "fileName": "../../shared_prefs/reels_prefs.db",
            "fileUrl": "https://cdn.example.com/evil.zip"
          },
          {
            "id": 3,
            "displayName": "Subdir",
            "translator": "T3",
            "languageCode": "en",
            "fileName": "sub/quran.sub.db",
            "fileUrl": "https://cdn.example.com/sub.zip"
          },
          {
            "id": 4,
            "displayName": "Insecure",
            "translator": "T4",
            "languageCode": "en",
            "fileName": "quran.http.db",
            "fileUrl": "http://cdn.example.com/quran.http.db.zip"
          }
        ]
      }
    """.trimIndent()
    val parsed = ReelsTranslationCatalog.parseCatalogJson(json)
    assertThat(parsed.map { it.fileName }).containsExactly("quran.valid.db")

    val dummyZip = tempFolder.newFile("dummy.zip")
    val destDir = tempFolder.newFolder("dest")
    assertThrows(SecurityException::class.java) {
      ReelsTranslationCatalog.extractAndVerifyTranslationZip(dummyZip, destDir, "../../evil.db")
    }
  }

  @Test
  fun audioUpdater_releaseUrls_traversal_monotonicRev_andPreviewCachePruning() {
    assertThat(ReelsAudioUpdater.resolveCandidateBaseUrls(isDebug = false))
      .containsExactly("https://quran-files.hisnulmuslimdua.com/data/api/audio_updates/")
    assertThat(ReelsAudioUpdater.resolveCandidateBaseUrls(isDebug = true).first())
      .contains("/data/api-test/audio_updates/")

    val qariDir = tempFolder.newFolder("qari_preview_prune")
    val previewAudioDir = tempFolder.newFolder("preview_ayah_audio")
    val previewSlicesDir = tempFolder.newFolder("preview_ayah_slices")
    val prevRev = ReelsPreferences.getAudioUpdateRevision(context)
    ReelsApiCachePolicy.resetForTesting(context)
    try {
      val qari = ShareStudioQari(
        id = 77,
        name = "Test Qari",
        url = "https://cdn.example.com/%03d.mp3",
        localDirPath = qariDir.absolutePath,
        isGapless = true,
        databaseName = "test_db",
        databasePath = File(qariDir, "test_db.db").absolutePath,
        gaplessDatabaseZipUrl = "https://cdn.example.com/test_db.zip"
      )
      assertThat(ReelsAudioUpdater.resolveLocalAudioFile(qari, "../../etc/passwd")).isNull()
      assertThat(ReelsAudioUpdater.resolveLocalAudioFile(qari, "sub/001.mp3")).isNull()
      assertThat(ReelsAudioUpdater.resolveLocalAudioFile(qari, "001.mp3")).isNotNull()

      // Stale older revision must never downgrade persisted audio_update_revision.
      ReelsPreferences.setAudioUpdateRevision(context, 42)
      val olderManifestClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
          Response.Builder()
            .request(chain.request())
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body("""{"current_revision":39,"updates":[]}""".toResponseBody("application/json".toMediaType()))
            .build()
        }
        .build()
      val olderRes = ReelsAudioUpdater.checkAndApplyUpdates(
        context = context,
        okHttpClient = olderManifestClient,
        qaris = emptyList(),
        forceCheck = true,
        nowMs = 1_700_000_000_000L
      )
      assertThat(olderRes.checked).isTrue()
      assertThat(olderRes.newRevision).isEqualTo(42)
      assertThat(ReelsPreferences.getAudioUpdateRevision(context)).isEqualTo(42)

      // Preview-only qari updates prune both preview_ayah_audio and preview_ayah_slices.
      val qariAudioCache = File(previewAudioDir, "qari_77").apply { mkdirs() }
      val qariSlicesCache = File(previewSlicesDir, "qari_77").apply { mkdirs() }
      val surah1 = File(qariDir, "001.mp3").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
      val clip1 = File(qariAudioCache, "001001.mp3").apply { writeBytes(byteArrayOf(5, 6)) }
      val slice1 = File(qariSlicesCache, "001_001_003.slice.mp3").apply { writeBytes(byteArrayOf(7, 8)) }
      val clip2 = File(qariAudioCache, "002001.mp3").apply { writeBytes(byteArrayOf(9, 10)) }
      val updates = ReelsAudioUpdater.parseAudioUpdatesJson(
        """
          {
            "current_revision": 43,
            "updates": [
              {
                "path": "qari_preview_prune",
                "files": [{ "filename": "001.mp3", "md5": "00000000000000000000000000000000" }]
              }
            ]
          }
        """.trimIndent()
      )!!
      val res = ReelsAudioUpdater.applyAudioUpdates(
        context = context,
        updates = updates,
        qaris = listOf(qari),
        previewAudioCacheDir = previewAudioDir,
        previewSlicesCacheDir = previewSlicesDir
      )
      assertThat(res.removedAudioFileCount).isEqualTo(1)
      assertThat(surah1.exists()).isFalse()
      assertThat(clip1.exists()).isFalse()
      assertThat(slice1.exists()).isFalse()
      assertThat(clip2.exists()).isTrue()
    } finally {
      ReelsApiCachePolicy.resetForTesting(context)
      ReelsPreferences.setAudioUpdateRevision(context, prevRev)
    }
  }

  @Test
  fun dailyNotificationTriggerHandled_rejectsOlderTimestampsWithoutRewinding() {
    val day1 = 1_700_000_000_000L
    val day2 = 1_700_086_400_000L
    assertThat(ReelsPreferences.tryMarkDailyNotificationTriggerHandled(context, day2)).isTrue()
    assertThat(ReelsPreferences.tryMarkDailyNotificationTriggerHandled(context, day1)).isFalse()
    // Ensure older rejected trigger did not rewind lastHandled back to day1.
    assertThat(ReelsPreferences.tryMarkDailyNotificationTriggerHandled(context, day2)).isFalse()
  }

  @Test
  fun dailyVerseCatalog_populatesMemoryFeedAndResolvesBundledEntryDirectly() {
    val cacheFile = File(context.filesDir, "daily_verses_cache.json")
    cacheFile.delete()
    ReelsDailyVerseCatalog.clearMemoryFeedForTesting()
    assertThat(ReelsDailyVerseCatalog.peekMemoryFeed()).isNull()

    val bundled = ReelsDailyVerseCatalog.loadCachedOrBundledFeed(context)
    assertThat(ReelsDailyVerseCatalog.peekMemoryFeed()).isEqualTo(bundled)
    assertThat(bundled.verses.size).isAtLeast(100)

    val dec1 = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 1, 8, 0, 0) }
    val primary = ReelsDailyVerseCatalog.resolvePrimaryEntry(bundled, dec1)
    assertThat(primary.sura).isEqualTo(18)
    assertThat(primary.startAyah).isEqualTo(10)
    assertThat(primary.endAyah).isEqualTo(10)
  }

  @Test
  fun ensureDailyReminderScheduled_preservesPendingInexactAlarmWithinGraceWindow() {
    ReelsPreferences.setDailyNotificationTime(context, 8, 21)
    ReelsPreferences.setDailyNotificationEnabled(context, true)
    val beforeTarget = Calendar.getInstance().apply {
      set(2026, Calendar.DECEMBER, 1, 8, 15, 0)
      set(Calendar.MILLISECOND, 0)
    }
    ReelsDailyNotificationManager.scheduleDailyReminder(context, beforeTarget.timeInMillis)
    val expectedTriggerMs = ReelsPreferences.getDailyNotificationNextTriggerMs(context)

    // Opening the app 1 minute past target while Android holds an inexact window must NOT cancel it.
    ReelsDailyNotificationManager.ensureDailyReminderScheduled(
      context = context,
      nowMs = expectedTriggerMs + 60_000L
    )
    assertThat(ReelsPreferences.getDailyNotificationNextTriggerMs(context)).isEqualTo(expectedTriggerMs)

    // After the 75-minute grace window expires, ensureDailyReminderScheduled schedules the next day.
    val afterGraceMs = expectedTriggerMs + 76L * 60_000L
    ReelsDailyNotificationManager.ensureDailyReminderScheduled(
      context = context,
      nowMs = afterGraceMs
    )
    assertThat(ReelsPreferences.getDailyNotificationNextTriggerMs(context)).isGreaterThan(afterGraceMs)
  }

  @Test
  fun darkThemeStylePreference_defaultsObsidianAndResolvesDistinctPalettes() {
    assertThat(ReelsPreferences.getDarkThemeStyle(context))
      .isEqualTo(ReelsPreferences.DARK_STYLE_OBSIDIAN_EMERALD)

    val obsidian = resolveDarkReelsPalette(ReelsPreferences.DARK_STYLE_OBSIDIAN_EMERALD)
    val obsidianChrome = resolveReaderChromeColors(
      com.quran.mobile.feature.translationview.TranslationViewStyleSettings.THEME_NIGHT,
      ReelsPreferences.DARK_STYLE_OBSIDIAN_EMERALD
    )

    ReelsPreferences.setDarkThemeStyle(context, ReelsPreferences.DARK_STYLE_SMOKED_ESPRESSO)
    assertThat(ReelsPreferences.getDarkThemeStyle(context))
      .isEqualTo(ReelsPreferences.DARK_STYLE_SMOKED_ESPRESSO)

    val espresso = resolveDarkReelsPalette(ReelsPreferences.DARK_STYLE_SMOKED_ESPRESSO)
    val espressoChrome = resolveReaderChromeColors(
      com.quran.mobile.feature.translationview.TranslationViewStyleSettings.THEME_NIGHT,
      ReelsPreferences.DARK_STYLE_SMOKED_ESPRESSO
    )

    assertThat(obsidian.background).isNotEqualTo(espresso.background)
    assertThat(obsidian.cardSurface).isNotEqualTo(espresso.cardSurface)
    assertThat(obsidianChrome.canvasBg).isNotEqualTo(espressoChrome.canvasBg)
  }

  @Test
  fun surahNamesAreCleanAscii_andNormalizedSearchMatchesDiacriticsSpacingAndArabic() {
    val surahs = ReelsQuranRepository.loadSurahList(context)
    assertThat(surahs).hasSize(114)

    val byNumber = surahs.associateBy { it.number }
    assertThat(byNumber.getValue(1).name).isEqualTo("Al-Fatihah")
    assertThat(byNumber.getValue(3).name).isEqualTo("Ali-Imran")
    assertThat(byNumber.getValue(4).name).isEqualTo("An-Nisa")
    assertThat(byNumber.getValue(20).name).isEqualTo("Ta-Ha")
    assertThat(byNumber.getValue(36).name).isEqualTo("Ya-Sin")
    assertThat(byNumber.getValue(112).name).isEqualTo("Al-Ikhlas")
    assertThat(byNumber.getValue(114).name).isEqualTo("An-Nas")
    // Verify no Latin macrons/underdots remain in English display names
    assertThat(surahs.all { s -> s.name.all { it.code in 32..126 } }).isTrue()

    assertThat(ReelsQuranRepository.matchesSurahQuery(byNumber.getValue(1), "fatiha")).isTrue()
    assertThat(ReelsQuranRepository.matchesSurahQuery(byNumber.getValue(1), "Al-Fātiḥah")).isTrue()
    assertThat(ReelsQuranRepository.matchesSurahQuery(byNumber.getValue(3), "ali imran")).isTrue()
    assertThat(ReelsQuranRepository.matchesSurahQuery(byNumber.getValue(3), "imran")).isTrue()
    assertThat(ReelsQuranRepository.matchesSurahQuery(byNumber.getValue(4), "nisa")).isTrue()
    assertThat(ReelsQuranRepository.matchesSurahQuery(byNumber.getValue(20), "taha")).isTrue()
    assertThat(ReelsQuranRepository.matchesSurahQuery(byNumber.getValue(36), "yasin")).isTrue()
    assertThat(ReelsQuranRepository.matchesSurahQuery(byNumber.getValue(36), "36")).isTrue()
    assertThat(ReelsQuranRepository.matchesSurahQuery(byNumber.getValue(36), "يس")).isTrue()
    assertThat(ReelsQuranRepository.matchesSurahQuery(byNumber.getValue(36), "fatiha")).isFalse()
  }
}
