package com.hisnulmuslimdua.reels

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import com.quran.mobile.feature.sharestudio.RemoteAyahBackgroundItem
import com.quran.mobile.feature.sharestudio.ShareStudioQari
import java.util.Calendar
import kotlin.random.Random

enum class ReelsHomeTab {
  HOME,
  QURAN,
  PREVIEW,
  MY_VIDEOS
}

enum class ForYouTopic(@StringRes val labelResId: Int) {
  CURATED(R.string.reels_feed_topic_all),
  MERCY(R.string.reels_feed_topic_mercy),
  PATIENCE(R.string.reels_feed_topic_patience),
  DUA(R.string.reels_feed_topic_prayer),
  SHORT_SURAHS(R.string.reels_feed_topic_short);

  companion object {
    fun fromTag(tag: String?): ForYouTopic {
      return when (tag?.trim()?.lowercase()) {
        "mercy", "rahmah" -> MERCY
        "patience", "sabr", "peace", "sabr_peace" -> PATIENCE
        "dua", "prayer", "tawbah", "dua_tawbah" -> DUA
        "short", "shorts", "short_surahs", "short-surahs" -> SHORT_SURAHS
        else -> CURATED
      }
    }
  }
}

data class ForYouReelEntry(
  val sura: Int,
  val startAyah: Int,
  val endAyah: Int,
  val topic: ForYouTopic,
  val paletteIndex: Int,
  val backgroundId: String? = null,
  val qariId: Int? = null
) {
  val key: String get() = "${topic.name}_${sura}_${startAyah}_${endAyah}"
}

data class ForYouBackdropGradient(
  val top: Color,
  val middle: Color,
  val bottom: Color
)

object ForYouReelsCatalog {

  val gradients: List<ForYouBackdropGradient> = listOf(
    ForYouBackdropGradient(
      top = Color(0xFF0A332A),
      middle = Color(0xFF041D18),
      bottom = Color(0xFF080D0C)
    ),
    ForYouBackdropGradient(
      top = Color(0xFF282038),
      middle = Color(0xFF141122),
      bottom = Color(0xFF080D0C)
    ),
    ForYouBackdropGradient(
      top = Color(0xFF3A2314),
      middle = Color(0xFF1D130D),
      bottom = Color(0xFF080D0C)
    ),
    ForYouBackdropGradient(
      top = Color(0xFF0E2A3D),
      middle = Color(0xFF081924),
      bottom = Color(0xFF080D0C)
    ),
    ForYouBackdropGradient(
      top = Color(0xFF163628),
      middle = Color(0xFF0B1F17),
      bottom = Color(0xFF080D0C)
    )
  )

  fun nextSessionShuffleSeed(): Int = Random.nextInt(1, Int.MAX_VALUE)

