package com.hisnulmuslimdua.reels

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaPlayer
import android.net.Uri
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes as Media3AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ExtractorsFactory
import com.quran.labs.androidquran.common.audio.DynamicQariCatalog
import com.quran.mobile.feature.sharestudio.AyahVideoExporter
import com.quran.mobile.feature.sharestudio.MpegPrecisionAudio
import com.quran.mobile.feature.sharestudio.RecitationMilestoneTracker
import com.quran.mobile.feature.sharestudio.ShareStudioDependencies
import com.quran.mobile.feature.sharestudio.ShareStudioQari
import timber.log.Timber
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipInputStream
import kotlin.math.max
import kotlin.math.min

data class PreviewAyahTimingCue(
  val ayah: Int,
  val startMs: Long,
  val endMs: Long
)

data class PreviewMpegHeadInfo(
  val id3EndOffset: Int,
  val bitrateKbps: Int,
  val sampleRateHz: Int,
  val firstFrameOffset: Int,
  val hasXingOrVbriHeader: Boolean = false,
  val isConsistentCbrFrames: Boolean = true
)

data class PreviewCbrSlicePlan(
  val rangeStartByte: Long,
  val rangeEndByteInclusive: Long,
  val estimatedTotalAudioBytes: Long
)

sealed class PreviewAudioSource {
  data class LocalGaplessRange(
    val surahFile: File,
    val dbPath: String?,
    val sura: Int,
    val startAyah: Int,
    val endAyah: Int,
    val qariId: Int = -1,
    val localDbTargetPath: String? = null,
    val gaplessDbZipUrl: String? = null,
    val fallbackPartialRange: PartialRangeGapless? = null
  ) : PreviewAudioSource()

  data class PerAyahClips(
    val qariId: Int,
    val sura: Int,
    val ayahUrls: List<Pair<Int, String>>,
    val cacheDir: File,
    val fallbackGapless: PartialRangeGapless,
    val basmalaUrl: String? = null,
    val localDirPath: String = ""
  ) : PreviewAudioSource()

  data class PlayableClipSpec(
    val displayAyah: Int,
    val cacheFileName: String,
    val url: String,
    val isOptionalBasmala: Boolean = false
  )

  data class PartialRangeGapless(
    val qariId: Int,
    val mp3Url: String,
    val gaplessDbZipUrl: String?,
    val localDbPath: String?,
    val sura: Int,
    val startAyah: Int,
    val endAyah: Int,
    val cacheDir: File,
    val perAyahFallback: PerAyahClips? = null
  ) : PreviewAudioSource()
}

/**
 * Resolves lightweight per-ayah or partial byte-range audio strictly for the Preview tab
 * so previewing ayahs never triggers full-surah (90–191 MB) downloads.
 */
object PreviewAudioResolver {

  internal const val SLICE_META_PREFIX = "v3:"

  fun formatSurahMp3Url(urlTemplateOrBase: String, sura: Int): String {
    val trimmed = urlTemplateOrBase.trim()
    return when {
      "%03d%03d" in trimmed || "%d%d" in trimmed -> trimmed
      "%03d" in trimmed || "%d" in trimmed -> String.format(Locale.US, trimmed, sura)
      else -> "${trimmed.trimEnd('/')}/${String.format(Locale.US, "%03d.mp3", sura)}"
    }
  }

  fun formatPerAyahMp3Url(baseOrTemplate: String, sura: Int, ayah: Int): String {
    val trimmed = baseOrTemplate.trim()
    return when {
      "%03d%03d" in trimmed || "%d%d" in trimmed -> String.format(Locale.US, trimmed, sura, ayah)
      else -> "${trimmed.trimEnd('/')}/${String.format(Locale.US, "%03d%03d.mp3", sura, ayah)}"
    }
  }

  fun resolvePerAyahBaseUrl(qari: ShareStudioQari): String? {
    DynamicQariCatalog.resolveMemoryPerAyahBaseUrl(
      qariId = qari.id,
      target = DynamicQariCatalog.TARGET_VIDEO
    )?.let { return it }
    if (!qari.isGapless) {
      val trimmed = qari.url.trim()
      return trimmed.takeIf { it.isNotEmpty() }
    }
    val key = "${qari.databaseName.orEmpty()}|${qari.url}|${qari.name}".lowercase()
    return when {
      "minshawi" in key && ("kids" in key || "repeat" in key || "teacher" in key) ->
        "https://everyayah.com/data/Minshawy_Teacher_128kbps/"
      "minshawi" in key || "minshaawee" in key ->
        "https://everyayah.com/data/Minshawy_Murattal_128kbps/"
      "husary" in key && "muallim" in key ->
        "https://everyayah.com/data/Husary_Muallim_128kbps/"
      "husary" in key || "husaree" in key ->
        "https://everyayah.com/data/Husary_128kbps/"
      "basfar" in key ->
        "https://everyayah.com/data/Abdullah_Basfar_192kbps/"
      "sudais" in key || "sudays" in key ->
        "https://everyayah.com/data/Abdurrahmaan_As-Sudais_192kbps/"
      "shuraym" in key || "shuraim" in key ->
        "https://everyayah.com/data/Saood_ash-Shuraym_128kbps/"
      "muaiqly" in key || "mu3aiqly" in key ->
        "https://everyayah.com/data/MaherAlMuaiqly128kbps/"
      "ghaamidi" in key || "ghamadi" in key || "ghamdi" in key ->
        "https://everyayah.com/data/Ghamadi_40kbps/"
      "dussary" in key || "dusary" in key ->
        "https://everyayah.com/data/Yasser_Ad-Dussary_128kbps/"
      "alafasy" in key || "3afaasee" in key ->
        "https://everyayah.com/data/Alafasy_128kbps/"
      "qatami" in key ->
        "https://everyayah.com/data/Nasser_Alqatami_128kbps/"
      "abdulbaset" in key || "abdul_basit" in key || "abdulbasit" in key ->
        "https://everyayah.com/data/Abdul_Basit_Murattal_192kbps/"
      "hani" in key || "rifa3ee" in key ->
        "https://everyayah.com/data/Hani_Rifai_192kbps/"
      "shatri" in key || "shaatree" in key || "shaatri" in key ->
        "https://everyayah.com/data/Abu_Bakr_Ash-Shaatree_128kbps/"
      else -> null
    }
  }

  internal fun resolveLocalTimingDbPath(cacheRootDir: File, qari: ShareStudioQari): String? {
    val configured = qari.databasePath?.takeIf { it.isNotBlank() }?.let(::File)
    if (configured != null && configured.exists() && configured.length() >= 4096L) {
      return configured.absolutePath
    }
    if (qari.localDirPath.isNotBlank()) {
      val localDir = File(qari.localDirPath)
      val localDb = localDir.listFiles()
        ?.asSequence()
        ?.filter { it.isFile && it.extension.equals("db", ignoreCase = true) && it.length() >= 4096L }
        ?.sortedBy { it.name }
        ?.firstOrNull()
      if (localDb != null) {
        return localDb.absolutePath
      }
    }
    val cachedDb = File(cacheRootDir, "preview_timing_dbs/qari_${qari.id}.db")
    if (cachedDb.exists() && cachedDb.length() >= 4096L) {
      return cachedDb.absolutePath
    }
    return null
  }

  fun resolveSource(
    cacheRootDir: File,
    qari: ShareStudioQari,
    sura: Int,
    startAyah: Int,
    endAyah: Int
  ): PreviewAudioSource {
    val s = min(startAyah, endAyah).coerceAtLeast(1)
    val e = max(startAyah, endAyah)

    val mp3Url = formatSurahMp3Url(qari.url, sura)
    val slicesDir = File(cacheRootDir, "preview_ayah_slices")
    val gaplessFallback = PreviewAudioSource.PartialRangeGapless(
      qariId = qari.id,
      mp3Url = mp3Url,
      gaplessDbZipUrl = qari.gaplessDatabaseZipUrl,
      localDbPath = qari.databasePath,
      sura = sura,
      startAyah = s,
      endAyah = e,
      cacheDir = slicesDir
    )

    val perAyahBase = resolvePerAyahBaseUrl(qari)
    val perAyahClips = perAyahBase?.let { base ->
      val basmalaUrl = if (s == 1 && sura != 1 && sura != 9) {
        formatPerAyahMp3Url(base, 1, 1)
      } else {
        null
      }
      val urls = (s..e).map { ayah ->
        ayah to formatPerAyahMp3Url(base, sura, ayah)
      }
      PreviewAudioSource.PerAyahClips(
        qariId = qari.id,
        sura = sura,
        ayahUrls = urls,
        cacheDir = File(cacheRootDir, "preview_ayah_audio"),
        fallbackGapless = gaplessFallback,
        basmalaUrl = basmalaUrl,
        localDirPath = qari.localDirPath
      )
    }

    val surahFileName = String.format(Locale.US, "%03d.mp3", sura)
    val localSurahFile = if (qari.localDirPath.isNotBlank()) {
      File(qari.localDirPath, surahFileName)
    } else {
      null
    }
    val localDbPath = resolveLocalTimingDbPath(cacheRootDir, qari)
    val hasGaplessTimingSource = localDbPath != null ||
      !qari.gaplessDatabaseZipUrl.isNullOrBlank() ||
      !qari.databasePath.isNullOrBlank()
    if (localSurahFile != null &&
      localSurahFile.exists() &&
      localSurahFile.length() > 4_096L &&
      (qari.isGapless || hasGaplessTimingSource) &&
      hasGaplessTimingSource
    ) {
      return PreviewAudioSource.LocalGaplessRange(
        surahFile = localSurahFile,
        dbPath = localDbPath,
        sura = sura,
        startAyah = s,
        endAyah = e,
        qariId = qari.id,
        localDbTargetPath = qari.databasePath,
        gaplessDbZipUrl = qari.gaplessDatabaseZipUrl,
        fallbackPartialRange = gaplessFallback.copy(perAyahFallback = perAyahClips)
      )
    }

    // Prefer gapless HTTP 206 byte-range slices first whenever the Qari is gapless and has
    // a timing DB source, keeping EveryAyah strictly as automatic fallback (e.g. VBR or non-206).
    val hasRemoteOrLocalGaplessDb = localDbPath != null || !qari.gaplessDatabaseZipUrl.isNullOrBlank()
    if (qari.isGapless && hasRemoteOrLocalGaplessDb) {
      return gaplessFallback.copy(perAyahFallback = perAyahClips)
    }

    if (perAyahClips != null) {
      return perAyahClips
    }

    return gaplessFallback
  }

  fun buildPlayableClips(source: PreviewAudioSource.PerAyahClips): List<PreviewAudioSource.PlayableClipSpec> {
    val result = ArrayList<PreviewAudioSource.PlayableClipSpec>(source.ayahUrls.size + 1)
    val basmalaUrl = source.basmalaUrl
    if (!basmalaUrl.isNullOrBlank()) {
      result.add(
        PreviewAudioSource.PlayableClipSpec(
          displayAyah = source.ayahUrls.firstOrNull()?.first ?: 1,
          cacheFileName = "001001.mp3",
          url = basmalaUrl,
          isOptionalBasmala = true
        )
      )
    }
    source.ayahUrls.forEach { (ayah, url) ->
      result.add(
        PreviewAudioSource.PlayableClipSpec(
          displayAyah = ayah,
          cacheFileName = String.format(Locale.US, "%03d%03d.mp3", source.sura, ayah),
          url = url,
          isOptionalBasmala = false
        )
      )
    }
    return result
  }

