package com.quran.mobile.feature.sharestudio

import android.media.MediaCodec
import android.media.MediaFormat
import android.util.LruCache
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.SeekPoint
import androidx.media3.extractor.TrackOutput
import timber.log.Timber
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.RandomAccessFile
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Exact MPEG-1 / 2 / 2.5 Layer III frame index and precision playback/export utilities.
 *
 * Android's platform `MediaPlayer` / `MediaExtractor` (`MP3Extractor::XINGSeeker`) and Media3's
 * quantized `XingSeeker` / unprimed `IndexSeeker` can land 1.5-3.2 seconds off on long surah MP3s
 * that carry low-resolution 100-entry `Info` or `Xing` TOCs. Scanning actual MPEG frame headers once
 * per file (typically < 60 ms) yields frame-exact byte offsets for Reading Mode, Edit Mode, and Export Mode.
 */
object MpegPrecisionAudio {

  data class MpegFrameInfo(
    val versionBits: Int,
    val sampleRate: Int,
    val channelCount: Int,
    val samplesPerFrame: Int,
    val bitrateBps: Int,
    val frameSize: Int
  ) {
    val bitrateKbps: Int get() = bitrateBps / 1000
  }

  data class FrameLocation(
    val frameIndex: Int,
    val byteOffset: Long,
    val samplesBefore: Long,
    val ptsUs: Long,
    val frameSize: Int
  )

  private const val CHECKPOINT_STRIDE = 8
  private const val SCAN_BUFFER_BYTES = 128 * 1024
  private const val CACHE_MAX_ENTRIES = 8
  private const val BOUNDARY_CACHE_MAX_ENTRIES = 128
  private const val BOUNDARY_WINDOW_HALF_MS = 950L
  private const val BOUNDARY_BIN_MS = 50
  private const val BOUNDARY_BIN_COUNT = 38 // 2 * 950 ms / 50 ms

  private val BITRATES_V1_L3 = intArrayOf(
    0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320, 0
  )
  private val BITRATES_V2_L3 = intArrayOf(
    0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160, 0
  )
  private val SAMPLE_RATES_V1 = intArrayOf(44100, 48000, 32000, 0)
  private val SAMPLE_RATES_V2 = intArrayOf(22050, 24000, 16000, 0)
  private val SAMPLE_RATES_V25 = intArrayOf(11025, 12000, 8000, 0)

  private val cacheLock = Any()
  private val tableCache = object : LruCache<String, MpegFrameSeekTable>(CACHE_MAX_ENTRIES) {}
  private val boundaryCache = object : LruCache<String, Long>(BOUNDARY_CACHE_MAX_ENTRIES) {}

  /**
   * Parses an MPEG-1 / 2 / 2.5 Layer III 32-bit big-endian frame header, returning frame metrics
   * or `null` if the sync word or header fields are invalid.
   */
  fun parseLayer3Header(header: Int): MpegFrameInfo? {
    if ((header and 0xFFE00000.toInt()) != 0xFFE00000.toInt()) return null
    val versionBits = (header ushr 19) and 0x3
    val layerBits = (header ushr 17) and 0x3
    val bitrateIdx = (header ushr 12) and 0xF
    val srIdx = (header ushr 10) and 0x3
    val padding = (header ushr 9) and 0x1
    val channelMode = (header ushr 6) and 0x3
    // Only valid Layer III MPEG-1, MPEG-2, or MPEG-2.5 frames.
    if (versionBits == 1 || layerBits != 1 || bitrateIdx == 0 || bitrateIdx == 15 || srIdx == 3) {
      return null
    }
    val channels = if (channelMode == 3) 1 else 2
    return if (versionBits == 3) {
      val sr = SAMPLE_RATES_V1[srIdx]
      val br = BITRATES_V1_L3[bitrateIdx] * 1000
      val size = (144 * br) / sr + padding
      if (size < 4) null else MpegFrameInfo(versionBits, sr, channels, 1152, br, size)
    } else {
      val sr = if (versionBits == 2) SAMPLE_RATES_V2[srIdx] else SAMPLE_RATES_V25[srIdx]
      val br = BITRATES_V2_L3[bitrateIdx] * 1000
      val size = (72 * br) / sr + padding
      if (size < 4) null else MpegFrameInfo(versionBits, sr, channels, 576, br, size)
    }
  }

  /**
   * Reads a 32-bit big-endian integer starting at [offset] in [buf].
   */
  fun readBigEndianInt(buf: ByteArray, offset: Int): Int {
    return ((buf[offset].toInt() and 0xFF) shl 24) or
      ((buf[offset + 1].toInt() and 0xFF) shl 16) or
      ((buf[offset + 2].toInt() and 0xFF) shl 8) or
      (buf[offset + 3].toInt() and 0xFF)
  }

