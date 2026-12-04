package com.hisnulmuslimdua.reels

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.compose.ui.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.quran.mobile.feature.sharestudio.ShareStudioQari
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@Config(application = ReelsApplication::class, sdk = [34])
@RunWith(RobolectricTestRunner::class)
class ReelsWordTimingTest {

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
  fun parseWordsCsv_parsesAndSortsValidSpans() {
    val parsed = ReelsWordTimingEngine.parseWordsCsv(
      "2:4570:5270, bad_token, 1:20:4550, 3:5270:6250, 4:6350:7920, :10:20"
    )
    assertThat(parsed).containsExactly(
      AyahWordTiming(1, 20L, 4550L),
      AyahWordTiming(2, 4570L, 5270L),
      AyahWordTiming(3, 5270L, 6250L),
      AyahWordTiming(4, 6350L, 7920L)
    ).inOrder()
  }

  @Test
  fun findActiveWordAtPosition_handlesBoundariesSmoothGapsAndOutOfBounds() {
    val timings = ReelsWordTimingEngine.parseWordsCsv(
      "1:3730:4130,2:4130:4530,3:4610:5330,4:5800:6500"
    )
    // Before word 1 starts (e.g. Basmallah pause)
    assertThat(ReelsWordTimingEngine.findActiveWordAtPosition(timings, 1500L)).isNull()
    // Inside word 1
    assertThat(ReelsWordTimingEngine.findActiveWordAtPosition(timings, 3800L)).isEqualTo(1)
    // Exact boundary between word 1 end (4130) and word 2 start (4130)
    assertThat(ReelsWordTimingEngine.findActiveWordAtPosition(timings, 4130L)).isEqualTo(2)
    // Tiny breathing gap between word 2 (4530) and word 3 (4610) = 80ms -> smooth hold on word 2
    assertThat(ReelsWordTimingEngine.findActiveWordAtPosition(timings, 4560L)).isEqualTo(2)
    // Larger pause between word 3 (5330) and word 4 (5800) = 470ms -> clears highlight
    assertThat(ReelsWordTimingEngine.findActiveWordAtPosition(timings, 5700L)).isNull()
    // Inside final word inclusive of endMs
    assertThat(ReelsWordTimingEngine.findActiveWordAtPosition(timings, 6500L)).isEqualTo(4)
    // Past end of ayah
    assertThat(ReelsWordTimingEngine.findActiveWordAtPosition(timings, 6600L)).isNull()
  }

