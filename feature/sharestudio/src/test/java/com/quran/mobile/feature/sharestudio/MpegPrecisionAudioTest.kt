package com.quran.mobile.feature.sharestudio

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.FileDataSource
import androidx.media3.extractor.DefaultExtractorInput
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.TrackOutput
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File

@Config(sdk = [33])
@RunWith(RobolectricTestRunner::class)
class MpegPrecisionAudioTest {

  @get:Rule
  val tempFolder = TemporaryFolder()

  private fun buildMpeg1L3Frame(
    bitrateIdx: Int,
    tagByte: Byte,
    embeddedTag: String? = null
  ): ByteArray {
    // MPEG-1 (ver=3), Layer III (layer=1), no CRC (1), sr=44100 (srIdx=0), pad=0, stereo (0)
    val bitratesKbps = intArrayOf(0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320, 0)
    val frameSize = (144 * bitratesKbps[bitrateIdx] * 1000) / 44100
    val header = (0xFFE shl 20) or (3 shl 19) or (1 shl 17) or (1 shl 16) or
      (bitrateIdx shl 12) or (0 shl 10)
    val frame = ByteArray(frameSize)
    frame[0] = ((header ushr 24) and 0xFF).toByte()
    frame[1] = ((header ushr 16) and 0xFF).toByte()
    frame[2] = ((header ushr 8) and 0xFF).toByte()
    frame[3] = (header and 0xFF).toByte()
    frame[4] = tagByte
    if (embeddedTag != null) {
      val tagBytes = embeddedTag.toByteArray(Charsets.US_ASCII)
      System.arraycopy(tagBytes, 0, frame, 36, tagBytes.size)
    }
    return frame
  }

  private fun writeSyntheticVbrMp3(file: File, metadataTag: String): List<Pair<Int, Long>> {
    val out = ByteArrayOutputStream()
    // 10-byte ID3v2 header + 16-byte ID3 payload (includes decoy 0xFF 0xFB bytes inside art/tags)
    val id3Payload = ByteArray(16).apply {
      this[2] = 0xFF.toByte()
      this[3] = 0xFB.toByte()
    }
    out.write(byteArrayOf('I'.code.toByte(), 'D'.code.toByte(), '3'.code.toByte(), 3, 0, 0, 0, 0, 0, 16))
    out.write(id3Payload)

    // Metadata frame 0 ("Xing" or "Info") - must NOT count toward audio duration or frame 0 offset.
    out.write(buildMpeg1L3Frame(bitrateIdx = 9, tagByte = 0x7F, embeddedTag = metadataTag))

    val expectedFrames = ArrayList<Pair<Int, Long>>()
    // Use 400 mixed-bitrate frames (~210 KB total) so scanning crosses the 128 KB stream buffer boundary.
    val pattern = intArrayOf(14, 9, 5, 11, 1, 9, 13, 6) // mixed 320, 128, 64, 192, 32, 128, 256, 80 kbps
    for (i in 0 until 400) {
      val byteOff = out.size()
      expectedFrames.add(i to byteOff.toLong())
      val brIdx = pattern[i % pattern.size]
      out.write(buildMpeg1L3Frame(bitrateIdx = brIdx, tagByte = (i and 0xFF).toByte()))
    }
    file.writeBytes(out.toByteArray())
    return expectedFrames
  }

  @Test
  fun seekTable_skipsId3AndMetadataFrame_andResolvesExactVbrOffsets() {
    val mp3 = File(tempFolder.root, "mixed_vbr_xing.mp3")
    val expected = writeSyntheticVbrMp3(mp3, "Xing")

    val table = MpegPrecisionAudio.getOrBuildSeekTable(mp3)
    assertThat(table).isNotNull()
    table!!

    assertThat(table.totalFrames).isEqualTo(400)
    assertThat(table.sampleRate).isEqualTo(44100)
    assertThat(table.channelCount).isEqualTo(2)
    assertThat(table.firstAudioOffset).isEqualTo(expected[0].second)
    assertThat(table.durationUs).isEqualTo((400L * 1152L * 1_000_000L) / 44100L)

    // Check deep frame #350 past the 128 KB refill boundary, exact offset & leadFrames=4 -> #346
    val frame350Us = (350L * 1152L * 1_000_000L) / 44100L
    val exact350 = table.findFrameAtOrBefore(frame350Us + 5_000L, leadFrames = 0)
    assertThat(exact350.frameIndex).isEqualTo(350)
    assertThat(exact350.byteOffset).isEqualTo(expected[350].second)
    assertThat(exact350.ptsUs).isEqualTo(frame350Us)

    val warmup346 = table.findFrameAtOrBefore(frame350Us + 5_000L, leadFrames = 4)
    assertThat(warmup346.frameIndex).isEqualTo(346)
    assertThat(warmup346.byteOffset).isEqualTo(expected[346].second)

    val byOffset = table.findFrameAtByteOffset(expected[317].second)
    assertThat(byOffset.frameIndex).isEqualTo(317)
    assertThat(byOffset.byteOffset).isEqualTo(expected[317].second)
  }