  /**
   * Returns total byte length of an ID3v2 header at [offset] (including header and optional footer),
   * or `null` if [buf] at [offset] does not start with an `ID3` header.
   */
  fun parseId3v2Length(buf: ByteArray, offset: Int = 0): Long? {
    if (offset < 0 || buf.size - offset < 10) return null
    if (buf[offset] != 'I'.code.toByte() ||
      buf[offset + 1] != 'D'.code.toByte() ||
      buf[offset + 2] != '3'.code.toByte()
    ) {
      return null
    }
    val size = ((buf[offset + 6].toInt() and 0x7F) shl 21) or
      ((buf[offset + 7].toInt() and 0x7F) shl 14) or
      ((buf[offset + 8].toInt() and 0x7F) shl 7) or
      (buf[offset + 9].toInt() and 0x7F)
    val hasFooter = (buf[offset + 5].toInt() and 0x10) != 0
    return 10L + size + if (hasFooter) 10L else 0L
  }

  /**
   * Returns `true` if a `Xing`, `VBRI`, or (when [includeInfo] is `true`) LAME CBR `Info` metadata
   * header appears within the frame payload starting at [start] (up to [maxLen] bytes).
   */
  fun containsMetadataTag(
    buf: ByteArray,
    start: Int,
    maxLen: Int,
    includeInfo: Boolean = true
  ): Boolean {
    val end = minOf(buf.size, start + minOf(maxLen, 256))
    for (i in start..(end - 4)) {
      val b0 = buf[i].toInt()
      val b1 = buf[i + 1].toInt()
      val b2 = buf[i + 2].toInt()
      val b3 = buf[i + 3].toInt()
      val isXing = b0 == 'X'.code && b1 == 'i'.code && b2 == 'n'.code && b3 == 'g'.code
      val isInfo = includeInfo && b0 == 'I'.code && b1 == 'n'.code && b2 == 'f'.code && b3 == 'o'.code
      val isVbri = b0 == 'V'.code && b1 == 'B'.code && b2 == 'R'.code && b3 == 'I'.code
      if (isXing || isInfo || isVbri) return true
    }
    return false
  }

  /**
   * Returns a cached or newly scanned [MpegFrameSeekTable] for [file], or `null` if [file] is not
   * a valid Layer III MP3 stream.
   */
  fun getOrBuildSeekTable(file: File): MpegFrameSeekTable? {
    if (!file.exists() || !file.isFile || file.length() < 64L) return null
    val key = "${file.absolutePath}:${file.length()}:${file.lastModified()}"
    synchronized(cacheLock) {
      tableCache.get(key)?.let { return it }
    }
    val built = buildSeekTableInternal(file) ?: return null
    synchronized(cacheLock) {
      tableCache.put(key, built)
    }
    return built
  }

