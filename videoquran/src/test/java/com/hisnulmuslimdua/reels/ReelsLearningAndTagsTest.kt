package com.hisnulmuslimdua.reels

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.json.JSONObject
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@Config(application = ReelsApplication::class, sdk = [33])
@RunWith(RobolectricTestRunner::class)
class ReelsLearningAndTagsTest {

  @get:Rule
  val tempFolder = TemporaryFolder()

  private lateinit var context: Context

  @Before
  fun setup() {
    context = ApplicationProvider.getApplicationContext()
    ReelsBookmarksStore.storageFileOverride = tempFolder.newFile("reels_bookmarks_test.json").apply {
      delete()
    }
    ReelsBookmarksStore.resetForTesting(context)
  }

  @After
  fun tearDown() {
    ReelsBookmarksStore.resetForTesting(context)
    ReelsBookmarksStore.storageFileOverride = null
  }

  @Test
  fun learningAdvance_ayahOnly_repeatsAyahThenMovesNextAndStops() {
    val a1 = ReelsAudioControls.computeLearningAdvance(
      currentAyah = 1,
      rangeStart = 1,
      rangeEnd = 2,
      ayahPlayCount = 3,
      rangePlayCount = 1,
      itemRepeatsDone = 0,
      rangeRepeatsDone = 0
    )
    assertThat(a1).isEqualTo(
      ReelsAudioControls.AdvanceAction.PlayAyah(
        ayah = 1,
        nextItemRepeatsDone = 1,
        nextRangeRepeatsDone = 0
      )
    )

    val a2 = ReelsAudioControls.computeLearningAdvance(
      currentAyah = 1,
      rangeStart = 1,
      rangeEnd = 2,
      ayahPlayCount = 3,
      rangePlayCount = 1,
      itemRepeatsDone = 1,
      rangeRepeatsDone = 0
    )
    assertThat(a2).isEqualTo(
      ReelsAudioControls.AdvanceAction.PlayAyah(
        ayah = 1,
        nextItemRepeatsDone = 2,
        nextRangeRepeatsDone = 0
      )
    )

    val a3 = ReelsAudioControls.computeLearningAdvance(
      currentAyah = 1,
      rangeStart = 1,
      rangeEnd = 2,
      ayahPlayCount = 3,
      rangePlayCount = 1,
      itemRepeatsDone = 2,
      rangeRepeatsDone = 0
    )
    assertThat(a3).isEqualTo(
      ReelsAudioControls.AdvanceAction.PlayAyah(
        ayah = 2,
        nextItemRepeatsDone = 0,
        nextRangeRepeatsDone = 0
      )
    )

    val stop = ReelsAudioControls.computeLearningAdvance(
      currentAyah = 2,
      rangeStart = 1,
      rangeEnd = 2,
      ayahPlayCount = 3,
      rangePlayCount = 1,
      itemRepeatsDone = 2,
      rangeRepeatsDone = 0
    )
    assertThat(stop).isEqualTo(ReelsAudioControls.AdvanceAction.Stop)
  }

  @Test
  fun learningAdvance_dualAyahAndRange_completesAllPassesThenStops() {
    val wrapPass2 = ReelsAudioControls.computeLearningAdvance(
      currentAyah = 6,
      rangeStart = 5,
      rangeEnd = 6,
      ayahPlayCount = 2,
      rangePlayCount = 2,
      itemRepeatsDone = 1,
      rangeRepeatsDone = 0
    )
    assertThat(wrapPass2).isEqualTo(
      ReelsAudioControls.AdvanceAction.PlayAyah(
        ayah = 5,
        nextItemRepeatsDone = 0,
        nextRangeRepeatsDone = 1
      )
    )

    val done = ReelsAudioControls.computeLearningAdvance(
      currentAyah = 6,
      rangeStart = 5,
      rangeEnd = 6,
      ayahPlayCount = 2,
      rangePlayCount = 2,
      itemRepeatsDone = 1,
      rangeRepeatsDone = 1
    )
    assertThat(done).isEqualTo(ReelsAudioControls.AdvanceAction.Stop)
  }