  @Test
  fun trimPcmToUsRange_trimsBoundaryBuffersToExactSampleCounts() {
    val sr = 44100
    val ch = 2
    val bytesPerSampleFrame = ch * 2
    val framesInBuf = 1152
    val pcm = ByteArray(framesInBuf * bytesPerSampleFrame) { i -> (i and 0x7F).toByte() }
    val bufStartUs = 1_000_000L

    // Trim strictly past buffer -> empty
    assertThat(
      MpegPrecisionAudio.trimPcmToUsRange(pcm, bufStartUs, sr, ch, 1_100_000L, Long.MAX_VALUE)
    ).isEmpty()

    // Range starts halfway into buffer (~13.06 ms -> ~576 frames skipped)
    val midUs = bufStartUs + ((576L * 1_000_000L) / sr)
    val trimmedTail = MpegPrecisionAudio.trimPcmToUsRange(pcm, bufStartUs, sr, ch, midUs, Long.MAX_VALUE)
    assertThat(trimmedTail.size).isEqualTo((framesInBuf - 576) * bytesPerSampleFrame)
    assertThat(trimmedTail.copyOfRange(0, 4))
      .isEqualTo(pcm.copyOfRange(576 * bytesPerSampleFrame, 576 * bytesPerSampleFrame + 4))

    // Range starts at 200 frames and ends at 700 frames -> exact 500 frames kept
    val sUs = bufStartUs + ((200L * 1_000_000L) / sr)
    val eUs = bufStartUs + ((700L * 1_000_000L) / sr)
    val middle = MpegPrecisionAudio.trimPcmToUsRange(pcm, bufStartUs, sr, ch, sUs, eUs)
    assertThat(middle.size).isEqualTo(500 * bytesPerSampleFrame)
  }

  @Test
  fun extractorsFactory_seeksInfoAndXingFilesViaExactSeekMap() {
    val mp3 = File(tempFolder.root, "mixed_info.mp3")
    val expected = writeSyntheticVbrMp3(mp3, "Info")

    val extractors = MpegPrecisionAudio.createExtractorsFactory(mp3).createExtractors()
    assertThat(extractors).hasLength(1)
    val extractor = extractors[0]

    var capturedSeekMap: SeekMap? = null
    val emittedPts = mutableListOf<Long>()
    val trackOut = object : TrackOutput {
      override fun format(format: Format) {}
      override fun sampleData(input: androidx.media3.common.DataReader, length: Int, allowEndOfInput: Boolean, sampleDataPart: Int): Int {
        val skip = ByteArray(length)
        return input.read(skip, 0, length)
      }
      override fun sampleData(data: ParsableByteArray, length: Int, sampleDataPart: Int) {
        data.skipBytes(length)
      }
      override fun sampleMetadata(timeUs: Long, flags: Int, size: Int, offset: Int, cryptoData: TrackOutput.CryptoData?) {
        emittedPts.add(timeUs)
      }
    }

    extractor.init(object : ExtractorOutput {
      override fun track(id: Int, type: Int): TrackOutput = trackOut
      override fun endTracks() {}
      override fun seekMap(seekMap: SeekMap) {
        capturedSeekMap = seekMap
      }
    })

    val ds = FileDataSource()
    ds.open(DataSpec(Uri.fromFile(mp3)))
    val input = DefaultExtractorInput(ds, 0L, mp3.length())
    val posHolder = PositionHolder()
    // First read triggers RESULT_SEEK past ID3+Info to frame 0, then reads frame 0.
    val r1 = extractor.read(input, posHolder)
    assertThat(r1).isEqualTo(Extractor.RESULT_SEEK)
    assertThat(posHolder.position).isEqualTo(expected[0].second)
    assertThat(capturedSeekMap).isNotNull()

    val frame120Us = (120L * 1152L * 1_000_000L) / 44100L
    val seekPoint = capturedSeekMap!!.getSeekPoints(frame120Us).first
    // Pre-roll 2 frames -> frame 118
    assertThat(seekPoint.position).isEqualTo(expected[118].second)

    ds.close()
    ds.open(DataSpec(Uri.fromFile(mp3), seekPoint.position, C.LENGTH_UNSET.toLong()))
    val seekInput = DefaultExtractorInput(ds, seekPoint.position, mp3.length())
    extractor.seek(seekPoint.position, seekPoint.timeUs)
    assertThat(extractor.read(seekInput, posHolder)).isEqualTo(Extractor.RESULT_CONTINUE)
    assertThat(emittedPts.last()).isEqualTo((118L * 1152L * 1_000_000L) / 44100L)
    ds.close()
  }