  @Test
  fun bundledWordAlignmentMatchesAll6236UthmaniAyahsExactly() {
    val alignmentDb = ReelsQuranRepository.ensureDatabaseAssetExtracted(context, "word_alignment.db")
    val uthmaniDb = ReelsQuranRepository.ensureDatabaseAssetExtracted(context, "quran.ar.uthmani.v2.db")

    val alignDbConn = SQLiteDatabase.openDatabase(alignmentDb.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
    val uthmaniConn = SQLiteDatabase.openDatabase(uthmaniDb.absolutePath, null, SQLiteDatabase.OPEN_READONLY)

    var verifiedAyahs = 0
    try {
      for (sura in 1..114) {
        val alignForSurah = ReelsWordTimingEngine.loadSurahWordAlignmentFromFile(alignmentDb, sura)
        val ayahs = ReelsQuranRepository.loadSurahAyahs(context, sura)
        assertThat(ayahs).isNotEmpty()
        for (ayahItem in ayahs) {
          val alignMap = alignForSurah[ayahItem.ayah].orEmpty()
          assertThat(alignMap).isNotEmpty()
          val tokens = ReelsWordTimingEngine.tokenizeUthmaniGlyphWords(
            sura = sura,
            ayah = ayahItem.ayah,
            arabicText = ayahItem.arabicText
          )
          val maxGlyph = alignMap.values.flatten().maxOrNull() ?: 0
          assertThat(tokens.size)
            .isEqualTo(maxGlyph)

          val audioRanges = ReelsWordTimingEngine.buildAudioWordCharRanges(
            sura = sura,
            ayah = ayahItem.ayah,
            arabicText = ayahItem.arabicText,
            alignmentMap = alignMap
          )
          assertThat(audioRanges.keys).containsExactlyElementsIn(alignMap.keys)
          verifiedAyahs++
        }
      }
      assertThat(verifiedAyahs).isEqualTo(6236)
    } finally {
      alignDbConn.close()
      uthmaniConn.close()
    }
  }

  @Test
  fun multiGlyphAndMergedWordEdgeCasesMapExactSubstrings() {
    // Multi-glyph audio word 3 in 2:181 -> "بَعۡدَ مَا"
    val surah2Alignment = ReelsWordTimingEngine.loadSurahWordAlignment(context, 2)[181]!!
    val ayah2181 = ReelsQuranRepository.loadSurahAyahs(context, 2).first { it.ayah == 181 }.arabicText
    val map2181 = ReelsWordTimingEngine.buildAudioWordCharRanges(2, 181, ayah2181, surah2Alignment)
    val word3Text = map2181[3]!!.joinToString(" ") { ayah2181.substring(it.first, it.last + 1) }
    assertThat(word3Text).isEqualTo("بَعۡدَ مَا")

    // Merged token + leading Rub El Hizb mark in 41:47
    val surah41Alignment = ReelsWordTimingEngine.loadSurahWordAlignment(context, 41)[47]!!
    val ayah4147 = ReelsQuranRepository.loadSurahAyahs(context, 41).first { it.ayah == 47 }.arabicText
    val map4147 = ReelsWordTimingEngine.buildAudioWordCharRanges(41, 47, ayah4147, surah41Alignment)
    val word1Text = map4147[1]!!.joinToString("") { ayah4147.substring(it.first, it.last + 1) }
    val word25Text = map4147[25]!!.joinToString("") { ayah4147.substring(it.first, it.last + 1) }
    val word26Text = map4147[26]!!.joinToString("") { ayah4147.substring(it.first, it.last + 1) }
    assertThat(word1Text).doesNotContain("۞")
    assertThat(word25Text).isEqualTo("مَا")
    assertThat(word26Text).isEqualTo("مِنَّا")
  }

  @Test
  fun timingDatabaseInspectionHandlesSchemaV1AndV2Safely() {
    val v1Db = File(tempFolder.root, "husary_v1.db")
    SQLiteDatabase.openOrCreateDatabase(v1Db, null).use { db ->
      db.execSQL("CREATE TABLE timings (sura INTEGER, ayah INTEGER, time INTEGER)")
      db.execSQL("INSERT INTO timings VALUES (1, 1, 120)")
    }
    assertThat(ReelsWordTimingEngine.hasWordTimingsSupport(v1Db)).isFalse()
    assertThat(ReelsWordTimingEngine.loadSurahWordTimings(v1Db, 1)).isEmpty()

    val v2Db = File(tempFolder.root, "idrees_v2.db")
    SQLiteDatabase.openOrCreateDatabase(v2Db, null).use { db ->
      db.execSQL("CREATE TABLE timings (sura INTEGER, ayah INTEGER, time INTEGER, words TEXT)")
      db.execSQL("INSERT INTO timings VALUES (112, 1, 3730, '1:3730:4130,2:4130:4530,3:4610:5330,4:5330:6130')")
    }
    assertThat(ReelsWordTimingEngine.hasWordTimingsSupport(v2Db)).isTrue()
    val surah112 = ReelsWordTimingEngine.loadSurahWordTimings(v2Db, 112)
    assertThat(surah112[1]).hasSize(4)
    assertThat(ReelsWordTimingEngine.findActiveWordAtPosition(surah112[1]!!, 4700L)).isEqualTo(3)
  }

  @Test
  fun knownWordSyncQariBadgeCheckRecognizesIdreesAbkarWithoutDb() {
    val idrees = ShareStudioQari(
      id = 11,
      name = "Idrees Abkar",
      url = "https://example.com/idrees/%03d.mp3",
      localDirPath = tempFolder.newFolder("idrees").absolutePath,
      isGapless = true,
      databaseName = "idrees_abkar",
      databasePath = File(tempFolder.root, "missing_idrees.db").absolutePath,
      gaplessDatabaseZipUrl = "https://example.com/idrees.zip"
    )
    val husary = idrees.copy(id = 1, name = "Husary", databaseName = "husary")
    val nonGapless = idrees.copy(id = 20, name = "Ayah Qari", isGapless = false, databaseName = null)

    assertThat(ReelsWordTimingEngine.supportsWordSync(context, idrees)).isTrue()
    assertThat(ReelsWordTimingEngine.supportsWordSync(context, husary)).isFalse()
    assertThat(ReelsWordTimingEngine.supportsWordSync(context, nonGapless)).isFalse()
  }

  @Test
  fun buildWordHighlightedArabicText_appliesGoldHighlightAndFallbackCleanly() {
    val ayah1 = "قُلۡ هُوَ ٱللَّهُ أَحَدٌ"
    val alignMap = mapOf(1 to listOf(1), 2 to listOf(2), 3 to listOf(3), 4 to listOf(4))
    val ranges = ReelsWordTimingEngine.buildAudioWordCharRanges(112, 1, ayah1, alignMap)

    val activeRes = buildWordHighlightedArabicText(
      arabicText = ayah1,
      sura = 112,
      ayah = 1,
      wordCharRanges = ranges,
      activeWord = 2,
      hasWordTimings = true
    )
    assertThat(activeRes.annotatedText.text).isEqualTo("$ayah1\u00A0١")
    assertThat(activeRes.activeCharIndex).isEqualTo(ranges[2]!!.first().first)
    val hasGoldHighlightSpan = activeRes.annotatedText.spanStyles.any {
      it.item.color == Color(0xFFFFC107) &&
        it.item.background == Color.Unspecified &&
        it.start == ranges[2]!!.first().first &&
        it.end == ranges[2]!!.first().last + 1
    }
    assertThat(hasGoldHighlightSpan).isTrue()
    assertThat(
      activeRes.annotatedText.spanStyles.none {
        it.item.background != Color.Unspecified && it.item.background != Color.Transparent
      }
    ).isTrue()

    val fallbackRes = buildWordHighlightedArabicText(
      arabicText = ayah1,
      sura = 112,
      ayah = 1,
      wordCharRanges = emptyMap(),
      activeWord = 99,
      hasWordTimings = false
    )
    assertThat(fallbackRes.activeCharIndex).isNull()
    assertThat(fallbackRes.annotatedText.text).isEqualTo("$ayah1\u00A0١")
  }

  @Test
  fun videoModePreferencesRoundTripCleanly() {
    assertThat(ReelsPreferences.isVideoModeTranslationEnabled(context)).isTrue()
    ReelsPreferences.setVideoModeTranslationEnabled(context, false)
    assertThat(ReelsPreferences.isVideoModeTranslationEnabled(context)).isFalse()

    assertThat(ReelsPreferences.getVideoModeBackgroundId(context)).isNull()
    ReelsPreferences.setVideoModeBackgroundId(context, ReelsPreferences.VIDEO_MODE_BG_GRADIENT_ONLY)
    assertThat(ReelsPreferences.getVideoModeBackgroundId(context))
      .isEqualTo(ReelsPreferences.VIDEO_MODE_BG_GRADIENT_ONLY)

    assertThat(ReelsPreferences.isVideoModeImageMotionEnabled(context)).isTrue()
    ReelsPreferences.setVideoModeImageMotionEnabled(context, false)
    assertThat(ReelsPreferences.isVideoModeImageMotionEnabled(context)).isFalse()
  }

  @Test
  fun playbackMediaService_createsChannelAndHandlesActiveStateSafely() {
    val controller = org.robolectric.Robolectric.buildService(ReelsPlaybackMediaService::class.java)
    val service = controller.create().get()
    assertThat(service).isNotNull()
    val nm = context.getSystemService(android.app.NotificationManager::class.java)
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
      val channel = nm.getNotificationChannel(ReelsPlaybackMediaService.CHANNEL_ID)
      assertThat(channel).isNotNull()
      assertThat(channel.importance).isEqualTo(android.app.NotificationManager.IMPORTANCE_LOW)
    }
    val appPlayer = (context as ReelsApplication).reelsAudioPlayer
    assertThat(appPlayer).isNotNull()
    assertThat(appPlayer.state.value.isActive).isFalse()
    controller.destroy()
  }