  @Test
  fun learningAdvance_infiniteModesAndSingleAyahRange() {
    val infAyah = ReelsAudioControls.computeLearningAdvance(
      currentAyah = 4,
      rangeStart = 1,
      rangeEnd = 10,
      ayahPlayCount = -1,
      rangePlayCount = 1,
      itemRepeatsDone = 0,
      rangeRepeatsDone = 0
    )
    assertThat(infAyah).isEqualTo(
      ReelsAudioControls.AdvanceAction.PlayAyah(
        ayah = 4,
        nextItemRepeatsDone = 0,
        nextRangeRepeatsDone = 0
      )
    )

    val infRange = ReelsAudioControls.computeLearningAdvance(
      currentAyah = 4,
      rangeStart = 2,
      rangeEnd = 4,
      ayahPlayCount = 1,
      rangePlayCount = -1,
      itemRepeatsDone = 0,
      rangeRepeatsDone = 0
    )
    assertThat(infRange).isEqualTo(
      ReelsAudioControls.AdvanceAction.PlayAyah(
        ayah = 2,
        nextItemRepeatsDone = 0,
        nextRangeRepeatsDone = 0
      )
    )

    val singleAyahRangePass1 = ReelsAudioControls.computeLearningAdvance(
      currentAyah = 7,
      rangeStart = 7,
      rangeEnd = 7,
      ayahPlayCount = 1,
      rangePlayCount = 2,
      itemRepeatsDone = 0,
      rangeRepeatsDone = 0
    )
    assertThat(singleAyahRangePass1).isEqualTo(
      ReelsAudioControls.AdvanceAction.PlayAyah(
        ayah = 7,
        nextItemRepeatsDone = 0,
        nextRangeRepeatsDone = 1
      )
    )
  }

  @Test
  fun resolveRecitePauseMs_handlesFixedAndSpeedScaledClampedMatchAyah() {
    assertThat(ReelsAudioControls.resolveRecitePauseMs(RepeatPauseMode.OFF, 10_000L, 1.0f)).isEqualTo(0L)
    assertThat(ReelsAudioControls.resolveRecitePauseMs(RepeatPauseMode.SECONDS_2, 10_000L, 1.0f)).isEqualTo(2_000L)
    assertThat(ReelsAudioControls.resolveRecitePauseMs(RepeatPauseMode.SECONDS_5, 10_000L, 1.0f)).isEqualTo(5_000L)

    assertThat(ReelsAudioControls.resolveRecitePauseMs(RepeatPauseMode.MATCH_AYAH, 10_000L, 1.0f)).isEqualTo(10_000L)
    assertThat(ReelsAudioControls.resolveRecitePauseMs(RepeatPauseMode.MATCH_AYAH, 10_000L, 0.75f)).isEqualTo(13_333L)
    assertThat(ReelsAudioControls.resolveRecitePauseMs(RepeatPauseMode.MATCH_AYAH, 10_000L, 1.25f)).isEqualTo(8_000L)
    assertThat(ReelsAudioControls.resolveRecitePauseMs(RepeatPauseMode.MATCH_AYAH, 900L, 1.25f)).isEqualTo(2_000L)
    assertThat(ReelsAudioControls.resolveRecitePauseMs(RepeatPauseMode.MATCH_AYAH, 45_000L, 0.75f)).isEqualTo(30_000L)
  }

