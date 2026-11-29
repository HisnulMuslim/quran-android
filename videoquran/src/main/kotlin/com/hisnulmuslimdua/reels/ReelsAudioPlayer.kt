package com.hisnulmuslimdua.reels

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.quran.mobile.feature.sharestudio.AyahVideoExporter
import com.quran.mobile.feature.sharestudio.MpegPrecisionAudio
import com.quran.mobile.feature.sharestudio.RecitationMilestoneTracker
import com.quran.mobile.feature.sharestudio.ShareStudioDependencies
import com.quran.mobile.feature.sharestudio.ShareStudioHost
import com.quran.mobile.feature.sharestudio.ShareStudioQari
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

enum class ReelsPlaybackPhase { IDLE, LOADING, PLAYING, PAUSED }

data class ReelsPlaybackUiState(
  val phase: ReelsPlaybackPhase = ReelsPlaybackPhase.IDLE,
  val activeSura: Int? = null,
  val activeAyah: Int? = null,
  val rangeStartAyah: Int = 1,
  val rangeEndAyah: Int = 1,
  val isContinuous: Boolean = false,
  val repeatCount: Int = 0,
  val sleepTimerMinutes: Int = 0,
  val sleepRemainingSeconds: Int = 0,
  val downloadPercent: Int? = null,
  val downloadStatus: String? = null,
  val activeWord: Int? = null,
  val hasWordTimings: Boolean = false
) {
  val isActive: Boolean
    get() = phase != ReelsPlaybackPhase.IDLE
}

/**
 * Pure state helpers for reading-page playback controls (Repeat, Sleep Timer, Ayah stepping).
 */
internal object ReelsAudioControls {
  val REPEAT_VALUES = listOf(0, 1, 2, 3, -1)
  val SLEEP_TIMER_VALUES = listOf(0, 5, 10, 15, 30, 45, 60)

  sealed interface AdvanceAction {
    data class PlayAyah(
      val ayah: Int,
      val nextItemRepeatsDone: Int,
      val nextRangeRepeatsDone: Int
    ) : AdvanceAction

    data object Stop : AdvanceAction
  }

  fun nextRepeatValue(current: Int): Int {
    val idx = REPEAT_VALUES.indexOf(current)
    return if (idx < 0) REPEAT_VALUES[1] else REPEAT_VALUES[(idx + 1) % REPEAT_VALUES.size]
  }

  fun nextSleepTimerMinutes(current: Int): Int {
    val idx = SLEEP_TIMER_VALUES.indexOf(current)
    return if (idx < 0) SLEEP_TIMER_VALUES[1] else SLEEP_TIMER_VALUES[(idx + 1) % SLEEP_TIMER_VALUES.size]
  }

  fun formatRepeatBadge(repeat: Int): String = when {
    repeat == -1 -> "∞"
    repeat > 0 -> repeat.toString()
    else -> ""
  }

  fun formatSleepBadge(remainingSeconds: Int, presetMinutes: Int): String = when {
    remainingSeconds > 0 -> "${((remainingSeconds + 59) / 60)}m"
    presetMinutes > 0 -> "${presetMinutes}m"
    else -> ""
  }

  fun resolveSkipTarget(
    currentAyah: Int,
    minAyah: Int,
    maxAyah: Int,
    forward: Boolean
  ): Int {
    val clampedMin = minAyah.coerceAtLeast(1)
    val clampedMax = maxAyah.coerceAtLeast(clampedMin)
    val next = if (forward) currentAyah + 1 else currentAyah - 1
    return next.coerceIn(clampedMin, clampedMax)
  }