  @Test
  fun computeBoundaryAdjustmentMs_snapsMisalignedBoundariesAndLeavesCleanAlignedUntouched() {
    // 1. Clean boundary: pause sits right across [-150ms .. +100ms], speech before & after -> 0ms delta
    val cleanBins = DoubleArray(38) { idx ->
      when (idx) {
        in 0..14 -> 3200.0
        in 15..20 -> 480.0
        else -> 3600.0
      }
    }
    assertThat(MpegPrecisionAudio.computeBoundaryAdjustmentMs(cleanBins, snapToSpeechOnset = true)).isEqualTo(0)
    assertThat(MpegPrecisionAudio.computeBoundaryAdjustmentMs(cleanBins, snapToSpeechOnset = false)).isEqualTo(0)

    // 2. Late-pause boundary (idrees_abkar 12:87 pattern): speech continues +350ms past DB timestamp,
    //    then 350ms silence at +450..+750ms (bins 28..34), then speech resumes at +800ms (bin 35+).
    val latePauseBins = DoubleArray(38) { idx ->
      when (idx) {
        in 0..27 -> 3400.0
        in 28..33 -> 540.0
        else -> 4200.0
      }
    }
    val startDelta = MpegPrecisionAudio.computeBoundaryAdjustmentMs(latePauseBins, snapToSpeechOnset = true)
    val endDelta = MpegPrecisionAudio.computeBoundaryAdjustmentMs(latePauseBins, snapToSpeechOnset = false)
    assertThat(startDelta).isIn(650..850)
    assertThat(endDelta).isIn(450..650)

    // 3. Early-pause boundary (idrees_abkar 2:52 pattern): pause was at -700..-450ms (bins 5..9),
    //    so DB timestamp clipped into active recitation (bin 19 = 3500).
    val earlyPauseBins = DoubleArray(38) { idx ->
      when (idx) {
        in 0..4 -> 2900.0
        in 5..9 -> 520.0
        else -> 3800.0
      }
    }
    val recoverDelta = MpegPrecisionAudio.computeBoundaryAdjustmentMs(earlyPauseBins, snapToSpeechOnset = true)
    assertThat(recoverDelta).isIn(-600..-400)
  }

  @Test
  fun pcmFadeOutTailBuffer_keepsPrefixUntouchedAndAttenuatesTailToZero() {
    // 100 stereo 16-bit frames (400 bytes), keeping trailing 40 frames (160 bytes) for fade-out.
    val channels = 2
    val bytesPerFrame = channels * 2
    val tailFrames = 40
    val buffer = MpegPrecisionAudio.PcmFadeOutTailBuffer(tailFrames * bytesPerFrame, channels)

    fun makeConstantPcm(frameCount: Int, amplitude: Short): ByteArray {
      val out = ByteArray(frameCount * bytesPerFrame)
      val lo = (amplitude.toInt() and 0xFF).toByte()
      val hi = ((amplitude.toInt() ushr 8) and 0xFF).toByte()
      for (f in 0 until frameCount) {
        val base = f * bytesPerFrame
        for (c in 0 until channels) {
          out[base + c * 2] = lo
          out[base + c * 2 + 1] = hi
        }
      }
      return out
    }

    fun readSample(pcm: ByteArray, frame: Int, ch: Int = 0): Short {
      val idx = frame * bytesPerFrame + ch * 2
      return ((pcm[idx].toInt() and 0xFF) or (pcm[idx + 1].toInt() shl 8)).toShort()
    }

    val chunk1 = makeConstantPcm(60, 10000)
    val chunk2 = makeConstantPcm(40, 10000)
    val pushed1 = buffer.push(chunk1)
    assertThat(pushed1.size).isEqualTo(20 * bytesPerFrame)
    // Early frames emitted before the tail window must remain bit-exact untouched.
    assertThat(readSample(pushed1, 0, 0).toInt()).isEqualTo(10000)
    assertThat(readSample(pushed1, 19, 1).toInt()).isEqualTo(10000)

    val pushed2 = buffer.push(chunk2)
    assertThat(pushed2.size).isEqualTo(40 * bytesPerFrame)
    assertThat(readSample(pushed2, 39, 1).toInt()).isEqualTo(10000)

    val fadedTail = buffer.finishWithFadeOut()
    assertThat(fadedTail.size).isEqualTo(tailFrames * bytesPerFrame)
    // Smooth raised-cosine fade starts at full amplitude and ends at silent 0.
    assertThat(readSample(fadedTail, 0, 0).toInt()).isEqualTo(10000)
    assertThat(readSample(fadedTail, tailFrames / 2, 0).toInt()).isIn(4500..5500)
    assertThat(readSample(fadedTail, tailFrames - 1, 0).toInt()).isEqualTo(0)
    assertThat(readSample(fadedTail, tailFrames - 1, 1).toInt()).isEqualTo(0)
  }
}