  private fun buildSeekTableInternal(file: File): MpegFrameSeekTable? {
    return try {
      val fileLen = file.length()
      var pos = 0L
      val id3Head = ByteArray(10)
      FileInputStream(file).use { fis ->
        val firstRead = fis.read(id3Head)
        if (firstRead == 10) {
          pos = (parseId3v2Length(id3Head) ?: 0L).coerceAtMost(fileLen)
        }
      }

      val buf = ByteArray(SCAN_BUFFER_BYTES)
      var validLen = 0
      var bufStartFilePos = pos
      var idx = 0

      FileInputStream(file).use { fis ->
        if (pos > 0L) {
          var skipped = 0L
          while (skipped < pos) {
            val s = fis.skip(pos - skipped)
            if (s <= 0L) {
              if (fis.read() < 0) break
              skipped++
            } else {
              skipped += s
            }
          }
        }

        fun ensureAvailable(needed: Int): Boolean {
          val available = validLen - idx
          if (available >= needed) return true
          if (idx > 0) {
            if (available > 0) {
              System.arraycopy(buf, idx, buf, 0, available)
              bufStartFilePos += idx
              validLen = available
              idx = 0
            } else {
              // If caller skipped past validLen, advance file stream to stay aligned with bufStartFilePos.
              var toSkip = (-available).toLong()
              while (toSkip > 0L) {
                val s = fis.skip(toSkip)
                if (s <= 0L) {
                  if (fis.read() < 0) break
                  toSkip--
                } else {
                  toSkip -= s
                }
              }
              bufStartFilePos += idx
              validLen = 0
              idx = 0
            }
          }
          while (validLen < needed && validLen < buf.size) {
            val r = fis.read(buf, validLen, buf.size - validLen)
            if (r < 0) break
            validLen += r
          }
          return (validLen - idx) >= needed
        }

        var checkpointsSize = ((fileLen / 417L) / CHECKPOINT_STRIDE + 16L).toInt().coerceIn(64, 262_144)
        var cpOffsets = LongArray(checkpointsSize)
        var cpSamples = LongArray(checkpointsSize)
        var cpCount = 0

        var firstAudioOffset = -1L
        var sampleRate = 0
        var channelCount = 0
        var samplesPerFrame = 0
        var totalSamples = 0L
        var totalFrames = 0
        var checkedMetadataFrame = false

        while (ensureAvailable(4)) {
          val info = parseLayer3Header(readBigEndianInt(buf, idx))
          if (info == null || bufStartFilePos + idx + info.frameSize > fileLen || !ensureAvailable(info.frameSize)) {
            idx++
            continue
          }
          // Before locking onto the first frame, verify a back-to-back matching frame header.
          if (firstAudioOffset < 0L) {
            if (!ensureAvailable(info.frameSize + 4)) {
              idx++
              continue
            }
            val nextInfo = parseLayer3Header(readBigEndianInt(buf, idx + info.frameSize))
            if (nextInfo == null || nextInfo.sampleRate != info.sampleRate) {
              idx++
              continue
            }
            sampleRate = info.sampleRate
            channelCount = info.channelCount
            samplesPerFrame = info.samplesPerFrame
            if (!checkedMetadataFrame) {
              checkedMetadataFrame = true
              ensureAvailable(minOf(info.frameSize, 256))
              if (containsMetadataTag(buf, idx, info.frameSize)) {
                idx += info.frameSize
                continue
              }
            }
            firstAudioOffset = bufStartFilePos + idx
          } else if (info.sampleRate != sampleRate) {
            idx++
            continue
          }

          if ((totalFrames % CHECKPOINT_STRIDE) == 0) {
            if (cpCount >= cpOffsets.size) {
              val grown = cpOffsets.size * 2
              cpOffsets = cpOffsets.copyOf(grown)
              cpSamples = cpSamples.copyOf(grown)
            }
            cpOffsets[cpCount] = bufStartFilePos + idx
            cpSamples[cpCount] = totalSamples
            cpCount++
          }

          totalSamples += info.samplesPerFrame
          totalFrames++
          idx += info.frameSize
        }

        if (totalFrames == 0 || sampleRate <= 0 || firstAudioOffset < 0L) {
          return null
        }

        val durationUs = (totalSamples * 1_000_000L) / sampleRate
        val audioBytes = (fileLen - firstAudioOffset).coerceAtLeast(0L)
        val avgBitrateBps = if (durationUs > 0L) {
          ((audioBytes * 8_000_000L) / durationUs).toInt().coerceAtLeast(8000)
        } else {
          128_000
        }

        MpegFrameSeekTable(
          file = file,
          fileLength = fileLen,
          firstAudioOffset = firstAudioOffset,
          sampleRate = sampleRate,
          channelCount = channelCount,
          samplesPerFrame = samplesPerFrame,
          averageBitrateBps = avgBitrateBps,
          totalFrames = totalFrames,
          totalSamples = totalSamples,
          durationUs = durationUs,
          checkpointOffsets = cpOffsets.copyOf(cpCount),
          checkpointSamples = cpSamples.copyOf(cpCount)
        )
      }
    } catch (e: Exception) {
      Timber.w(e, "Failed to scan MPEG frames for %s", file.name)
      null
    }
  }

  /**
   * Creates an ExoPlayer [ExtractorsFactory] backed by [PrecisionMp3Extractor] when [file] is a valid
   * local MP3, eliminating Media3's quantized Xing TOC seek drift and unprimed IndexSeeker stalls.
   */
  @OptIn(UnstableApi::class)
  fun createExtractorsFactory(file: File): ExtractorsFactory {
    val table = getOrBuildSeekTable(file)
    return if (table != null) {
      ExtractorsFactory { arrayOf(PrecisionMp3Extractor(file, table)) }
    } else {
      DefaultExtractorsFactory()
    }
  }

  /**
   * Trims a 16-bit PCM stereo/mono buffer spanning `[bufStartUs, bufStartUs + frameDurationUs)`
   * cleanly to `[rangeStartUs, rangeEndUs]`, preserving exact boundary sub-slices.
   */
  fun trimPcmToUsRange(
    pcm: ByteArray,
    bufStartUs: Long,
    sampleRate: Int,
    channelCount: Int,
    rangeStartUs: Long,
    rangeEndUs: Long
  ): ByteArray {
    if (pcm.isEmpty() || sampleRate <= 0 || channelCount <= 0) return ByteArray(0)
    val bytesPerSampleFrame = channelCount * 2
    val totalFrames = pcm.size / bytesPerSampleFrame
    if (totalFrames <= 0) return ByteArray(0)
    val usableBytes = totalFrames * bytesPerSampleFrame
    val bufDurUs = (totalFrames.toLong() * 1_000_000L) / sampleRate
    val bufEndUs = bufStartUs + bufDurUs

    if (bufEndUs <= rangeStartUs) return ByteArray(0)
    if (rangeEndUs != Long.MAX_VALUE && bufStartUs >= rangeEndUs) return ByteArray(0)

    val startFrame = if (bufStartUs < rangeStartUs) {
      (((rangeStartUs - bufStartUs).toDouble() * sampleRate) / 1_000_000.0)
        .roundToInt()
        .coerceIn(0, totalFrames)
    } else {
      0
    }
    val endFrame = if (rangeEndUs != Long.MAX_VALUE && bufEndUs > rangeEndUs) {
      (((rangeEndUs - bufStartUs).toDouble() * sampleRate) / 1_000_000.0)
        .roundToInt()
        .coerceIn(startFrame, totalFrames)
    } else {
      totalFrames
    }

    val startByte = startFrame * bytesPerSampleFrame
    val endByte = (endFrame * bytesPerSampleFrame).coerceIn(startByte, usableBytes)
    return if (startByte == 0 && endByte == pcm.size) {
      pcm
    } else {
      pcm.copyOfRange(startByte, endByte)
    }
  }