  @Test
  fun parseWordsCsv_handlesFloatMillisAndStaleSchemaV1UpgradeCheck() {
    val parsed = ReelsWordTimingEngine.parseWordsCsv("1:5425.0:7908.6,2:7909:8500")
    assertThat(parsed).hasSize(2)
    assertThat(parsed[0]).isEqualTo(AyahWordTiming(wordNumber = 1, startMs = 5425L, endMs = 7909L))
    assertThat(parsed[1]).isEqualTo(AyahWordTiming(wordNumber = 2, startMs = 7909L, endMs = 8500L))

    val staleV1 = File(tempFolder.root, "minshawi_v1.db")
    SQLiteDatabase.openOrCreateDatabase(staleV1, null).use { db ->
      db.execSQL("CREATE TABLE timings (sura INTEGER, ayah INTEGER, time INTEGER)")
      db.execSQL("INSERT INTO timings VALUES (1, 1, 100)")
    }
    assertThat(ReelsWordTimingEngine.needsSchemaV2Upgrade(staleV1, "minshawi_murattal")).isTrue()
    assertThat(ReelsWordTimingEngine.needsSchemaV2Upgrade(staleV1, "abdullah_basfar")).isFalse()

    val qaris = (context as ReelsApplication).shareStudioDependencies.getAvailableQaris()
    assertThat(qaris.count { ReelsWordTimingEngine.supportsWordSync(context, it) }).isEqualTo(17)
    assertThat(qaris.any { it.id == 20 || it.databaseName == "ayman_suwaid" }).isFalse()

    val luhaidan = qaris.first { it.id == 21 }
    assertThat(luhaidan.name).isEqualTo("Muhammad Al-Luhaidan")
    assertThat(luhaidan.databaseName).isEqualTo("muhammad_al_luhaidan")
    assertThat(ReelsWordTimingEngine.supportsWordSync(context, luhaidan)).isTrue()

    val minshawiKids = qaris.first { it.id == 22 }
    assertThat(minshawiKids.name).isEqualTo("Minshawi Kids Repeat")
    assertThat(minshawiKids.databaseName).isEqualTo("minshawi_kids_repeat_wbw")
    assertThat(minshawiKids.url)
      .isEqualTo("https://download.quranicaudio.com/qdc/siddiq_minshawi/kids_repeat/%d.mp3")
    assertThat(ReelsWordTimingEngine.supportsWordSync(context, minshawiKids)).isTrue()
    assertThat(PreviewAudioResolver.resolvePerAyahBaseUrl(minshawiKids))
      .isEqualTo("https://everyayah.com/data/Minshawy_Teacher_128kbps/")

    val afasy = qaris.first { it.id == 8 }
    assertThat(afasy.databaseName).isEqualTo("mishari_alafasy_wbw")
    assertThat(afasy.url).isEqualTo("https://download.quranicaudio.com/qdc/mishari_al_afasy/murattal/%d.mp3")
    assertThat(afasy.gaplessDatabaseZipUrl)
      .isEqualTo("https://quran-files.hisnulmuslimdua.com/data/databases/audio/mishari_alafasy_wbw.zip")
  }