  fun parseGaplessRangeCues(
    rawTimings: List<Pair<Int, Long>>,
    startAyah: Int,
    endAyah: Int,
    sura: Int = 0
  ): List<PreviewAyahTimingCue> {
    if (rawTimings.isEmpty()) return emptyList()
    val sorted = rawTimings.sortedWith(compareBy<Pair<Int, Long>> { it.first }.thenBy { it.second })
    val s = min(startAyah, endAyah).coerceAtLeast(1)
    val e = max(startAyah, endAyah)
    val includesLeadingBasmala = s == 1 && sura != 1 && sura != 9
    val cues = ArrayList<PreviewAyahTimingCue>(e - s + 1)
    for (ayah in s..e) {
      val idx = sorted.indexOfFirst { it.first == ayah }
      if (idx < 0) continue
      val verseStartMs = sorted[idx].second.coerceAtLeast(0L)
      val startMs = if (ayah == 1 && includesLeadingBasmala) {
        sorted.firstOrNull { it.first == 0 }?.second?.coerceAtLeast(0L)?.coerceAtMost(verseStartMs) ?: 0L
      } else {
        verseStartMs
      }
      val nextEntry = sorted.firstOrNull { it.first > ayah }
      val endMs = when {
        nextEntry != null && nextEntry.second > verseStartMs -> nextEntry.second
        else -> Long.MAX_VALUE
      }
      cues.add(PreviewAyahTimingCue(ayah = ayah, startMs = startMs, endMs = endMs))
    }
    return cues
  }

  internal fun buildPerAyahExportSegment(
    qariName: String,
    sura: Int,
    clipFiles: List<Pair<Int, File>>,
    durationProvider: (File) -> Long?
  ): AyahVideoExporter.AudioSegment? {
    if (clipFiles.isEmpty()) return null
    val parts = ArrayList<AyahVideoExporter.AudioTrackPart>(clipFiles.size)
    val cues = ArrayList<AyahVideoExporter.AyahAudioCue>(clipFiles.size)
    var cumulativeMs = 0L
    clipFiles.forEachIndexed { idx, (ayahNum, file) ->
      parts.add(AyahVideoExporter.AudioTrackPart(file = file, startMs = 0L, endMs = Long.MAX_VALUE))
      val durMs = durationProvider(file)?.takeIf { it > 0L }
      val endMs = if (durMs != null) cumulativeMs + durMs else Long.MAX_VALUE
      cues.add(
        AyahVideoExporter.AyahAudioCue(
          sura = sura,
          ayah = ayahNum,
          relativeStartMs = cumulativeMs,
          relativeEndMs = endMs,
          partIndex = idx
        )
      )
      if (durMs != null) {
        cumulativeMs += durMs
      }
    }
    return AyahVideoExporter.AudioSegment(
      file = parts.first().file,
      startMs = 0L,
      endMs = Long.MAX_VALUE,
      qariName = qariName,
      parts = parts,
      ayahCues = cues
    )
  }

  internal fun refineGaplessRangeCues(
    audioFile: File,
    sliceStartMs: Long,
    cues: List<PreviewAyahTimingCue>
  ): List<PreviewAyahTimingCue> {
    if (cues.isEmpty()) return cues
    val refined = MpegPrecisionAudio.refineGaplessAyahBounds(
      file = audioFile,
      sliceStartMs = sliceStartMs,
      rawBounds = cues.map { it.ayah to (it.startMs to it.endMs) }
    )
    return cues.mapIndexed { idx, cue ->
      val bounds = refined[idx].second
      cue.copy(startMs = bounds.first, endMs = bounds.second)
    }
  }

  internal fun buildGaplessExportSegment(
    qariName: String,
    sura: Int,
    audioFile: File,
    cues: List<PreviewAyahTimingCue>,
    sliceStartMs: Long
  ): AyahVideoExporter.AudioSegment? {
    val refinedCues = refineGaplessRangeCues(audioFile, sliceStartMs, cues)
    if (refinedCues.isEmpty()) return null
    val firstStartMs = refinedCues.first().startMs
    val lastEndMs = refinedCues.last().endMs
    val partStartMs = (firstStartMs - sliceStartMs).coerceAtLeast(0L)
    val partEndMs = if (lastEndMs == Long.MAX_VALUE) {
      Long.MAX_VALUE
    } else {
      (lastEndMs - sliceStartMs).coerceAtLeast(partStartMs + 500L)
    }
    val exportCues = refinedCues.map { cue ->
      val relStart = (cue.startMs - firstStartMs).coerceAtLeast(0L)
      val relEnd = if (cue.endMs == Long.MAX_VALUE) {
        Long.MAX_VALUE
      } else {
        (cue.endMs - firstStartMs).coerceAtLeast(relStart + 250L)
      }
      AyahVideoExporter.AyahAudioCue(
        sura = sura,
        ayah = cue.ayah,
        relativeStartMs = relStart,
        relativeEndMs = relEnd,
        partIndex = 0,
        audioStartMs = cue.startMs
      )
    }
    return AyahVideoExporter.AudioSegment(
      file = audioFile,
      startMs = partStartMs,
      endMs = partEndMs,
      qariName = qariName,
      parts = listOf(AyahVideoExporter.AudioTrackPart(audioFile, partStartMs, partEndMs)),
      ayahCues = exportCues
    )
  }

  fun estimateSurahTotalMs(rawTimings: List<Pair<Int, Long>>): Long {
    val maxTime = rawTimings.maxOfOrNull { it.second } ?: 0L
    return maxTime.coerceAtLeast(0L)
  }

  fun parseId3v2Length(header: ByteArray): Int =
    (MpegPrecisionAudio.parseId3v2Length(header) ?: 0L)
      .coerceIn(0L, Int.MAX_VALUE.toLong())
      .toInt()

  private fun parseFrameAt(bytes: ByteArray, offset: Int): MpegPrecisionAudio.MpegFrameInfo? {
    if (offset < 0 || offset + 4 > bytes.size) return null
    return MpegPrecisionAudio.parseLayer3Header(MpegPrecisionAudio.readBigEndianInt(bytes, offset))
  }

  private fun findSynchronizedFrameIndex(bytes: ByteArray, scanStart: Int, scanLimit: Int): Int {
    val limit = min(bytes.size - 8, scanLimit)
    var i = scanStart.coerceAtLeast(0)
    while (i <= limit) {
      val first = parseFrameAt(bytes, i)
      if (first != null) {
        val nextOffset = i + first.frameSize
        if (nextOffset + 4 <= bytes.size) {
          val second = parseFrameAt(bytes, nextOffset)
          if (second != null &&
            second.sampleRate == first.sampleRate &&
            second.versionBits == first.versionBits
          ) {
            return i
          }
        }
      }
      i++
    }
    return -1
  }

  fun snapToFirstMpegFrame(chunk: ByteArray, scanStart: Int = 0): Int {
    val idx = findSynchronizedFrameIndex(chunk, scanStart, chunk.size - 8)
    return if (idx >= 0) idx else 0
  }

  fun hasConsistentCbrBitrate(
    chunk: ByteArray,
    scanStart: Int,
    expectedBitrateKbps: Int,
    maxFramesToCheck: Int = 24
  ): Boolean {
    var cursor = scanStart.coerceAtLeast(0)
    var matchedFrames = 0
    while (matchedFrames < maxFramesToCheck && cursor + 4 <= chunk.size) {
      val frame = parseFrameAt(chunk, cursor) ?: break
      if (frame.bitrateKbps != expectedBitrateKbps) return false
      matchedFrames++
      cursor += frame.frameSize
    }
    return matchedFrames >= 2
  }

  fun inspectMpegStreamHead(headerBytes: ByteArray): PreviewMpegHeadInfo? {
    val id3End = parseId3v2Length(headerBytes).coerceAtMost(headerBytes.size)
    return inspectMpegAudioFrames(
      bytes = headerBytes,
      scanStart = id3End,
      id3EndOffset = id3End,
      bytesFileOffset = 0
    )
  }

  fun inspectMpegAudioFrames(
    bytes: ByteArray,
    scanStart: Int,
    id3EndOffset: Int,
    bytesFileOffset: Int = 0
  ): PreviewMpegHeadInfo? {
    val i = findSynchronizedFrameIndex(bytes, scanStart, scanStart + 32_768)
    if (i < 0) return null
    val first = parseFrameAt(bytes, i) ?: return null
    val nextOffset = i + first.frameSize
    val second = parseFrameAt(bytes, nextOffset) ?: return null

    // Frame 0 may carry a LAME "Info" (CBR) or "Xing"/"VBRI" (VBR) header at a different bitrate;
    // always sample audio bitrate/offset after that header frame, and only reject Xing/VBRI for
    // CBR byte-range slicing so CBR QDC word-sync reciters (Sudais, Shuraym, Alafasy, etc.) stay
    // on gapless slices with full word timings instead of falling back to untimed per-ayah clips.
    val hasMetaTag = MpegPrecisionAudio.containsMetadataTag(bytes, i, first.frameSize, includeInfo = true)
    val hasVbrHeader = MpegPrecisionAudio.containsMetadataTag(bytes, i, first.frameSize, includeInfo = false)
    val audioFirstFrame = if (hasMetaTag) second else first
    val audioBitrateKbps = audioFirstFrame.bitrateKbps
    val audioSampleRateHz = audioFirstFrame.sampleRate

    var consistentBitrate = true
    var cursor = if (hasMetaTag) nextOffset + second.frameSize else nextOffset
    var checkedFrames = 1
    while (checkedFrames < 32 && cursor + 4 <= bytes.size) {
      val frame = parseFrameAt(bytes, cursor) ?: break
      if (frame.bitrateKbps != audioBitrateKbps) {
        consistentBitrate = false
        break
      }
      cursor += frame.frameSize
      checkedFrames++
    }

    return PreviewMpegHeadInfo(
      id3EndOffset = id3EndOffset,
      bitrateKbps = audioBitrateKbps,
      sampleRateHz = audioSampleRateHz,
      firstFrameOffset = bytesFileOffset + if (hasMetaTag) nextOffset else i,
      hasXingOrVbriHeader = hasVbrHeader,
      isConsistentCbrFrames = consistentBitrate
    )
  }

  fun isSafeForCbrByteSlice(
    totalContentLength: Long,
    headInfo: PreviewMpegHeadInfo,
    surahTotalMs: Long,
    targetStartMs: Long,
    hasExactSurahDuration: Boolean = true
  ): Boolean {
    if (headInfo.hasXingOrVbriHeader || !headInfo.isConsistentCbrFrames) return false
    if (targetStartMs <= 2_500L) return true
    if (surahTotalMs > 20_000L && headInfo.bitrateKbps > 0) {
      val audioStartByte = max(headInfo.id3EndOffset, headInfo.firstFrameOffset).toLong()
      val actualAudioBytes = totalContentLength - audioStartByte
      val expectedCbrBytes = (surahTotalMs * headInfo.bitrateKbps * 1000L) / 8_000L
      if (expectedCbrBytes > 0L) {
        if (hasExactSurahDuration) {
          val diffRatio = kotlin.math.abs(actualAudioBytes - expectedCbrBytes).toDouble() / expectedCbrBytes.toDouble()
          if (diffRatio > 0.15) return false
        } else {
          // Without an ayah=999 end row, surahTotalMs is the last ayah's start time (a lower bound).
          val lastAyahSlackBytes = (90L * headInfo.bitrateKbps * 1000L) / 8L
          if (actualAudioBytes < expectedCbrBytes * 0.85) return false
          if (actualAudioBytes > expectedCbrBytes * 1.15 + lastAyahSlackBytes) return false
        }
      }
    }
    return true
  }

  fun parseContentRangeTotalLength(contentRangeHeader: String?): Long? {
    if (contentRangeHeader.isNullOrBlank()) return null
    val slashIdx = contentRangeHeader.lastIndexOf('/')
    if (slashIdx < 0 || slashIdx >= contentRangeHeader.length - 1) return null
    return contentRangeHeader.substring(slashIdx + 1).trim().toLongOrNull()
  }