  /**
   * Holds the trailing window of 16-bit PCM bytes while streaming so the final [maxTailBytes]
   * of a recitation can receive a smooth fade-out envelope regardless of known total duration.
   */
  internal class PcmFadeOutTailBuffer(
    rawMaxTailBytes: Int,
    private val channelCount: Int
  ) {
    private val bytesPerFrame: Int = (channelCount.coerceAtLeast(1) * 2)
    val maxTailBytes: Int = (rawMaxTailBytes.coerceAtLeast(0) / bytesPerFrame) * bytesPerFrame
    private var tail = ByteArray(0)

    fun push(chunk: ByteArray): ByteArray {
      if (chunk.isEmpty()) return ByteArray(0)
      if (maxTailBytes <= 0) return chunk

      val combined = ByteArray(tail.size + chunk.size)
      if (tail.isNotEmpty()) {
        System.arraycopy(tail, 0, combined, 0, tail.size)
      }
      System.arraycopy(chunk, 0, combined, tail.size, chunk.size)

      val flushRaw = (combined.size - maxTailBytes).coerceAtLeast(0)
      val flushLen = (flushRaw / bytesPerFrame) * bytesPerFrame
      if (flushLen <= 0) {
        tail = combined
        return ByteArray(0)
      }
      val flushBytes = combined.copyOfRange(0, flushLen)
      tail = combined.copyOfRange(flushLen, combined.size)
      return flushBytes
    }

    fun finishWithFadeOut(): ByteArray {
      val remaining = tail
      tail = ByteArray(0)
      if (remaining.isEmpty()) return remaining
      applyFadeOutToPcm16InPlace(remaining, channelCount)
      return remaining
    }
  }

  /**
   * Applies a smooth monotonic gain envelope from `1.0` to `0.0` across 16-bit little-endian PCM frames.
   */
  fun applyFadeOutToPcm16InPlace(pcm: ByteArray, channelCount: Int) {
    val safeChannels = channelCount.coerceAtLeast(1)
    val bytesPerFrame = safeChannels * 2
    val totalFrames = pcm.size / bytesPerFrame
    if (totalFrames <= 0) return
    val denom = (totalFrames - 1).coerceAtLeast(1).toDouble()
    for (frame in 0 until totalFrames) {
      val linear = 1.0 - (frame.toDouble() / denom)
      // Raised-cosine curve preserves tail warmth without abrupt drops or trailing click.
      val gain = (0.5 - 0.5 * kotlin.math.cos(Math.PI * linear)).coerceIn(0.0, 1.0)
      val base = frame * bytesPerFrame
      for (ch in 0 until safeChannels) {
        val loIdx = base + ch * 2
        val hiIdx = loIdx + 1
        val raw = ((pcm[loIdx].toInt() and 0xFF) or (pcm[hiIdx].toInt() shl 8)).toShort().toInt()
        val scaled = (raw * gain).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
        pcm[loIdx] = (scaled and 0xFF).toByte()
        pcm[hiIdx] = ((scaled ushr 8) and 0xFF).toByte()
      }
    }
  }

  /**
   * Computes an offset adjustment (in ms) for a DB ayah boundary when [binsRms] (50 ms bins
   * spanning `[-950ms, +950ms]`) shows the timestamp sitting inside active recitation while a clear
   * `>=150ms` inter-ayah pause lies `200..900ms` away. Returns `0` when already aligned cleanly.
   */
  internal fun computeBoundaryAdjustmentMs(
    binsRms: DoubleArray,
    binDurationMs: Int = BOUNDARY_BIN_MS,
    snapToSpeechOnset: Boolean = true
  ): Int {
    val count = binsRms.size
    if (count < 30 || binDurationMs <= 0) return 0
    val windowHalfMs = (count * binDurationMs) / 2
    fun binOffsetMs(idx: Int): Int = -windowHalfMs + idx * binDurationMs + binDurationMs / 2

    val smCount = count - 2
    var valleySmIdx = 0
    var valleyRms = Double.MAX_VALUE
    var nearMin = Double.MAX_VALUE
    for (k in 0 until smCount) {
      val avg = (binsRms[k] + binsRms[k + 1] + binsRms[k + 2]) / 3.0
      if (avg < valleyRms) {
        valleyRms = avg
        valleySmIdx = k
      }
      val offMs = binOffsetMs(k + 1)
      if (abs(offMs) <= 200 && avg < nearMin) {
        nearMin = avg
      }
    }

    val valleyOffMs = binOffsetMs(valleySmIdx + 1)
    if (nearMin <= maxOf(valleyRms * 2.2, 950.0) || abs(valleyOffMs) < 200) {
      return 0
    }
    if (!snapToSpeechOnset) {
      return valleyOffMs
    }

    val onsetThresh = maxOf(valleyRms * 2.1, 900.0)
    var rawIdx = valleySmIdx + 1
    while (rawIdx < count && binsRms[rawIdx] < onsetThresh) {
      rawIdx++
    }
    return if (rawIdx >= count) {
      valleyOffMs
    } else {
      binOffsetMs((rawIdx - 1).coerceAtLeast(0))
    }
  }