  fun buildFeed(
    surahs: List<ReelsSurahInfo>,
    dailyVerseFeed: ReelsDailyVerseFeed,
    topic: ForYouTopic,
    shuffleSeed: Int = 0,
    fallbackTargetEntry: ReelsDailyVerseEntry? = null,
    now: Calendar = Calendar.getInstance()
  ): List<ForYouReelEntry> {
    val ayahCountBySura = surahs.associate { it.number to it.ayahCount }
    val seen = HashSet<String>()

    fun appendEntry(
      target: MutableList<ForYouReelEntry>,
      sura: Int,
      start: Int,
      end: Int,
      entryTopic: ForYouTopic,
      paletteIdx: Int,
      backgroundId: String? = null,
      qariId: Int? = null
    ) {
      val maxAyah = ayahCountBySura[sura] ?: return
      if (maxAyah <= 0) return
      val s = start.coerceIn(1, maxAyah)
      val e = end.coerceIn(s, minOf(maxAyah, s + 6))
      val dedupKey = "$sura:$s-$e"
      if (seen.add(dedupKey)) {
        target.add(
          ForYouReelEntry(
            sura = sura,
            startAyah = s,
            endAyah = e,
            topic = entryTopic,
            paletteIndex = ((paletteIdx % gradients.size) + gradients.size) % gradients.size,
            backgroundId = backgroundId?.takeIf { it.isNotBlank() },
            qariId = qariId?.takeIf { it >= 0 }
          )
        )
      }
    }

    val pinnedEntries = ArrayList<ForYouReelEntry>(1)
    val primaryEntries = ArrayList<ForYouReelEntry>()
    val secondaryEntries = ArrayList<ForYouReelEntry>()

    if (topic == ForYouTopic.CURATED) {
      val todayIso = ReelsDailyVerseCatalog.formatIsoDate(now)
      dailyVerseFeed.pinned
        ?.takeIf { !ReelsDailyVerseCatalog.isExpired(dailyVerseFeed.pinnedExpiresAt, todayIso) }
        ?.let { pinned ->
          appendEntry(
            target = pinnedEntries,
            sura = pinned.sura,
            start = pinned.startAyah,
            end = pinned.endAyah,
            entryTopic = ForYouTopic.fromTag(pinned.tag),
            paletteIdx = 0,
            backgroundId = pinned.backgroundId,
            qariId = pinned.qariId
          )
        }
      dailyVerseFeed.previewVerses.forEachIndexed { idx, entry ->
        appendEntry(
          target = primaryEntries,
          sura = entry.sura,
          start = entry.startAyah,
          end = entry.endAyah,
          entryTopic = ForYouTopic.fromTag(entry.tag),
          paletteIdx = idx,
          backgroundId = entry.backgroundId,
          qariId = entry.qariId
        )
      }
      dailyVerseFeed.verses.forEachIndexed { idx, entry ->
        appendEntry(
          target = secondaryEntries,
          sura = entry.sura,
          start = entry.startAyah,
          end = entry.endAyah,
          entryTopic = ForYouTopic.fromTag(entry.tag),
          paletteIdx = idx,
          backgroundId = entry.backgroundId,
          qariId = entry.qariId
        )
      }
    } else {
      val combinedJsonEntries = dailyVerseFeed.previewVerses + dailyVerseFeed.verses
      combinedJsonEntries
        .filter { ForYouTopic.fromTag(it.tag) == topic }
        .forEachIndexed { idx, entry ->
          appendEntry(
            target = primaryEntries,
            sura = entry.sura,
            start = entry.startAyah,
            end = entry.endAyah,
            entryTopic = topic,
            paletteIdx = idx,
            backgroundId = entry.backgroundId,
            qariId = entry.qariId
          )
        }
    }

    if (topic == ForYouTopic.CURATED && fallbackTargetEntry != null) {
      appendEntry(
        target = pinnedEntries,
        sura = fallbackTargetEntry.sura,
        start = fallbackTargetEntry.startAyah,
        end = fallbackTargetEntry.endAyah,
        entryTopic = ForYouTopic.fromTag(fallbackTargetEntry.tag),
        paletteIdx = 0,
        backgroundId = fallbackTargetEntry.backgroundId,
        qariId = fallbackTargetEntry.qariId
      )
    }

    if (shuffleSeed <= 0) {
      return pinnedEntries + primaryEntries + secondaryEntries
    }

    val rng = Random(shuffleSeed)
    if (primaryEntries.size > 1) primaryEntries.shuffle(rng)
    if (secondaryEntries.size > 1) secondaryEntries.shuffle(rng)
    return pinnedEntries + primaryEntries + secondaryEntries
  }

  /** Finds the index of the reel matching [target]'s surah and ayah range, or `-1`. */
  fun findEntryIndex(
    entries: List<ForYouReelEntry>,
    target: ReelsDailyVerseEntry
  ): Int = entries.indexOfFirst {
    it.sura == target.sura && it.startAyah == target.startAyah && it.endAyah == target.endAyah
  }