  fun computeCbrSlicePlan(
    totalContentLength: Long,
    id3EndOffset: Long,
    bitrateKbps: Int,
    surahTotalMs: Long,
    targetStartMs: Long,
    targetEndMs: Long,
    preRollMs: Long = 2_500L,
    postRollMs: Long = 2_500L,
    hasExactSurahDuration: Boolean = true
  ): PreviewCbrSlicePlan? {
    if (totalContentLength <= id3EndOffset + 4096L || bitrateKbps <= 0) return null
    val totalAudioBytes = totalContentLength - id3EndOffset
    val bytesPerSecCbr = (bitrateKbps * 1000L) / 8L
    if (bytesPerSecCbr <= 0L) return null

    val effStartMs = (targetStartMs - preRollMs).coerceAtLeast(0L)
    val startCbr = id3EndOffset + (effStartMs * bytesPerSecCbr) / 1000L
    val maxStart = (totalContentLength - 1025L).coerceAtLeast(id3EndOffset)

    val (rangeStart, rangeEnd) = if (targetEndMs == Long.MAX_VALUE) {
      val low = if (hasExactSurahDuration && surahTotalMs > 0L) {
        val startProp = id3EndOffset + ((effStartMs.toDouble() / surahTotalMs.toDouble()) * totalAudioBytes).toLong()
        min(startCbr, startProp).coerceIn(id3EndOffset, maxStart)
      } else {
        startCbr.coerceIn(id3EndOffset, maxStart)
      }
      low to (totalContentLength - 1L)
    } else {
      val effEndMs = (targetEndMs + postRollMs).coerceAtLeast(effStartMs + 1_500L)
      val endCbr = id3EndOffset + (effEndMs * bytesPerSecCbr) / 1000L
      if (hasExactSurahDuration && surahTotalMs > 0L) {
        val startProp = id3EndOffset + ((effStartMs.toDouble() / surahTotalMs.toDouble()) * totalAudioBytes).toLong()
        val endProp = id3EndOffset + ((effEndMs.toDouble() / surahTotalMs.toDouble()) * totalAudioBytes).toLong()
        val low = min(startCbr, startProp).coerceIn(id3EndOffset, maxStart)
        val high = max(endCbr, endProp).coerceIn((low + 1024L).coerceAtMost(totalContentLength - 1L), totalContentLength - 1L)
        low to high
      } else {
        val low = startCbr.coerceIn(id3EndOffset, maxStart)
        val high = endCbr.coerceIn((low + 1024L).coerceAtMost(totalContentLength - 1L), totalContentLength - 1L)
        low to high
      }
    }

    return PreviewCbrSlicePlan(
      rangeStartByte = rangeStart,
      rangeEndByteInclusive = rangeEnd,
      estimatedTotalAudioBytes = totalAudioBytes
    )
  }

  fun trimCacheDir(dir: File, maxBytes: Long = 64L * 1024L * 1024L) {
    if (!dir.exists() || !dir.isDirectory) return
    val files = dir.walkTopDown()
      .filter { it.isFile && !it.name.endsWith(".tmp") }
      .toList()
    var total = files.sumOf { it.length() }
    if (total <= maxBytes) return
    val sortedOldestFirst = files.sortedBy { it.lastModified() }
    for (file in sortedOldestFirst) {
      if (total <= maxBytes) break
      val len = file.length()
      if (file.delete()) {
        total -= len
      }
    }
  }
}

data class PreviewAudioUiState(
  val isPlaying: Boolean = false,
  val isPausedByUser: Boolean = false,
  val isMuted: Boolean = false,
  val isAutoNext: Boolean = true,
  val loopMode: PreviewLoopMode = PreviewLoopMode.AUTO_NEXT_1X,
  val currentLoopPass: Int = 1,
  val isBuffering: Boolean = false,
  val activeKey: String? = null,
  val sura: Int = 0,
  val currentAyah: Int = 0,
  val qariId: Int = 0,
  val activeWord: Int? = null,
  val errorMessage: String? = null
)

/**
 * Isolated Preview playback engine that loads and plays ONLY selected ayahs (~60–250 KB/ayah
 * for per-ayah Qaris, or ~200–800 KB HTTP-206 slices for gapless-only Qaris) without ever
 * triggering full-surah MP3 downloads.
 */