  /**
   * Refines an ayah start or end boundary timestamp in [file] (offset by [sliceStartMs]) if the
   * decoded waveform around the boundary shows it lands inside ongoing recitation adjacent to a
   * clear inter-ayah breath/silence gap (common in upstream `.db` files like `idrees_abkar.db`).
   */
  fun refineGaplessBoundaryMs(
    file: File,
    sliceStartMs: Long,
    rawBoundaryMs: Long,
    minBoundMs: Long,
    maxBoundMs: Long,
    snapToSpeechOnset: Boolean
  ): Long {
    if (rawBoundaryMs <= sliceStartMs + BOUNDARY_WINDOW_HALF_MS || minBoundMs >= maxBoundMs) {
      return rawBoundaryMs.coerceIn(minOf(minBoundMs, maxBoundMs), maxOf(minBoundMs, maxBoundMs))
    }
    val cacheKey =
      "${file.absolutePath}:${file.length()}:$sliceStartMs:$rawBoundaryMs:$snapToSpeechOnset"
    synchronized(cacheLock) {
      boundaryCache.get(cacheKey)?.let { cached ->
        return cached.coerceIn(minBoundMs, maxBoundMs)
      }
    }

    val table = getOrBuildSeekTable(file) ?: return rawBoundaryMs.coerceIn(minBoundMs, maxBoundMs)
    val localMs = rawBoundaryMs - sliceStartMs
    val bins = decodeBoundary50msRmsBins(file, table, localMs)
      ?: return rawBoundaryMs.coerceIn(minBoundMs, maxBoundMs)
    val deltaMs = computeBoundaryAdjustmentMs(bins, snapToSpeechOnset = snapToSpeechOnset)
    val refined = (rawBoundaryMs + deltaMs).coerceIn(minBoundMs, maxBoundMs)
    if (deltaMs != 0) {
      Timber.d(
        "Refined %s boundary in %s: %d -> %d (delta=%+dms)",
        if (snapToSpeechOnset) "start" else "end",
        file.name,
        rawBoundaryMs,
        refined,
        refined - rawBoundaryMs
      )
    }
    synchronized(cacheLock) {
      boundaryCache.put(cacheKey, refined)
    }
    return refined
  }

  /**
   * Batch-refines a list of `ayah to (startMs to endMs)` cues against [file]. Preserves surah start
   * (`ayah <= 1`) when [skipFirstAyahIfSurahStart] is `true` so Basmala/opening recitation is never trimmed.
   */
  fun refineGaplessAyahBounds(
    file: File,
    sliceStartMs: Long,
    rawBounds: List<Pair<Int, Pair<Long, Long>>>,
    skipFirstAyahIfSurahStart: Boolean = true
  ): List<Pair<Int, Pair<Long, Long>>> {
    if (rawBounds.isEmpty() || !file.exists() || !file.isFile) return rawBounds
    return rawBounds.map { (ayahNum, bounds) ->
      val (rawStart, rawEnd) = bounds
      val refinedStart = if (ayahNum <= 1 && skipFirstAyahIfSurahStart) {
        rawStart
      } else {
        val minStart = maxOf(sliceStartMs, rawStart - BOUNDARY_WINDOW_HALF_MS)
        val maxStart = if (rawEnd == Long.MAX_VALUE) {
          rawStart + BOUNDARY_WINDOW_HALF_MS
        } else {
          minOf(rawStart + BOUNDARY_WINDOW_HALF_MS, (rawEnd - 300L).coerceAtLeast(minStart))
        }
        refineGaplessBoundaryMs(
          file = file,
          sliceStartMs = sliceStartMs,
          rawBoundaryMs = rawStart,
          minBoundMs = minStart,
          maxBoundMs = maxStart,
          snapToSpeechOnset = true
        )
      }

      val refinedEnd = if (rawEnd == Long.MAX_VALUE) {
        Long.MAX_VALUE
      } else {
        val minEnd = maxOf(refinedStart + 300L, rawEnd - BOUNDARY_WINDOW_HALF_MS)
        val maxEnd = rawEnd + BOUNDARY_WINDOW_HALF_MS
        refineGaplessBoundaryMs(
          file = file,
          sliceStartMs = sliceStartMs,
          rawBoundaryMs = rawEnd,
          minBoundMs = minEnd,
          maxBoundMs = maxEnd,
          snapToSpeechOnset = false
        )
      }
      ayahNum to (refinedStart to refinedEnd)
    }
  }

