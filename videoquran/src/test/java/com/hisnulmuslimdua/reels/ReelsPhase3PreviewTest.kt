package com.hisnulmuslimdua.reels

import android.content.Context
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.quran.labs.androidquran.common.audio.DynamicQariCatalog
import com.quran.labs.androidquran.ui.translation.TranslationView
import com.quran.labs.androidquran.view.DividerView
import com.quran.mobile.feature.sharestudio.AyahCardBitmapRenderer
import com.quran.mobile.feature.sharestudio.AyahShareCardData
import com.quran.mobile.feature.sharestudio.RemoteAyahBackgroundItem
import com.quran.mobile.feature.sharestudio.ShareAyahImageActivity
import com.quran.mobile.feature.sharestudio.ShareStudioQari
import com.quran.mobile.feature.translationview.TranslationViewStyleSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Calendar
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReelsPhase3PreviewTest {

  @get:Rule
  val tempFolder = TemporaryFolder()

  private lateinit var context: Context

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    context.getSharedPreferences(ReelsPreferences.PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .clear()
      .commit()
    ReelsApiCachePolicy.resetForTesting(context)
    DynamicQariCatalog.clearMemoryCacheForTesting()
    DynamicQariCatalog.resetFetchTimestampForTesting(context)
  }

  @Test
  fun homeTabs_defaultIsQuran_andPreviewStringsAreCalm() {
    assertThat(ReelsHomeTab.entries.first()).isEqualTo(ReelsHomeTab.QURAN)
    assertThat(context.getString(R.string.reels_tab_quran)).isEqualTo("Quran")
    assertThat(context.getString(R.string.reels_tab_preview)).isEqualTo("For You")
    assertThat(context.getString(R.string.reels_tab_my_videos)).isEqualTo("My Videos")
    assertThat(context.getString(R.string.reels_preview_title)).isEqualTo("Studio Preview")
    assertThat(context.getString(R.string.reels_feed_topic_all)).isEqualTo("All")
    assertThat(context.getString(R.string.reels_audio_auto_curated)).isEqualTo("Auto")
  }

  @Test
  fun previewCatalog_loadsTopicsAndBackgroundIdsFromJson() {
    val surahs = ReelsQuranRepository.loadSurahList(context)
    val dailyFeed = ReelsDailyVerseCatalog.loadCachedOrBundledFeed(context)

    assertThat(dailyFeed.previewVerses).isNotEmpty()
    assertThat(dailyFeed.previewVerses.size).isAtLeast(100)
    assertThat(dailyFeed.verses.size).isAtLeast(90)
    assertThat(dailyFeed.previewVerses.first().sura).isEqualTo(113)
    assertThat(dailyFeed.previewVerses.first().backgroundId).isEqualTo("bg_vid_aurora_dawn")

    // Verify every single preview entry resolves non-empty Arabic & English text.
    dailyFeed.previewVerses.forEach { entry ->
      val card = ReelsQuranRepository.buildShareCardDataForRange(
        context = context,
        sura = entry.sura,
        startAyah = entry.startAyah,
        endAyah = entry.endAyah
      )
      assertThat(card.arabicText).isNotEmpty()
      assertThat(card.translationText).isNotEmpty()
    }

    ForYouTopic.entries.forEach { topic ->
      val feed = ForYouReelsCatalog.buildFeed(
        surahs = surahs,
        dailyVerseFeed = dailyFeed,
        topic = topic,
        shuffleSeed = 0
      )
      assertThat(feed).isNotEmpty()
      feed.forEach { item ->
        val maxAyah = surahs.first { it.number == item.sura }.ayahCount
        assertThat(item.startAyah).isAtLeast(1)
        assertThat(item.endAyah).isAtMost(maxAyah)
        assertThat(item.endAyah).isAtLeast(item.startAyah)
      }
    }

    assertThat(ForYouTopic.fromTag("short")).isEqualTo(ForYouTopic.SHORT_SURAHS)
    assertThat(ForYouTopic.fromTag("sabr")).isEqualTo(ForYouTopic.PATIENCE)
    assertThat(ForYouTopic.fromTag("rahmah")).isEqualTo(ForYouTopic.MERCY)
    assertThat(ForYouTopic.fromTag("prayer")).isEqualTo(ForYouTopic.DUA)
    assertThat(ForYouTopic.fromTag(null)).isEqualTo(ForYouTopic.CURATED)
  }

  @Test
  fun previewCatalog_cachedRemoteJsonWithoutPreview_inheritsBundledPreviewEntries() {
    val cacheFile = File(context.filesDir, "daily_verses_cache.json")
    try {
      cacheFile.writeText(
        """
        {
          "version": 1,
          "pinned": { "sura": 2, "startAyah": 255, "endAyah": 255 },
          "verses": [ { "sura": 94, "startAyah": 5, "endAyah": 6 } ]
        }
        """.trimIndent()
      )
      val feed = ReelsDailyVerseCatalog.loadCachedOrBundledFeed(context)
      assertThat(feed.pinned?.sura).isEqualTo(2)
      assertThat(feed.previewVerses).isNotEmpty()
      val surahs = ReelsQuranRepository.loadSurahList(context)
      val curated = ForYouReelsCatalog.buildFeed(surahs, feed, ForYouTopic.CURATED)
      assertThat(curated.first().sura).isEqualTo(2)
      assertThat(curated.first().startAyah).isEqualTo(255)
    } finally {
      cacheFile.delete()
    }
  }

  @Test
  fun previewCatalog_shuffleChangesOrderDeterministically() {
    val surahs = ReelsQuranRepository.loadSurahList(context)
    val dailyFeed = ReelsDailyVerseCatalog.loadCachedOrBundledFeed(context)
    val ordered = ForYouReelsCatalog.buildFeed(surahs, dailyFeed, ForYouTopic.CURATED, shuffleSeed = 0)
    val shuffledA = ForYouReelsCatalog.buildFeed(surahs, dailyFeed, ForYouTopic.CURATED, shuffleSeed = 42)
    val shuffledB = ForYouReelsCatalog.buildFeed(surahs, dailyFeed, ForYouTopic.CURATED, shuffleSeed = 42)

    assertThat(ForYouReelsCatalog.nextSessionShuffleSeed()).isGreaterThan(0)
    assertThat(shuffledA).isEqualTo(shuffledB)
    assertThat(shuffledA.map { it.sura to it.startAyah })
      .isNotEqualTo(ordered.map { it.sura to it.startAyah })

    // Tiered shuffle keeps pinned first and keeps curated preview entries at the top ahead of extra verses
    val previewCount = dailyFeed.previewVerses.distinctBy { it.sura to it.startAyah to it.endAyah }.size
    val shuffledTopTierKeys = shuffledA.take(previewCount).map { "${it.sura}:${it.startAyah}-${it.endAyah}" }.toSet()
    val orderedPreviewKeys = ordered.take(previewCount).map { "${it.sura}:${it.startAyah}-${it.endAyah}" }.toSet()
    assertThat(shuffledTopTierKeys).isEqualTo(orderedPreviewKeys)

    val withPinned = dailyFeed.copy(pinned = ReelsDailyVerseEntry(sura = 2, startAyah = 255, endAyah = 255))
    val pinnedShuffled = ForYouReelsCatalog.buildFeed(surahs, withPinned, ForYouTopic.CURATED, shuffleSeed = 99)
    assertThat(pinnedShuffled.first().sura).isEqualTo(2)
    assertThat(pinnedShuffled.first().startAyah).isEqualTo(255)
  }

  @Test
  fun pickBackground_honorsPreferredIdAndPrioritizesCachedVideos() {
    val items = listOf(
      RemoteAyahBackgroundItem(id = "photo1", name = "Photo", nameKn = null, thumbnailUrl = "t1", imageUrl = "i1"),
      RemoteAyahBackgroundItem(id = "vid1", name = "Vid1", nameKn = null, thumbnailUrl = "t2", videoUrl = "v1"),
      RemoteAyahBackgroundItem(id = "vid2", name = "Vid2", nameKn = null, thumbnailUrl = "t3", videoUrl = "v2")
    )

    val pickedFirst = ForYouReelsCatalog.pickBackgroundForIndex(0, items, setOf("vid2"))
    val pickedSecond = ForYouReelsCatalog.pickBackgroundForIndex(1, items, setOf("vid2"))
    val pickedWrapped = ForYouReelsCatalog.pickBackgroundForIndex(2, items, setOf("vid2"))
    val pickedExplicit = ForYouReelsCatalog.pickBackgroundForIndex(0, items, setOf("vid2"), preferredBackgroundId = "vid1")
    val pickedMissingPreferred = ForYouReelsCatalog.pickBackgroundForIndex(0, items, setOf("vid2"), preferredBackgroundId = "missing_id")

    assertThat(pickedFirst?.id).isEqualTo("vid2")
    assertThat(pickedSecond?.id).isEqualTo("vid1")
    assertThat(pickedWrapped?.id).isEqualTo("vid2")
    assertThat(pickedExplicit?.id).isEqualTo("vid1")
    assertThat(pickedMissingPreferred?.id).isEqualTo("vid2")
    assertThat(ForYouReelsCatalog.pickBackgroundForIndex(0, emptyList(), emptySet(), preferredBackgroundId = "vid1")).isNull()
  }

  @Test
  fun previewAudioResolver_prefersGaplessByteRangeFirstForGaplessQarisAndAttachesPerAyahFallback() {
    val cacheRoot = tempFolder.newFolder("cache")
    val qari = ShareStudioQari(
      id = 8,
      name = "Mishari Rashid Al-Afasy",
      url = "https://download.quranicaudio.com/quran/mishaari_raashid_al_3afaasee/%03d.mp3",
      localDirPath = tempFolder.newFolder("qari_empty").absolutePath,
      isGapless = true,
      databaseName = "mishari_alafasy",
      databasePath = File(cacheRoot, "missing.db").absolutePath,
      gaplessDatabaseZipUrl = "https://example.com/mishari.zip"
    )

    val source = PreviewAudioResolver.resolveSource(cacheRoot, qari, sura = 79, startAyah = 37, endAyah = 39)
    assertThat(source).isInstanceOf(PreviewAudioSource.PartialRangeGapless::class.java)
    val partial = source as PreviewAudioSource.PartialRangeGapless
    assertThat(partial.mp3Url)
      .isEqualTo("https://download.quranicaudio.com/quran/mishaari_raashid_al_3afaasee/079.mp3")
    val clips = partial.perAyahFallback
    assertThat(clips).isNotNull()
    assertThat(clips!!.ayahUrls).containsExactly(
      37 to "https://everyayah.com/data/Alafasy_128kbps/079037.mp3",
      38 to "https://everyayah.com/data/Alafasy_128kbps/079038.mp3",
      39 to "https://everyayah.com/data/Alafasy_128kbps/079039.mp3"
    ).inOrder()
    assertThat(clips.basmalaUrl).isNull()

    val nonGaplessQari = ShareStudioQari(
      id = 20,
      name = "Gapped Qari",
      url = "https://everyayah.com/data/Alafasy_128kbps/%03d%03d.mp3",
      localDirPath = tempFolder.newFolder("qari_gapped").absolutePath,
      isGapless = false,
      databaseName = null,
      databasePath = null,
      gaplessDatabaseZipUrl = null
    )
    val directPerAyah = PreviewAudioResolver.resolveSource(cacheRoot, nonGaplessQari, sura = 79, startAyah = 37, endAyah = 39)
    assertThat(directPerAyah).isInstanceOf(PreviewAudioSource.PerAyahClips::class.java)
  }

  @Test
  fun previewAudioResolver_includesBismillahInShuraymPerAyahFallbackAtSuraStartExceptFatihahAndTawbah() {
    val cacheRoot = tempFolder.newFolder("cache_basmala")
    val shuraym = ShareStudioQari(
      id = 4,
      name = "Saood Ash-Shuraym",
      url = "https://download.quranicaudio.com/quran/sa3ood_al-shuraym/%03d.mp3",
      localDirPath = tempFolder.newFolder("qari_shuraym").absolutePath,
      isGapless = true,
      databaseName = "shuraym",
      databasePath = File(cacheRoot, "missing_shuraym.db").absolutePath,
      gaplessDatabaseZipUrl = "https://example.com/shuraym.zip"
    )

    val surah113 = (PreviewAudioResolver.resolveSource(cacheRoot, shuraym, sura = 113, startAyah = 1, endAyah = 2)
      as PreviewAudioSource.PartialRangeGapless).perAyahFallback!!
    assertThat(surah113.basmalaUrl).isEqualTo("https://everyayah.com/data/Saood_ash-Shuraym_128kbps/001001.mp3")
    val clips113 = PreviewAudioResolver.buildPlayableClips(surah113)
    assertThat(clips113.map { Triple(it.displayAyah, it.cacheFileName, it.isOptionalBasmala) }).containsExactly(
      Triple(1, "001001.mp3", true),
      Triple(1, "113001.mp3", false),
      Triple(2, "113002.mp3", false)
    ).inOrder()

    val fatihah = (PreviewAudioResolver.resolveSource(cacheRoot, shuraym, sura = 1, startAyah = 1, endAyah = 2)
      as PreviewAudioSource.PartialRangeGapless).perAyahFallback!!
    assertThat(fatihah.basmalaUrl).isNull()

    val tawbah = (PreviewAudioResolver.resolveSource(cacheRoot, shuraym, sura = 9, startAyah = 1, endAyah = 2)
      as PreviewAudioSource.PartialRangeGapless).perAyahFallback!!
    assertThat(tawbah.basmalaUrl).isNull()

    val midSurah = (PreviewAudioResolver.resolveSource(cacheRoot, shuraym, sura = 113, startAyah = 2, endAyah = 3)
      as PreviewAudioSource.PartialRangeGapless).perAyahFallback!!
    assertThat(midSurah.basmalaUrl).isNull()
  }

  @Test
  fun previewAudioResolver_usesLocalFileOnlyWhenAlreadyCachedOnDisk() {
    val cacheRoot = tempFolder.newFolder("cache")
    val qariDir = tempFolder.newFolder("qari_local")
    val surahMp3 = File(qariDir, "002.mp3").apply { writeBytes(ByteArray(32_768) { 1 }) }
    val dbFile = tempFolder.newFile("mishari.db").apply { writeBytes(ByteArray(4096) { 2 }) }

    val qari = ShareStudioQari(
      id = 8,
      name = "Alafasy",
      url = "https://download.quranicaudio.com/quran/mishaari_raashid_al_3afaasee/",
      localDirPath = qariDir.absolutePath,
      isGapless = true,
      databaseName = "mishari_alafasy",
      databasePath = dbFile.absolutePath,
      gaplessDatabaseZipUrl = null
    )

    val source = PreviewAudioResolver.resolveSource(cacheRoot, qari, sura = 2, startAyah = 255, endAyah = 255)
    assertThat(source).isInstanceOf(PreviewAudioSource.LocalGaplessRange::class.java)
    assertThat((source as PreviewAudioSource.LocalGaplessRange).surahFile).isEqualTo(surahMp3)
  }

  @Test
  fun previewAudioResolver_unmappedGaplessUsesLightweightHttp206SlicePlan() {
    val cacheRoot = tempFolder.newFolder("cache")
    val idrees = ShareStudioQari(
      id = 11,
      name = "Idrees Abkar",
      url = "https://download.quranicaudio.com/quran/idrees_abkar/%03d.mp3",
      localDirPath = tempFolder.newFolder("qari_idrees").absolutePath,
      isGapless = true,
      databaseName = "idrees_abkar",
      databasePath = File(cacheRoot, "idrees.db").absolutePath,
      gaplessDatabaseZipUrl = "https://example.com/idrees.zip"
    )

    val source = PreviewAudioResolver.resolveSource(cacheRoot, idrees, sura = 2, startAyah = 255, endAyah = 255)
    assertThat(source).isInstanceOf(PreviewAudioSource.PartialRangeGapless::class.java)
    assertThat((source as PreviewAudioSource.PartialRangeGapless).mp3Url)
      .isEqualTo("https://download.quranicaudio.com/quran/idrees_abkar/002.mp3")

    // Verify MPEG header detection and partial slice calculation on ~112 MB gapless surah
    val fakeStream = ByteArray(1024)
    fakeStream[0] = 'I'.code.toByte()
    fakeStream[1] = 'D'.code.toByte()
    fakeStream[2] = '3'.code.toByte()
    fakeStream[8] = 0x01 // sync-safe size (1 << 7) = 128 -> id3End = 138
    val frame1 = 138
    val frame2 = 138 + 417 // MPEG-1 Layer 3 128kbps @ 44100Hz = 417 bytes
    for (offset in listOf(frame1, frame2)) {
      fakeStream[offset] = 0xFF.toByte()
      fakeStream[offset + 1] = 0xFB.toByte()
      fakeStream[offset + 2] = 0x90.toByte()
      fakeStream[offset + 3] = 0x00.toByte()
    }

    val headInfo = PreviewAudioResolver.inspectMpegStreamHead(fakeStream)
    assertThat(headInfo).isNotNull()
    assertThat(headInfo!!.id3EndOffset).isEqualTo(138)
    assertThat(headInfo.bitrateKbps).isEqualTo(128)
    assertThat(headInfo.sampleRateHz).isEqualTo(44100)
    assertThat(PreviewAudioResolver.snapToFirstMpegFrame(fakeStream)).isEqualTo(frame1)
    assertThat(PreviewAudioResolver.parseContentRangeTotalLength("bytes 0-65535/112554532"))
      .isEqualTo(112_554_532L)

    // For a 45-second Ayat al-Kursi inside a ~7034s (~112.5 MB) surah, range must stay < 1 MB!
    val plan = PreviewAudioResolver.computeCbrSlicePlan(
      totalContentLength = 112_554_532L,
      id3EndOffset = 138L,
      bitrateKbps = 128,
      surahTotalMs = 7_034_000L,
      targetStartMs = 6_200_000L,
      targetEndMs = 6_245_000L
    )
    assertThat(plan).isNotNull()
    val bytesToFetch = plan!!.rangeEndByteInclusive - plan.rangeStartByte
    assertThat(bytesToFetch).isLessThan(1_000_000L)
    assertThat(plan.rangeStartByte).isAtLeast(138L)
    assertThat(plan.rangeEndByteInclusive).isLessThan(112_554_532L)
  }

  @Test
  fun parseGaplessRangeCues_andTrimCacheDir_behaveAccurately() {
    val raw = listOf(1 to 4_000L, 2 to 9_500L, 3 to 15_000L, 999 to 22_000L)
    val cues = PreviewAudioResolver.parseGaplessRangeCues(raw, startAyah = 2, endAyah = 3, sura = 113)
    assertThat(cues).containsExactly(
      PreviewAyahTimingCue(ayah = 2, startMs = 9_500L, endMs = 15_000L),
      PreviewAyahTimingCue(ayah = 3, startMs = 15_000L, endMs = 22_000L)
    ).inOrder()

    // Sura start (except Al-Fatihah 1 and At-Tawbah 9) includes opening Bismillah at 0L / ayah=0 row
    val start113 = PreviewAudioResolver.parseGaplessRangeCues(raw, startAyah = 1, endAyah = 2, sura = 113)
    assertThat(start113.first()).isEqualTo(PreviewAyahTimingCue(ayah = 1, startMs = 0L, endMs = 9_500L))
    val startWithZeroRow = PreviewAudioResolver.parseGaplessRangeCues(listOf(0 to 250L) + raw, startAyah = 1, endAyah = 2, sura = 113)
    assertThat(startWithZeroRow.first()).isEqualTo(PreviewAyahTimingCue(ayah = 1, startMs = 250L, endMs = 9_500L))
    val startFatihah = PreviewAudioResolver.parseGaplessRangeCues(listOf(0 to 0L) + raw, startAyah = 1, endAyah = 2, sura = 1)
    assertThat(startFatihah.first()).isEqualTo(PreviewAyahTimingCue(ayah = 1, startMs = 4_000L, endMs = 9_500L))
    val startTawbah = PreviewAudioResolver.parseGaplessRangeCues(raw, startAyah = 1, endAyah = 2, sura = 9)
    assertThat(startTawbah.first()).isEqualTo(PreviewAyahTimingCue(ayah = 1, startMs = 4_000L, endMs = 9_500L))

    val cacheDir = tempFolder.newFolder("lru")
    val oldFile = File(cacheDir, "old.mp3").apply {
      writeBytes(ByteArray(2048))
      setLastModified(1000L)
    }
    val newFile = File(cacheDir, "new.mp3").apply {
      writeBytes(ByteArray(2048))
      setLastModified(9000L)
    }
    PreviewAudioResolver.trimCacheDir(cacheDir, maxBytes = 2500L)
    assertThat(oldFile.exists()).isFalse()
    assertThat(newFile.exists()).isTrue()
  }

  @Test
  fun shareIntentExtras_andInfiniteRepeat_roundTripCleanly() {
    val card = AyahShareCardData(
      referenceText = "Al-Ikhlas 112:1",
      arabicText = "قُلْ هُوَ اللَّهُ أَحَدٌ",
      translationText = "Say, He is Allah, [who is] One.",
      startSura = 112,
      startAyah = 1,
      endSura = 112,
      endAyah = 1
    )
    val intent = ShareAyahImageActivity.createIntent(
      context = context,
      data = card,
      isVideoMode = true,
      initialQariId = 8,
      initialBackgroundId = "bg_calm_01"
    )
    assertThat(intent.getIntExtra("extra_initial_qari_id", -1)).isEqualTo(8)
    assertThat(intent.getStringExtra("extra_initial_background_id")).isEqualTo("bg_calm_01")

    val testScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    val player = ReelsAudioPlayer(context, testScope)
    player.setInfiniteRepeat(true)
    assertThat(player.state.value.repeatCount).isLessThan(0)
    player.setInfiniteRepeat(false)
    assertThat(player.state.value.repeatCount).isEqualTo(0)
    player.stop(notify = false)
    testScope.cancel()
  }

  @Test
  fun quickExportSegmentBuilders_constructPerAyahAndSlicedSegmentsAccurately() {
    val clip1 = tempFolder.newFile("079037.mp3")
    val clip2 = tempFolder.newFile("079038.mp3")
    val perAyahSeg = PreviewAudioResolver.buildPerAyahExportSegment(
      qariName = "Alafasy",
      sura = 79,
      clipFiles = listOf(37 to clip1, 38 to clip2),
      durationProvider = { f -> if (f == clip1) 3_200L else 4_100L }
    )
    assertThat(perAyahSeg).isNotNull()
    assertThat(perAyahSeg!!.parts).hasSize(2)
    assertThat(perAyahSeg.ayahCues).hasSize(2)
    assertThat(perAyahSeg.ayahCues[0].relativeStartMs).isEqualTo(0L)
    assertThat(perAyahSeg.ayahCues[0].relativeEndMs).isEqualTo(3_200L)
    assertThat(perAyahSeg.ayahCues[0].partIndex).isEqualTo(0)
    assertThat(perAyahSeg.ayahCues[1].relativeStartMs).isEqualTo(3_200L)
    assertThat(perAyahSeg.ayahCues[1].relativeEndMs).isEqualTo(7_300L)
    assertThat(perAyahSeg.ayahCues[1].partIndex).isEqualTo(1)

    val sliceFile = tempFolder.newFile("002_255_255.slice.mp3")
    val sliceSeg = PreviewAudioResolver.buildGaplessExportSegment(
      qariName = "Az-Zahrani",
      sura = 2,
      audioFile = sliceFile,
      cues = listOf(PreviewAyahTimingCue(ayah = 255, startMs = 102_500L, endMs = 148_000L)),
      sliceStartMs = 100_000L
    )
    assertThat(sliceSeg).isNotNull()
    assertThat(sliceSeg!!.startMs).isEqualTo(2_500L)
    assertThat(sliceSeg.endMs).isEqualTo(48_000L)
    assertThat(sliceSeg.ayahCues.single().relativeStartMs).isEqualTo(0L)
    assertThat(sliceSeg.ayahCues.single().relativeEndMs).isEqualTo(45_500L)

    val dummyUri = android.net.Uri.parse("content://com.quran.video.fileprovider/shared/test.mp4")
    val quickShareIntent = buildQuickShareVideoIntent(dummyUri)
    assertThat(quickShareIntent.type).isEqualTo("video/mp4")
    assertThat(quickShareIntent.hasExtra(android.content.Intent.EXTRA_TEXT)).isFalse()
    assertThat(quickShareIntent.getStringExtra(android.content.Intent.EXTRA_TEXT)).isNull()
  }

  @Test
  fun autoNextPreference_defaultsOn_andUpdatesControllerState() {
    assertThat(ReelsPreferences.isPreviewAutoNextEnabled(context)).isTrue()

    ReelsPreferences.setPreviewAutoNextEnabled(context, false)
    assertThat(ReelsPreferences.isPreviewAutoNextEnabled(context)).isFalse()

    ReelsPreferences.setPreviewAutoNextEnabled(context, true)
    assertThat(ReelsPreferences.isPreviewAutoNextEnabled(context)).isTrue()

    val deps = ReelsShareStudioDependencies(context, okhttp3.OkHttpClient())
    val controller = PreviewAudioController(context, deps)
    assertThat(controller.state.value.isAutoNext).isTrue()
    controller.setAutoNextEnabled(false)
    assertThat(controller.state.value.isAutoNext).isFalse()
    controller.setAutoNextEnabled(true)
    assertThat(controller.state.value.isAutoNext).isTrue()
    controller.stopAndRelease()
  }

  @Test
  fun previewAudioResolver_neverFallsBackToEveryAyahWhenLocalSurahExists() {
    val cacheRoot = tempFolder.newFolder("cache_downloaded")
    val qariDir = tempFolder.newFolder("qari_downloaded_shuraym")
    val surahMp3 = File(qariDir, "112.mp3").apply { writeBytes(ByteArray(12_288) { 7 }) }

    // 1) Local surah MP3 present + timing DB cached in preview_timing_dbs -> LocalGaplessRange (never EveryAyah)
    val cachedTimingDb = File(cacheRoot, "preview_timing_dbs/qari_10.db").apply {
      parentFile?.mkdirs()
      writeBytes(ByteArray(8_192) { 3 })
    }
    val shuraymWithCachedDb = ShareStudioQari(
      id = 10,
      name = "Sa'ud ash-Shuraym",
      url = "https://download.quranicaudio.com/quran/sa3ood_al-shuraym/",
      localDirPath = qariDir.absolutePath,
      isGapless = true,
      databaseName = "shuraym",
      databasePath = File(qariDir, "shuraym.db").absolutePath,
      gaplessDatabaseZipUrl = "https://android.quran.com/data/databases/audio/shuraym.zip"
    )
    val fromCachedDb = PreviewAudioResolver.resolveSource(cacheRoot, shuraymWithCachedDb, sura = 112, startAyah = 1, endAyah = 2)
    assertThat(fromCachedDb).isInstanceOf(PreviewAudioSource.LocalGaplessRange::class.java)
    val localCachedSource = fromCachedDb as PreviewAudioSource.LocalGaplessRange
    assertThat(localCachedSource.surahFile).isEqualTo(surahMp3)
    assertThat(localCachedSource.dbPath).isEqualTo(cachedTimingDb.absolutePath)

    // 2) Local surah MP3 present even before timing DB is unzipped -> still LocalGaplessRange (unzips DB, never EveryAyah)
    cachedTimingDb.delete()
    val beforeDbExtracted = PreviewAudioResolver.resolveSource(cacheRoot, shuraymWithCachedDb, sura = 112, startAyah = 1, endAyah = 2)
    assertThat(beforeDbExtracted).isInstanceOf(PreviewAudioSource.LocalGaplessRange::class.java)
    val pendingDbSource = beforeDbExtracted as PreviewAudioSource.LocalGaplessRange
    assertThat(pendingDbSource.surahFile).isEqualTo(surahMp3)
    assertThat(pendingDbSource.dbPath).isNull()
    assertThat(pendingDbSource.gaplessDbZipUrl).isEqualTo("https://android.quran.com/data/databases/audio/shuraym.zip")

    // 3) Local surah MP3 absent -> PartialRangeGapless carries perAyahFallback with localDirPath; non-gapless uses PerAyahClips directly
    val emptyQariDir = tempFolder.newFolder("qari_empty_per_ayah")
    val withoutSurah = shuraymWithCachedDb.copy(localDirPath = emptyQariDir.absolutePath)
    val gaplessPrimary = PreviewAudioResolver.resolveSource(cacheRoot, withoutSurah, sura = 112, startAyah = 1, endAyah = 2)
    assertThat(gaplessPrimary).isInstanceOf(PreviewAudioSource.PartialRangeGapless::class.java)
    assertThat((gaplessPrimary as PreviewAudioSource.PartialRangeGapless).perAyahFallback?.localDirPath)
      .isEqualTo(emptyQariDir.absolutePath)

    val gappedOnly = withoutSurah.copy(isGapless = false, databaseName = null, databasePath = null, gaplessDatabaseZipUrl = null)
    val perAyahDirect = PreviewAudioResolver.resolveSource(cacheRoot, gappedOnly, sura = 112, startAyah = 1, endAyah = 2)
    assertThat(perAyahDirect).isInstanceOf(PreviewAudioSource.PerAyahClips::class.java)
    assertThat((perAyahDirect as PreviewAudioSource.PerAyahClips).localDirPath).isEqualTo(emptyQariDir.absolutePath)
  }

  @Test
  fun previewAudioResolver_detectsVbrXingHeaderAndVaryingBitratesSafelyForCbrSlicing() {
    val cbrStream = ByteArray(1024)
    val f1 = 0
    val f2 = 417 // 128 kbps @ 44100 Hz
    for (offset in listOf(f1, f2)) {
      cbrStream[offset] = 0xFF.toByte()
      cbrStream[offset + 1] = 0xFB.toByte()
      cbrStream[offset + 2] = 0x90.toByte() // 128 kbps
      cbrStream[offset + 3] = 0x00.toByte()
    }
    val cbrInfo = PreviewAudioResolver.inspectMpegStreamHead(cbrStream)!!
    assertThat(cbrInfo.hasXingOrVbriHeader).isFalse()
    assertThat(cbrInfo.isConsistentCbrFrames).isTrue()
    assertThat(
      PreviewAudioResolver.isSafeForCbrByteSlice(
        totalContentLength = 1_600_000L,
        headInfo = cbrInfo,
        surahTotalMs = 100_000L,
        targetStartMs = 45_000L
      )
    ).isTrue()

    // Inject "Xing" VBR tag inside first frame
    val vbrStream = cbrStream.copyOf()
    vbrStream[36] = 'X'.code.toByte()
    vbrStream[37] = 'i'.code.toByte()
    vbrStream[38] = 'n'.code.toByte()
    vbrStream[39] = 'g'.code.toByte()
    val vbrInfo = PreviewAudioResolver.inspectMpegStreamHead(vbrStream)!!
    assertThat(vbrInfo.hasXingOrVbriHeader).isTrue()
    assertThat(
      PreviewAudioResolver.isSafeForCbrByteSlice(
        totalContentLength = 1_600_000L,
        headInfo = vbrInfo,
        surahTotalMs = 100_000L,
        targetStartMs = 45_000L
      )
    ).isFalse()
  }

  @Test
  fun previewAudioResolver_supportsMpeg2Layer3AndSkipsMetadataFrameBitrate() {
    // MPEG-2 Layer III: 22050 Hz, 64 kbps -> frameSize = (72 * 64000) / 22050 = 208 bytes
    val mpeg2Buffer = ByteArray(1024)
    val startOffset = 64
    for (frameIdx in 0..2) {
      val off = startOffset + frameIdx * 208
      mpeg2Buffer[off] = 0xFF.toByte()
      mpeg2Buffer[off + 1] = 0xF3.toByte()
      mpeg2Buffer[off + 2] = 0x80.toByte()
      mpeg2Buffer[off + 3] = 0x00.toByte()
    }
    assertThat(PreviewAudioResolver.snapToFirstMpegFrame(mpeg2Buffer)).isEqualTo(startOffset)
    val mpeg2Info = PreviewAudioResolver.inspectMpegStreamHead(mpeg2Buffer)
    assertThat(mpeg2Info).isNotNull()
    assertThat(mpeg2Info!!.sampleRateHz).isEqualTo(22050)
    assertThat(mpeg2Info.bitrateKbps).isEqualTo(64)
    assertThat(mpeg2Info.hasXingOrVbriHeader).isFalse()
    assertThat(mpeg2Info.isConsistentCbrFrames).isTrue()

    // Metadata "Info" frame (LAME CBR header) at 64 kbps followed by 128 kbps audio frames
    // (QDC Shuraym/Sudais/Alafasy/Hani CBR pattern): safe for CBR byte slicing with firstFrameOffset past frame 0
    val infoStream = ByteArray(1400)
    infoStream[0] = 0xFF.toByte()
    infoStream[1] = 0xFB.toByte()
    infoStream[2] = 0x50.toByte() // 64 kbps @ 44100 Hz (208 bytes)
    infoStream[3] = 0x00.toByte()
    infoStream[36] = 'I'.code.toByte()
    infoStream[37] = 'n'.code.toByte()
    infoStream[38] = 'f'.code.toByte()
    infoStream[39] = 'o'.code.toByte()
    for (off in listOf(208, 208 + 417)) {
      infoStream[off] = 0xFF.toByte()
      infoStream[off + 1] = 0xFB.toByte()
      infoStream[off + 2] = 0x90.toByte() // 128 kbps @ 44100 Hz (417 bytes)
      infoStream[off + 3] = 0x00.toByte()
    }
    val infoMeta = PreviewAudioResolver.inspectMpegStreamHead(infoStream)!!
    assertThat(infoMeta.hasXingOrVbriHeader).isFalse()
    assertThat(infoMeta.firstFrameOffset).isEqualTo(208)
    assertThat(infoMeta.bitrateKbps).isEqualTo(128)
    assertThat(
      PreviewAudioResolver.isSafeForCbrByteSlice(
        totalContentLength = 1_600_000L,
        headInfo = infoMeta,
        surahTotalMs = 100_000L,
        targetStartMs = 45_000L
      )
    ).isTrue()

    // Metadata "VBRI" VBR header must still be rejected for CBR byte slicing
    val vbriStream = infoStream.copyOf()
    vbriStream[36] = 'V'.code.toByte()
    vbriStream[37] = 'B'.code.toByte()
    vbriStream[38] = 'R'.code.toByte()
    vbriStream[39] = 'I'.code.toByte()
    val vbriMeta = PreviewAudioResolver.inspectMpegStreamHead(vbriStream)!!
    assertThat(vbriMeta.hasXingOrVbriHeader).isTrue()
    assertThat(
      PreviewAudioResolver.isSafeForCbrByteSlice(
        totalContentLength = 1_600_000L,
        headInfo = vbriMeta,
        surahTotalMs = 100_000L,
        targetStartMs = 45_000L
      )
    ).isFalse()
  }

  @Test
  fun previewAudioResolver_handlesVariableBitrateMissingEndSentinelAndEveryAyahFallbacks() {
    // Mixed 128 kbps + 160 kbps chunk (VBR without Xing header) must be rejected
    val vbrChunk = ByteArray(1024)
    vbrChunk[0] = 0xFF.toByte()
    vbrChunk[1] = 0xFB.toByte()
    vbrChunk[2] = 0x90.toByte() // 128 kbps (417 bytes)
    vbrChunk[417] = 0xFF.toByte()
    vbrChunk[418] = 0xFB.toByte()
    vbrChunk[419] = 0xA0.toByte() // 160 kbps
    assertThat(PreviewAudioResolver.hasConsistentCbrBitrate(vbrChunk, 0, expectedBitrateKbps = 128)).isFalse()

    // Pure CBR surah missing ayah=999 end row (actual 180s = 2,880,000B, last ayah start = 140s)
    val cbrHead = PreviewMpegHeadInfo(
      id3EndOffset = 0,
      bitrateKbps = 128,
      sampleRateHz = 44100,
      firstFrameOffset = 0,
      hasXingOrVbriHeader = false,
      isConsistentCbrFrames = true
    )
    assertThat(
      PreviewAudioResolver.isSafeForCbrByteSlice(
        totalContentLength = 2_880_000L,
        headInfo = cbrHead,
        surahTotalMs = 140_000L,
        targetStartMs = 100_000L,
        hasExactSurahDuration = false
      )
    ).isTrue()
    val exactPlan = PreviewAudioResolver.computeCbrSlicePlan(
      totalContentLength = 2_880_000L,
      id3EndOffset = 0L,
      bitrateKbps = 128,
      surahTotalMs = 140_000L,
      targetStartMs = 100_000L,
      targetEndMs = 110_000L,
      hasExactSurahDuration = false
    )!!
    assertThat(exactPlan.rangeStartByte).isEqualTo(97_500L * 16_000L / 1000L)
    assertThat(exactPlan.rangeEndByteInclusive).isEqualTo(112_500L * 16_000L / 1000L)

    // Newly mapped EveryAyah fallbacks (and ensure Nabil ar-Rifa'i is not mismatched to Hani Rifai)
    val abdulBaset = ShareStudioQari(13, "AbdulBaset", "https://download.quranicaudio.com/quran/abdul_basit_murattal/", "", true, "abdulbaset", null, null)
    val hani = ShareStudioQari(15, "Hani ar-Rifa'i", "https://download.quranicaudio.com/quran/hani_ar-rifai/", "", true, "hani_rifai_wbw", null, null)
    val shatri = ShareStudioQari(12, "Abu Bakr Ash-Shatri", "https://download.quranicaudio.com/quran/abu_bakr_ash-shaatree/", "", true, "shatri", null, null)
    val nabil = ShareStudioQari(16, "Nabil ar-Rifa'i", "https://download.quranicaudio.com/quran/nabil_ar-rifai/", "", true, "nabil_rifa3i", null, null)
    assertThat(PreviewAudioResolver.resolvePerAyahBaseUrl(abdulBaset)).contains("Abdul_Basit_Murattal_192kbps")
    assertThat(PreviewAudioResolver.resolvePerAyahBaseUrl(hani)).contains("Hani_Rifai_192kbps")
    assertThat(PreviewAudioResolver.resolvePerAyahBaseUrl(shatri)).contains("Abu_Bakr_Ash-Shaatree_128kbps")
    assertThat(PreviewAudioResolver.resolvePerAyahBaseUrl(nabil)).isNull()
  }

  @Test
  fun audioStorageManager_inspectsFormatsAndDeletesSurahAndQariCleanly() {
    val gaplessDir = tempFolder.newFolder("audio_mgr_gapless")
    val gappedDir = tempFolder.newFolder("audio_mgr_gapped")
    val surah112 = File(gaplessDir, "112.mp3").apply { writeBytes(ByteArray(12_000) { 1 }) }
    val dbFile = File(gaplessDir, "zahrani.db").apply { writeBytes(ByteArray(8_192) { 2 }) }
    for (ayah in 1..4) {
      File(gappedDir, "11200$ayah.mp3").writeBytes(ByteArray(4_096) { 3 })
    }

    val surahs = listOf(
      ReelsSurahInfo(number = 1, name = "Al-Fatihah", meaningName = "The Opening", ayahCount = 7, isMakki = true),
      ReelsSurahInfo(number = 112, name = "Al-Ikhlas", meaningName = "The Sincerity", ayahCount = 4, isMakki = true)
    )
    val gaplessQari = ShareStudioQari(
      id = 9,
      name = "Az-Zahrani",
      url = "https://download.quranicaudio.com/quran/abdulaziz_zahrani/%03d.mp3",
      localDirPath = gaplessDir.absolutePath,
      isGapless = true,
      databaseName = "zahrani",
      databasePath = dbFile.absolutePath,
      gaplessDatabaseZipUrl = null
    )
    val gappedQari = ShareStudioQari(
      id = 21,
      name = "Per-Ayah Qari",
      url = "https://everyayah.com/data/Alafasy_128kbps/%03d%03d.mp3",
      localDirPath = gappedDir.absolutePath,
      isGapless = false,
      databaseName = null,
      databasePath = null,
      gaplessDatabaseZipUrl = null
    )

    assertThat(ReelsAudioStorage.formatStorageSize(512L)).isEqualTo("512 B")
    assertThat(ReelsAudioStorage.formatStorageSize(20_480L)).isEqualTo("20 KB")
    assertThat(ReelsAudioStorage.formatStorageSize(2L * 1024L * 1024L)).isEqualTo("2.0 MB")

    val inventories = ReelsAudioStorage.inspectAllQaris(listOf(gaplessQari, gappedQari), surahs)
    val gaplessInv = inventories.first { it.qari.id == 9 }
    val gappedInv = inventories.first { it.qari.id == 21 }
    assertThat(gaplessInv.downloadedSurahBytes.keys).containsExactly(112)
    assertThat(gaplessInv.totalBytes).isEqualTo(12_000L + 8_192L)
    assertThat(gappedInv.downloadedSurahBytes.keys).containsExactly(112)

    ReelsAudioStorage.deleteSurah(context, gaplessQari, 112)
    assertThat(surah112.exists()).isFalse()
    assertThat(ReelsAudioStorage.inspectQariInventory(gaplessQari, surahs).downloadedSurahBytes).isEmpty()

    ReelsAudioStorage.deleteAllForQari(context, gappedQari)
    assertThat(ReelsAudioStorage.inspectQariInventory(gappedQari, surahs).totalBytes).isEqualTo(0L)
  }

  @Test
  fun shareStudioDepsReflectsAppThemePreference() {
    val deps = ReelsShareStudioDependencies(context, okhttp3.OkHttpClient())
    ReelsPreferences.setAppThemeMode(context, ReelsPreferences.APP_THEME_DARK, syncReadingTheme = false)
    assertThat(deps.isDarkTheme(context)).isTrue()

    ReelsPreferences.setAppThemeMode(context, ReelsPreferences.APP_THEME_LIGHT, syncReadingTheme = false)
    assertThat(deps.isDarkTheme(context)).isFalse()

    ReelsPreferences.setAppThemeMode(context, ReelsPreferences.APP_THEME_SYSTEM, syncReadingTheme = false)
  }

  @Test
  fun previewTranslationPreferenceDefaultsTrueAndTogglesCleanly() {
    assertThat(ReelsPreferences.isPreviewTranslationEnabled(context)).isTrue()

    ReelsPreferences.setPreviewTranslationEnabled(context, false)
    assertThat(ReelsPreferences.isPreviewTranslationEnabled(context)).isFalse()

    ReelsPreferences.setPreviewTranslationEnabled(context, true)
    assertThat(ReelsPreferences.isPreviewTranslationEnabled(context)).isTrue()
  }

  @Test
  fun previewAudioProgressStartsZeroAndFootnoteMarkersStripCleanly() {
    val controller = PreviewAudioController(
      context = context,
      deps = ReelsShareStudioDependencies(context, okhttp3.OkHttpClient())
    )
    assertThat(controller.playbackProgress.value).isEqualTo(0f)
    controller.stopAndRelease()
    assertThat(controller.playbackProgress.value).isEqualTo(0f)

    val cleaned = AyahCardBitmapRenderer.stripFootnoteMarkers(
      "Indeed, your Lord knows [1] that you stand almost two-thirds [12] of the night."
    )
    assertThat(cleaned).doesNotContain("[1]")
    assertThat(cleaned).doesNotContain("[12]")
    assertThat(cleaned).contains("Indeed, your Lord knows that you stand almost two-thirds of the night.")
  }

  @Test
  fun curatedJsonQari_populatesAllSectionsAndParsesPinnedZeroId() {
    val bundled = ReelsDailyVerseCatalog.loadCachedOrBundledFeed(context)
    val availableQaris = ReelsShareStudioDependencies(context, okhttp3.OkHttpClient()).getAvailableQaris()
    val validIds = availableQaris.map { it.id }.toSet()

    assertThat(bundled.fridayEntry?.qariId).isIn(validIds)
    assertThat(bundled.previewVerses.all { it.qariId in validIds }).isTrue()
    assertThat(bundled.verses.all { it.qariId in validIds }).isTrue()
    assertThat(bundled.previewVerses.mapNotNull { it.qariId }.toSet().size).isAtLeast(6)
    assertThat(bundled.verses.mapNotNull { it.qariId }.toSet().size).isAtLeast(6)

    val parsedWithPinnedZero = ReelsDailyVerseCatalog.parseFeedJson(
      """
      {
        "version": 2,
        "pinned": { "sura": 2, "startAyah": 255, "endAyah": 255, "qariId": 0 },
        "verses": [ { "sura": 94, "startAyah": 5, "endAyah": 6, "qariId": 7 } ]
      }
      """.trimIndent()
    )!!
    assertThat(parsedWithPinnedZero.pinned?.qariId).isEqualTo(0)
    assertThat(parsedWithPinnedZero.verses.first().qariId).isEqualTo(7)
  }

  private fun testQari(
    id: Int,
    name: String,
    isGapless: Boolean = true,
    databaseName: String? = "qari_$id"
  ) = ShareStudioQari(
    id = id,
    name = name,
    url = if (isGapless) "https://example.com/$id/%03d.mp3" else "https://example.com/$id/%03d%03d.mp3",
    localDirPath = tempFolder.newFolder("qari_dir_$id").absolutePath,
    isGapless = isGapless,
    databaseName = databaseName,
    databasePath = if (isGapless && databaseName != null) {
      File(tempFolder.root, "missing_${id}_$databaseName.db").absolutePath
    } else {
      null
    },
    gaplessDatabaseZipUrl = if (isGapless && databaseName != null) {
      "https://example.com/$databaseName.zip"
    } else {
      null
    }
  )

  @Test
  fun previewQariPreferenceAndSelection_supportsAutoCuratedOverrideAndReset() {
    assertThat(ReelsPreferences.getPreviewQariOverrideId(context)).isNull()

    val qaris = listOf(
      testQari(id = 0, name = "Minshawi"),
      testQari(id = 7, name = "Dussary"),
      testQari(id = 8, name = "Alafasy"),
      testQari(id = 9, name = "Az-Zahrani")
    )

    // Auto mode (override == null): entry qari wins over default, unknown/missing falls back to default
    assertThat(
      ForYouReelsCatalog.pickQariForEntry(qaris, overrideQariId = null, entryQariId = 7, defaultQariId = 9)?.id
    ).isEqualTo(7)
    assertThat(
      ForYouReelsCatalog.pickQariForEntry(qaris, overrideQariId = null, entryQariId = 999, defaultQariId = 9)?.id
    ).isEqualTo(9)
    assertThat(
      ForYouReelsCatalog.pickQariForEntry(qaris, overrideQariId = null, entryQariId = null, defaultQariId = 9)?.id
    ).isEqualTo(9)

    // Manual override (including id = 0) wins over curated entry qari
    ReelsPreferences.setPreviewQariOverrideId(context, 0)
    assertThat(ReelsPreferences.getPreviewQariOverrideId(context)).isEqualTo(0)
    assertThat(
      ForYouReelsCatalog.pickQariForEntry(
        qaris,
        overrideQariId = ReelsPreferences.getPreviewQariOverrideId(context),
        entryQariId = 7,
        defaultQariId = 9
      )?.id
    ).isEqualTo(0)

    // Selecting Auto (Curated) clears override back to null
    ReelsPreferences.setPreviewQariOverrideId(context, null)
    assertThat(ReelsPreferences.getPreviewQariOverrideId(context)).isNull()
  }

  @Test
  fun upcomingTimingPrefetch_selectsOnlyBoundedUpcomingAutoQaris() = runBlocking {
    val qaris = listOf(
      testQari(id = 1, name = "Husary"),
      testQari(id = 7, name = "Dussary"),
      testQari(id = 8, name = "Alafasy"),
      testQari(id = 9, name = "Az-Zahrani"),
      testQari(id = 10, name = "Qatami"),
      testQari(id = 20, name = "Gapped", isGapless = false, databaseName = null)
    )
    val entries = listOf(
      ForYouReelEntry(113, 1, 5, ForYouTopic.SHORT_SURAHS, 0, qariId = 1),
      ForYouReelEntry(39, 62, 62, ForYouTopic.MERCY, 1, qariId = 8),
      ForYouReelEntry(73, 20, 20, ForYouTopic.DUA, 2, qariId = 8), // duplicate qari within window
      ForYouReelEntry(98, 8, 8, ForYouTopic.MERCY, 3, qariId = 7),
      ForYouReelEntry(94, 5, 6, ForYouTopic.PATIENCE, 4, qariId = 10) // outside offsets 1..3
    )

    val prefetched = ForYouReelsCatalog.collectUpcomingQarisForPrefetch(
      settledPage = 0,
      virtualPageCount = entries.size,
      entries = entries,
      availableQaris = qaris,
      overrideQariId = null,
      defaultQariId = 9
    )
    assertThat(prefetched.map { it.id }).containsExactly(8, 7).inOrder()

    // When manually overridden to one Qari, curated timing DB prefetching is skipped
    val skippedWhenOverridden = ForYouReelsCatalog.collectUpcomingQarisForPrefetch(
      settledPage = 0,
      virtualPageCount = entries.size,
      entries = entries,
      availableQaris = qaris,
      overrideQariId = 9,
      defaultQariId = 9
    )
    assertThat(skippedWhenOverridden).isEmpty()

    // Prefetch controller helper treats cached DB as ready and skips non-gapless Qaris
    val cacheDir = File(context.cacheDir, "preview_timing_dbs").apply { mkdirs() }
    val fakeDb = File(cacheDir, "qari_8.db").apply { writeBytes(ByteArray(8_192) { 3 }) }
    try {
      val controller = PreviewAudioController(
        context = context,
        deps = ReelsShareStudioDependencies(context, okhttp3.OkHttpClient())
      )
      assertThat(controller.prefetchTimingDatabase(qaris.first { it.id == 8 })).isTrue()
      assertThat(controller.prefetchTimingDatabase(qaris.first { it.id == 20 })).isFalse()
      controller.stopAndRelease()
    } finally {
      fakeDb.delete()
    }
  }

  @Test
  fun legacyCachedFeedWithoutQariIds_backfillsBundledCuratedQarisUntilRemoteUpdates() {
    val cacheFile = File(context.filesDir, "daily_verses_cache.json")
    try {
      cacheFile.writeText(
        """
        {
          "version": 2,
          "schedule": { "friday": { "sura": 18, "startAyah": 10, "endAyah": 10, "tag": "friday" } },
          "preview": [ { "sura": 24, "startAyah": 35, "endAyah": 35, "tag": "short" } ],
          "verses": [ { "sura": 94, "startAyah": 5, "endAyah": 6 } ]
        }
        """.trimIndent()
      )
      val backfilled = ReelsDailyVerseCatalog.loadCachedOrBundledFeed(context)
      assertThat(backfilled.fridayEntry?.qariId).isEqualTo(8)
      assertThat(backfilled.previewVerses.first().qariId).isEqualTo(1)

      // Remote feed that already uses qariId remains authoritative (does not backfill un-tagged items)
      cacheFile.writeText(
        """
        {
          "version": 2,
          "schedule": { "friday": { "sura": 18, "startAyah": 10, "endAyah": 10, "tag": "friday", "qariId": 9 } },
          "preview": [ { "sura": 24, "startAyah": 35, "endAyah": 35, "tag": "short" } ],
          "verses": [ { "sura": 94, "startAyah": 5, "endAyah": 6 } ]
        }
        """.trimIndent()
      )
      val authoritative = ReelsDailyVerseCatalog.loadCachedOrBundledFeed(context)
      assertThat(authoritative.fridayEntry?.qariId).isEqualTo(9)
      assertThat(authoritative.previewVerses.first().qariId).isNull()
    } finally {
      cacheFile.delete()
    }
  }

  @Test
  fun previewAudioController_perAyahSelectionAndWindowToggle_clearsBufferingCleanly() {
    val controller = PreviewAudioController(
      context = context,
      deps = ReelsShareStudioDependencies(context, okhttp3.OkHttpClient())
    )
    val qari = ShareStudioQari(
      id = 6,
      name = "Saad Al-Ghamdi",
      url = "https://everyayah.com/data/Ghamadi_40kbps/",
      localDirPath = "",
      isGapless = false,
      databaseName = null,
      databasePath = null,
      gaplessDatabaseZipUrl = null
    )
    val cacheDir = File(context.cacheDir, "preview_ayah_audio/qari_6").apply { mkdirs() }
    val cachedClip = File(cacheDir, "021107.mp3").apply { writeBytes(ByteArray(2048) { 0x55 }) }
    try {
      controller.setAutoNextEnabled(false)
      controller.playSelection(
        key = "reel_21_107",
        qari = qari,
        sura = 21,
        startAyah = 107,
        endAyah = 107
      )
      assertThat(controller.state.value.activeKey).isEqualTo("reel_21_107")
      assertThat(controller.state.value.sura).isEqualTo(21)
      assertThat(controller.state.value.currentAyah).isEqualTo(107)
      assertThat(controller.state.value.isAutoNext).isFalse()

      controller.setPlaybackWindowActive(true)
      controller.setMuted(true)
      assertThat(controller.state.value.isMuted).isTrue()

      controller.setAutoNextEnabled(true)
      assertThat(controller.state.value.isAutoNext).isTrue()
      controller.setAutoNextEnabled(false)
      assertThat(controller.state.value.isAutoNext).isFalse()

      controller.setPlaybackWindowActive(false)
      assertThat(controller.state.value.isBuffering).isFalse()
      assertThat(controller.state.value.isPlaying).isFalse()
      controller.stopAndRelease()
    } finally {
      cachedClip.delete()
    }
  }

  @Test
  fun forYouReelsCatalog_resolvesAndFallbackInjectsDailyVerseTargetCleanly() {
    val surahs = ReelsQuranRepository.loadSurahList(context)
    val dailyFeed = ReelsDailyVerseCatalog.loadCachedOrBundledFeed(context)
    val baseEntries = ForYouReelsCatalog.buildFeed(
      surahs = surahs,
      dailyVerseFeed = dailyFeed,
      topic = ForYouTopic.CURATED,
      shuffleSeed = 77
    )
    assertThat(baseEntries).isNotEmpty()

    // 1) Existing verse resolves to its shuffled index without duplicating when passed as fallbackTargetEntry
    val existing = baseEntries.last()
    val existingTarget = ReelsDailyVerseEntry(
      sura = existing.sura,
      startAyah = existing.startAyah,
      endAyah = existing.endAyah,
      qariId = existing.qariId
    )
    val feedWithExistingTarget = ForYouReelsCatalog.buildFeed(
      surahs = surahs,
      dailyVerseFeed = dailyFeed,
      topic = ForYouTopic.CURATED,
      shuffleSeed = 77,
      fallbackTargetEntry = existingTarget
    )
    assertThat(feedWithExistingTarget).hasSize(baseEntries.size)
    assertThat(ForYouReelsCatalog.findEntryIndex(feedWithExistingTarget, existingTarget))
      .isEqualTo(baseEntries.lastIndex)

    // 2) An external/scheduled entry not in the base feed is prepended once when requested via Play in Preview
    val unindexedTarget = ReelsDailyVerseEntry(sura = 2, startAyah = 2, endAyah = 3, qariId = 8)
    assertThat(ForYouReelsCatalog.findEntryIndex(baseEntries, unindexedTarget)).isEqualTo(-1)
    val feedWithInjectedTarget = ForYouReelsCatalog.buildFeed(
      surahs = surahs,
      dailyVerseFeed = dailyFeed,
      topic = ForYouTopic.CURATED,
      shuffleSeed = 77,
      fallbackTargetEntry = unindexedTarget
    )
    val injectedIndex = ForYouReelsCatalog.findEntryIndex(feedWithInjectedTarget, unindexedTarget)
    assertThat(injectedIndex).isAtLeast(0)
    assertThat(feedWithInjectedTarget[injectedIndex].qariId).isEqualTo(8)
  }

  @Test
  fun previewMidAyahSwipeHint_firesOncePerProcessAndRespects24HourCooldown() {
    ReelsPreferences.resetPreviewMidAyahHintProcessStateForTest()
    val t0 = 1_700_000_000_000L
    val dayMs = 24L * 60L * 60L * 1000L

    // First manual mid-ayah swipe shows hint
    assertThat(ReelsPreferences.consumePreviewMidAyahSwipeHintIfEligible(context, t0)).isTrue()
    // Repeated swipe in same process does not re-show, even after 25h
    assertThat(ReelsPreferences.consumePreviewMidAyahSwipeHintIfEligible(context, t0 + 60_000L)).isFalse()
    assertThat(ReelsPreferences.consumePreviewMidAyahSwipeHintIfEligible(context, t0 + dayMs + 60_000L)).isFalse()

    // Simulated process restart still within 24h stays suppressed
    ReelsPreferences.resetPreviewMidAyahHintProcessStateForTest()
    assertThat(ReelsPreferences.consumePreviewMidAyahSwipeHintIfEligible(context, t0 + dayMs - 1_000L)).isFalse()

    // Process restart after 24h cooldown allows once again
    ReelsPreferences.resetPreviewMidAyahHintProcessStateForTest()
    assertThat(ReelsPreferences.consumePreviewMidAyahSwipeHintIfEligible(context, t0 + dayMs + 1_000L)).isTrue()
    assertThat(ReelsPreferences.consumePreviewMidAyahSwipeHintIfEligible(context, t0 + dayMs + 2_000L)).isFalse()
  }

  @Test
  fun previewMutedPreference_defaultsFalse_andUpdatesControllerState() {
    assertThat(ReelsPreferences.isPreviewMuted(context)).isFalse()
    ReelsPreferences.setPreviewMuted(context, true)
    assertThat(ReelsPreferences.isPreviewMuted(context)).isTrue()
    ReelsPreferences.setPreviewMuted(context, false)
    assertThat(ReelsPreferences.isPreviewMuted(context)).isFalse()

    val deps = ReelsShareStudioDependencies(context, okhttp3.OkHttpClient())
    val controller = PreviewAudioController(context, deps)
    controller.setMuted(true)
    assertThat(controller.state.value.isMuted).isTrue()
    controller.setMuted(false)
    assertThat(controller.state.value.isMuted).isFalse()
    controller.stopAndRelease()
  }

  @Test
  fun shareStudioDependencies_exposesSurahAyahCountAndReloadsAyahRangeSlides() = runBlocking {
    val deps = ReelsShareStudioDependencies(context, okhttp3.OkHttpClient())
    assertThat(deps.getSurahAyahCount(1)).isEqualTo(7)
    assertThat(deps.getSurahAyahCount(2)).isEqualTo(286)
    assertThat(deps.getSurahAyahCount(0)).isEqualTo(0)

    val cardData = deps.loadAyahRangeCardData(context, sura = 114, startAyah = 1, endAyah = 3)
    assertThat(cardData).isNotNull()
    assertThat(cardData!!.startSura).isEqualTo(114)
    assertThat(cardData.startAyah).isEqualTo(1)
    assertThat(cardData.endAyah).isEqualTo(3)
    assertThat(cardData.ayahSlides).hasSize(3)
    assertThat(cardData.ayahSlides.map { it.ayah }).containsExactly(1, 2, 3).inOrder()
  }

  @Test
  fun translationBlockStylePreference_defaultsToClassicDividerAndPersistsAllOptions() {
    assertThat(ReelsPreferences.getTranslationBlockStyle(context))
      .isEqualTo(TranslationViewStyleSettings.BLOCK_STYLE_CLASSIC)

    ReelsPreferences.setTranslationBlockStyle(context, TranslationViewStyleSettings.BLOCK_STYLE_BANDS)
    assertThat(ReelsPreferences.getTranslationBlockStyle(context))
      .isEqualTo(TranslationViewStyleSettings.BLOCK_STYLE_BANDS)

    ReelsPreferences.setTranslationBlockStyle(context, TranslationViewStyleSettings.BLOCK_STYLE_CARDS)
    assertThat(ReelsPreferences.getTranslationBlockStyle(context))
      .isEqualTo(TranslationViewStyleSettings.BLOCK_STYLE_CARDS)

    ReelsPreferences.setTranslationBlockStyle(context, TranslationViewStyleSettings.BLOCK_STYLE_LEFT_ACCENT)
    assertThat(ReelsPreferences.getTranslationBlockStyle(context))
      .isEqualTo(TranslationViewStyleSettings.BLOCK_STYLE_LEFT_ACCENT)

    ReelsPreferences.setTranslationBlockStyle(context, TranslationViewStyleSettings.BLOCK_STYLE_CLASSIC)
    assertThat(ReelsPreferences.getTranslationBlockStyle(context))
      .isEqualTo(TranslationViewStyleSettings.BLOCK_STYLE_CLASSIC)
  }

  @Test
  fun loadPageVerses_loadsExactBoundsAcrossSingleAndMultiSurahPages() {
    val page1 = ReelsQuranRepository.loadPageVerses(
      context = context,
      page = 1,
      forceIncludeArabic = true
    )
    assertThat(page1.verses.size).isEqualTo(7)
    assertThat(page1.verses.first().sura).isEqualTo(1)
    assertThat(page1.verses.first().ayah).isEqualTo(1)
    assertThat(page1.verses.last().sura).isEqualTo(1)
    assertThat(page1.verses.last().ayah).isEqualTo(7)

    val page2 = ReelsQuranRepository.loadPageVerses(
      context = context,
      page = 2,
      forceIncludeArabic = true
    )
    assertThat(page2.verses.size).isEqualTo(5)
    assertThat(page2.verses.first().sura).isEqualTo(2)
    assertThat(page2.verses.first().ayah).isEqualTo(1)
    assertThat(page2.verses.last().sura).isEqualTo(2)
    assertThat(page2.verses.last().ayah).isEqualTo(5)

    val page604 = ReelsQuranRepository.loadPageVerses(
      context = context,
      page = 604,
      forceIncludeArabic = true
    )
    assertThat(page604.verses.size).isEqualTo(15)
    assertThat(page604.verses.first().sura).isEqualTo(112)
    assertThat(page604.verses.first().ayah).isEqualTo(1)
    assertThat(page604.verses.last().sura).isEqualTo(114)
    assertThat(page604.verses.last().ayah).isEqualTo(6)
    assertThat(page604.verses.map { it.sura }.distinct()).containsExactly(112, 113, 114).inOrder()
  }

  @Test
  fun previewAudioUiStateAndGaplessExportCuesSupportWordHighlightMetadata() {
    val defaultUiState = PreviewAudioUiState()
    assertThat(defaultUiState.activeWord).isNull()
    val playingWordState = defaultUiState.copy(sura = 1, currentAyah = 2, activeWord = 3)
    assertThat(playingWordState.activeWord).isEqualTo(3)

    val dummyAudio = tempFolder.newFile("gapless_export_word_test.mp3").apply {
      writeBytes(ByteArray(16) { 0 })
    }
    val segment = PreviewAudioResolver.buildGaplessExportSegment(
      qariName = "Idrees Abkar",
      sura = 12,
      audioFile = dummyAudio,
      cues = listOf(
        PreviewAyahTimingCue(ayah = 87, startMs = 1506_190L, endMs = 1521_400L)
      ),
      sliceStartMs = 1500_000L
    )
    assertThat(segment).isNotNull()
    val cue = segment!!.ayahCues.single()
    assertThat(cue.sura).isEqualTo(12)
    assertThat(cue.ayah).isEqualTo(87)
    assertThat(cue.audioStartMs).isEqualTo(1506_190L)
  }

  @Test
  fun myVideosTabAndSurahPreselectionHooksExposeFullCatalog() {
    assertThat(ReelsHomeTab.entries).containsExactly(
      ReelsHomeTab.QURAN,
      ReelsHomeTab.PREVIEW,
      ReelsHomeTab.MY_VIDEOS
    ).inOrder()

    val deps = ReelsShareStudioDependencies(
      appContext = context,
      okHttpClient = okhttp3.OkHttpClient()
    )
    val surahs = deps.getSurahCatalog()
    assertThat(surahs).hasSize(114)
    assertThat(surahs.first().number).isEqualTo(1)
    assertThat(surahs.first().ayahCount).isEqualTo(7)
    assertThat(surahs.last().number).isEqualTo(114)
    assertThat(deps.getPreferredInitialVideoVerse()).isNotNull()
  }

  @Test
  fun wordByWordHighlightPreferenceDefaultsTrueAndPersists() {
    context.getSharedPreferences("reels_prefs", Context.MODE_PRIVATE)
      .edit()
      .clear()
      .commit()

    assertThat(ReelsPreferences.isWordByWordHighlightEnabled(context)).isTrue()
    ReelsPreferences.setWordByWordHighlightEnabled(context, false)
    assertThat(ReelsPreferences.isWordByWordHighlightEnabled(context)).isFalse()
    ReelsPreferences.setWordByWordHighlightEnabled(context, true)
    assertThat(ReelsPreferences.isWordByWordHighlightEnabled(context)).isTrue()
  }

  @Test
  fun cacheManagerClearsTransientCachesWithoutRemovingMyVideosOrOfflineAudio() {
    val cacheAudio = File(context.cacheDir, "preview_ayah_audio/qari_1/1.mp3").apply {
      parentFile?.mkdirs()
      writeBytes(ByteArray(2048) { 1 })
    }
    val cacheBg = File(context.cacheDir, "remote_ayah_backgrounds/vid_1.mp4").apply {
      parentFile?.mkdirs()
      writeBytes(ByteArray(4096) { 2 })
    }
    val strayExportTemp = File(context.filesDir, "shared_exports/stale_temp.mp4").apply {
      parentFile?.mkdirs()
      writeBytes(ByteArray(1024) { 3 })
    }
    val myVideoFile = File(context.filesDir, "shared_exports/gallery/saved_112.mp4").apply {
      parentFile?.mkdirs()
      writeBytes(ByteArray(5120) { 4 })
    }
    val offlineAudioFile = File(context.filesDir, "audio/alafasy/001.mp3").apply {
      parentFile?.mkdirs()
      writeBytes(ByteArray(3072) { 5 })
    }
    val translationDb = File(context.filesDir, "quran.ensi.db").apply {
      writeBytes(ByteArray(1024) { 6 })
    }

    try {
      val measuredBefore = ReelsCacheManager.calculateCacheSizeBytes(context)
      assertThat(measuredBefore).isAtLeast(2048L + 4096L + 1024L)
      assertThat(ReelsCacheManager.formatCacheSize(0L)).isEqualTo("0 KB")
      assertThat(ReelsCacheManager.formatCacheSize(2_500_000L)).isEqualTo("2.4 MB")

      val freed = ReelsCacheManager.clearAppCache(context)
      assertThat(freed).isAtLeast(2048L + 4096L + 1024L)
      assertThat(cacheAudio.exists()).isFalse()
      assertThat(cacheBg.exists()).isFalse()
      assertThat(strayExportTemp.exists()).isFalse()

      // Persisted My Videos gallery, Offline Audio Manager files, and translations stay intact.
      assertThat(myVideoFile.exists()).isTrue()
      assertThat(offlineAudioFile.exists()).isTrue()
      assertThat(translationDb.exists()).isTrue()
    } finally {
      File(context.filesDir, "shared_exports").deleteRecursively()
      File(context.filesDir, "audio").deleteRecursively()
      translationDb.delete()
    }
  }

  @Test
  fun appInfoActionsBuildSupportEmailStoreAndSourceCreditsCleanly() {
    assertThat(ReelsAppInfoActions.productionPackageId(context)).isEqualTo("com.quran.video")
    assertThat(ReelsAppInfoActions.playStoreWebUrl(context))
      .isEqualTo("https://play.google.com/store/apps/details?id=com.quran.video")
    assertThat(ReelsAppInfoActions.buildShareAppText(context))
      .contains("https://quran.hisnulmuslimdua.com/")
    assertThat(ReelsAppInfoActions.moreAppsMarketUrl())
      .isEqualTo("market://search?q=pub:Muslim Akhi")

    val mailUri = ReelsAppInfoActions.buildSupportMailtoUri(context)
    val decoded = mailUri.toString()
    assertThat(mailUri.scheme).isEqualTo("mailto")
    assertThat(decoded).contains("hmkannada@gmail.com")
    assertThat(decoded).contains("Video%20Quran%20App%20Support")
    assertThat(decoded).contains("Debug%20info")

    val titles = ReelsAppInfoActions.dataSourceCredits.map { it.title }
    assertThat(titles).containsAtLeast("Quran.com", "QuranicAudio", "EveryAyah")
    assertThat(ReelsAppInfoActions.dataSourceCredits.all { it.url.startsWith("https://") }).isTrue()
  }

  @Test
  fun translationViewAppliesBlockStyleChangesImmediatelyOnSetVersesAndRefresh() {
    ReelsPreferences.setIsIncludeTranslation(context, true)
    ReelsPreferences.setWantArabicInTranslationView(context, true)
    ReelsPreferences.setTranslationBlockStyle(context, TranslationViewStyleSettings.BLOCK_STYLE_BANDS)

    val page2 = ReelsQuranRepository.loadPageVerses(
      context = context,
      page = 2,
      forceIncludeArabic = true,
      forceIncludeTranslation = true
    )
    assertThat(page2.translations).isNotEmpty()

    val translationView = TranslationView(context)
    val recycler = translationView.getChildAt(0) as RecyclerView

    fun layoutAndFindRowMargins(): List<Int> {
      translationView.measure(
        View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
        View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY)
      )
      translationView.layout(0, 0, 1080, 1920)
      return (0 until recycler.childCount).mapNotNull { i ->
        (recycler.getChildAt(i).layoutParams as? ViewGroup.MarginLayoutParams)?.leftMargin
      }
    }

    // 1. Initial bind in Bands mode -> full-bleed (0px left margin)
    translationView.setVerses(page2.translations, page2.verses)
    assertThat(layoutAndFindRowMargins().maxOrNull()).isEqualTo(0)

    // 2. Switch to Cards and re-call setVerses without closing/reopening or separate refresh()
    ReelsPreferences.setTranslationBlockStyle(context, TranslationViewStyleSettings.BLOCK_STYLE_CARDS)
    translationView.setVerses(page2.translations, page2.verses)
    assertThat(layoutAndFindRowMargins().maxOrNull() ?: 0).isGreaterThan(0)

    // 3. Switch back to Bands via refresh() alone -> returns to 0px full-bleed immediately
    ReelsPreferences.setTranslationBlockStyle(context, TranslationViewStyleSettings.BLOCK_STYLE_BANDS)
    translationView.refresh()
    assertThat(layoutAndFindRowMargins().maxOrNull()).isEqualTo(0)
  }

  @Test
  fun safeQuranViewPager_rtlPageMathAndSwipeInterceptMatchAppBehavior() {
    assertThat(ReelsReaderPagerMath.pageToAdapterPosition(1, 604)).isEqualTo(603)
    assertThat(ReelsReaderPagerMath.pageToAdapterPosition(2, 604)).isEqualTo(602)
    assertThat(ReelsReaderPagerMath.pageToAdapterPosition(604, 604)).isEqualTo(0)
    assertThat(ReelsReaderPagerMath.adapterPositionToPage(603, 604)).isEqualTo(1)
    assertThat(ReelsReaderPagerMath.adapterPositionToPage(602, 604)).isEqualTo(2)
    assertThat(ReelsReaderPagerMath.adapterPositionToPage(0, 604)).isEqualTo(604)

    val activity = Robolectric.buildActivity(android.app.Activity::class.java).setup().get()
    val pager = SafeQuranViewPager(activity)
    val translationView = TranslationView(activity)
    pager.adapter = object : androidx.viewpager.widget.PagerAdapter() {
      override fun getCount(): Int = 3
      override fun isViewFromObject(view: View, obj: Any): Boolean = view === obj
      override fun instantiateItem(container: ViewGroup, position: Int): Any {
        val child = if (position == 1) translationView else View(activity)
        container.addView(child)
        return child
      }
      override fun destroyItem(container: ViewGroup, position: Int, obj: Any) {
        container.removeView(obj as View)
      }
    }
    pager.setCurrentItem(1, false)
    activity.setContentView(pager, ViewGroup.LayoutParams(1080, 1920))
    pager.measure(
      View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
      View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY)
    )
    pager.layout(0, 0, 1080, 1920)

    val t0 = SystemClock.uptimeMillis()
    // Bottom-left to top-right diagonal swipe (dx=120, dy=190): must NOT be intercepted by ViewPager
    val diagDown = MotionEvent.obtain(t0, t0, MotionEvent.ACTION_DOWN, 200f, 1500f, 0)
    val diagMove = MotionEvent.obtain(t0, t0 + 16, MotionEvent.ACTION_MOVE, 320f, 1310f, 0)
    val diagUp = MotionEvent.obtain(t0, t0 + 32, MotionEvent.ACTION_UP, 340f, 1290f, 0)
    assertThat(pager.onInterceptTouchEvent(diagDown)).isFalse()
    assertThat(pager.onInterceptTouchEvent(diagMove)).isFalse()
    pager.onInterceptTouchEvent(diagUp)

    // Clear horizontal swipe (dx=140, dy=8): ViewPager MUST intercept to turn page
    val t1 = t0 + 120
    val horizDown = MotionEvent.obtain(t1, t1, MotionEvent.ACTION_DOWN, 200f, 1000f, 0)
    val horizMove = MotionEvent.obtain(t1, t1 + 16, MotionEvent.ACTION_MOVE, 340f, 1008f, 0)
    val horizUp = MotionEvent.obtain(t1, t1 + 32, MotionEvent.ACTION_UP, 380f, 1010f, 0)
    assertThat(pager.onInterceptTouchEvent(horizDown)).isFalse()
    assertThat(pager.onInterceptTouchEvent(horizMove)).isTrue()
    pager.onInterceptTouchEvent(horizUp)
  }

  @Test
  fun translationView_classicAndBandsLayoutsExposeDividerViews() {
    ReelsPreferences.setIsIncludeTranslation(context, true)
    ReelsPreferences.setWantArabicInTranslationView(context, true)
    val page2 = ReelsQuranRepository.loadPageVerses(
      context = context,
      page = 2,
      forceIncludeArabic = true,
      forceIncludeTranslation = true
    )

    val translationView = TranslationView(context)
    val recycler = translationView.getChildAt(0) as RecyclerView

    fun measureAndCollectDividerHeights(): List<Int> {
      translationView.measure(
        View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
        View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY)
      )
      translationView.layout(0, 0, 1080, 1920)
      return (0 until recycler.childCount).mapNotNull { i ->
        (recycler.getChildAt(i) as? DividerView)?.height
      }
    }

    ReelsPreferences.setTranslationBlockStyle(context, TranslationViewStyleSettings.BLOCK_STYLE_CLASSIC)
    translationView.setVerses(page2.translations, page2.verses)
    val classicHeights = measureAndCollectDividerHeights()
    assertThat(classicHeights).isNotEmpty()
    assertThat(classicHeights.any { it > 0 }).isTrue()

    ReelsPreferences.setTranslationBlockStyle(context, TranslationViewStyleSettings.BLOCK_STYLE_BANDS)
    translationView.refresh()
    val bandsHeights = measureAndCollectDividerHeights()
    assertThat(bandsHeights).isNotEmpty()
    assertThat(bandsHeights.any { it > 0 }).isTrue()
  }

  @Test
  fun videoReadingMode_zoomRangeDecoupledAndDoubleTapResetsToDefault() {
    ReelsPreferences.setTextSizes(context, 36, 17)
    // Initially inherits Reader Arabic size
    assertThat(ReelsPreferences.getVideoArabicTextSize(context)).isEqualTo(36)

    // Zooming Video Mode up to 64sp must leave Normal Reading Mode size untouched
    ReelsPreferences.setVideoTextSizes(context, 64, 20)
    assertThat(ReelsPreferences.getVideoArabicTextSize(context)).isEqualTo(64)
    assertThat(ReelsPreferences.getAyahTextSize(context)).isEqualTo(36)
    assertThat(ReelsPreferences.getTranslationTextSize(context)).isEqualTo(17)

    // Clamps cleanly at 18..64
    ReelsPreferences.setVideoTextSizes(context, 90, 40)
    assertThat(ReelsPreferences.getVideoArabicTextSize(context))
      .isEqualTo(ReelsPreferences.MAX_VIDEO_ARABIC_TEXT_SIZE)
    assertThat(ReelsPreferences.getVideoTranslationTextSize(context))
      .isEqualTo(ReelsPreferences.MAX_VIDEO_TRANSLATION_TEXT_SIZE)

    val zoom64Typo = resolveVideoStageTypography(
      baseArabicSp = 64,
      baseTranslationSp = 17,
      arabicLength = 80,
      cleanTranslationLength = 0,
      showTranslation = false
    )
    assertThat(zoom64Typo.arabicSp).isEqualTo(64)
    assertThat(zoom64Typo.arabicLineHeightFactor).isWithin(0.02f).of(1.63f)

    // Long ayah (Ayat al-Kursi / Al-Baqarah 2:282 length) eases slightly so it stays comfortable
    val longAyahTypo = resolveVideoStageTypography(
      baseArabicSp = 60,
      baseTranslationSp = 17,
      arabicLength = 540,
      cleanTranslationLength = 0,
      showTranslation = false
    )
    assertThat(longAyahTypo.arabicSp).isEqualTo(54)

    // Double-tap resets zoomed > default (58 -> 28) and restores 58 when double-tapped again at 28
    val (afterFirstDoubleTap, savedZoom) = resolveDoubleTapVideoArabicSize(58, null)
    assertThat(afterFirstDoubleTap).isEqualTo(ReelsPreferences.DEFAULT_VIDEO_ARABIC_TEXT_SIZE)
    assertThat(savedZoom).isEqualTo(58)

    val (afterSecondDoubleTap, clearedSaved) = resolveDoubleTapVideoArabicSize(afterFirstDoubleTap, savedZoom)
    assertThat(afterSecondDoubleTap).isEqualTo(58)
    assertThat(clearedSaved).isNull()
  }

  @Test
  fun forYouFeed_smoothTypographyCurveAndDiacriticNormalization() {
    val unvocalizedArabic = "رب هب لي حكما وألحقني بالصالحين"
    val vocalizedArabic = "رَبِّ هَبۡ لِي حُكۡمٗا وَأَلۡحِقۡنِي بِٱلصَّـٰلِحِينَ"
    // Combining marks must not inflate Arabic effective visual length
    val lenPlain = countEffectivePreviewLength(unvocalizedArabic, null)
    val lenVocalized = countEffectivePreviewLength(vocalizedArabic, null)
    assertThat(kotlin.math.abs(lenVocalized - lenPlain)).isAtMost(3.5f)

    // Smooth curve shrinks monotonically as length grows without large staircase drops
    var prevTypo = resolvePreviewTypography("قُلۡ", "One.", showTranslation = true)
    for (extraChars in 20..800 step 10) {
      val nextTypo = resolvePreviewTypography(
        arabicText = "ا".repeat(extraChars / 3),
        cleanTranslation = "w".repeat(extraChars),
        showTranslation = true
      )
      assertThat(nextTypo.arabicSp).isAtMost(prevTypo.arabicSp)
      assertThat(nextTypo.translationSp).isAtMost(prevTypo.translationSp)
      assertThat(prevTypo.arabicSp - nextTypo.arabicSp).isAtMost(1.0f)
      prevTypo = nextTypo
    }

    val veryShortNoTrans = resolvePreviewTypography("قُلۡ هُوَ ٱللَّهُ أَحَدٌ", "", showTranslation = false)
    val longWithTrans = resolvePreviewTypography(
      arabicText = "ا".repeat(450),
      cleanTranslation = "w".repeat(600),
      showTranslation = true
    )
    assertThat(veryShortNoTrans.arabicSp).isAtLeast(40.0f)
    assertThat(longWithTrans.arabicSp).isWithin(0.05f).of(17.5f)
    assertThat(longWithTrans.translationSp).isWithin(0.05f).of(12.5f)
  }

  @Test
  fun parseGaplessRangeCues_andComputeCbrSlicePlan_doNotTruncateLastAyahWithout999Sentinel() {
    val rawWithout999 = listOf(285 to 7_155_640L, 286 to 7_186_730L)
    val cues = PreviewAudioResolver.parseGaplessRangeCues(
      rawTimings = rawWithout999,
      startAyah = 286,
      endAyah = 286,
      sura = 2
    )
    assertThat(cues).containsExactly(
      PreviewAyahTimingCue(ayah = 286, startMs = 7_186_730L, endMs = Long.MAX_VALUE)
    )

    val totalLen = 115_960_000L
    val plan = PreviewAudioResolver.computeCbrSlicePlan(
      totalContentLength = totalLen,
      id3EndOffset = 128L,
      bitrateKbps = 128,
      surahTotalMs = 7_186_730L,
      targetStartMs = cues.first().startMs,
      targetEndMs = cues.first().endMs,
      hasExactSurahDuration = false
    )
    assertThat(plan).isNotNull()
    assertThat(plan!!.rangeStartByte).isAtLeast(128L)
    assertThat(plan.rangeStartByte).isLessThan(totalLen - 1024L)
    assertThat(plan.rangeEndByteInclusive).isEqualTo(totalLen - 1L)
  }

  @Test
  fun previewAudioResolver_formatsAsciiDigitsUnderArabicLocaleAndHandlesPercentEncodedUrls() {
    val prevLocale = Locale.getDefault()
    try {
      Locale.setDefault(Locale("ar", "EG"))
      assertThat(
        PreviewAudioResolver.formatSurahMp3Url("https://cdn.example.com/audio%20pack/", 2)
      ).isEqualTo("https://cdn.example.com/audio%20pack/002.mp3")
      assertThat(
        PreviewAudioResolver.formatSurahMp3Url("https://cdn.example.com/qdc/%d.mp3", 114)
      ).isEqualTo("https://cdn.example.com/qdc/114.mp3")
      assertThat(
        PreviewAudioResolver.formatPerAyahMp3Url("https://everyayah.com/data/Alafasy%20128/", 2, 255)
      ).isEqualTo("https://everyayah.com/data/Alafasy%20128/002255.mp3")
    } finally {
      Locale.setDefault(prevLocale)
    }
  }

  @Test
  fun forYouReelsCatalog_excludesExpiredPinnedEntry() {
    val surahs = ReelsQuranRepository.loadSurahList(context)
    val now = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 1, 10, 0, 0) }
    val expiredFeed = ReelsDailyVerseFeed(
      pinned = ReelsDailyVerseEntry(sura = 18, startAyah = 10, endAyah = 10, tag = "featured"),
      pinnedExpiresAt = "2026-11-29",
      previewVerses = listOf(ReelsDailyVerseEntry(sura = 94, startAyah = 5, endAyah = 6, tag = "patience")),
      verses = listOf(ReelsDailyVerseEntry(sura = 2, startAyah = 286, endAyah = 286, tag = "dua"))
    )

    val expiredResult = ForYouReelsCatalog.buildFeed(
      surahs = surahs,
      dailyVerseFeed = expiredFeed,
      topic = ForYouTopic.CURATED,
      now = now
    )
    assertThat(expiredResult.none { it.sura == 18 && it.startAyah == 10 }).isTrue()

    val activeFeed = expiredFeed.copy(pinnedExpiresAt = "2026-12-05")
    val activeResult = ForYouReelsCatalog.buildFeed(
      surahs = surahs,
      dailyVerseFeed = activeFeed,
      topic = ForYouTopic.CURATED,
      now = now
    )
    assertThat(activeResult.first().sura).isEqualTo(18)
    assertThat(activeResult.first().startAyah).isEqualTo(10)
  }

  @Test
  fun silentFocusMode_persistsPreferencesAndResolvesCanvasTapsCorrectly() {
    assertThat(ReelsPreferences.isVideoSilentFocusMode(context)).isFalse()
    assertThat(ReelsPreferences.isVideoHifzBlurEnabled(context)).isFalse()

    ReelsPreferences.setVideoSilentFocusMode(context, true)
    ReelsPreferences.setVideoHifzBlurEnabled(context, true)

    assertThat(ReelsPreferences.isVideoSilentFocusMode(context)).isTrue()
    assertThat(ReelsPreferences.isVideoHifzBlurEnabled(context)).isTrue()

    assertThat(
      resolveSilentFocusTapAction(
        tapX = 500f,
        stageWidthPx = 1000f,
        hifzBlurActive = true,
        isHifzRevealed = false
      )
    ).isEqualTo(SilentFocusTapAction.REVEAL_HIFZ)

    assertThat(
      resolveSilentFocusTapAction(
        tapX = 120f,
        stageWidthPx = 1000f,
        hifzBlurActive = true,
        isHifzRevealed = true
      )
    ).isEqualTo(SilentFocusTapAction.PREVIOUS_AYAH)

    assertThat(
      resolveSilentFocusTapAction(
        tapX = 640f,
        stageWidthPx = 1000f,
        hifzBlurActive = false,
        isHifzRevealed = true
      )
    ).isEqualTo(SilentFocusTapAction.NEXT_AYAH)
  }

  @Test
  fun videoCanvasDoubleTapZones_prevNextAndAudioPlayPauseWithoutZoom() {
    // Left edge double-tap navigates previous in both Silent and Audio modes
    assertThat(resolveVideoCanvasDoubleTapAction(120f, 1000f, isSilentFocusMode = false))
      .isEqualTo(VideoCanvasDoubleTapAction.PREVIOUS_AYAH)
    assertThat(resolveVideoCanvasDoubleTapAction(120f, 1000f, isSilentFocusMode = true))
      .isEqualTo(VideoCanvasDoubleTapAction.PREVIOUS_AYAH)

    // Right edge double-tap navigates next in both modes
    assertThat(resolveVideoCanvasDoubleTapAction(880f, 1000f, isSilentFocusMode = false))
      .isEqualTo(VideoCanvasDoubleTapAction.NEXT_AYAH)
    assertThat(resolveVideoCanvasDoubleTapAction(880f, 1000f, isSilentFocusMode = true))
      .isEqualTo(VideoCanvasDoubleTapAction.NEXT_AYAH)

    // Center double-tap toggles playback in Audio mode, and does nothing in Silent mode
    assertThat(resolveVideoCanvasDoubleTapAction(500f, 1000f, isSilentFocusMode = false))
      .isEqualTo(VideoCanvasDoubleTapAction.TOGGLE_PLAY_PAUSE)
    assertThat(resolveVideoCanvasDoubleTapAction(500f, 1000f, isSilentFocusMode = true))
      .isEqualTo(VideoCanvasDoubleTapAction.NONE)
  }
}