class PreviewAudioController(
  context: Context,
  private val deps: ShareStudioDependencies
) {
  companion object {
    internal fun shouldAdvanceAfterReelPass(
      loopMode: PreviewLoopMode,
      completedPassesIncludingThis: Int
    ): Boolean {
      return when (loopMode) {
        PreviewLoopMode.AUTO_NEXT_1X -> true
        PreviewLoopMode.LOOP_3X_NEXT -> completedPassesIncludingThis >= 3
        PreviewLoopMode.LOOP_INFINITE -> false
      }
    }
  }

  private val appContext = context.applicationContext
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private val downloadMutex = Mutex()
  private val timingDbMutexes = ConcurrentHashMap<Int, Mutex>()
  private var completedLoopPassesForActiveKey: Int = 0

  private fun timingDbMutexFor(qariId: Int): Mutex =
    timingDbMutexes.computeIfAbsent(qariId) { Mutex() }

  /**
   * Downloads and caches the gapless timing DB for [qari] if missing locally without blocking
   * downloads or playback for other reciters.
   */
  suspend fun prefetchTimingDatabase(qari: ShareStudioQari): Boolean {
    if (!qari.isGapless) return false
    if (PreviewAudioResolver.resolveLocalTimingDbPath(appContext.cacheDir, qari) != null) {
      return true
    }
    return withContext(Dispatchers.IO) {
      ensureTimingDatabase(
        qariId = qari.id,
        localDbPath = qari.databasePath,
        gaplessDbZipUrl = qari.gaplessDatabaseZipUrl
      ) != null
    }
  }

  private val _state = MutableStateFlow(PreviewAudioUiState())
  val state: StateFlow<PreviewAudioUiState> = _state.asStateFlow()

  init {
    scope.launch {
      state
        .map { it.isPlaying }
        .distinctUntilChanged()
        .collect { playing ->
          RecitationMilestoneTracker.setAudioPlaying(appContext, "preview_feed", playing)
        }
    }
  }

  private val _playbackProgress = MutableStateFlow(0f)
  val playbackProgress: StateFlow<Float> = _playbackProgress.asStateFlow()

  private val _rangeCompletedEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
  val rangeCompletedEvents: SharedFlow<String> = _rangeCompletedEvents.asSharedFlow()

  private var mediaPlayer: MediaPlayer? = null
  private var nextMediaPlayer: MediaPlayer? = null
  private var nextPreparingPlayer: MediaPlayer? = null
  private var nextPreparingTargetIndex: Int = -1
  private var gaplessExoPlayer: ExoPlayer? = null
  private var gaplessExoListener: Player.Listener? = null
  private var gaplessLoopStartMs: Long = 0L
  private var gaplessLoopStartAyah: Int = 1
  private var gaplessEndedWaitingLoop: Boolean = false
  private var playbackSessionToken: Int = 0
  private var loadJob: Job? = null
  private var progressTickerJob: Job? = null

  private var perAyahClipFiles: Array<File?> = emptyArray()
  private var perAyahClipSpecs: List<PreviewAudioSource.PlayableClipSpec> = emptyList()
  private var perAyahExpectedKey: String? = null
  private var perAyahCurrentIndex: Int = 0
  private var perAyahChainedNextIndex: Int = -1
  private var perAyahWaitingForClipIndex: Int = -1
  private var perAyahEndedWaitingLoop: Boolean = false

  private var playbackWindowActive: Boolean = false
  private var desiredKey: String? = null
  private var desiredQari: ShareStudioQari? = null
  private var desiredSura: Int = 0
  private var desiredStartAyah: Int = 0
  private var desiredEndAyah: Int = 0
  private var lastCompletedEmittedKey: String? = null
  private var noisyReceiverRegistered: Boolean = false
  private val noisyAudioReceiver = object : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
      if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY && !_state.value.isMuted) {
        setMuted(true)
      }
    }
  }

  private fun setNoisyReceiverRegistered(registered: Boolean) {
    if (registered == noisyReceiverRegistered) return
    if (registered) {
      val ok = runCatching {
        ContextCompat.registerReceiver(
          appContext,
          noisyAudioReceiver,
          IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
          ContextCompat.RECEIVER_NOT_EXPORTED
        )
      }.isSuccess
      if (ok) noisyReceiverRegistered = true
    } else {
      runCatching { appContext.unregisterReceiver(noisyAudioReceiver) }
      noisyReceiverRegistered = false
    }
  }

  fun playSelection(
    key: String,
    qari: ShareStudioQari,
    sura: Int,
    startAyah: Int,
    endAyah: Int
  ) {
    val s = min(startAyah, endAyah).coerceAtLeast(1)
    val e = max(startAyah, endAyah)
    val sameSelection = desiredKey == key &&
      desiredQari?.id == qari.id &&
      desiredSura == sura &&
      desiredStartAyah == s &&
      desiredEndAyah == e

    desiredKey = key
    desiredQari = qari
    desiredSura = sura
    desiredStartAyah = s
    desiredEndAyah = e
    lastCompletedEmittedKey = null

    val hasActivePlayer = mediaPlayer != null || gaplessExoPlayer != null
    if (sameSelection && hasActivePlayer && !(_state.value.isBuffering)) {
      applyPlaybackState()
      return
    }

    completedLoopPassesForActiveKey = 0
    _state.value = _state.value.copy(
      activeKey = key,
      sura = sura,
      currentAyah = s,
      qariId = qari.id,
      currentLoopPass = 1,
      activeWord = null,
      isPausedByUser = false,
      isPlaying = false,
      isBuffering = playbackWindowActive,
      errorMessage = null
    )

    if (playbackWindowActive) {
      startLoadingAndPlaying(key, qari, sura, s, e)
    }
  }

  fun setPlaybackWindowActive(active: Boolean) {
    if (playbackWindowActive == active) return
    playbackWindowActive = active
    setNoisyReceiverRegistered(active)
    if (!active) {
      loadJob?.cancel()
      progressTickerJob?.cancel()
      releasePlayerOnly()
      _state.value = _state.value.copy(isPlaying = false, isBuffering = false, activeWord = null)
    } else {
      val key = desiredKey ?: return
      val qari = desiredQari ?: return
      if (!_state.value.isPausedByUser) {
        startLoadingAndPlaying(key, qari, desiredSura, desiredStartAyah, desiredEndAyah)
      }
    }
  }

  fun toggleUserPause() {
    val nextPaused = !_state.value.isPausedByUser
    _state.value = _state.value.copy(isPausedByUser = nextPaused)
    applyPlaybackState()
  }

  fun setUserPaused(paused: Boolean) {
    if (_state.value.isPausedByUser == paused) return
    _state.value = _state.value.copy(isPausedByUser = paused)
    applyPlaybackState()
  }

  fun toggleMuted() {
    setMuted(!_state.value.isMuted)
  }

  fun setMuted(muted: Boolean) {
    if (_state.value.isMuted == muted) return
    _state.value = _state.value.copy(isMuted = muted)
    val vol = if (muted) 0f else 1f
    runCatching { gaplessExoPlayer?.volume = vol }
    runCatching { mediaPlayer?.setVolume(vol, vol) }
    runCatching { nextMediaPlayer?.setVolume(vol, vol) }
    runCatching { nextPreparingPlayer?.setVolume(vol, vol) }
  }

  fun setAutoNextEnabled(enabled: Boolean) {
    setLoopMode(if (enabled) PreviewLoopMode.AUTO_NEXT_1X else PreviewLoopMode.LOOP_INFINITE)
  }

  fun setLoopMode(mode: PreviewLoopMode) {
    val autoNextCompat = mode != PreviewLoopMode.LOOP_INFINITE
    if (_state.value.loopMode == mode && _state.value.isAutoNext == autoNextCompat) return
    completedLoopPassesForActiveKey = 0
    _state.value = _state.value.copy(
      loopMode = mode,
      isAutoNext = autoNextCompat,
      currentLoopPass = 1
    )
    val shouldHardwareLoopSingle = mode == PreviewLoopMode.LOOP_INFINITE
    val exo = gaplessExoPlayer
    if (exo != null) {
      val key = desiredKey ?: return
      if (!coroutineContextValid(key)) return
      if (mode != PreviewLoopMode.AUTO_NEXT_1X && gaplessEndedWaitingLoop && playbackWindowActive && !_state.value.isPausedByUser) {
        gaplessEndedWaitingLoop = false
        _playbackProgress.value = 0f
        exo.seekTo(gaplessLoopStartMs)
        exo.playWhenReady = true
        _state.value = _state.value.copy(
          isPlaying = true,
          isBuffering = false,
          currentAyah = gaplessLoopStartAyah
        )
      }
      return
    }
    val key = perAyahExpectedKey ?: return
    if (!coroutineContextValid(key)) return
    if (perAyahClipSpecs.size == 1) {
      val mp = mediaPlayer
      if (mp != null) {
        runCatching { mp.isLooping = shouldHardwareLoopSingle }
        if (mode != PreviewLoopMode.AUTO_NEXT_1X && perAyahEndedWaitingLoop && playbackWindowActive && !_state.value.isPausedByUser) {
          perAyahEndedWaitingLoop = false
          _playbackProgress.value = 0f
          val restarted = runCatching {
            mp.seekTo(0)
            mp.start()
          }.isSuccess
          if (restarted) {
            _state.value = _state.value.copy(
              isPlaying = true,
              isBuffering = false,
              currentAyah = perAyahClipSpecs[0].displayAyah
            )
            startPerAyahProgressTicker(expectedKey = key, totalClips = 1)
          }
        }
      }
    } else if (perAyahClipSpecs.size > 1) {
      if (mode == PreviewLoopMode.AUTO_NEXT_1X && perAyahCurrentIndex == perAyahClipSpecs.lastIndex) {
        runCatching { mediaPlayer?.setNextMediaPlayer(null) }
        releaseNextPlayersOnly()
      } else if (mode != PreviewLoopMode.AUTO_NEXT_1X) {
        if (perAyahEndedWaitingLoop && playbackWindowActive && !_state.value.isPausedByUser) {
          perAyahEndedWaitingLoop = false
          _playbackProgress.value = 0f
          perAyahClipFiles.getOrNull(0)?.let { firstFile ->
            startPerAyahClipPlayer(
              clipIndex = 0,
              file = firstFile,
              expectedKey = key,
              sessionToken = playbackSessionToken
            )
          }
        } else if (perAyahCurrentIndex == perAyahClipSpecs.lastIndex) {
          scheduleNextClipPreloadIfReady(expectedKey = key, sessionToken = playbackSessionToken)
        }
      }
    }
  }

  private fun emitRangeCompletedOnce(expectedKey: String) {
    if (lastCompletedEmittedKey == expectedKey) return
    lastCompletedEmittedKey = expectedKey
    _rangeCompletedEvents.tryEmit(expectedKey)
  }

  fun stopAndRelease() {
    playbackWindowActive = false
    setNoisyReceiverRegistered(false)
    desiredKey = null
    loadJob?.cancel()
    progressTickerJob?.cancel()
    releasePlayerOnly()
    RecitationMilestoneTracker.setAudioPlaying(appContext, "preview_feed", false)
    _state.value = _state.value.copy(isPlaying = false, isBuffering = false, activeWord = null)
    scope.cancel()
  }

  private fun applyPlaybackState() {
    val shouldPlay = playbackWindowActive && !_state.value.isPausedByUser
    val exo = gaplessExoPlayer
    if (exo != null) {
      exo.playWhenReady = shouldPlay
      _state.value = _state.value.copy(
        isPlaying = shouldPlay && exo.playbackState == Player.STATE_READY
      )
      return
    }
    val mp = mediaPlayer
    if (mp != null) {
      runCatching {
        if (shouldPlay && !mp.isPlaying) {
          mp.start()
          _state.value = _state.value.copy(isPlaying = true)
        } else if (!shouldPlay && mp.isPlaying) {
          mp.pause()
          _state.value = _state.value.copy(isPlaying = false)
        }
      }
      return
    }
    if (shouldPlay && loadJob?.isActive != true) {
      val key = desiredKey ?: return
      val qari = desiredQari ?: return
      startLoadingAndPlaying(key, qari, desiredSura, desiredStartAyah, desiredEndAyah)
    }
  }

  private fun releaseNextPlayersOnly() {
    perAyahChainedNextIndex = -1
    nextPreparingTargetIndex = -1
    nextPreparingPlayer?.let { mp ->
      runCatching {
        mp.setOnPreparedListener(null)
        mp.setOnCompletionListener(null)
        mp.setOnErrorListener(null)
        mp.release()
      }
    }
    nextPreparingPlayer = null
    nextMediaPlayer?.let { mp ->
      runCatching {
        mp.setOnPreparedListener(null)
        mp.setOnCompletionListener(null)
        mp.setOnErrorListener(null)
        mp.release()
      }
    }
    nextMediaPlayer = null
  }

  private fun releaseActiveMediaPlayerOnly() {
    runCatching { mediaPlayer?.setNextMediaPlayer(null) }
    mediaPlayer?.let { mp ->
      runCatching {
        mp.setOnPreparedListener(null)
        mp.setOnCompletionListener(null)
        mp.setOnErrorListener(null)
        if (mp.isPlaying) mp.stop()
        mp.release()
      }
    }
    mediaPlayer = null
  }

  private fun releaseActiveGaplessExoPlayerOnly() {
    gaplessLoopStartMs = 0L
    gaplessLoopStartAyah = 1
    gaplessEndedWaitingLoop = false
    gaplessExoListener?.let { listener ->
      runCatching { gaplessExoPlayer?.removeListener(listener) }
    }
    gaplessExoListener = null
    gaplessExoPlayer?.let { exo ->
      runCatching {
        exo.stop()
        exo.release()
      }
    }
    gaplessExoPlayer = null
  }

  private fun releasePlayerOnly() {
    playbackSessionToken++
    progressTickerJob?.cancel()
    progressTickerJob = null
    _playbackProgress.value = 0f
    perAyahClipFiles = emptyArray()
    perAyahClipSpecs = emptyList()
    perAyahExpectedKey = null
    perAyahCurrentIndex = 0
    perAyahWaitingForClipIndex = -1
    perAyahEndedWaitingLoop = false
    runCatching { mediaPlayer?.setNextMediaPlayer(null) }
    releaseNextPlayersOnly()
    releaseActiveMediaPlayerOnly()
    releaseActiveGaplessExoPlayerOnly()
  }

  private fun startLoadingAndPlaying(
    key: String,
    qari: ShareStudioQari,
    sura: Int,
    startAyah: Int,
    endAyah: Int
  ) {
    loadJob?.cancel()
    releasePlayerOnly()
    _state.value = _state.value.copy(
      activeKey = key,
      sura = sura,
      currentAyah = startAyah,
      qariId = qari.id,
      isBuffering = true,
      isPlaying = false,
      errorMessage = null
    )

    val source = PreviewAudioResolver.resolveSource(
      cacheRootDir = appContext.cacheDir,
      qari = qari,
      sura = sura,
      startAyah = startAyah,
      endAyah = endAyah
    )

    loadJob = scope.launch {
      when (source) {
        is PreviewAudioSource.LocalGaplessRange -> {
          playLocalGaplessRange(expectedKey = key, source = source)
        }
        is PreviewAudioSource.PerAyahClips -> {
          playPerAyahClips(expectedKey = key, source = source)
        }
        is PreviewAudioSource.PartialRangeGapless -> {
          playPartialGapless(expectedKey = key, source = source)
        }
      }
    }
  }

  private fun pruneRedundantPreviewCacheForSurah(qariId: Int, sura: Int) {
    if (qariId < 0 || sura <= 0) return
    val suraPrefix = String.format(Locale.US, "%03d", sura)
    val perAyahDir = File(appContext.cacheDir, "preview_ayah_audio/qari_$qariId")
    if (perAyahDir.exists() && perAyahDir.isDirectory) {
      perAyahDir.listFiles()?.forEach { file ->
        if (file.isFile && file.name.startsWith(suraPrefix) && file.name.endsWith(".mp3")) {
          file.delete()
        }
      }
    }
    val slicesDir = File(appContext.cacheDir, "preview_ayah_slices/qari_$qariId")
    if (slicesDir.exists() && slicesDir.isDirectory) {
      val slicePrefix = "${suraPrefix}_"
      slicesDir.listFiles()?.forEach { file ->
        if (file.isFile && file.name.startsWith(slicePrefix)) {
          file.delete()
        }
      }
    }
  }

  private suspend fun playLocalGaplessRange(
    expectedKey: String,
    source: PreviewAudioSource.LocalGaplessRange
  ) {
    scope.launch(Dispatchers.IO) {
      runCatching { pruneRedundantPreviewCacheForSurah(source.qariId, source.sura) }
    }
    val resolvedDbPath = source.dbPath ?: withContext(Dispatchers.IO) {
      ensureTimingDatabase(
        qariId = source.qariId,
        localDbPath = source.localDbTargetPath,
        gaplessDbZipUrl = source.gaplessDbZipUrl
      )
    }
    if (!coroutineContextValid(expectedKey)) return
    if (resolvedDbPath != null) {
      val raw = withContext(Dispatchers.IO) {
        deps.queryGaplessAyahTimings(resolvedDbPath, source.sura)
      }.orEmpty()
      if (!coroutineContextValid(expectedKey)) return
      val cues = PreviewAudioResolver.parseGaplessRangeCues(
        rawTimings = raw,
        startAyah = source.startAyah,
        endAyah = source.endAyah,
        sura = source.sura
      )
      if (cues.isNotEmpty()) {
        playGaplessLocalSliceOrFile(
          expectedKey = expectedKey,
          audioFile = source.surahFile,
          dbPath = resolvedDbPath,
          sura = source.sura,
          startAyah = source.startAyah,
          endAyah = source.endAyah,
          sliceStartMs = 0L,
          precomputedCues = cues
        )
        return
      }
    }
    source.fallbackPartialRange?.let { partial ->
      playPartialGapless(expectedKey = expectedKey, source = partial)
    }
  }

  private suspend fun playPerAyahClips(
    expectedKey: String,
    source: PreviewAudioSource.PerAyahClips,
    allowGaplessFallback: Boolean = true
  ) {
    val initialSpecs = PreviewAudioResolver.buildPlayableClips(source)
    if (initialSpecs.isEmpty()) return
    val qariDir = File(source.cacheDir, "qari_${source.qariId}")

    // Download or reuse the starting clip first (Bismillah when sura != 1 && != 9 starts at Ayah 1, else starting ayah)
    val firstCandidate = initialSpecs.first()
    var firstFile = withContext(Dispatchers.IO) {
      resolveLocalClipOrDownload(
        localDirPath = source.localDirPath,
        cacheFileName = firstCandidate.cacheFileName,
        url = firstCandidate.url,
        cacheTarget = File(qariDir, firstCandidate.cacheFileName)
      )
    }
    if (!coroutineContextValid(expectedKey)) return

    val specs: List<PreviewAudioSource.PlayableClipSpec> = if (firstFile == null && firstCandidate.isOptionalBasmala && initialSpecs.size > 1) {
      val trimmed = initialSpecs.drop(1)
      val requiredFirst = trimmed.first()
      firstFile = withContext(Dispatchers.IO) {
        resolveLocalClipOrDownload(
          localDirPath = source.localDirPath,
          cacheFileName = requiredFirst.cacheFileName,
          url = requiredFirst.url,
          cacheTarget = File(qariDir, requiredFirst.cacheFileName)
        )
      }
      if (!coroutineContextValid(expectedKey)) return
      trimmed
    } else {
      initialSpecs
    }

    if (firstFile == null) {
      val canFallbackGapless = allowGaplessFallback &&
        (!source.fallbackGapless.gaplessDbZipUrl.isNullOrBlank() || !source.fallbackGapless.localDbPath.isNullOrBlank())
      if (canFallbackGapless) {
        playPartialGapless(expectedKey = expectedKey, source = source.fallbackGapless)
      } else {
        _state.value = _state.value.copy(
          isPlaying = false,
          isBuffering = false,
          errorMessage = "Audio unavailable"
        )
      }
      return
    }

    // Concurrently prefetch remaining selected clips (~60-200 KB each) if not already on disk
    val remainingSpecs = specs.drop(1)
    val remainingJobs = remainingSpecs.associate { spec ->
      spec.cacheFileName to scope.async(Dispatchers.IO) {
        resolveLocalClipOrDownload(
          localDirPath = source.localDirPath,
          cacheFileName = spec.cacheFileName,
          url = spec.url,
          cacheTarget = File(qariDir, spec.cacheFileName)
        )
      }
    }

    withContext(Dispatchers.IO) {
      PreviewAudioResolver.trimCacheDir(source.cacheDir)
    }
    if (!coroutineContextValid(expectedKey)) return

    // Play per-ayah clips with MediaPlayer (native looping for single clips; setNextMediaPlayer
    // pre-prepared chaining for multi-ayah ranges) to avoid ExoPlayer Codec2 flush loops on MP3s.
    releasePlayerOnly()
    val sessionToken = playbackSessionToken
    perAyahExpectedKey = expectedKey
    perAyahClipSpecs = specs
    perAyahClipFiles = arrayOfNulls<File>(specs.size).also { it[0] = firstFile }
    perAyahCurrentIndex = 0
    perAyahChainedNextIndex = -1
    perAyahWaitingForClipIndex = -1
    perAyahEndedWaitingLoop = false

    startPerAyahClipPlayer(
      clipIndex = 0,
      file = firstFile,
      expectedKey = expectedKey,
      sessionToken = sessionToken
    )

    for ((offset, spec) in remainingSpecs.withIndex()) {
      val clipIndex = offset + 1
      val clipFile = remainingJobs[spec.cacheFileName]?.await()
      if (playbackSessionToken != sessionToken || !coroutineContextValid(expectedKey)) return
      if (clipFile == null) {
        val canFallbackGapless = allowGaplessFallback &&
          (!source.fallbackGapless.gaplessDbZipUrl.isNullOrBlank() || !source.fallbackGapless.localDbPath.isNullOrBlank())
        if (canFallbackGapless) {
          playPartialGapless(expectedKey = expectedKey, source = source.fallbackGapless)
        } else {
          releasePlayerOnly()
          _state.value = _state.value.copy(
            isPlaying = false,
            isBuffering = false,
            errorMessage = "Audio unavailable"
          )
        }
        return
      }
      perAyahClipFiles[clipIndex] = clipFile
      if (perAyahWaitingForClipIndex == clipIndex) {
        perAyahWaitingForClipIndex = -1
        startPerAyahClipPlayer(
          clipIndex = clipIndex,
          file = clipFile,
          expectedKey = expectedKey,
          sessionToken = sessionToken
        )
      } else {
        scheduleNextClipPreloadIfReady(expectedKey = expectedKey, sessionToken = sessionToken)
      }
    }
  }

  private fun startPerAyahClipPlayer(
    clipIndex: Int,
    file: File,
    expectedKey: String,
    sessionToken: Int
  ) {
    if (playbackSessionToken != sessionToken || !coroutineContextValid(expectedKey)) return
    val spec = perAyahClipSpecs.getOrNull(clipIndex) ?: return
    releaseNextPlayersOnly()
    releaseActiveMediaPlayerOnly()
    perAyahCurrentIndex = clipIndex
    perAyahWaitingForClipIndex = -1
    perAyahEndedWaitingLoop = false
    var createdPlayer: MediaPlayer? = null
    createdPlayer = prepareFileMediaPlayer(
      file = file,
      seekToMs = 0L,
      expectedKey = expectedKey,
      activeAyah = spec.displayAyah,
      sessionToken = sessionToken,
      onPrepared = { mp ->
        if (playbackSessionToken != sessionToken || !coroutineContextValid(expectedKey) || mp !== mediaPlayer) {
          return@prepareFileMediaPlayer
        }
        mp.isLooping = (perAyahClipSpecs.size == 1 && _state.value.loopMode == PreviewLoopMode.LOOP_INFINITE)
        perAyahCurrentIndex = clipIndex
        perAyahWaitingForClipIndex = -1
        perAyahEndedWaitingLoop = false
        if (clipIndex == 0) _playbackProgress.value = 0f
        if (playbackWindowActive && !_state.value.isPausedByUser) {
          mp.start()
          _state.value = _state.value.copy(
            isPlaying = true,
            isBuffering = false,
            currentAyah = spec.displayAyah
          )
        } else {
          _state.value = _state.value.copy(
            isPlaying = false,
            isBuffering = false,
            currentAyah = spec.displayAyah
          )
        }
        startPerAyahProgressTicker(expectedKey = expectedKey, totalClips = perAyahClipSpecs.size)
        scheduleNextClipPreloadIfReady(expectedKey = expectedKey, sessionToken = sessionToken)
      },
      onCompleted = {
        val mp = createdPlayer ?: return@prepareFileMediaPlayer
        handlePerAyahClipCompleted(
          completedMp = mp,
          clipIndex = clipIndex,
          expectedKey = expectedKey,
          sessionToken = sessionToken
        )
      }
    )
  }

  private fun handlePerAyahClipCompleted(
    completedMp: MediaPlayer,
    clipIndex: Int,
    expectedKey: String,
    sessionToken: Int
  ) {
    if (playbackSessionToken != sessionToken || !coroutineContextValid(expectedKey) || completedMp !== mediaPlayer) {
      return
    }
    if (!playbackWindowActive || _state.value.isPausedByUser) {
      _state.value = _state.value.copy(isPlaying = false, isBuffering = false)
      return
    }
    val specs = perAyahClipSpecs
    if (specs.isEmpty()) return

    if (specs.size == 1) {
      val nextPasses = completedLoopPassesForActiveKey + 1
      val st = _state.value
      if (shouldAdvanceAfterReelPass(st.loopMode, nextPasses)) {
        completedLoopPassesForActiveKey = nextPasses
        perAyahEndedWaitingLoop = true
        _playbackProgress.value = 1f
        _state.value = st.copy(isPlaying = false, isBuffering = false)
        emitRangeCompletedOnce(expectedKey)
      } else {
        completedLoopPassesForActiveKey = nextPasses
        _playbackProgress.value = 0f
        val useHardwareLoop = st.loopMode == PreviewLoopMode.LOOP_INFINITE
        val looped = runCatching {
          completedMp.isLooping = useHardwareLoop
          completedMp.seekTo(0)
          completedMp.start()
        }.isSuccess
        if (looped) {
          _state.value = _state.value.copy(
            isPlaying = true,
            isBuffering = false,
            currentAyah = specs[0].displayAyah,
            currentLoopPass = nextPasses + 1
          )
        } else {
          _state.value = _state.value.copy(currentLoopPass = nextPasses + 1)
          perAyahClipFiles.getOrNull(0)?.let { firstFile ->
            startPerAyahClipPlayer(0, firstFile, expectedKey, sessionToken)
          }
        }
      }
      return
    }

    val promoted = nextMediaPlayer
    val promotedIdx = perAyahChainedNextIndex
    if (promoted != null && promotedIdx in specs.indices) {
      nextMediaPlayer = null
      perAyahChainedNextIndex = -1
      runCatching {
        completedMp.setOnPreparedListener(null)
        completedMp.setOnCompletionListener(null)
        completedMp.setOnErrorListener(null)
        completedMp.release()
      }
      mediaPlayer = promoted
      perAyahCurrentIndex = promotedIdx
      val targetAyah = specs[promotedIdx].displayAyah
      val nextLoopPass = if (promotedIdx == 0) {
        completedLoopPassesForActiveKey += 1
        completedLoopPassesForActiveKey + 1
      } else {
        _state.value.currentLoopPass
      }
      if (promotedIdx == 0) _playbackProgress.value = 0f
      if (!runCatching { promoted.isPlaying }.getOrDefault(false)) {
        runCatching { promoted.start() }
      }
      _state.value = _state.value.copy(
        isPlaying = true,
        isBuffering = false,
        currentAyah = targetAyah,
        currentLoopPass = nextLoopPass
      )
      startPerAyahProgressTicker(expectedKey = expectedKey, totalClips = specs.size)
      scheduleNextClipPreloadIfReady(expectedKey = expectedKey, sessionToken = sessionToken)
      return
    }

    if (clipIndex >= specs.lastIndex) {
      val nextPasses = completedLoopPassesForActiveKey + 1
      if (shouldAdvanceAfterReelPass(_state.value.loopMode, nextPasses)) {
        completedLoopPassesForActiveKey = nextPasses
        perAyahEndedWaitingLoop = true
        _playbackProgress.value = 1f
        _state.value = _state.value.copy(isPlaying = false, isBuffering = false)
        emitRangeCompletedOnce(expectedKey)
      } else {
        completedLoopPassesForActiveKey = nextPasses
        _playbackProgress.value = 0f
        _state.value = _state.value.copy(currentLoopPass = nextPasses + 1)
        perAyahClipFiles.getOrNull(0)?.let { firstFile ->
          startPerAyahClipPlayer(0, firstFile, expectedKey, sessionToken)
        }
      }
      return
    }

    val nextIndex = clipIndex + 1
    val nextFile = perAyahClipFiles.getOrNull(nextIndex)
    if (nextFile != null) {
      if (nextPreparingPlayer != null && nextPreparingTargetIndex == nextIndex) {
        releaseActiveMediaPlayerOnly()
        perAyahWaitingForClipIndex = nextIndex
        _state.value = _state.value.copy(isPlaying = false, isBuffering = true)
      } else {
        startPerAyahClipPlayer(nextIndex, nextFile, expectedKey, sessionToken)
      }
    } else {
      releaseActiveMediaPlayerOnly()
      perAyahWaitingForClipIndex = nextIndex
      _state.value = _state.value.copy(isPlaying = false, isBuffering = true)
    }
  }

  private fun nextPerAyahTargetIndex(): Int {
    val specs = perAyahClipSpecs
    if (specs.size <= 1) return -1
    return if (perAyahCurrentIndex < specs.lastIndex) {
      perAyahCurrentIndex + 1
    } else if (!shouldAdvanceAfterReelPass(_state.value.loopMode, completedLoopPassesForActiveKey + 1)) {
      0
    } else {
      -1
    }
  }

  private fun scheduleNextClipPreloadIfReady(expectedKey: String, sessionToken: Int) {
    if (playbackSessionToken != sessionToken || !coroutineContextValid(expectedKey)) return
    if (perAyahClipSpecs.size <= 1) return
    val targetIdx = nextPerAyahTargetIndex()
    if (targetIdx < 0) {
      runCatching { mediaPlayer?.setNextMediaPlayer(null) }
      releaseNextPlayersOnly()
      return
    }
    if (perAyahChainedNextIndex == targetIdx && nextMediaPlayer != null) return
    if (nextPreparingTargetIndex == targetIdx && nextPreparingPlayer != null) return
    val targetFile = perAyahClipFiles.getOrNull(targetIdx) ?: return
    val targetSpec = perAyahClipSpecs.getOrNull(targetIdx) ?: return
    val currentMp = mediaPlayer ?: return

    runCatching { currentMp.setNextMediaPlayer(null) }
    releaseNextPlayersOnly()

    val nextMp = createConfiguredFileMediaPlayer(targetFile) ?: return
    nextPreparingPlayer = nextMp
    nextPreparingTargetIndex = targetIdx
    runCatching {
      nextMp.setOnPreparedListener { prepared ->
        if (playbackSessionToken != sessionToken ||
          !coroutineContextValid(expectedKey) ||
          prepared !== nextPreparingPlayer
        ) {
          runCatching { prepared.release() }
          return@setOnPreparedListener
        }
        nextPreparingPlayer = null
        nextPreparingTargetIndex = -1
        val activeMp = mediaPlayer
        if (activeMp == null) {
          if (perAyahWaitingForClipIndex == targetIdx && playbackWindowActive && !_state.value.isPausedByUser) {
            perAyahWaitingForClipIndex = -1
            mediaPlayer = prepared
            perAyahCurrentIndex = targetIdx
            if (targetIdx == 0) _playbackProgress.value = 0f
            prepared.start()
            _state.value = _state.value.copy(
              isPlaying = true,
              isBuffering = false,
              currentAyah = targetSpec.displayAyah
            )
            startPerAyahProgressTicker(expectedKey = expectedKey, totalClips = perAyahClipSpecs.size)
            scheduleNextClipPreloadIfReady(expectedKey = expectedKey, sessionToken = sessionToken)
          } else {
            runCatching { prepared.release() }
          }
          return@setOnPreparedListener
        }
        val attached = runCatching { activeMp.setNextMediaPlayer(prepared) }.isSuccess
        if (attached) {
          nextMediaPlayer = prepared
          perAyahChainedNextIndex = targetIdx
        } else {
          runCatching { prepared.release() }
        }
      }
      nextMp.setOnCompletionListener {
        handlePerAyahClipCompleted(
          completedMp = nextMp,
          clipIndex = targetIdx,
          expectedKey = expectedKey,
          sessionToken = sessionToken
        )
      }
      nextMp.setOnErrorListener { errored, _, _ ->
        if (playbackSessionToken != sessionToken || !coroutineContextValid(expectedKey)) {
          runCatching { errored.release() }
          return@setOnErrorListener true
        }
        if (errored === nextPreparingPlayer) {
          nextPreparingPlayer = null
          nextPreparingTargetIndex = -1
          runCatching { errored.release() }
        } else if (errored === nextMediaPlayer) {
          nextMediaPlayer = null
          perAyahChainedNextIndex = -1
          runCatching { errored.release() }
        } else if (errored === mediaPlayer) {
          _state.value = _state.value.copy(
            isPlaying = false,
            isBuffering = false,
            currentAyah = targetSpec.displayAyah
          )
        }
        true
      }
      nextMp.prepareAsync()
    }.onFailure {
      if (nextPreparingPlayer === nextMp) {
        nextPreparingPlayer = null
        nextPreparingTargetIndex = -1
      }
      runCatching { nextMp.release() }
    }
  }

  private suspend fun playPartialGapless(
    expectedKey: String,
    source: PreviewAudioSource.PartialRangeGapless
  ) {
    val dbPath = withContext(Dispatchers.IO) {
      ensureTimingDatabase(source)
    }
    if (!coroutineContextValid(expectedKey)) return
    if (dbPath == null) {
      val fallback = source.perAyahFallback
      if (fallback != null) {
        playPerAyahClips(expectedKey = expectedKey, source = fallback, allowGaplessFallback = false)
      } else {
        streamDirectHttpFallback(expectedKey, source)
      }
      return
    }

    val rawTimings = withContext(Dispatchers.IO) {
      deps.queryGaplessAyahTimings(dbPath, source.sura)
    }.orEmpty()
    if (!coroutineContextValid(expectedKey)) return

    val cues = PreviewAudioResolver.parseGaplessRangeCues(
      rawTimings = rawTimings,
      startAyah = source.startAyah,
      endAyah = source.endAyah,
      sura = source.sura
    )
    if (cues.isEmpty()) {
      val fallback = source.perAyahFallback
      if (fallback != null) {
        playPerAyahClips(expectedKey = expectedKey, source = fallback, allowGaplessFallback = false)
      } else {
        streamDirectHttpFallback(expectedKey, source)
      }
      return
    }

    val sliceFiles = withContext(Dispatchers.IO) {
      downloadCbrByteRangeSlice(
        client = deps.okHttpClient,
        source = source,
        cues = cues,
        surahTotalMs = PreviewAudioResolver.estimateSurahTotalMs(rawTimings),
        hasExactSurahDuration = rawTimings.any { it.first >= 999 }
      )
    }
    if (!coroutineContextValid(expectedKey)) return

    if (sliceFiles != null) {
      playGaplessLocalSliceOrFile(
        expectedKey = expectedKey,
        audioFile = sliceFiles.first,
        dbPath = dbPath,
        sura = source.sura,
        startAyah = source.startAyah,
        endAyah = source.endAyah,
        sliceStartMs = sliceFiles.second,
        precomputedCues = cues
      )
    } else {
      val fallback = source.perAyahFallback
      if (fallback != null) {
        playPerAyahClips(expectedKey = expectedKey, source = fallback, allowGaplessFallback = false)
      } else {
        val wordTimings = withContext(Dispatchers.IO) {
          val dbFile = File(dbPath)
          if (ReelsWordTimingEngine.hasWordTimingsSupport(dbFile)) {
            ReelsWordTimingEngine.loadSurahWordTimings(dbFile, source.sura)
          } else {
            emptyMap()
          }
        }
        if (!coroutineContextValid(expectedKey)) return
        streamDirectHttpFallback(expectedKey, source, precomputedCues = cues, wordTimingsByAyah = wordTimings)
      }
    }
  }

  @OptIn(UnstableApi::class)
  private suspend fun playGaplessLocalSliceOrFile(
    expectedKey: String,
    audioFile: File,
    dbPath: String,
    sura: Int,
    startAyah: Int,
    endAyah: Int,
    sliceStartMs: Long,
    precomputedCues: List<PreviewAyahTimingCue>? = null
  ) {
    val rawCues = precomputedCues ?: withContext(Dispatchers.IO) {
      val raw = deps.queryGaplessAyahTimings(dbPath, sura).orEmpty()
      PreviewAudioResolver.parseGaplessRangeCues(raw, startAyah, endAyah, sura = sura)
    }
    if (!coroutineContextValid(expectedKey)) return

    val (cues, extractorsFactory, wordTimingsByAyah) = withContext(Dispatchers.IO) {
      val factory = MpegPrecisionAudio.createExtractorsFactory(audioFile)
      val refined = PreviewAudioResolver.refineGaplessRangeCues(audioFile, sliceStartMs, rawCues)
      val dbFile = File(dbPath)
      val words = if (ReelsWordTimingEngine.hasWordTimingsSupport(dbFile)) {
        ReelsWordTimingEngine.loadSurahWordTimings(dbFile, sura)
      } else {
        emptyMap()
      }
      Triple(refined, factory, words)
    }
    if (!coroutineContextValid(expectedKey)) return

    val rangeStartMs = cues.firstOrNull()?.startMs ?: sliceStartMs
    val rangeEndMs = cues.lastOrNull()?.endMs ?: Long.MAX_VALUE
    val localSeekMs = (rangeStartMs - sliceStartMs).coerceAtLeast(0L)
    val localEndMs = if (rangeEndMs == Long.MAX_VALUE) {
      Long.MAX_VALUE
    } else {
      (rangeEndMs - sliceStartMs).coerceAtLeast(localSeekMs + 500L)
    }

    startGaplessExoPlayer(
      expectedKey = expectedKey,
      mediaUri = Uri.fromFile(audioFile),
      extractorsFactory = extractorsFactory,
      activeAyah = startAyah,
      cues = cues,
      sliceStartMs = sliceStartMs,
      localLoopStartMs = localSeekMs,
      localLoopEndMs = localEndMs,
      wordTimingsByAyah = wordTimingsByAyah
    )
  }

  @OptIn(UnstableApi::class)
  private fun streamDirectHttpFallback(
    expectedKey: String,
    source: PreviewAudioSource.PartialRangeGapless,
    precomputedCues: List<PreviewAyahTimingCue> = emptyList(),
    wordTimingsByAyah: Map<Int, List<AyahWordTiming>> = emptyMap()
  ) {
    val startMs = precomputedCues.firstOrNull()?.startMs ?: 0L
    val endMs = precomputedCues.lastOrNull()?.endMs ?: Long.MAX_VALUE
    startGaplessExoPlayer(
      expectedKey = expectedKey,
      mediaUri = Uri.parse(source.mp3Url),
      extractorsFactory = DefaultExtractorsFactory(),
      activeAyah = source.startAyah,
      cues = precomputedCues,
      sliceStartMs = 0L,
      localLoopStartMs = startMs,
      localLoopEndMs = endMs,
      wordTimingsByAyah = wordTimingsByAyah
    )
  }

  @OptIn(UnstableApi::class)
  private fun startGaplessExoPlayer(
    expectedKey: String,
    mediaUri: Uri,
    extractorsFactory: ExtractorsFactory,
    activeAyah: Int,
    cues: List<PreviewAyahTimingCue>,
    sliceStartMs: Long,
    localLoopStartMs: Long,
    localLoopEndMs: Long,
    wordTimingsByAyah: Map<Int, List<AyahWordTiming>> = emptyMap()
  ) {
    releasePlayerOnly()
    val sessionToken = playbackSessionToken
    val shouldPlay = playbackWindowActive && !_state.value.isPausedByUser
    gaplessLoopStartMs = localLoopStartMs
    gaplessLoopStartAyah = cues.firstOrNull()?.ayah ?: activeAyah
    gaplessEndedWaitingLoop = false

    val mediaSourceFactory = ProgressiveMediaSource.Factory(
      DefaultDataSource.Factory(appContext),
      extractorsFactory
    )
    val player = ExoPlayer.Builder(appContext)
      .setAudioAttributes(
        Media3AudioAttributes.Builder()
          .setUsage(C.USAGE_MEDIA)
          .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
          .build(),
        /* handleAudioFocus = */ false
      )
      .build()

    var hasReachedReadyOnce = false
    val listener = object : Player.Listener {
      override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackSessionToken != sessionToken ||
          !coroutineContextValid(expectedKey) ||
          gaplessExoPlayer !== player
        ) {
          return
        }
        when (playbackState) {
          Player.STATE_READY -> {
            val playNow = playbackWindowActive && !_state.value.isPausedByUser
            if (player.playWhenReady != playNow) {
              player.playWhenReady = playNow
            }
            val posMs = player.currentPosition.coerceAtLeast(0L)
            if (!hasReachedReadyOnce) {
              Timber.i(
                "PreviewAudio STATE_READY key=%s uri=%s sliceStartMs=%d localStartMs=%d localEndMs=%d exoPosMs=%d exoDurMs=%d playNow=%b",
                expectedKey,
                mediaUri.lastPathSegment ?: mediaUri.toString(),
                sliceStartMs,
                localLoopStartMs,
                localLoopEndMs,
                posMs,
                player.duration,
                playNow
              )
            }
            hasReachedReadyOnce = true
            val matchedAyah = cues.lastOrNull { (sliceStartMs + posMs) >= it.startMs }?.ayah
              ?: cues.firstOrNull()?.ayah
              ?: activeAyah
            _state.value = _state.value.copy(
              isPlaying = playNow,
              isBuffering = false,
              currentAyah = matchedAyah
            )
            if (progressTickerJob?.isActive != true) {
              startRangeProgressTicker(
                expectedKey = expectedKey,
                cues = cues,
                sliceStartMs = sliceStartMs,
                localLoopStartMs = localLoopStartMs,
                localLoopEndMs = localLoopEndMs,
                wordTimingsByAyah = wordTimingsByAyah
              )
            }
          }
          Player.STATE_ENDED -> {
            if (!coroutineContextValid(expectedKey) || !playbackWindowActive || _state.value.isPausedByUser) {
              return
            }
            val nextPasses = completedLoopPassesForActiveKey + 1
            if (shouldAdvanceAfterReelPass(_state.value.loopMode, nextPasses)) {
              completedLoopPassesForActiveKey = nextPasses
              gaplessEndedWaitingLoop = true
              player.playWhenReady = false
              _playbackProgress.value = 1f
              _state.value = _state.value.copy(isPlaying = false, isBuffering = false, activeWord = null)
              emitRangeCompletedOnce(expectedKey)
            } else {
              completedLoopPassesForActiveKey = nextPasses
              gaplessEndedWaitingLoop = false
              _playbackProgress.value = 0f
              player.seekTo(localLoopStartMs)
              player.playWhenReady = true
              _state.value = _state.value.copy(
                isPlaying = true,
                isBuffering = false,
                currentAyah = cues.firstOrNull()?.ayah ?: activeAyah,
                currentLoopPass = nextPasses + 1,
                activeWord = null
              )
            }
          }
          Player.STATE_BUFFERING -> {
            if (!hasReachedReadyOnce) {
              _state.value = _state.value.copy(isBuffering = true)
            }
          }
          else -> Unit
        }
      }

      override fun onPlayerError(error: PlaybackException) {
        if (playbackSessionToken != sessionToken ||
          !coroutineContextValid(expectedKey) ||
          gaplessExoPlayer !== player
        ) {
          return
        }
        _state.value = _state.value.copy(
          isPlaying = false,
          isBuffering = false,
          errorMessage = "Audio unavailable"
        )
      }
    }

    gaplessExoPlayer = player
    gaplessExoListener = listener
    player.addListener(listener)
    player.volume = if (_state.value.isMuted) 0f else 1f
    val mediaSource = mediaSourceFactory.createMediaSource(MediaItem.fromUri(mediaUri))
    if (localLoopStartMs > 0L) {
      player.setMediaSource(mediaSource, localLoopStartMs)
    } else {
      player.setMediaSource(mediaSource)
    }
    player.playWhenReady = shouldPlay
    player.prepare()
  }

  private fun createConfiguredFileMediaPlayer(file: File): MediaPlayer? {
    val mp = MediaPlayer()
    return try {
      mp.setAudioAttributes(
        AudioAttributes.Builder()
          .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
          .setUsage(AudioAttributes.USAGE_MEDIA)
          .build()
      )
      val vol = if (_state.value.isMuted) 0f else 1f
      mp.setVolume(vol, vol)
      mp.setDataSource(file.absolutePath)
      mp
    } catch (t: Throwable) {
      runCatching { mp.release() }
      Timber.w(t, "Failed configuring MediaPlayer for %s", file.name)
      null
    }
  }

  private fun prepareFileMediaPlayer(
    file: File,
    seekToMs: Long,
    expectedKey: String,
    activeAyah: Int,
    sessionToken: Int = playbackSessionToken,
    onPrepared: (MediaPlayer) -> Unit,
    onCompleted: () -> Unit
  ): MediaPlayer? {
    val mp = createConfiguredFileMediaPlayer(file)
    if (mp == null) {
      releasePlayerOnly()
      _state.value = _state.value.copy(
        isPlaying = false,
        isBuffering = false,
        errorMessage = "Audio unavailable"
      )
      return null
    }
    mediaPlayer = mp
    runCatching {
      mp.setOnPreparedListener { prepared ->
        if (playbackSessionToken != sessionToken || !coroutineContextValid(expectedKey) || prepared !== mediaPlayer) {
          runCatching { prepared.release() }
          return@setOnPreparedListener
        }
        if (seekToMs > 0L) {
          runCatching { prepared.seekTo(seekToMs.toInt()) }
        }
        onPrepared(prepared)
      }
      mp.setOnCompletionListener { completed ->
        if (playbackSessionToken != sessionToken || !coroutineContextValid(expectedKey) || completed !== mediaPlayer) {
          return@setOnCompletionListener
        }
        onCompleted()
      }
      mp.setOnErrorListener { errored, _, _ ->
        if (playbackSessionToken != sessionToken || !coroutineContextValid(expectedKey) || errored !== mediaPlayer) {
          runCatching { errored.release() }
          return@setOnErrorListener true
        }
        releasePlayerOnly()
        _state.value = _state.value.copy(
          isPlaying = false,
          isBuffering = false,
          currentAyah = activeAyah,
          errorMessage = "Audio unavailable"
        )
        true
      }
      mp.prepareAsync()
    }.onFailure {
      releasePlayerOnly()
      _state.value = _state.value.copy(
        isPlaying = false,
        isBuffering = false,
        errorMessage = "Audio unavailable"
      )
      return null
    }
    return mp
  }

  private fun startRangeProgressTicker(
    expectedKey: String,
    cues: List<PreviewAyahTimingCue>,
    sliceStartMs: Long,
    localLoopStartMs: Long,
    localLoopEndMs: Long,
    wordTimingsByAyah: Map<Int, List<AyahWordTiming>> = emptyMap()
  ) {
    progressTickerJob?.cancel()
    progressTickerJob = scope.launch {
      while (isActive && coroutineContextValid(expectedKey)) {
        val exo = gaplessExoPlayer ?: break
        if (exo.playbackState == Player.STATE_READY && exo.isPlaying) {
          val localPos = exo.currentPosition.coerceAtLeast(localLoopStartMs)
          if (localLoopEndMs < Long.MAX_VALUE && localPos >= localLoopEndMs) {
            val nextPasses = completedLoopPassesForActiveKey + 1
            if (shouldAdvanceAfterReelPass(_state.value.loopMode, nextPasses)) {
              completedLoopPassesForActiveKey = nextPasses
              gaplessEndedWaitingLoop = true
              _playbackProgress.value = 1f
              exo.playWhenReady = false
              _state.value = _state.value.copy(isPlaying = false, isBuffering = false, activeWord = null)
              emitRangeCompletedOnce(expectedKey)
              break
            } else {
              completedLoopPassesForActiveKey = nextPasses
              _playbackProgress.value = 0f
              exo.seekTo(localLoopStartMs)
              _state.value = _state.value.copy(
                currentAyah = cues.firstOrNull()?.ayah ?: desiredStartAyah,
                currentLoopPass = nextPasses + 1,
                activeWord = null
              )
            }
          } else {
            val durMs = exo.duration
            val effectiveEndMs = if (localLoopEndMs < Long.MAX_VALUE) {
              localLoopEndMs
            } else if (durMs > 0L && durMs != C.TIME_UNSET) {
              durMs.coerceAtLeast(localLoopStartMs + 1L)
            } else {
              localLoopStartMs + 1L
            }
            val spanMs = (effectiveEndMs - localLoopStartMs).coerceAtLeast(1L)
            _playbackProgress.value =
              ((localPos - localLoopStartMs).toFloat() / spanMs.toFloat()).coerceIn(0f, 1f)
            val absoluteMs = sliceStartMs + localPos
            val matchedAyah = cues.lastOrNull { absoluteMs >= it.startMs }?.ayah
              ?: cues.firstOrNull()?.ayah
            val nextWord = if (
              matchedAyah != null &&
              wordTimingsByAyah.isNotEmpty() &&
              ReelsPreferences.isWordByWordHighlightEnabled(appContext)
            ) {
              ReelsWordTimingEngine.findActiveWordAtPosition(
                wordTimingsByAyah[matchedAyah].orEmpty(),
                absoluteMs
              )
            } else {
              null
            }
            if ((matchedAyah != null && matchedAyah != _state.value.currentAyah) ||
              nextWord != _state.value.activeWord
            ) {
              _state.value = _state.value.copy(
                currentAyah = matchedAyah ?: _state.value.currentAyah,
                activeWord = nextWord
              )
            }
          }
        }
        delay(55L)
      }
    }
  }

  private fun startPerAyahProgressTicker(expectedKey: String, totalClips: Int) {
    progressTickerJob?.cancel()
    val count = totalClips.coerceAtLeast(1)
    progressTickerJob = scope.launch {
      var cachedPlayer: MediaPlayer? = null
      var cachedDurationMs = 0L
      while (isActive && coroutineContextValid(expectedKey)) {
        val mp = mediaPlayer ?: break
        if (runCatching { mp.isPlaying }.getOrDefault(false)) {
          if (mp !== cachedPlayer || cachedDurationMs <= 0L) {
            cachedPlayer = mp
            cachedDurationMs = runCatching { mp.duration.toLong() }.getOrDefault(0L)
          }
          val rawPos = runCatching { mp.currentPosition.toLong() }.getOrDefault(0L).coerceAtLeast(0L)
          val pos = if (count == 1 && _state.value.loopMode == PreviewLoopMode.LOOP_INFINITE && cachedDurationMs > 0L) {
            rawPos % cachedDurationMs
          } else {
            rawPos
          }
          val itemIdx = perAyahCurrentIndex.coerceIn(0, count - 1)
          val itemFrac = if (cachedDurationMs > 0L) {
            (pos.toFloat() / cachedDurationMs.toFloat()).coerceIn(0f, 1f)
          } else {
            0f
          }
          _playbackProgress.value =
            ((itemIdx + itemFrac) / count.toFloat()).coerceIn(0f, 1f)
        }
        delay(80L)
      }
    }
  }

  private fun coroutineContextValid(expectedKey: String): Boolean {
    return desiredKey == expectedKey && playbackWindowActive
  }

  private suspend fun resolveLocalClipOrDownload(
    localDirPath: String,
    cacheFileName: String,
    url: String,
    cacheTarget: File
  ): File? {
    if (localDirPath.isNotBlank()) {
      val localFile = File(localDirPath, cacheFileName)
      if (localFile.exists() && localFile.length() > 512L) {
        return localFile
      }
    }
    return downloadSmallFile(
      client = deps.okHttpClient,
      url = url,
      target = cacheTarget
    )
  }

  private suspend fun downloadSmallFile(
    client: OkHttpClient,
    url: String,
    target: File
  ): File? {
    if (target.exists() && target.length() > 512L) {
      target.setLastModified(System.currentTimeMillis())
      return target
    }
    return downloadMutex.withLock {
      if (target.exists() && target.length() > 512L) {
        target.setLastModified(System.currentTimeMillis())
        return@withLock target
      }
      target.parentFile?.mkdirs()
      val tmp = File(target.parentFile, "${target.name}.tmp")
      runCatching {
        val req = Request.Builder().url(url).build()
        client.newCall(req).execute().use { resp ->
          if (!resp.isSuccessful) return@use null
          val body = resp.body ?: return@use null
          FileOutputStream(tmp).use { out ->
            body.byteStream().copyTo(out)
          }
          if (tmp.length() <= 512L) {
            tmp.delete()
            return@use null
          }
          if (target.exists()) target.delete()
          if (tmp.renameTo(target)) target else null
        }
      }.getOrNull().also {
        if (tmp.exists() && it == null) tmp.delete()
      }
    }
  }

  private suspend fun ensureTimingDatabase(source: PreviewAudioSource.PartialRangeGapless): String? =
    ensureTimingDatabase(
      qariId = source.qariId,
      localDbPath = source.localDbPath,
      gaplessDbZipUrl = source.gaplessDbZipUrl
    )

  private suspend fun ensureTimingDatabase(
    qariId: Int,
    localDbPath: String?,
    gaplessDbZipUrl: String?
  ): String? {
    val expectedDbStem = gaplessDbZipUrl
      ?.substringAfterLast('/')
      ?.let { name -> if (name.endsWith(".zip", ignoreCase = true)) name.dropLast(4) else name }
      ?.takeIf { it.isNotBlank() }
    var fallbackExistingPath: String? = null
    val existing = localDbPath
    if (!existing.isNullOrBlank()) {
      val existingFile = File(existing)
      if (existingFile.exists() && existingFile.length() > 4096L) {
        if (!ReelsWordTimingEngine.needsSchemaV2Upgrade(existingFile, expectedDbStem ?: existingFile.nameWithoutExtension)) {
          return existing
        }
        fallbackExistingPath = existing
      }
    }
    val dbDir = File(appContext.cacheDir, "preview_timing_dbs").apply { mkdirs() }
    val cachedFallbackDb = if (qariId >= 0) File(dbDir, "qari_${qariId}.db") else null
    if (cachedFallbackDb != null && cachedFallbackDb.exists() && cachedFallbackDb.length() > 4096L) {
      if (!ReelsWordTimingEngine.needsSchemaV2Upgrade(cachedFallbackDb, expectedDbStem)) {
        return cachedFallbackDb.absolutePath
      }
      if (fallbackExistingPath == null) {
        fallbackExistingPath = cachedFallbackDb.absolutePath
      }
    }
    val targetDb = if (!existing.isNullOrBlank()) {
      File(existing).also { it.parentFile?.mkdirs() }
    } else {
      cachedFallbackDb ?: return fallbackExistingPath
    }
    if (fallbackExistingPath == null && targetDb.exists() && targetDb.length() > 4096L) {
      return targetDb.absolutePath
    }
    val zipUrl = gaplessDbZipUrl ?: return fallbackExistingPath
    return timingDbMutexFor(qariId).withLock {
      if (targetDb.exists() && targetDb.length() > 4096L &&
        !ReelsWordTimingEngine.needsSchemaV2Upgrade(targetDb, expectedDbStem ?: targetDb.nameWithoutExtension)
      ) {
        return@withLock targetDb.absolutePath
      }
      val parentDir = (targetDb.parentFile ?: dbDir).apply { mkdirs() }
      val tmpDb = File.createTempFile("${targetDb.name}.", ".tmp", parentDir)
      val maxDecompressedBytes = 50L * 1024L * 1024L
      val extracted = runCatching {
        val req = Request.Builder().url(zipUrl).build()
        deps.okHttpClient.newCall(req).execute().use { resp ->
          if (!resp.isSuccessful) return@use false
          val body = resp.body ?: return@use false
          ZipInputStream(body.byteStream().buffered()).use { zis ->
            var entry = zis.nextEntry
            var wrote = false
            while (entry != null) {
              val entryName = entry.name
              if (!entry.isDirectory &&
                !entryName.startsWith("__MACOSX") &&
                ".." !in entryName &&
                entryName.endsWith(".db", ignoreCase = true)
              ) {
                var totalDecompressed = 0L
                FileOutputStream(tmpDb).use { out ->
                  val buffer = ByteArray(16 * 1024)
                  while (true) {
                    val read = zis.read(buffer)
                    if (read <= 0) break
                    totalDecompressed += read
                    if (totalDecompressed > maxDecompressedBytes) {
                      throw IllegalStateException("Timing database zip exceeds max decompressed size")
                    }
                    out.write(buffer, 0, read)
                  }
                }
                wrote = tmpDb.length() > 4096L
              }
              runCatching { zis.closeEntry() }
              if (wrote) break
              entry = zis.nextEntry
            }
            wrote
          }
        }
      }.getOrDefault(false)
      if (extracted && tmpDb.exists()) {
        val moved = tmpDb.renameTo(targetDb) || runCatching {
          tmpDb.copyTo(targetDb, overwrite = true)
          true
        }.getOrDefault(false)
        if (moved) {
          ReelsWordTimingEngine.clearInMemoryCaches()
          return@withLock targetDb.absolutePath
        }
      }
      tmpDb.delete()
      fallbackExistingPath
    }
  }

  private suspend fun downloadCbrByteRangeSlice(
    client: OkHttpClient,
    source: PreviewAudioSource.PartialRangeGapless,
    cues: List<PreviewAyahTimingCue>,
    surahTotalMs: Long,
    hasExactSurahDuration: Boolean = true
  ): Pair<File, Long>? {
    val startMs = cues.firstOrNull()?.startMs ?: return null
    val endMs = cues.lastOrNull()?.endMs ?: Long.MAX_VALUE
    val qariSliceDir = File(source.cacheDir, "qari_${source.qariId}").apply { mkdirs() }
    val sliceFile = File(qariSliceDir, String.format(Locale.US, "%03d_%03d_%03d.slice.mp3", source.sura, source.startAyah, source.endAyah))
    val metaFile = File(qariSliceDir, String.format(Locale.US, "%03d_%03d_%03d.meta", source.sura, source.startAyah, source.endAyah))
    if (sliceFile.exists() && sliceFile.length() > 4096L && metaFile.exists()) {
      val metaText = runCatching { metaFile.readText().trim() }.getOrNull()
      val savedStartMs = if (metaText != null && metaText.startsWith(PreviewAudioResolver.SLICE_META_PREFIX)) {
        metaText.removePrefix(PreviewAudioResolver.SLICE_META_PREFIX).toLongOrNull()
      } else {
        null
      }
      if (savedStartMs != null && savedStartMs <= startMs) {
        sliceFile.setLastModified(System.currentTimeMillis())
        Timber.i(
          "PreviewAudio slice cache HIT qari=%d sura=%d ayah=%d-%d savedStartMs=%d targetStartMs=%d targetEndMs=%d localSeekMs=%d",
          source.qariId,
          source.sura,
          source.startAyah,
          source.endAyah,
          savedStartMs,
          startMs,
          endMs,
          startMs - savedStartMs
        )
        return sliceFile to savedStartMs
      }
    }

    // Fetch only the first 64 KB to read total Content-Range, ID3 size, and MP3 frame bitrate.
    val headReq = Request.Builder()
      .url(source.mp3Url)
      .header("Range", "bytes=0-65535")
      .build()
    val headResult = runCatching {
      client.newCall(headReq).execute().use { resp ->
        if (resp.code != 206) return@use null
        val totalLen = PreviewAudioResolver.parseContentRangeTotalLength(resp.header("Content-Range"))
          ?: return@use null
        val headBytes = resp.body?.bytes() ?: return@use null
        val id3End = PreviewAudioResolver.parseId3v2Length(headBytes)
        val resolvedHeadInfo = when {
          id3End <= headBytes.size - 8192 -> PreviewAudioResolver.inspectMpegStreamHead(headBytes)
          id3End.toLong() < totalLen - 8192L -> {
            // Embedded ID3v2 artwork exceeded 64 KB: fetch 16 KB right after ID3 end to inspect frames.
            val tailEnd = min(totalLen - 1L, id3End.toLong() + 16_383L)
            val tailReq = Request.Builder()
              .url(source.mp3Url)
              .header("Range", "bytes=$id3End-$tailEnd")
              .build()
            client.newCall(tailReq).execute().use { tailResp ->
              if (tailResp.code != 206) return@use null
              val tailBytes = tailResp.body?.bytes() ?: return@use null
              PreviewAudioResolver.inspectMpegAudioFrames(
                bytes = tailBytes,
                scanStart = 0,
                id3EndOffset = id3End,
                bytesFileOffset = id3End
              )
            }
          }
          else -> null
        } ?: return@use null
        totalLen to resolvedHeadInfo
      }
    }.getOrNull() ?: return null

    val (totalLen, headInfo) = headResult
    if (!PreviewAudioResolver.isSafeForCbrByteSlice(
        totalContentLength = totalLen,
        headInfo = headInfo,
        surahTotalMs = surahTotalMs,
        targetStartMs = startMs,
        hasExactSurahDuration = hasExactSurahDuration
      )
    ) {
      return null
    }
    val audioStartOffset = max(headInfo.id3EndOffset, headInfo.firstFrameOffset).toLong()
    val plan = PreviewAudioResolver.computeCbrSlicePlan(
      totalContentLength = totalLen,
      id3EndOffset = audioStartOffset,
      bitrateKbps = headInfo.bitrateKbps,
      surahTotalMs = surahTotalMs,
      targetStartMs = startMs,
      targetEndMs = endMs,
      hasExactSurahDuration = hasExactSurahDuration
    ) ?: return null

    // Guard against accidentally fetching excessive bytes on unexpected streams (max 5 MB)
    if (plan.rangeEndByteInclusive - plan.rangeStartByte > 5L * 1024L * 1024L) return null

    val rangeReq = Request.Builder()
      .url(source.mp3Url)
      .header("Range", "bytes=${plan.rangeStartByte}-${plan.rangeEndByteInclusive}")
      .build()

    val downloaded = runCatching {
      client.newCall(rangeReq).execute().use { resp ->
        if (resp.code != 206) return@use null
        val rawChunk = resp.body?.bytes() ?: return@use null
        if (rawChunk.size < 2048) return@use null
        val snapOffset = PreviewAudioResolver.snapToFirstMpegFrame(rawChunk)
        if (!PreviewAudioResolver.hasConsistentCbrBitrate(rawChunk, snapOffset, headInfo.bitrateKbps)) {
          return@use null
        }
        val alignedByteOffset = (plan.rangeStartByte + snapOffset - audioStartOffset).coerceAtLeast(0L)
        val bytesPerSec = (headInfo.bitrateKbps * 1000L) / 8L
        val computedSliceStartMs = if (bytesPerSec > 0L) (alignedByteOffset * 1000L) / bytesPerSec else startMs

        val tmp = File(qariSliceDir, "${sliceFile.name}.tmp")
        FileOutputStream(tmp).use { out ->
          out.write(rawChunk, snapOffset, rawChunk.size - snapOffset)
        }
        if (sliceFile.exists()) sliceFile.delete()
        if (!tmp.renameTo(sliceFile)) {
          tmp.delete()
          return@use null
        }
        metaFile.writeText("${PreviewAudioResolver.SLICE_META_PREFIX}$computedSliceStartMs")
        PreviewAudioResolver.trimCacheDir(source.cacheDir)
        sliceFile to computedSliceStartMs
      }
    }.getOrNull()

    return downloaded
  }

  /**
   * Resolves selected-ayah audio for 1-tap Share Video without triggering full-surah downloads.
   * Reuses locally cached per-ayah clips or partial HTTP-206 slices from Preview playback.
   */
  suspend fun resolveSegmentForQuickExport(
    qari: ShareStudioQari,
    sura: Int,
    startAyah: Int,
    endAyah: Int,
    exporter: AyahVideoExporter
  ): AyahVideoExporter.AudioSegment = withContext(Dispatchers.IO) {
    val source = PreviewAudioResolver.resolveSource(
      cacheRootDir = appContext.cacheDir,
      qari = qari,
      sura = sura,
      startAyah = startAyah,
      endAyah = endAyah
    )

    when (source) {
      is PreviewAudioSource.LocalGaplessRange -> {
        val resolvedDbPath = source.dbPath ?: ensureTimingDatabase(
          qariId = source.qariId,
          localDbPath = source.localDbTargetPath,
          gaplessDbZipUrl = source.gaplessDbZipUrl
        )
        if (resolvedDbPath != null) {
          val raw = deps.queryGaplessAyahTimings(resolvedDbPath, source.sura).orEmpty()
          val cues = PreviewAudioResolver.parseGaplessRangeCues(
            rawTimings = raw,
            startAyah = source.startAyah,
            endAyah = source.endAyah,
            sura = source.sura
          )
          PreviewAudioResolver.buildGaplessExportSegment(
            qariName = qari.name,
            sura = source.sura,
            audioFile = source.surahFile,
            cues = cues,
            sliceStartMs = 0L
          )?.let { return@withContext it }
        }
      }
      is PreviewAudioSource.PerAyahClips -> {
        resolvePerAyahExportSegment(qari.name, source)?.let { return@withContext it }
        resolvePartialGaplessSegment(qari.name, source.fallbackGapless)?.let { return@withContext it }
      }
      is PreviewAudioSource.PartialRangeGapless -> {
        resolvePartialGaplessSegment(qari.name, source)?.let { return@withContext it }
        source.perAyahFallback?.let { fallback ->
          resolvePerAyahExportSegment(qari.name, fallback)?.let { return@withContext it }
        }
      }
    }

    exporter.resolveAudioForAyah(
      sura = sura,
      startAyah = startAyah,
      endAyah = endAyah,
      qariId = qari.id
    )
  }

  private suspend fun resolvePerAyahExportSegment(
    qariName: String,
    source: PreviewAudioSource.PerAyahClips
  ): AyahVideoExporter.AudioSegment? {
    val qariDir = File(source.cacheDir, "qari_${source.qariId}")
    val specs = PreviewAudioResolver.buildPlayableClips(source)
    val resolvedClips = ArrayList<Pair<Int, File>>(specs.size)
    for (spec in specs) {
      val file = resolveLocalClipOrDownload(
        localDirPath = source.localDirPath,
        cacheFileName = spec.cacheFileName,
        url = spec.url,
        cacheTarget = File(qariDir, spec.cacheFileName)
      )
      if (file == null) {
        if (spec.isOptionalBasmala) continue
        return null
      }
      resolvedClips.add(spec.displayAyah to file)
    }
    return PreviewAudioResolver.buildPerAyahExportSegment(
      qariName = qariName,
      sura = source.sura,
      clipFiles = resolvedClips,
      durationProvider = { file -> readAudioDurationMs(file) }
    )
  }

  private suspend fun resolvePartialGaplessSegment(
    qariName: String,
    source: PreviewAudioSource.PartialRangeGapless
  ): AyahVideoExporter.AudioSegment? {
    val dbPath = ensureTimingDatabase(source) ?: return null
    val raw = deps.queryGaplessAyahTimings(dbPath, source.sura).orEmpty()
    val cues = PreviewAudioResolver.parseGaplessRangeCues(
      rawTimings = raw,
      startAyah = source.startAyah,
      endAyah = source.endAyah,
      sura = source.sura
    )
    if (cues.isEmpty()) return null
    val (sliceFile, sliceStartMs) = downloadCbrByteRangeSlice(
      client = deps.okHttpClient,
      source = source,
      cues = cues,
      surahTotalMs = PreviewAudioResolver.estimateSurahTotalMs(raw),
      hasExactSurahDuration = raw.any { it.first >= 999 }
    ) ?: return null
    return PreviewAudioResolver.buildGaplessExportSegment(
      qariName = qariName,
      sura = source.sura,
      audioFile = sliceFile,
      cues = cues,
      sliceStartMs = sliceStartMs
    )
  }

  private fun readAudioDurationMs(file: File): Long? {
    val extractor = MediaExtractor()
    return try {
      extractor.setDataSource(file.absolutePath)
      for (i in 0 until extractor.trackCount) {
        val fmt = extractor.getTrackFormat(i)
        val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
        if (mime.startsWith("audio/") && fmt.containsKey(MediaFormat.KEY_DURATION)) {
          val durUs = fmt.getLong(MediaFormat.KEY_DURATION)
          if (durUs > 0L) return durUs / 1000L
        }
      }
      null
    } catch (_: Exception) {
      null
    } finally {
      runCatching { extractor.release() }
    }
  }
}