  private fun decodeBoundary50msRmsBins(
    file: File,
    table: MpegFrameSeekTable,
    localBoundaryMs: Long
  ): DoubleArray? {
    val fileDurMs = table.durationUs / 1000L
    if (localBoundaryMs < BOUNDARY_WINDOW_HALF_MS || localBoundaryMs + BOUNDARY_WINDOW_HALF_MS > fileDurMs) {
      return null
    }
    val winStartMs = localBoundaryMs - BOUNDARY_WINDOW_HALF_MS
    val winEndUs = (localBoundaryMs + BOUNDARY_WINDOW_HALF_MS + 60L) * 1000L
    val startLoc = table.findFrameAtOrBefore(winStartMs * 1000L, leadFrames = 3)

    val binSumSq = DoubleArray(BOUNDARY_BIN_COUNT)
    val binCounts = IntArray(BOUNDARY_BIN_COUNT)
    var codec: MediaCodec? = null
    return try {
      val format = MediaFormat.createAudioFormat(
        MediaFormat.MIMETYPE_AUDIO_MPEG,
        table.sampleRate,
        table.channelCount
      ).apply {
        setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 8192)
      }
      codec = MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_AUDIO_MPEG)
      codec.configure(format, null, null, 0)
      codec.start()

      var outSampleRate = table.sampleRate
      var outChannelCount = table.channelCount.coerceAtLeast(1)
      val hdrBuf = ByteArray(4)
      val frameBuf = ByteArray(4096)
      val outInfo = MediaCodec.BufferInfo()
      var rafOffset = startLoc.byteOffset
      var queuedSamples = startLoc.samplesBefore
      var inputDone = false
      var outputDone = false
      var iterations = 0

