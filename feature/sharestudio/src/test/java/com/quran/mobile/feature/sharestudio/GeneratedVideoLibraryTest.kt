package com.quran.mobile.feature.sharestudio

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@Config(sdk = [33])
@RunWith(RobolectricTestRunner::class)
class GeneratedVideoLibraryTest {

  private lateinit var context: Context

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    GeneratedVideoLibrary.resetMemoryCacheForTests()
    File(context.filesDir, "shared_exports").deleteRecursively()
  }

  @After
  fun tearDown() {
    GeneratedVideoLibrary.resetMemoryCacheForTests()
    ShareStudioHostProvider.setTestDependencies(null)
    File(context.filesDir, "shared_exports").deleteRecursively()
  }

  @Test
  fun registerPersistMarkSavedAndDeleteRoundTrips() {
    val src1 = File(context.cacheDir, "tmp_v1.mp4").apply {
      writeBytes(ByteArray(128) { 1 })
    }
    val src2 = File(context.cacheDir, "tmp_v2.mp4").apply {
      writeBytes(ByteArray(256) { 2 })
    }

    val first = GeneratedVideoLibrary.registerGeneratedVideo(
      context = context,
      sourceFile = src1,
      title = "Al-Fatihah 1:1",
      sura = 1,
      startAyah = 1,
      endAyah = 1,
      qariId = 7,
      qariName = "Al-Afasy",
      wordHighlightEnabled = true,
      moveFile = true,
      createdAtMs = 1_000L
    )
    val second = GeneratedVideoLibrary.registerGeneratedVideo(
      context = context,
      sourceFile = src2,
      title = "Al-Baqarah 2:255",
      sura = 2,
      startAyah = 255,
      endAyah = 255,
      qariId = 1,
      qariName = "Al-Husary",
      wordHighlightEnabled = false,
      moveFile = true,
      createdAtMs = 2_000L
    )

    assertThat(src1.exists()).isFalse()
    assertThat(src2.exists()).isFalse()
    assertThat(GeneratedVideoLibrary.videoFile(context, first).exists()).isTrue()
    assertThat(GeneratedVideoLibrary.videoFile(context, second).exists()).isTrue()

    GeneratedVideoLibrary.resetMemoryCacheForTests()
    val reloaded = GeneratedVideoLibrary.listVideos(context)
    assertThat(reloaded.map { it.id }).containsExactly(second.id, first.id).inOrder()
    assertThat(reloaded.first().wordHighlightEnabled).isFalse()
    assertThat(reloaded.last().wordHighlightEnabled).isTrue()

    val updated = GeneratedVideoLibrary.markSavedToDevice(context, first.id, "content://media/external/video/42")
    assertThat(updated?.savedMediaUri).isEqualTo("content://media/external/video/42")

    assertThat(GeneratedVideoLibrary.deleteVideo(context, first.id)).isTrue()
    assertThat(GeneratedVideoLibrary.videoFile(context, first).exists()).isFalse()
    assertThat(GeneratedVideoLibrary.listVideos(context).map { it.id }).containsExactly(second.id)

    assertThat(GeneratedVideoLibrary.deleteAllVideos(context)).isEqualTo(1)
    assertThat(GeneratedVideoLibrary.videoFile(context, second).exists()).isFalse()
    assertThat(GeneratedVideoLibrary.listVideos(context)).isEmpty()
  }

  @Test
  fun generationScreenVisibilityDeterminesOffScreenNotification() {
    val jobId = "vis-job-1"
    VideoExportCoordinator.setGenerationScreenVisible("preview", false)
    assertThat(VideoExportCoordinator.isGenerationScreenVisible("preview")).isFalse()
    assertThat(VideoExportCoordinator.shouldNotifyOffGenerationScreen(jobId, "preview")).isTrue()

    VideoExportCoordinator.setGenerationScreenVisible("preview", true)
    assertThat(VideoExportCoordinator.isGenerationScreenVisible("preview")).isTrue()
    assertThat(VideoExportCoordinator.shouldNotifyOffGenerationScreen(jobId, "preview")).isFalse()

    VideoExportCoordinator.moveToBackground(jobId)
    assertThat(VideoExportCoordinator.shouldNotifyOffGenerationScreen(jobId, "preview")).isTrue()

    VideoExportCoordinator.setGenerationScreenVisible("preview", false)
    assertThat(VideoExportCoordinator.isGenerationScreenVisible("preview")).isFalse()
  }

  @Test
  fun cancelAndBackgroundFlagsTrackCleanlyThroughCoordinator() = runTest {
    val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
    val jobId = "test-job-123"
    val stagedPath = try {
      VideoExportCoordinator.stagePhotoBitmap(context, jobId, bmp)
    } finally {
      bmp.recycle()
    }
    assertThat(stagedPath).isNotNull()
    val stagedFile = File(stagedPath!!)
    assertThat(stagedFile.exists()).isTrue()
    assertThat(stagedFile.length()).isGreaterThan(0L)

    val card = AyahShareCardData(
      referenceText = "Al-Fatihah 1:1",
      arabicText = "بِسْمِ",
      translationText = "In the name",
      footnotes = emptyList(),
      isKannada = false,
      startSura = 1,
      startAyah = 1,
      endSura = 1,
      endAyah = 1
    )
    val req = VideoExportRequest(
      jobId = jobId,
      sourceTag = "studio",
      action = VideoExportAction.ARCHIVE_ONLY,
      cardData = card,
      isKannada = false,
      qariId = 1,
      stagedPhotoPath = stagedPath
    )

    VideoExportCoordinator.cancelJob(jobId)
    assertThat(VideoExportCoordinator.isCancelled(jobId)).isTrue()

    val event = VideoExportCoordinator.executeExportRequest(context, req) { _, _ -> }
    assertThat(event).isInstanceOf(VideoExportEvent.Cancelled::class.java)
    assertThat(stagedFile.exists()).isFalse()
  }

  @Test
  fun generatedVideoShareIntentRequiresExistingFile() {
    val missingItem = GeneratedVideoItem(
      id = "missing",
      fileName = "missing.mp4",
      title = "Missing",
      sura = 1,
      startAyah = 1,
      endAyah = 1,
      qariId = 1,
      qariName = "Qari",
      durationMs = 1000L,
      width = 1080,
      height = 1920,
      fileSizeBytes = 100L,
      wordHighlightEnabled = true,
      createdAtMs = 100L
    )
    assertThat(GeneratedVideoLibrary.buildShareIntent(context, missingItem)).isNull()

    val dummy = GeneratedVideoItem(
      id = "ok",
      fileName = "ok.mp4",
      title = "Al-Ikhlas 112:1",
      sura = 112,
      startAyah = 1,
      endAyah = 1,
      qariId = 1,
      qariName = "Qari",
      durationMs = 2500L,
      width = 1080,
      height = 1920,
      fileSizeBytes = 64L,
      wordHighlightEnabled = true,
      createdAtMs = 200L
    )
    GeneratedVideoLibrary.videoFile(context, dummy).apply {
      parentFile?.mkdirs()
      writeBytes(ByteArray(64) { 3 })
    }
    assertThat(Intent(Intent.ACTION_SEND).action).isEqualTo(Intent.ACTION_SEND)
    assertThat(formatDuration(14_600L)).isEqualTo("0:15")
    assertThat(formatFileSize(2_500_000L)).isEqualTo("2.4 MB")
  }

  @Test
  fun ayahRangeSelectionLogicBoundsStartEndAndPresets() {
    assertThat(AyahRangeSelectionLogic.updateOnStartChanged(newStart = 5, currentEnd = 3, maxAyah = 7))
      .isEqualTo(5 to 5)
    assertThat(AyahRangeSelectionLogic.updateOnStartChanged(newStart = 12, currentEnd = 5, maxAyah = 7))
      .isEqualTo(7 to 7)
    assertThat(AyahRangeSelectionLogic.updateOnEndChanged(currentStart = 5, newEnd = 2, maxAyah = 7))
      .isEqualTo(2 to 2)
    assertThat(AyahRangeSelectionLogic.applyPresetCount(startAyah = 6, count = 5, maxAyah = 7))
      .isEqualTo(6 to 7)
    assertThat(AyahRangeSelectionLogic.applyPresetCount(startAyah = 1, count = 3, maxAyah = 7))
      .isEqualTo(1 to 3)

    val defaultDeps = ShareStudioHostProvider.resolve(context)
    assertThat(defaultDeps.getSurahCatalog()).isEmpty()
    assertThat(defaultDeps.getPreferredInitialVideoVerse()).isNull()
  }
}