  fun computeNextAdvance(
    currentAyah: Int,
    rangeStart: Int,
    rangeEnd: Int,
    isContinuous: Boolean,
    repeatSetting: Int,
    itemRepeatsDone: Int,
    rangeRepeatsDone: Int
  ): AdvanceAction {
    if (isContinuous) {
      val shouldRepeatItem = repeatSetting == -1 || itemRepeatsDone < repeatSetting
      if (shouldRepeatItem) {
        return AdvanceAction.PlayAyah(
          ayah = currentAyah,
          nextItemRepeatsDone = if (repeatSetting == -1) 0 else itemRepeatsDone + 1,
          nextRangeRepeatsDone = rangeRepeatsDone
        )
      }
      if (currentAyah < rangeEnd) {
        return AdvanceAction.PlayAyah(
          ayah = currentAyah + 1,
          nextItemRepeatsDone = 0,
          nextRangeRepeatsDone = rangeRepeatsDone
        )
      }
      return AdvanceAction.Stop
    }

    if (currentAyah < rangeEnd) {
      return AdvanceAction.PlayAyah(
        ayah = currentAyah + 1,
        nextItemRepeatsDone = 0,
        nextRangeRepeatsDone = rangeRepeatsDone
      )
    }

    val shouldRepeatRange = repeatSetting == -1 || rangeRepeatsDone < repeatSetting
    if (shouldRepeatRange) {
      return AdvanceAction.PlayAyah(
        ayah = rangeStart,
        nextItemRepeatsDone = 0,
        nextRangeRepeatsDone = if (repeatSetting == -1) 0 else rangeRepeatsDone + 1
      )
    }
    return AdvanceAction.Stop
  }
}