  /**
   * Assigns a background for a card: honors an explicit [preferredBackgroundId] from JSON when
   * present in [catalogItems], otherwise cycles stably through cached then remaining items.
   */
  fun pickBackgroundForIndex(
    index: Int,
    catalogItems: List<RemoteAyahBackgroundItem>,
    cachedVideoIds: Set<String>,
    preferredBackgroundId: String? = null
  ): RemoteAyahBackgroundItem? {
    if (catalogItems.isEmpty()) return null
    if (!preferredBackgroundId.isNullOrBlank()) {
      catalogItems.firstOrNull { it.id == preferredBackgroundId }?.let { return it }
    }
    val cachedVideos = catalogItems.filter { it.isVideo && it.id in cachedVideoIds }
    val allVideos = catalogItems.filter { it.isVideo }
    val ordered = when {
      allVideos.isNotEmpty() -> {
        val remaining = allVideos.filterNot { it.id in cachedVideoIds }
        cachedVideos + remaining
      }
      else -> catalogItems
    }
    if (ordered.isEmpty()) return null
    return ordered[((index % ordered.size) + ordered.size) % ordered.size]
  }

  /**
   * Resolves the active reciter for a reel: explicit [overrideQariId] (manual user lock) takes
   * precedence over curated [entryQariId] (Auto mode), then falls back to [defaultQariId].
   */
  fun pickQariForEntry(
    availableQaris: List<ShareStudioQari>,
    overrideQariId: Int?,
    entryQariId: Int?,
    defaultQariId: Int,
    fallbackQari: (List<ShareStudioQari>) -> ShareStudioQari? = { it.firstOrNull() }
  ): ShareStudioQari? {
    if (availableQaris.isEmpty()) return null
    if (overrideQariId != null) {
      availableQaris.firstOrNull { it.id == overrideQariId }?.let { return it }
    }
    if (entryQariId != null) {
      availableQaris.firstOrNull { it.id == entryQariId }?.let { return it }
    }
    return availableQaris.firstOrNull { it.id == defaultQariId }
      ?: fallbackQari(availableQaris)
  }

  /**
   * Collects distinct gapless reciters needed by upcoming reels in [offsets] ahead of
   * [settledPage], mirroring how Preview prefetches upcoming videos without fetching all Qaris.
   */
  fun collectUpcomingQarisForPrefetch(
    settledPage: Int,
    virtualPageCount: Int,
    entries: List<ForYouReelEntry>,
    availableQaris: List<ShareStudioQari>,
    overrideQariId: Int?,
    defaultQariId: Int,
    offsets: List<Int> = listOf(1, 2, 3),
    fallbackQari: (List<ShareStudioQari>) -> ShareStudioQari? = { it.firstOrNull() }
  ): List<ShareStudioQari> {
    if (settledPage < 0 || entries.isEmpty() || availableQaris.isEmpty() || overrideQariId != null) {
      return emptyList()
    }
    val seenQariIds = HashSet<Int>()
    pickQariForEntry(
      availableQaris = availableQaris,
      overrideQariId = null,
      entryQariId = entries[settledPage % entries.size].qariId,
      defaultQariId = defaultQariId,
      fallbackQari = fallbackQari
    )?.let { active -> seenQariIds.add(active.id) }

    val result = ArrayList<ShareStudioQari>(offsets.size)
    for (offset in offsets) {
      if (offset <= 0) continue
      val targetPage = settledPage + offset
      if (targetPage >= virtualPageCount) break
      val upcomingEntry = entries[targetPage % entries.size]
      val qari = pickQariForEntry(
        availableQaris = availableQaris,
        overrideQariId = null,
        entryQariId = upcomingEntry.qariId,
        defaultQariId = defaultQariId,
        fallbackQari = fallbackQari
      ) ?: continue
      if (qari.isGapless && seenQariIds.add(qari.id)) {
        result.add(qari)
      }
    }
    return result
  }
}