      RandomAccessFile(file, "r").use { raf ->
        while (!outputDone && iterations < 240) {
          iterations++
          if (!inputDone) {
            val inIdx = codec.dequeueInputBuffer(2_000L)
            if (inIdx >= 0) {
              val inBuf = codec.getInputBuffer(inIdx)
              if (inBuf == null || table.samplesToUs(queuedSamples) > winEndUs || rafOffset + 4 > table.fileLength) {
                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                inputDone = true
              } else {
                var frameInfo: MpegFrameInfo? = null
                var syncGuard = 0
                while (rafOffset + 4 <= table.fileLength && syncGuard < 4096) {
                  raf.seek(rafOffset)
                  if (raf.read(hdrBuf) != 4) break
                  val parsed = parseLayer3Header(readBigEndianInt(hdrBuf, 0))
                  if (parsed != null && rafOffset + parsed.frameSize <= table.fileLength && parsed.frameSize <= frameBuf.size) {
                    frameInfo = parsed
                    break
                  }
                  rafOffset++
                  syncGuard++
                }
                if (frameInfo == null) {
                  codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                  inputDone = true
                } else {
                  raf.seek(rafOffset)
                  raf.readFully(frameBuf, 0, frameInfo.frameSize)
                  inBuf.clear()
                  inBuf.put(frameBuf, 0, frameInfo.frameSize)
                  val ptsUs = table.samplesToUs(queuedSamples)
                  codec.queueInputBuffer(inIdx, 0, frameInfo.frameSize, ptsUs, 0)
                  rafOffset += frameInfo.frameSize
                  queuedSamples += frameInfo.samplesPerFrame
                }
              }
            }
          }

          val outIdx = codec.dequeueOutputBuffer(outInfo, 2_000L)
          when {
            outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
              val outFmt = codec.outputFormat
              if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                outSampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8000)
              }
              if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                outChannelCount = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
              }
            }
            outIdx >= 0 -> {
              val outBuf = codec.getOutputBuffer(outIdx)
              if (outBuf != null && outInfo.size >= 2) {
                outBuf.position(outInfo.offset)
                outBuf.limit(outInfo.offset + outInfo.size)
                val shortBuf = outBuf.slice().order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                val totalShorts = shortBuf.remaining()
                val baseMs = outInfo.presentationTimeUs / 1000L
                var i = 0
                while (i + outChannelCount <= totalShorts) {
                  val sampleFrame = i / outChannelCount
                  val relMs = baseMs + (sampleFrame * 1000L) / outSampleRate - winStartMs
                  val binIdx = (relMs / BOUNDARY_BIN_MS).toInt()
                  var ch = 0
                  while (ch < outChannelCount) {
                    val sampleVal = shortBuf.get(i + ch).toDouble()
                    if (binIdx in 0 until BOUNDARY_BIN_COUNT) {
                      binSumSq[binIdx] += sampleVal * sampleVal
                      binCounts[binIdx]++
                    }
                    ch++
                  }
                  i += outChannelCount
                }
              }
              codec.releaseOutputBuffer(outIdx, false)
              if ((outInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                outputDone = true
              }
            }
          }
        }
      }

      val populatedBins = binCounts.count { it > 0 }
      if (populatedBins < BOUNDARY_BIN_COUNT - 4) return null
      DoubleArray(BOUNDARY_BIN_COUNT) { idx ->
        val c = binCounts[idx]
        if (c > 0) sqrt(binSumSq[idx] / c.toDouble()) else 0.0
      }
    } catch (t: Throwable) {
      Timber.d(t, "Skipping boundary refinement for %s", file.name)
      null
    } finally {
      runCatching { codec?.stop() }
      runCatching { codec?.release() }
    }
  }

  class MpegFrameSeekTable(
    val file: File,
    val fileLength: Long,
    val firstAudioOffset: Long,
    val sampleRate: Int,
    val channelCount: Int,
    val samplesPerFrame: Int,
    val averageBitrateBps: Int,
    val totalFrames: Int,
    val totalSamples: Long,
    val durationUs: Long,
    private val checkpointOffsets: LongArray,
    private val checkpointSamples: LongArray
  ) {

    fun samplesToUs(samples: Long): Long = (samples * 1_000_000L) / sampleRate

    /**
     * Resolves the exact MPEG frame at or immediately before [targetUs], optionally stepping back
     * [leadFrames] frames so decoders receive clean MP3 bit-reservoir context before playback.
     */
    fun findFrameAtOrBefore(targetUs: Long, leadFrames: Int = 0): FrameLocation {
      if (checkpointOffsets.isEmpty()) {
        return FrameLocation(0, firstAudioOffset, 0L, 0L, 4)
      }
      val clampedUs = targetUs.coerceIn(0L, durationUs)
      val ceilSample = (clampedUs * sampleRate + 999_999L) / 1_000_000L
      var cpIdx = binarySearchFloorLong(checkpointSamples, ceilSample)
      while (cpIdx > 0 && samplesToUs(checkpointSamples[cpIdx]) > clampedUs) {
        cpIdx--
      }
      var frameIdx = cpIdx * CHECKPOINT_STRIDE
      var offset = checkpointOffsets[cpIdx]
      var samples = checkpointSamples[cpIdx]

      var lastValid = FrameLocation(frameIdx, offset, samples, samplesToUs(samples), 4)
      RandomAccessFile(file, "r").use { raf ->
        val hdr = ByteArray(4)
        var guard = 0
        while (offset + 4 <= fileLength && guard < CHECKPOINT_STRIDE + 64) {
          guard++
          raf.seek(offset)
          if (raf.read(hdr) != 4) break
          val info = parseLayer3Header(readBigEndianInt(hdr, 0))
          if (info == null) {
            offset++
            continue
          }
          if (samplesToUs(samples) > clampedUs) break
          lastValid = FrameLocation(frameIdx, offset, samples, samplesToUs(samples), info.frameSize)
          if (samplesToUs(samples + info.samplesPerFrame) > clampedUs) break
          offset += info.frameSize
          samples += info.samplesPerFrame
          frameIdx++
        }
      }

      if (leadFrames <= 0 || lastValid.frameIndex == 0) {
        return lastValid
      }

      val desiredFrameIdx = maxOf(0, lastValid.frameIndex - leadFrames)
      val leadCpIdx = (desiredFrameIdx / CHECKPOINT_STRIDE).coerceIn(0, checkpointOffsets.lastIndex)
      var walkIdx = leadCpIdx * CHECKPOINT_STRIDE
      var walkOff = checkpointOffsets[leadCpIdx]
      var walkSamples = checkpointSamples[leadCpIdx]
      RandomAccessFile(file, "r").use { raf ->
        val hdr = ByteArray(4)
        while (walkIdx < desiredFrameIdx && walkOff + 4 <= fileLength) {
          raf.seek(walkOff)
          if (raf.read(hdr) != 4) break
          val info = parseLayer3Header(readBigEndianInt(hdr, 0))
          if (info == null) {
            walkOff++
            continue
          }
          walkOff += info.frameSize
          walkSamples += info.samplesPerFrame
          walkIdx++
        }
        raf.seek(walkOff)
        val size = if (walkOff + 4 <= fileLength && raf.read(hdr) == 4) {
          parseLayer3Header(readBigEndianInt(hdr, 0))?.frameSize ?: 4
        } else 4
        return FrameLocation(walkIdx, walkOff, walkSamples, samplesToUs(walkSamples), size)
      }
    }

    fun findFrameAtByteOffset(byteOffset: Long): FrameLocation {
      if (checkpointOffsets.isEmpty() || byteOffset <= firstAudioOffset) {
        return FrameLocation(0, firstAudioOffset, 0L, 0L, 4)
      }
      val cpIdx = binarySearchFloorLong(checkpointOffsets, byteOffset)
      var frameIdx = cpIdx * CHECKPOINT_STRIDE
      var offset = checkpointOffsets[cpIdx]
      var samples = checkpointSamples[cpIdx]
      var matched = FrameLocation(frameIdx, offset, samples, samplesToUs(samples), 4)
      RandomAccessFile(file, "r").use { raf ->
        val hdr = ByteArray(4)
        var guard = 0
        while (offset + 4 <= fileLength && guard < CHECKPOINT_STRIDE + 64) {
          guard++
          raf.seek(offset)
          if (raf.read(hdr) != 4) break
          val info = parseLayer3Header(readBigEndianInt(hdr, 0))
          if (info == null) {
            offset++
            continue
          }
          matched = FrameLocation(frameIdx, offset, samples, samplesToUs(samples), info.frameSize)
          if (offset >= byteOffset || offset + info.frameSize > byteOffset) break
          offset += info.frameSize
          samples += info.samplesPerFrame
          frameIdx++
        }
      }
      return matched
    }

    private fun binarySearchFloorLong(arr: LongArray, value: Long): Int {
      var low = 0
      var high = arr.lastIndex
      while (low <= high) {
        val mid = (low + high) ushr 1
        val midVal = arr[mid]
        when {
          midVal < value -> low = mid + 1
          midVal > value -> high = mid - 1
          else -> return mid
        }
      }
      return (low - 1).coerceAtLeast(0)
    }
  }

  @OptIn(UnstableApi::class)
  private class PrecisionMp3Extractor(
    private val file: File,
    private val table: MpegFrameSeekTable
  ) : Extractor {

    private val scratch = ParsableByteArray(4096)
    private var output: ExtractorOutput? = null
    private var trackOutput: TrackOutput? = null
    private var emittedHeader = false
    private var currentSamples = 0L
    private var expectedPosition = table.firstAudioOffset

    override fun sniff(input: ExtractorInput): Boolean = true

    override fun init(output: ExtractorOutput) {
      this.output = output
      this.trackOutput = output.track(0, C.TRACK_TYPE_AUDIO)
      output.endTracks()
    }

    override fun seek(position: Long, timeUs: Long) {
      val loc = if (position <= table.firstAudioOffset && timeUs <= 0L) {
        FrameLocation(0, table.firstAudioOffset, 0L, 0L, 4)
      } else {
        table.findFrameAtByteOffset(position)
      }
      currentSamples = loc.samplesBefore
      expectedPosition = loc.byteOffset
    }

    override fun release() {
      // Stateless outside per-playback Extractor fields.
    }

    override fun read(input: ExtractorInput, seekPosition: PositionHolder): Int {
      val out = output ?: return Extractor.RESULT_END_OF_INPUT
      val track = trackOutput ?: return Extractor.RESULT_END_OF_INPUT

      if (!emittedHeader) {
        emittedHeader = true
        track.format(
          Format.Builder()
            .setSampleMimeType(MimeTypes.AUDIO_MPEG)
            .setMaxInputSize(4096)
            .setChannelCount(table.channelCount)
            .setSampleRate(table.sampleRate)
            .setAverageBitrate(table.averageBitrateBps)
            .build()
        )
        out.seekMap(ExactMpegSeekMap(table))
      }

      if (input.position != expectedPosition) {
        seekPosition.position = expectedPosition
        return Extractor.RESULT_SEEK
      }

      val len = input.length
      if (len != C.LENGTH_UNSET.toLong() && input.position + 4 > len) {
        return Extractor.RESULT_END_OF_INPUT
      }

      val headerOk = try {
        input.peekFully(scratch.data, 0, 4, true)
      } catch (_: EOFException) {
        false
      }
      if (!headerOk) return Extractor.RESULT_END_OF_INPUT

      val info = parseLayer3Header(readBigEndianInt(scratch.data, 0))
      if (info == null) {
        if (!input.skipFully(1, true)) return Extractor.RESULT_END_OF_INPUT
        expectedPosition = input.position
        return Extractor.RESULT_CONTINUE
      }

      if (len != C.LENGTH_UNSET.toLong() && input.position + info.frameSize > len) {
        return Extractor.RESULT_END_OF_INPUT
      }

      scratch.reset(info.frameSize)
      val readFrame = try {
        input.readFully(scratch.data, 0, info.frameSize, true)
      } catch (_: EOFException) {
        false
      }
      if (!readFrame) return Extractor.RESULT_END_OF_INPUT

      scratch.setPosition(0)
      track.sampleData(scratch, info.frameSize)
      track.sampleMetadata(
        table.samplesToUs(currentSamples),
        C.BUFFER_FLAG_KEY_FRAME,
        info.frameSize,
        0,
        null
      )
      currentSamples += info.samplesPerFrame
      expectedPosition += info.frameSize
      return Extractor.RESULT_CONTINUE
    }

    private class ExactMpegSeekMap(
      private val table: MpegFrameSeekTable
    ) : SeekMap {
      override fun isSeekable(): Boolean = true
      override fun getDurationUs(): Long = table.durationUs
      override fun getSeekPoints(timeUs: Long): SeekMap.SeekPoints {
        // Pre-roll 2 frames (~52 ms) so MP3 bit reservoir decodes cleanly while ExoPlayer drops < timeUs.
        val loc = table.findFrameAtOrBefore(timeUs, leadFrames = 2)
        return SeekMap.SeekPoints(SeekPoint(loc.ptsUs, loc.byteOffset))
      }
    }
  }
}