  @Test
  fun sanitizeQdcVerseSegments_fixesGlitchesAndPreservesKidsRepeatPasses() {
    // 112:2 leading start=0 (< timestamp_from=5475) + repeated kids pass
    val segs1122 = org.json.JSONArray("[[1,0,6673],[2,6673,7734],[1,7734,9000],[2,9000,9893],[3,9893]]")
    val cleaned1122 = ReelsWordTimingEngine.sanitizeQdcVerseSegments(segs1122, 5475L, 10118L)
    assertThat(cleaned1122).containsExactly(
      AyahWordTiming(1, 5475L, 6673L),
      AyahWordTiming(2, 6673L, 7734L),
      AyahWordTiming(1, 7734L, 9000L),
      AyahWordTiming(2, 9000L, 9893L)
    ).inOrder()
    // Highlights first pass then kids repeat pass
    assertThat(ReelsWordTimingEngine.findActiveWordAtPosition(cleaned1122, 6000L)).isEqualTo(1)
    assertThat(ReelsWordTimingEngine.findActiveWordAtPosition(cleaned1122, 7000L)).isEqualTo(2)
    assertThat(ReelsWordTimingEngine.findActiveWordAtPosition(cleaned1122, 8200L)).isEqualTo(1)
    assertThat(ReelsWordTimingEngine.findActiveWordAtPosition(cleaned1122, 9500L)).isEqualTo(2)

    // Reversed first segment (2:11) & trailing wraparound segment (2:15)
    val segsReversed = org.json.JSONArray("[[1,270852,249996],[2,249996,250842],[3,270850,249100]]")
    val cleanedReversed = ReelsWordTimingEngine.sanitizeQdcVerseSegments(segsReversed, 249072L, 270930L)
    assertThat(cleanedReversed).containsExactly(
      AyahWordTiming(1, 249072L, 249996L),
      AyahWordTiming(2, 249996L, 250842L),
      AyahWordTiming(3, 270850L, 270930L)
    ).inOrder()
  }