class ReelsAudioPlayer(
  private val context: Context,
  private val scope: CoroutineScope,
  private val manageSystemMediaSession: Boolean = false
) {
  private val _state = MutableStateFlow(ReelsPlaybackUiState())
  val state: StateFlow<ReelsPlaybackUiState> = _state.asStateFlow()

  init {
    scope.launch {
      state
        .map { it.phase == ReelsPlaybackPhase.PLAYING }
        .distinctUntilChanged()
        .collect { playing ->
          RecitationMilestoneTracker.setAudioPlaying(context, "reader_player", playing)
        }
    }
  }

  private var exoPlayer: ExoPlayer? = null
  private var activePlayerListener: Player.Listener? = null
  private var loadedFilePath: String? = null
  private var playerVolume: Float = 1.0f
  private var tickerJob: Job? = null
  private var loadJob: Job? = null
  private var prefetchJob: Job? = null
  private var sleepTimerJob: Job? = null

  private var activeQariId: Int = ReelsPreferences.DEFAULT_QARI_ID
  private var itemRepeatsDone: Int = 0
  private var rangeRepeatsDone: Int = 0
  var continuousSurahAdvance: Boolean = false

  private val audioManager: AudioManager? by lazy {
    if (!manageSystemMediaSession) null else context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
  }
  private var audioFocusRequest: android.media.AudioFocusRequest? = null
  private var hasAudioFocus: Boolean = false
  private var resumeOnAudioFocusGain: Boolean = false
  private var noisyReceiverRegistered: Boolean = false

  private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
    when (focusChange) {
      AudioManager.AUDIOFOCUS_LOSS -> {
        resumeOnAudioFocusGain = false
        hasAudioFocus = false
        pauseFromSystem(abandonFocus = false)
      }
      AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
        resumeOnAudioFocusGain = _state.value.phase == ReelsPlaybackPhase.PLAYING
        pauseFromSystem(abandonFocus = false)
      }
      AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
        playerVolume = 0.25f
        exoPlayer?.volume = 0.25f
      }
      AudioManager.AUDIOFOCUS_GAIN -> {
        playerVolume = 1.0f
        exoPlayer?.volume = 1.0f
        if (resumeOnAudioFocusGain) {
          resumeOnAudioFocusGain = false
          if (_state.value.phase == ReelsPlaybackPhase.PAUSED) {
            togglePauseResume()
          }
        }
      }
    }
  }

  private val becomingNoisyReceiver = object : BroadcastReceiver() {
    override fun onReceive(ctx: Context?, intent: Intent?) {
      if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
        if (_state.value.phase == ReelsPlaybackPhase.PLAYING) {
          pauseFromSystem(abandonFocus = false)
        }
      }
    }
  }

  internal fun currentQariId(): Int = activeQariId

  private var onActiveAyahCallback: ((Int, Int) -> Unit)? = null
  private var onLoadingCallback: ((Boolean) -> Unit)? = null
  private var onFinishedCallback: (() -> Unit)? = null
  private var onErrorCallback: (() -> Unit)? = null

  /**
   * Starts finite-range recitation (`startAyah..endAyah`), honoring Repeat & Sleep Timer controls.
   */
  fun playRange(
    sura: Int,
    startAyah: Int,
    endAyah: Int,
    qariId: Int,
    onLoadingChanged: (Boolean) -> Unit = {},
    onActiveAyahChanged: (Int, Int) -> Unit = { _, _ -> },
    onFinished: () -> Unit = {},
    onError: () -> Unit = {}
  ) {
    startPlayback(
      sura = sura,
      initialAyah = startAyah,
      rangeStart = startAyah,
      rangeEnd = maxOf(startAyah, endAyah),
      isContinuous = false,
      qariId = qariId,
      onLoadingChanged = onLoadingChanged,
      onActiveAyahChanged = onActiveAyahChanged,
      onFinished = onFinished,
      onError = onError
    )
  }

  /**
   * Starts continuous Surah recitation from [startAyah] through [surahAyahCount].
   */
  fun playContinuousFrom(
    sura: Int,
    startAyah: Int,
    surahAyahCount: Int,
    qariId: Int,
    onLoadingChanged: (Boolean) -> Unit = {},
    onActiveAyahChanged: (Int, Int) -> Unit = { _, _ -> },
    onFinished: () -> Unit = {},
    onError: () -> Unit = {}
  ) {
    startPlayback(
      sura = sura,
      initialAyah = startAyah.coerceIn(1, surahAyahCount.coerceAtLeast(1)),
      rangeStart = 1,
      rangeEnd = surahAyahCount.coerceAtLeast(1),
      isContinuous = true,
      qariId = qariId,
      onLoadingChanged = onLoadingChanged,
      onActiveAyahChanged = onActiveAyahChanged,
      onFinished = onFinished,
      onError = onError
    )
  }

  private fun startPlayback(
    sura: Int,
    initialAyah: Int,
    rangeStart: Int,
    rangeEnd: Int,
    isContinuous: Boolean,
    qariId: Int,
    onLoadingChanged: (Boolean) -> Unit,
    onActiveAyahChanged: (Int, Int) -> Unit,
    onFinished: () -> Unit,
    onError: () -> Unit
  ) {
    val prevRepeat = _state.value.repeatCount
    val prevSleepMinutes = _state.value.sleepTimerMinutes
    val prevSleepRemaining = _state.value.sleepRemainingSeconds
    releasePlaybackJobs(resetMediaPlayer = true)

    activeQariId = qariId
    itemRepeatsDone = 0
    rangeRepeatsDone = 0
    onLoadingCallback = onLoadingChanged
    onActiveAyahCallback = onActiveAyahChanged
    onFinishedCallback = onFinished
    onErrorCallback = onError

    _state.value = ReelsPlaybackUiState(
      phase = ReelsPlaybackPhase.LOADING,
      activeSura = sura,
      activeAyah = initialAyah,
      rangeStartAyah = rangeStart,
      rangeEndAyah = rangeEnd,
      isContinuous = isContinuous,
      repeatCount = prevRepeat,
      sleepTimerMinutes = prevSleepMinutes,
      sleepRemainingSeconds = prevSleepRemaining
    )
    if (manageSystemMediaSession) {
      requestSystemAudioFocus()
      registerNoisyReceiver()
      ReelsPlaybackMediaService.startOrSync(context)
    }
    playAyahInternal(sura = sura, ayah = initialAyah, allowSeamlessGapless = false)
  }

  private fun playAyahInternal(
    sura: Int,
    ayah: Int,
    allowSeamlessGapless: Boolean
  ) {
    loadJob?.cancel()
    tickerJob?.cancel()
    prefetchJob?.cancel()
    onLoadingCallback?.invoke(true)
    _state.update {
      it.copy(
        phase = ReelsPlaybackPhase.LOADING,
        activeSura = sura,
        activeAyah = ayah,
        downloadPercent = null,
        downloadStatus = null,
        activeWord = null,
        hasWordTimings = false
      )
    }

    val qariId = activeQariId
    loadJob = scope.launch {
      val resolvedPlayback = withContext(Dispatchers.IO) {
        val deps = (context.applicationContext as? ShareStudioHost)?.shareStudioDependencies
        val availableQaris = deps?.getAvailableQaris().orEmpty()
        val activeQariObj = availableQaris.firstOrNull { it.id == qariId }
          ?: availableQaris.firstOrNull()
        ReelsWordTimingEngine.purgeStaleTimingDbIfNeeded(context, activeQariObj)

        val resolvedQariId = activeQariObj?.id ?: qariId
        val gaplessSegment = runCatching {
          AyahVideoExporter(context).resolveAudioForAyah(
            sura = sura,
            startAyah = ayah,
            endAyah = ayah,
            qariId = resolvedQariId,
            onProgress = { progress ->
              _state.update { cur ->
                if (cur.phase == ReelsPlaybackPhase.LOADING &&
                  cur.activeSura == sura &&
                  cur.activeAyah == ayah
                ) {
                  cur.copy(
                    downloadPercent = progress.percent?.coerceIn(0, 100),
                    downloadStatus = progress.statusText
                  )
                } else {
                  cur
                }
              }
            }
          )
        }.getOrNull()

        val perAyahFallback = if (gaplessSegment == null && deps != null && activeQariObj != null) {
          resolvePerAyahFallbackSegment(deps, activeQariObj, sura, ayah)
        } else {
          null
        }
        val segment = gaplessSegment ?: perAyahFallback
        val isPerAyahFallback = gaplessSegment == null && perAyahFallback != null

        val wordTimings = if (segment != null && !isPerAyahFallback) {
          val dbFile = ReelsWordTimingEngine.resolveTimingDbFile(context, activeQariObj)
          if (dbFile != null && ReelsWordTimingEngine.hasWordTimingsSupport(dbFile)) {
            ReelsWordTimingEngine.loadSurahWordTimings(dbFile, sura)[ayah].orEmpty()
          } else {
            emptyList()
          }
        } else {
          emptyList()
        }
        Triple(segment, wordTimings, resolvedQariId)
      }

      if (!isActive) return@launch
      onLoadingCallback?.invoke(false)

      val (segment, wordTimings, resolvedQariId) = resolvedPlayback
      if (segment == null || segment.parts.isEmpty()) {
        onErrorCallback?.invoke()
        stop(notify = true)
        return@launch
      }

      // Trigger background prefetch of the next ayah cleanly while current ayah recites.
      val st = _state.value
      val peekNext = ReelsAudioControls.computeNextAdvance(
        currentAyah = ayah,
        rangeStart = st.rangeStartAyah,
        rangeEnd = st.rangeEndAyah,
        isContinuous = st.isContinuous,
        repeatSetting = st.repeatCount,
        itemRepeatsDone = itemRepeatsDone,
        rangeRepeatsDone = rangeRepeatsDone
      )
      if (peekNext is ReelsAudioControls.AdvanceAction.PlayAyah && peekNext.ayah != ayah) {
        prefetchJob = scope.launch(Dispatchers.IO) {
          runCatching {
            AyahVideoExporter(context).resolveAudioForAyah(
              sura = sura,
              startAyah = peekNext.ayah,
              endAyah = peekNext.ayah,
              qariId = resolvedQariId
            )
          }
        }
      }

      playPartsSequentially(
        sura = sura,
        ayah = ayah,
        parts = segment.parts,
        partIndex = 0,
        allowSeamlessGapless = allowSeamlessGapless,
        wordTimings = wordTimings
      )
    }
  }

  private fun resolvePerAyahFallbackSegment(
    deps: ShareStudioDependencies,
    qari: ShareStudioQari,
    sura: Int,
    ayah: Int
  ): AyahVideoExporter.AudioSegment? {
    val base = PreviewAudioResolver.resolvePerAyahBaseUrl(qari) ?: return null
    val dir = File(context.cacheDir, "preview_ayah_audio/qari_${qari.id}").apply { mkdirs() }
    val clipName = "%03d%03d.mp3".format(Locale.US, sura, ayah)
    val clipFile = File(dir, clipName)
    if (!clipFile.exists() || clipFile.length() < 512L) {
      val url = PreviewAudioResolver.formatPerAyahMp3Url(base, sura, ayah)
      val downloaded = runCatching {
        val req = Request.Builder().url(url).build()
        deps.okHttpClient.newCall(req).execute().use { resp ->
          if (!resp.isSuccessful) return@use false
          val body = resp.body ?: return@use false
          val tmp = File(dir, "$clipName.part")
          FileOutputStream(tmp).use { out -> body.byteStream().copyTo(out) }
          if (tmp.length() < 512L) {
            tmp.delete()
            return@use false
          }
          if (clipFile.exists()) clipFile.delete()
          tmp.renameTo(clipFile)
        }
      }.getOrDefault(false)
      if (!downloaded && (!clipFile.exists() || clipFile.length() < 512L)) {
        return null
      }
    }
    return AyahVideoExporter.AudioSegment(
      file = clipFile,
      startMs = 0L,
      endMs = Long.MAX_VALUE,
      qariName = qari.name,
      parts = listOf(AyahVideoExporter.AudioTrackPart(clipFile, 0L, Long.MAX_VALUE)),
      ayahCues = emptyList()
    )
  }

  @OptIn(UnstableApi::class)
  private fun playPartsSequentially(
    sura: Int,
    ayah: Int,
    parts: List<AyahVideoExporter.AudioTrackPart>,
    partIndex: Int,
    allowSeamlessGapless: Boolean,
    wordTimings: List<AyahWordTiming>
  ) {
    val part = parts.getOrNull(partIndex)
    if (part == null || !part.file.exists()) {
      onErrorCallback?.invoke()
      stop(notify = true)
      return
    }

    try {
      val targetPath = part.file.absolutePath
      val existingPlayer = exoPlayer
      val player: ExoPlayer
      val startSeek = part.startMs.coerceAtLeast(0L)
      if (allowSeamlessGapless &&
        existingPlayer != null &&
        loadedFilePath == targetPath &&
        partIndex == 0 &&
        existingPlayer.playbackState != Player.STATE_IDLE &&
        existingPlayer.playbackState != Player.STATE_ENDED
      ) {
        player = existingPlayer
        val curPos = player.currentPosition.coerceAtLeast(0L)
        if (kotlin.math.abs(curPos - startSeek) > 450L) {
          player.seekTo(startSeek)
        }
        player.playWhenReady = true
      } else {
        existingPlayer?.let { old ->
          activePlayerListener?.let { old.removeListener(it) }
          runCatching {
            old.stop()
            old.release()
          }
        }
        activePlayerListener = null

        val extractorsFactory = MpegPrecisionAudio.createExtractorsFactory(part.file)
        val mediaSourceFactory = ProgressiveMediaSource.Factory(
          DefaultDataSource.Factory(context.applicationContext),
          extractorsFactory
        )
        val wakeMode = if (manageSystemMediaSession) C.WAKE_MODE_LOCAL else C.WAKE_MODE_NONE
        player = ExoPlayer.Builder(context.applicationContext)
          .setAudioAttributes(
            AudioAttributes.Builder()
              .setUsage(C.USAGE_MEDIA)
              .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
              .build(),
            /* handleAudioFocus = */ false
          )
          .setWakeMode(wakeMode)
          .build()
          .apply {
            volume = playerVolume
            setMediaSource(mediaSourceFactory.createMediaSource(MediaItem.fromUri(Uri.fromFile(part.file))), startSeek)
            prepare()
            playWhenReady = true
          }
        exoPlayer = player
        loadedFilePath = targetPath
      }

      activePlayerListener?.let { player.removeListener(it) }
      val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
          if (playbackState == Player.STATE_ENDED && exoPlayer === player) {
            handlePartFinished(sura, ayah, parts, partIndex, wordTimings)
          }
        }

        override fun onPlayerError(error: PlaybackException) {
          if (exoPlayer === player) {
            onErrorCallback?.invoke()
            stop(notify = true)
          }
        }
      }
      activePlayerListener = listener
      player.addListener(listener)

      val hasWords = wordTimings.isNotEmpty()
      _state.update {
        it.copy(
          phase = ReelsPlaybackPhase.PLAYING,
          activeSura = sura,
          activeAyah = ayah,
          downloadPercent = null,
          downloadStatus = null,
          activeWord = null,
          hasWordTimings = hasWords
        )
      }
      onActiveAyahCallback?.invoke(sura, ayah)

      val limitMs = part.endMs.takeIf { it > part.startMs && it != Long.MAX_VALUE }
      tickerJob?.cancel()
      tickerJob = scope.launch {
        val pollIntervalMs = if (hasWords) 40L else 100L
        while (isActive) {
          val active = exoPlayer ?: break
          val stateNow = _state.value
          if (stateNow.phase == ReelsPlaybackPhase.PLAYING) {
            if (active.playbackState == Player.STATE_READY) {
              val posMs = active.currentPosition.coerceAtLeast(0L)
              if (limitMs != null && posMs >= limitMs) {
                if (stateNow.activeWord != null) {
                  _state.update { it.copy(activeWord = null) }
                }
                handlePartFinished(sura, ayah, parts, partIndex, wordTimings)
                break
              }
              val nextWord = if (hasWords) {
                ReelsWordTimingEngine.findActiveWordAtPosition(wordTimings, posMs)
              } else {
                null
              }
              if (stateNow.activeWord != nextWord || stateNow.hasWordTimings != hasWords) {
                _state.update {
                  if (it.activeSura == sura && it.activeAyah == ayah && it.phase == ReelsPlaybackPhase.PLAYING) {
                    it.copy(activeWord = nextWord, hasWordTimings = hasWords)
                  } else {
                    it
                  }
                }
              }
            }
          } else if (stateNow.activeWord != null) {
            _state.update { it.copy(activeWord = null) }
          }
          delay(pollIntervalMs)
        }
      }
    } catch (_: Exception) {
      onErrorCallback?.invoke()
      stop(notify = true)
    }
  }

  private fun handlePartFinished(
    sura: Int,
    ayah: Int,
    parts: List<AyahVideoExporter.AudioTrackPart>,
    partIndex: Int,
    wordTimings: List<AyahWordTiming>
  ) {
    if (partIndex + 1 < parts.size) {
      playPartsSequentially(
        sura = sura,
        ayah = ayah,
        parts = parts,
        partIndex = partIndex + 1,
        allowSeamlessGapless = false,
        wordTimings = wordTimings
      )
      return
    }

    val current = _state.value
    if (current.phase == ReelsPlaybackPhase.IDLE) return

    when (
      val action = ReelsAudioControls.computeNextAdvance(
        currentAyah = ayah,
        rangeStart = current.rangeStartAyah,
        rangeEnd = current.rangeEndAyah,
        isContinuous = current.isContinuous,
        repeatSetting = current.repeatCount,
        itemRepeatsDone = itemRepeatsDone,
        rangeRepeatsDone = rangeRepeatsDone
      )
    ) {
      is ReelsAudioControls.AdvanceAction.PlayAyah -> {
        val isRepeatingSameAyah = action.ayah == ayah
        itemRepeatsDone = action.nextItemRepeatsDone
        rangeRepeatsDone = action.nextRangeRepeatsDone
        playAyahInternal(
          sura = sura,
          ayah = action.ayah,
          allowSeamlessGapless = !isRepeatingSameAyah
        )
      }

      ReelsAudioControls.AdvanceAction.Stop -> {
        if (continuousSurahAdvance && current.isContinuous && sura < 114) {
          advanceToSurah(targetSura = sura + 1, startAtEnd = false)
        } else {
          stop(notify = true)
        }
      }
    }
  }

  fun togglePauseResume() {
    val current = _state.value
    val player = exoPlayer ?: return
    when (current.phase) {
      ReelsPlaybackPhase.PLAYING -> {
        resumeOnAudioFocusGain = false
        runCatching { player.playWhenReady = false }
        _state.update { it.copy(phase = ReelsPlaybackPhase.PAUSED, activeWord = null) }
      }

      ReelsPlaybackPhase.PAUSED -> {
        if (manageSystemMediaSession) {
          requestSystemAudioFocus()
          registerNoisyReceiver()
        }
        runCatching { player.playWhenReady = true }
        _state.update { it.copy(phase = ReelsPlaybackPhase.PLAYING) }
        if (manageSystemMediaSession) {
          ReelsPlaybackMediaService.startOrSync(context)
        }
      }

      else -> Unit
    }
  }

  private fun pauseFromSystem(abandonFocus: Boolean) {
    val current = _state.value
    if (current.phase == ReelsPlaybackPhase.PLAYING) {
      exoPlayer?.runCatching { playWhenReady = false }
      _state.update { it.copy(phase = ReelsPlaybackPhase.PAUSED, activeWord = null) }
    }
    if (abandonFocus && manageSystemMediaSession) {
      abandonSystemAudioFocus()
    }
  }

  fun skipPrevious() {
    skip(forward = false)
  }

  fun skipNext() {
    skip(forward = true)
  }

  private fun skip(forward: Boolean) {
    val current = _state.value
    val sura = current.activeSura ?: return
    val ayah = current.activeAyah ?: return
    if (current.isContinuous) {
      if (!forward && ayah <= 1 && sura > 1) {
        advanceToSurah(targetSura = sura - 1, startAtEnd = true)
        return
      }
      if (forward && ayah >= current.rangeEndAyah && sura < 114) {
        advanceToSurah(targetSura = sura + 1, startAtEnd = false)
        return
      }
    }
    val targetAyah = ReelsAudioControls.resolveSkipTarget(
      currentAyah = ayah,
      minAyah = current.rangeStartAyah,
      maxAyah = current.rangeEndAyah,
      forward = forward
    )
    if (targetAyah == ayah && current.phase == ReelsPlaybackPhase.PLAYING) {
      // Restart current ayah from beginning if already at boundary
      itemRepeatsDone = 0
      playAyahInternal(sura = sura, ayah = targetAyah, allowSeamlessGapless = false)
      return
    }
    itemRepeatsDone = 0
    playAyahInternal(sura = sura, ayah = targetAyah, allowSeamlessGapless = false)
  }

  private fun advanceToSurah(targetSura: Int, startAtEnd: Boolean) {
    val ayahCount = ReelsQuranRepository.quranInfo.getNumberOfAyahs(targetSura).coerceAtLeast(1)
    val startAyah = if (startAtEnd) ayahCount else 1
    itemRepeatsDone = 0
    rangeRepeatsDone = 0
    _state.update {
      it.copy(
        activeSura = targetSura,
        activeAyah = startAyah,
        rangeStartAyah = 1,
        rangeEndAyah = ayahCount,
        activeWord = null,
        hasWordTimings = false
      )
    }
    playAyahInternal(sura = targetSura, ayah = startAyah, allowSeamlessGapless = false)
  }

  fun cycleRepeat() {
    itemRepeatsDone = 0
    rangeRepeatsDone = 0
    _state.update { it.copy(repeatCount = ReelsAudioControls.nextRepeatValue(it.repeatCount)) }
  }

  fun setInfiniteRepeat(enabled: Boolean) {
    itemRepeatsDone = 0
    rangeRepeatsDone = 0
    _state.update { it.copy(repeatCount = if (enabled) -1 else 0) }
  }

  fun cycleSleepTimer() {
    val nextMinutes = ReelsAudioControls.nextSleepTimerMinutes(_state.value.sleepTimerMinutes)
    sleepTimerJob?.cancel()
    sleepTimerJob = null

    if (nextMinutes <= 0) {
      _state.update { it.copy(sleepTimerMinutes = 0, sleepRemainingSeconds = 0) }
      return
    }

    val totalSeconds = nextMinutes * 60
    _state.update {
      it.copy(sleepTimerMinutes = nextMinutes, sleepRemainingSeconds = totalSeconds)
    }
    sleepTimerJob = scope.launch {
      var remaining = totalSeconds
      while (isActive && remaining > 0) {
        delay(1000L)
        remaining--
        _state.update { it.copy(sleepRemainingSeconds = remaining) }
      }
      if (isActive && remaining <= 0) {
        stop(notify = true)
      }
    }
  }

  fun updateQariAndRestartIfPlaying(newQariId: Int) {
    val cur = _state.value
    activeQariId = newQariId
    if (cur.isActive && cur.activeSura != null && cur.activeAyah != null) {
      playAyahInternal(
        sura = cur.activeSura,
        ayah = cur.activeAyah,
        allowSeamlessGapless = false
      )
    }
  }

  fun clearUiCallbacks() {
    onActiveAyahCallback = null
    onLoadingCallback = null
    onFinishedCallback = null
    onErrorCallback = null
  }

  fun stop(notify: Boolean = true, onFinished: (() -> Unit)? = null) {
    val finishCb = onFinished ?: onFinishedCallback
    releasePlaybackJobs(resetMediaPlayer = true)
    sleepTimerJob?.cancel()
    sleepTimerJob = null
    itemRepeatsDone = 0
    rangeRepeatsDone = 0
    resumeOnAudioFocusGain = false
    if (manageSystemMediaSession) {
      unregisterNoisyReceiver()
      abandonSystemAudioFocus()
    }
    _state.value = ReelsPlaybackUiState()
    onActiveAyahCallback = null
    onLoadingCallback = null
    onFinishedCallback = null
    onErrorCallback = null
    if (notify) {
      finishCb?.invoke()
    }
  }

  private fun requestSystemAudioFocus() {
    val mgr = audioManager ?: return
    if (hasAudioFocus) return
    val granted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val req = audioFocusRequest ?: android.media.AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(
          android.media.AudioAttributes.Builder()
            .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
            .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        )
        .setOnAudioFocusChangeListener(audioFocusListener)
        .build()
        .also { audioFocusRequest = it }
      mgr.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    } else {
      @Suppress("DEPRECATION")
      mgr.requestAudioFocus(
        audioFocusListener,
        AudioManager.STREAM_MUSIC,
        AudioManager.AUDIOFOCUS_GAIN
      ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }
    hasAudioFocus = granted
  }

  private fun abandonSystemAudioFocus() {
    val mgr = audioManager ?: return
    if (!hasAudioFocus) return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      audioFocusRequest?.let { mgr.abandonAudioFocusRequest(it) }
    } else {
      @Suppress("DEPRECATION")
      mgr.abandonAudioFocus(audioFocusListener)
    }
    hasAudioFocus = false
  }

  private fun registerNoisyReceiver() {
    if (noisyReceiverRegistered) return
    runCatching {
      ContextCompat.registerReceiver(
        context.applicationContext,
        becomingNoisyReceiver,
        IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
        ContextCompat.RECEIVER_NOT_EXPORTED
      )
      noisyReceiverRegistered = true
    }
  }

  private fun unregisterNoisyReceiver() {
    if (!noisyReceiverRegistered) return
    runCatching {
      context.applicationContext.unregisterReceiver(becomingNoisyReceiver)
    }
    noisyReceiverRegistered = false
  }

  private fun releasePlaybackJobs(resetMediaPlayer: Boolean) {
    loadJob?.cancel()
    loadJob = null
    tickerJob?.cancel()
    tickerJob = null
    prefetchJob?.cancel()
    prefetchJob = null
    if (resetMediaPlayer) {
      exoPlayer?.let { old ->
        activePlayerListener?.let { old.removeListener(it) }
        runCatching {
          old.stop()
          old.release()
        }
      }
      activePlayerListener = null
      exoPlayer = null
      loadedFilePath = null
    }
  }
}