  @Test
  fun formatLearningRepeatBadge_coversDefaultSingleDualSpeedAndPause() {
    assertThat(
      ReelsAudioControls.formatLearningRepeatBadge(1, 1, RepeatPauseMode.OFF, 1.0f)
    ).isEmpty()
    assertThat(
      ReelsAudioControls.formatLearningRepeatBadge(3, 1, RepeatPauseMode.OFF, 1.0f)
    ).isEqualTo("3×")
    assertThat(
      ReelsAudioControls.formatLearningRepeatBadge(1, -1, RepeatPauseMode.OFF, 1.0f)
    ).isEqualTo("∞")
    assertThat(
      ReelsAudioControls.formatLearningRepeatBadge(2, 3, RepeatPauseMode.OFF, 1.0f)
    ).isEqualTo("2×·3×")
    assertThat(
      ReelsAudioControls.formatLearningRepeatBadge(10, 25, RepeatPauseMode.OFF, 1.0f)
    ).isEqualTo("10×·25×")
    assertThat(
      ReelsAudioControls.formatLearningRepeatBadge(1, 1, RepeatPauseMode.OFF, 0.5f)
    ).isEqualTo("0.5×")
    assertThat(
      ReelsAudioControls.formatLearningRepeatBadge(1, 1, RepeatPauseMode.OFF, 1.25f)
    ).isEqualTo("1.25×")
    assertThat(
      ReelsAudioControls.formatLearningRepeatBadge(1, 1, RepeatPauseMode.OFF, 1.5f)
    ).isEqualTo("1.5×")
    assertThat(
      ReelsAudioControls.formatLearningRepeatBadge(1, 1, RepeatPauseMode.OFF, 0.75f)
    ).isEqualTo("0.75×")
    assertThat(
      ReelsAudioControls.formatLearningRepeatBadge(1, 1, RepeatPauseMode.SECONDS_2, 1.0f)
    ).isEqualTo("2s")
    assertThat(
      ReelsAudioControls.formatLearningRepeatBadge(1, 1, RepeatPauseMode.SECONDS_5, 1.0f)
    ).isEqualTo("5s")
    assertThat(
      ReelsAudioControls.formatLearningRepeatBadge(1, 1, RepeatPauseMode.MATCH_AYAH, 1.0f)
    ).isEqualTo("⏸")
  }

  @Test
  fun learningAdvance_supportsHighRepeatCountsUpTo25() {
    assertThat(ReelsAudioControls.MAX_LEARNING_PLAY_COUNT).isEqualTo(25)

    val repeat10 = ReelsAudioControls.computeLearningAdvance(
      currentAyah = 3,
      rangeStart = 1,
      rangeEnd = 5,
      ayahPlayCount = 10,
      rangePlayCount = 25,
      itemRepeatsDone = 8,
      rangeRepeatsDone = 2
    )
    assertThat(repeat10).isEqualTo(
      ReelsAudioControls.AdvanceAction.PlayAyah(
        ayah = 3,
        nextItemRepeatsDone = 9,
        nextRangeRepeatsDone = 2
      )
    )

    val wrap25thRange = ReelsAudioControls.computeLearningAdvance(
      currentAyah = 5,
      rangeStart = 1,
      rangeEnd = 5,
      ayahPlayCount = 10,
      rangePlayCount = 25,
      itemRepeatsDone = 9,
      rangeRepeatsDone = 23
    )
    assertThat(wrap25thRange).isEqualTo(
      ReelsAudioControls.AdvanceAction.PlayAyah(
        ayah = 1,
        nextItemRepeatsDone = 0,
        nextRangeRepeatsDone = 24
      )
    )

    val doneAfter25 = ReelsAudioControls.computeLearningAdvance(
      currentAyah = 5,
      rangeStart = 1,
      rangeEnd = 5,
      ayahPlayCount = 10,
      rangePlayCount = 25,
      itemRepeatsDone = 9,
      rangeRepeatsDone = 24
    )
    assertThat(doneAfter25).isEqualTo(ReelsAudioControls.AdvanceAction.Stop)
  }