  @Test
  fun retiredQariId20FallsBackCleanlyToDefault() {
    ReelsPreferences.setDefaultQariId(context, 20)
    assertThat(ReelsPreferences.getDefaultQariId(context)).isEqualTo(ReelsPreferences.DEFAULT_QARI_ID)
    assertThat((context as ReelsApplication).shareStudioDependencies.getDefaultQariId())
      .isEqualTo(ReelsPreferences.DEFAULT_QARI_ID)
  }

  @Test
  fun timingDbFallbackInterceptor_fallsBackCleanlyOn403() {
    val fallbackUrls = mutableListOf<String>()
    val fallbackClient = OkHttpClient.Builder()
      .addInterceptor { chain ->
        val req = chain.request()
        fallbackUrls.add(req.url.toString())
        Response.Builder()
          .request(req)
          .protocol(Protocol.HTTP_1_1)
          .code(200)
          .message("OK")
          .body("fallback-zip-bytes".toResponseBody("application/zip".toMediaType()))
          .build()
      }
      .build()

    val primaryClient = OkHttpClient.Builder()
      .addInterceptor(
        ReelsWordTimingEngine.createTimingDbFallbackInterceptor(
          fallbackClient = fallbackClient,
          upstreamAudioDbPrefix = "https://files.quran.app/hafs/databases/audio/"
        )
      )
      .addInterceptor { chain ->
        Response.Builder()
          .request(chain.request())
          .protocol(Protocol.HTTP_1_1)
          .code(403)
          .message("Forbidden")
          .body("AccessDenied".toResponseBody("application/xml".toMediaType()))
          .build()
      }
      .build()

    val req = Request.Builder()
      .url("https://quran-files.hisnulmuslimdua.com/data/databases/audio/muhammad_al_luhaidan.zip")
      .build()
    primaryClient.newCall(req).execute().use { resp ->
      assertThat(resp.isSuccessful).isTrue()
      assertThat(resp.body?.string()).isEqualTo("fallback-zip-bytes")
    }
    assertThat(fallbackUrls).containsExactly(
      "https://files.quran.app/hafs/databases/audio/muhammad_al_luhaidan.zip"
    )
  }

  @Test
  fun queryGaplessAyahTimings_synthesizes999RowFromSchemaV2WordsWhenMissing() {
    val dbFile = tempFolder.newFile("yasser_missing_999.db")
    SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { db ->
      db.execSQL("""CREATE TABLE "timings" ("sura" INTEGER, "ayah" INTEGER, "time" REAL, "words" TEXT)""")
      db.execSQL("INSERT INTO timings VALUES (2, 285, 7155640, '27:7185269:7186600')")
      db.execSQL("INSERT INTO timings VALUES (2, 286, 7186730, '1:7186830:7187160,49:7241289:7247380')")
    }

    val deps = (context as ReelsApplication).shareStudioDependencies
    val rows = deps.queryGaplessAyahTimings(dbFile.absolutePath, 2)
    assertThat(rows).containsExactly(
      285 to 7_155_640L,
      286 to 7_186_730L,
      999 to 7_247_980L
    ).inOrder()
  }
}