  @Test
  fun previewLoopMode_persistsCyclesMigratesLegacyAndControlsAdvance() {
    // Legacy auto-next = false migrates cleanly to LOOP_INFINITE when no loop mode key exists
    ReelsPreferences.setPreviewAutoNextEnabled(context, false)
    assertThat(ReelsPreferences.getPreviewLoopMode(context)).isEqualTo(PreviewLoopMode.LOOP_INFINITE)

    ReelsPreferences.setPreviewLoopMode(context, PreviewLoopMode.LOOP_3X_NEXT)
    assertThat(ReelsPreferences.getPreviewLoopMode(context)).isEqualTo(PreviewLoopMode.LOOP_3X_NEXT)
    assertThat(ReelsPreferences.isPreviewAutoNextEnabled(context)).isTrue()

    assertThat(PreviewLoopMode.AUTO_NEXT_1X.next()).isEqualTo(PreviewLoopMode.LOOP_3X_NEXT)
    assertThat(PreviewLoopMode.LOOP_3X_NEXT.next()).isEqualTo(PreviewLoopMode.LOOP_INFINITE)
    assertThat(PreviewLoopMode.LOOP_INFINITE.next()).isEqualTo(PreviewLoopMode.AUTO_NEXT_1X)

    assertThat(PreviewAudioController.shouldAdvanceAfterReelPass(PreviewLoopMode.AUTO_NEXT_1X, 1)).isTrue()
    assertThat(PreviewAudioController.shouldAdvanceAfterReelPass(PreviewLoopMode.LOOP_3X_NEXT, 1)).isFalse()
    assertThat(PreviewAudioController.shouldAdvanceAfterReelPass(PreviewLoopMode.LOOP_3X_NEXT, 2)).isFalse()
    assertThat(PreviewAudioController.shouldAdvanceAfterReelPass(PreviewLoopMode.LOOP_3X_NEXT, 3)).isTrue()
    assertThat(PreviewAudioController.shouldAdvanceAfterReelPass(PreviewLoopMode.LOOP_INFINITE, 10)).isFalse()

    listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f).forEach { speed ->
      ReelsPreferences.setPlaybackSpeed(context, speed)
      assertThat(ReelsPreferences.getPlaybackSpeed(context)).isWithin(0.001f).of(speed)
    }
    assertThat(ReelsPreferences.normalizePlaybackSpeed(0.49f)).isWithin(0.001f).of(0.5f)
    assertThat(ReelsPreferences.normalizePlaybackSpeed(0.76f)).isWithin(0.001f).of(0.75f)
    assertThat(ReelsPreferences.normalizePlaybackSpeed(1.52f)).isWithin(0.001f).of(1.5f)
    assertThat(ReelsAudioControls.formatPlaybackSpeedLabel(0.5f)).isEqualTo("0.5×")
    assertThat(ReelsAudioControls.formatPlaybackSpeedLabel(1.5f)).isEqualTo("1.5×")
  }

  @Test
  fun bookmarksStore_handlesStarterTagsUpsertDedupNoteLimitCustomTagsCascadeAndSearch() {
    val initial = ReelsBookmarksStore.currentSnapshot(context)
    assertThat(initial.tags.map { it.id }).containsExactly(
      ReelsBookmarksStore.TAG_READ_LATER,
      ReelsBookmarksStore.TAG_MEMORIZE,
      ReelsBookmarksStore.TAG_STUDY,
      ReelsBookmarksStore.TAG_MAKE_VIDEO
    ).inOrder()
    assertThat(initial.items).isEmpty()

    val longNote = "n".repeat(350)
    val saved = ReelsBookmarksStore.upsertBookmark(
      context = context,
      sura = 2,
      startAyah = 255,
      endAyah = 255,
      tagIds = listOf(ReelsBookmarksStore.TAG_MEMORIZE),
      note = longNote
    )
    assertThat(saved.note.length).isEqualTo(ReelsBookmarksStore.MAX_NOTE_LENGTH)

    val customTag = ReelsBookmarksStore.createCustomTag(context, "Khutbah")
    assertThat(customTag).isNotNull()
    assertThat(ReelsBookmarksStore.createCustomTag(context, "khutbah")).isNull()
    assertThat(ReelsBookmarksStore.renameCustomTag(context, ReelsBookmarksStore.TAG_READ_LATER, "Later")).isFalse()
    assertThat(ReelsBookmarksStore.deleteCustomTag(context, ReelsBookmarksStore.TAG_MEMORIZE)).isFalse()
    assertThat(ReelsBookmarksStore.renameCustomTag(context, customTag!!.id, "Jumuah")).isTrue()

    val updated = ReelsBookmarksStore.upsertBookmark(
      context = context,
      sura = 2,
      startAyah = 255,
      endAyah = 255,
      tagIds = listOf(customTag.id),
      note = "Ayat al-Kursi reflection"
    )
    assertThat(updated.createdAtMs).isEqualTo(saved.createdAtMs)
    assertThat(ReelsBookmarksStore.currentSnapshot(context).items).hasSize(1)

    // Cold reload from JSON file verifies schemaVersion and persistence
    ReelsBookmarksStore.resetForTesting(null)
    val rawJson = JSONObject(ReelsBookmarksStore.storageFileOverride!!.readText())
    assertThat(rawJson.getInt("schemaVersion")).isEqualTo(ReelsBookmarksStore.SCHEMA_VERSION)
    val reloaded = ReelsBookmarksStore.currentSnapshot(context)
    assertThat(reloaded.items).hasSize(1)
    assertThat(reloaded.tags.firstOrNull { it.id == customTag.id }?.name).isEqualTo("Jumuah")

    // Search across surah name, sura:ayah ref, tag name, and note text
    val surahNames = mapOf(2 to "Al-Baqarah", 18 to "Al-Kahf")
    assertThat(ReelsBookmarksStore.filterItems(reloaded, null, "baqarah", surahNames)).hasSize(1)
    assertThat(ReelsBookmarksStore.filterItems(reloaded, null, "2:255", surahNames)).hasSize(1)
    assertThat(ReelsBookmarksStore.filterItems(reloaded, null, "jumuah", surahNames)).hasSize(1)
    assertThat(ReelsBookmarksStore.filterItems(reloaded, null, "kursi", surahNames)).hasSize(1)
    assertThat(ReelsBookmarksStore.filterItems(reloaded, null, "nonexistent", surahNames)).isEmpty()

    // Deleting custom tag cascades lone orphaned item back to read_later
    assertThat(ReelsBookmarksStore.deleteCustomTag(context, customTag.id)).isTrue()
    val afterCascade = ReelsBookmarksStore.currentSnapshot(context)
    assertThat(afterCascade.items.single().tagIds).containsExactly(ReelsBookmarksStore.TAG_READ_LATER)

    // Quick toggle saves under Read Later, preserves existing note/tags, and removeBookmarkByRange removes it
    val quickSaved = ReelsBookmarksStore.quickToggleReadLater(context, 18, 1, 10)
    assertThat(quickSaved.tagIds).containsExactly(ReelsBookmarksStore.TAG_READ_LATER)
    assertThat(ReelsBookmarksStore.isSaved(context, 18, 1, 10)).isTrue()
    ReelsBookmarksStore.upsertBookmark(
      context = context,
      sura = 18,
      startAyah = 1,
      endAyah = 10,
      tagIds = listOf(ReelsBookmarksStore.TAG_STUDY),
      note = "Friday surah"
    )
    val reSaved = ReelsBookmarksStore.quickToggleReadLater(context, 18, 1, 10)
    assertThat(reSaved.tagIds).containsAtLeast(
      ReelsBookmarksStore.TAG_READ_LATER,
      ReelsBookmarksStore.TAG_STUDY
    )
    assertThat(reSaved.note).isEqualTo("Friday surah")
    ReelsBookmarksStore.removeBookmarkByRange(context, 18, 1, 10)
    assertThat(ReelsBookmarksStore.isSaved(context, 18, 1, 10)).isFalse()
  }

  @Test
  fun bookmarksSnapshot_findForAyah_matchesRangeAndPrefersExactSingleAyah() {
    val rangeItem = ReelsBookmarksStore.upsertBookmark(
      context = context,
      sura = 2,
      startAyah = 255,
      endAyah = 257,
      tagIds = listOf(ReelsBookmarksStore.TAG_MEMORIZE),
      note = "Kursi section",
      nowMs = 1_000L
    )
    val snapshotAfterRange = ReelsBookmarksStore.currentSnapshot(context)
    assertThat(snapshotAfterRange.findForAyah(2, 256)?.id).isEqualTo(rangeItem.id)
    assertThat(snapshotAfterRange.findForAyah(2, 254)).isNull()

    val exactItem = ReelsBookmarksStore.upsertBookmark(
      context = context,
      sura = 2,
      startAyah = 256,
      endAyah = 256,
      tagIds = listOf(ReelsBookmarksStore.TAG_STUDY),
      note = "Exact ayah",
      nowMs = 2_000L
    )
    val snapshotWithBoth = ReelsBookmarksStore.currentSnapshot(context)
    assertThat(snapshotWithBoth.findForAyah(2, 256)?.id).isEqualTo(exactItem.id)
    assertThat(snapshotWithBoth.findForAyah(2, 255)?.id).isEqualTo(rangeItem.id)
  }
}
