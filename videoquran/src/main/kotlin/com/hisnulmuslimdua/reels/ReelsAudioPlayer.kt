package com.hisnulmuslimdua.reels

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.SystemClock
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

enum class RepeatPauseMode(val fixedDelayMs: Long) {
  OFF(0L),
  SECONDS_2(2_000L),
  SECONDS_5(5_000L),
  MATCH_AYAH(-1L)
}

data class ReelsPlaybackUiState(
  val phase: ReelsPlaybackPhase = ReelsPlaybackPhase.IDLE,
  val activeSura: Int? = null,
  val activeAyah: Int? = null,
  val rangeStartAyah: Int = 1,
  val rangeEndAyah: Int = 1,
  val isContinuous: Boolean = false,
  val repeatCount: Int = 0,
  val ayahPlayCount: Int = 1,
  val rangePlayCount: Int = 1,
  val pauseMode: RepeatPauseMode = RepeatPauseMode.OFF,
  val playbackSpeed: Float = 1.0f,
  val recitePauseRemainingMs: Long? = null,
  val currentAyahPlayIndex: Int = 1,
  val currentRangePlayIndex: Int = 1,
  val sleepTimerMinutes: Int = 0,
  val sleepRemainingSeconds: Int = 0,
  val downloadPercent: Int? = null,
  val downloadStatus: String? = null,
  val activeWord: Int? = null,
  val hasWordTimings: Boolean = false,
  /**
   * How far through the active ayah's audio playback is (0…1, in 2% steps): Video Mode follows a
   * split long ayah by it when the reciter has no word timings.
   */
  val ayahProgress: Float? = null
) {
  val isActive: Boolean
    get() = phase != ReelsPlaybackPhase.IDLE

  val hasLearningOverrides: Boolean
    get() = ayahPlayCount != 1 || rangePlayCount != 1 || pauseMode != RepeatPauseMode.OFF || playbackSpeed != 1.0f
}

/**
 * Pure state helpers for reading-page playback controls (Repeat, Learning Mode, Sleep Timer, Ayah stepping).
 */
internal object ReelsAudioControls {
  const val MAX_LEARNING_PLAY_COUNT = 25
  val REPEAT_VALUES = listOf(0, 1, 2, 3, -1)
  val LEARNING_PLAY_COUNTS = listOf(1, 2, 3, 5, 7, 10, -1)
  val PLAYBACK_SPEEDS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f)
  val SLEEP_TIMER_VALUES = listOf(0, 5, 10, 15, 30, 45, 60)

  private const val MIN_MATCH_AYAH_PAUSE_MS = 2_000L
  private const val MAX_MATCH_AYAH_PAUSE_MS = 30_000L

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

  fun computeLearningAdvance(
    currentAyah: Int,
    rangeStart: Int,
    rangeEnd: Int,
    ayahPlayCount: Int,
    rangePlayCount: Int,
    itemRepeatsDone: Int,
    rangeRepeatsDone: Int
  ): AdvanceAction {
    val shouldRepeatAyah = ayahPlayCount == -1 ||
      (ayahPlayCount > 1 && itemRepeatsDone + 1 < ayahPlayCount)
    if (shouldRepeatAyah) {
      return AdvanceAction.PlayAyah(
        ayah = currentAyah,
        nextItemRepeatsDone = if (ayahPlayCount == -1) 0 else itemRepeatsDone + 1,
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

    val shouldRepeatRange = rangePlayCount == -1 ||
      (rangePlayCount > 1 && rangeRepeatsDone + 1 < rangePlayCount)
    if (shouldRepeatRange) {
      return AdvanceAction.PlayAyah(
        ayah = rangeStart,
        nextItemRepeatsDone = 0,
        nextRangeRepeatsDone = if (rangePlayCount == -1) 0 else rangeRepeatsDone + 1
      )
    }
    return AdvanceAction.Stop
  }

  fun resolveRecitePauseMs(
    pauseMode: RepeatPauseMode,
    ayahDurationMs: Long,
    playbackSpeed: Float
  ): Long {
    return when (pauseMode) {
      RepeatPauseMode.OFF -> 0L
      RepeatPauseMode.SECONDS_2 -> 2_000L
      RepeatPauseMode.SECONDS_5 -> 5_000L
      RepeatPauseMode.MATCH_AYAH -> {
        val safeSpeed = playbackSpeed.coerceIn(0.5f, 2.0f)
        val scaled = (ayahDurationMs.coerceAtLeast(1_500L) / safeSpeed).toLong()
        scaled.coerceIn(MIN_MATCH_AYAH_PAUSE_MS, MAX_MATCH_AYAH_PAUSE_MS)
      }
    }
  }

  fun formatLearningCount(playCount: Int): String = when {
    playCount == -1 -> "∞"
    playCount > 1 -> "${playCount}×"
    else -> "1×"
  }

  fun formatPlaybackSpeedLabel(speed: Float): String = when {
    kotlin.math.abs(speed - 0.5f) < 0.05f -> "0.5×"
    kotlin.math.abs(speed - 0.75f) < 0.05f -> "0.75×"
    kotlin.math.abs(speed - 1.25f) < 0.05f -> "1.25×"
    kotlin.math.abs(speed - 1.5f) < 0.05f -> "1.5×"
    else -> "1×"
  }

  fun formatLearningRepeatBadge(
    ayahPlayCount: Int,
    rangePlayCount: Int,
    pauseMode: RepeatPauseMode,
    playbackSpeed: Float
  ): String {
    val hasAyah = ayahPlayCount == -1 || ayahPlayCount > 1
    val hasRange = rangePlayCount == -1 || rangePlayCount > 1
    val ayahLabel = if (ayahPlayCount == -1) "∞" else "${ayahPlayCount}×"
    val rangeLabel = if (rangePlayCount == -1) "∞" else "${rangePlayCount}×"
    return when {
      hasAyah && hasRange -> "$ayahLabel·$rangeLabel"
      hasAyah -> ayahLabel
      hasRange -> rangeLabel
      kotlin.math.abs(playbackSpeed - 1.0f) >= 0.05f -> formatPlaybackSpeedLabel(playbackSpeed)
      pauseMode != RepeatPauseMode.OFF -> when (pauseMode) {
        RepeatPauseMode.SECONDS_2 -> "2s"
        RepeatPauseMode.SECONDS_5 -> "5s"
        RepeatPauseMode.MATCH_AYAH -> "⏸"
        RepeatPauseMode.OFF -> ""
      }
      else -> ""
    }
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
  private var recitePauseJob: Job? = null
  private var pendingPauseTarget: Triple<Int, Int, Boolean>? = null
  private var activePartStartedAtMs: Long = 0L
  private var activePartPlannedDurationMs: Long = 0L

  private var activeQariId: Int = ReelsPreferences.DEFAULT_QARI_ID
  private var itemRepeatsDone: Int = 0
  private var rangeRepeatsDone: Int = 0
  private var sessionAyahPlayCount: Int = 1
  private var sessionRangePlayCount: Int = 1
  private var sessionPauseMode: RepeatPauseMode = RepeatPauseMode.OFF
  private var sessionPlaybackSpeed: Float = ReelsPreferences.getPlaybackSpeed(context)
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
  private var onCompletedCallback: (() -> Unit)? = null
  private var onErrorCallback: (() -> Unit)? = null
  /** Set while an ayah failed to load offline; the same ayah loads again once the connection is back. */
  private var networkWait: ConnectivityManager.NetworkCallback? = null

  /**
   * Starts finite-range recitation (`startAyah..endAyah`), honoring Repeat & Sleep Timer controls.
   * [onCompleted] fires only when the range plays through to its natural end (not on stop, error
   * or sleep timer), after [onFinished].
   */
  fun playRange(
    sura: Int,
    startAyah: Int,
    endAyah: Int,
    qariId: Int,
    onLoadingChanged: (Boolean) -> Unit = {},
    onActiveAyahChanged: (Int, Int) -> Unit = { _, _ -> },
    onFinished: () -> Unit = {},
    onError: () -> Unit = {},
    onCompleted: () -> Unit = {}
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
      onError = onError,
      onCompleted = onCompleted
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
    onError: () -> Unit,
    onCompleted: () -> Unit = {}
  ) {
    val prevRepeat = _state.value.repeatCount
    val prevSleepMinutes = _state.value.sleepTimerMinutes
    val prevSleepRemaining = _state.value.sleepRemainingSeconds
    releasePlaybackJobs(resetMediaPlayer = true)

    activeQariId = qariId
    itemRepeatsDone = 0
    rangeRepeatsDone = 0
    pendingPauseTarget = null
    onLoadingCallback = onLoadingChanged
    onActiveAyahCallback = onActiveAyahChanged
    onFinishedCallback = onFinished
    onCompletedCallback = onCompleted
    onErrorCallback = onError

    _state.value = ReelsPlaybackUiState(
      phase = ReelsPlaybackPhase.LOADING,
      activeSura = sura,
      activeAyah = initialAyah,
      rangeStartAyah = rangeStart,
      rangeEndAyah = rangeEnd,
      isContinuous = isContinuous,
      repeatCount = prevRepeat,
      ayahPlayCount = sessionAyahPlayCount,
      rangePlayCount = sessionRangePlayCount,
      pauseMode = sessionPauseMode,
      playbackSpeed = sessionPlaybackSpeed,
      recitePauseRemainingMs = null,
      currentAyahPlayIndex = 1,
      currentRangePlayIndex = 1,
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
    cancelNetworkWait()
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
        hasWordTimings = false,
        ayahProgress = null
      )
    }

    val qariId = activeQariId
    loadJob = scope.launch {
      val resolvedPlayback = withContext(Dispatchers.IO) {
        val deps = (context.applicationContext as? ShareStudioHost)?.shareStudioDependencies
        val availableQaris = deps?.getAvailableQaris().orEmpty()
        val activeQariObj = availableQaris.firstOrNull { it.id == qariId }
          ?: availableQaris.firstOrNull()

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
        if (!isOnline()) {
          // Offline: wait and retry this ayah, keeping the range and its callbacks, so a routine step
          // (Ayat al-Kursi in Before Sleep) carries on as itself instead of failing.
          waitForNetworkThenRetry(sura, ayah)
          return@launch
        }
        onErrorCallback?.invoke()
        stop(notify = true)
        return@launch
      }

      // Trigger background prefetch of the next ayah cleanly while current ayah recites.
      val st = _state.value
      val peekNext = computeNextForState(st, ayah)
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
        player.setPlaybackSpeed(sessionPlaybackSpeed)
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
            setPlaybackSpeed(sessionPlaybackSpeed)
            setMediaSource(mediaSourceFactory.createMediaSource(MediaItem.fromUri(Uri.fromFile(part.file))), startSeek)
            prepare()
            playWhenReady = true
          }
        exoPlayer = player
        loadedFilePath = targetPath
      }

      activePartStartedAtMs = SystemClock.elapsedRealtime()
      activePartPlannedDurationMs = if (part.endMs > part.startMs && part.endMs != Long.MAX_VALUE) {
        part.endMs - part.startMs
      } else {
        0L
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
          hasWordTimings = hasWords,
          ayahProgress = null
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
              val nextProgress = ayahProgressAt(posMs, part, limitMs, active.duration, isAyahPart = partIndex == parts.lastIndex)
              if (stateNow.activeWord != nextWord || stateNow.hasWordTimings != hasWords || stateNow.ayahProgress != nextProgress) {
                _state.update {
                  if (it.activeSura == sura && it.activeAyah == ayah && it.phase == ReelsPlaybackPhase.PLAYING) {
                    it.copy(activeWord = nextWord, hasWordTimings = hasWords, ayahProgress = nextProgress)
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

  /** Progress through the ayah's own audio part (a Bismillah part before it counts as 0), in 2% steps. */
  private fun ayahProgressAt(
    posMs: Long,
    part: AyahVideoExporter.AudioTrackPart,
    limitMs: Long?,
    durationMs: Long,
    isAyahPart: Boolean
  ): Float? {
    if (!isAyahPart) return 0f
    val start = part.startMs.coerceAtLeast(0L)
    val end = limitMs ?: durationMs.takeIf { it != C.TIME_UNSET && it > 0L } ?: return null
    if (end <= start) return null
    val fraction = ((posMs - start).toFloat() / (end - start).toFloat()).coerceIn(0f, 1f)
    return (fraction * 50f).toInt() / 50f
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

    when (val action = computeNextForState(current, ayah)) {
      is ReelsAudioControls.AdvanceAction.PlayAyah -> {
        val isRepeatingSameAyah = action.ayah == ayah
        itemRepeatsDone = action.nextItemRepeatsDone
        rangeRepeatsDone = action.nextRangeRepeatsDone

        val exoDuration = runCatching {
          exoPlayer?.duration?.takeIf { it > 0L && it != C.TIME_UNSET }
        }.getOrNull()
        val elapsedMs = (SystemClock.elapsedRealtime() - activePartStartedAtMs).coerceAtLeast(1_500L)
        val ayahDurationMs = activePartPlannedDurationMs.takeIf { it > 0L } ?: exoDuration ?: elapsedMs
        val pauseMs = ReelsAudioControls.resolveRecitePauseMs(
          pauseMode = current.pauseMode,
          ayahDurationMs = ayahDurationMs,
          playbackSpeed = current.playbackSpeed
        )

        if (pauseMs <= 0L) {
          _state.update {
            it.copy(
              recitePauseRemainingMs = null,
              currentAyahPlayIndex = itemRepeatsDone + 1,
              currentRangePlayIndex = rangeRepeatsDone + 1
            )
          }
          playAyahInternal(
            sura = sura,
            ayah = action.ayah,
            allowSeamlessGapless = !isRepeatingSameAyah
          )
        } else {
          // Immediately pause ExoPlayer before countdown so the next ayah cannot bleed through
          tickerJob?.cancel()
          tickerJob = null
          exoPlayer?.runCatching { playWhenReady = false }
          val target = Triple(sura, action.ayah, !isRepeatingSameAyah)
          pendingPauseTarget = target
          recitePauseJob?.cancel()
          _state.update {
            it.copy(
              phase = ReelsPlaybackPhase.PLAYING,
              activeWord = null,
              recitePauseRemainingMs = pauseMs,
              currentAyahPlayIndex = itemRepeatsDone + 1,
              currentRangePlayIndex = rangeRepeatsDone + 1
            )
          }
          recitePauseJob = scope.launch {
            var remaining = pauseMs
            while (isActive && remaining > 0L) {
              val step = kotlin.math.min(250L, remaining)
              delay(step)
              remaining -= step
              _state.update { it.copy(recitePauseRemainingMs = remaining.coerceAtLeast(0L)) }
            }
            if (isActive && _state.value.phase == ReelsPlaybackPhase.PLAYING) {
              val resolved = pendingPauseTarget
              pendingPauseTarget = null
              _state.update { it.copy(recitePauseRemainingMs = null) }
              if (resolved != null) {
                playAyahInternal(
                  sura = resolved.first,
                  ayah = resolved.second,
                  allowSeamlessGapless = resolved.third
                )
              }
            }
          }
        }
      }

      ReelsAudioControls.AdvanceAction.Stop -> {
        if (continuousSurahAdvance && current.isContinuous && sura < 114) {
          advanceToSurah(targetSura = sura + 1, startAtEnd = false)
        } else {
          val completedCb = onCompletedCallback
          stop(notify = true)
          completedCb?.invoke()
        }
      }
    }
  }

  private fun computeNextForState(st: ReelsPlaybackUiState, ayah: Int): ReelsAudioControls.AdvanceAction {
    return if (sessionAyahPlayCount != 1 || sessionRangePlayCount != 1) {
      ReelsAudioControls.computeLearningAdvance(
        currentAyah = ayah,
        rangeStart = st.rangeStartAyah,
        rangeEnd = st.rangeEndAyah,
        ayahPlayCount = sessionAyahPlayCount,
        rangePlayCount = sessionRangePlayCount,
        itemRepeatsDone = itemRepeatsDone,
        rangeRepeatsDone = rangeRepeatsDone
      )
    } else {
      ReelsAudioControls.computeNextAdvance(
        currentAyah = ayah,
        rangeStart = st.rangeStartAyah,
        rangeEnd = st.rangeEndAyah,
        isContinuous = st.isContinuous,
        repeatSetting = st.repeatCount,
        itemRepeatsDone = itemRepeatsDone,
        rangeRepeatsDone = rangeRepeatsDone
      )
    }
  }

  fun skipRecitePauseNow() {
    val resolved = pendingPauseTarget ?: return
    recitePauseJob?.cancel()
    recitePauseJob = null
    pendingPauseTarget = null
    _state.update { it.copy(recitePauseRemainingMs = null) }
    playAyahInternal(
      sura = resolved.first,
      ayah = resolved.second,
      allowSeamlessGapless = resolved.third
    )
  }

  fun togglePauseResume() {
    val current = _state.value
    when (current.phase) {
      ReelsPlaybackPhase.PLAYING -> {
        resumeOnAudioFocusGain = false
        recitePauseJob?.cancel()
        recitePauseJob = null
        exoPlayer?.runCatching { playWhenReady = false }
        _state.update {
          it.copy(
            phase = ReelsPlaybackPhase.PAUSED,
            activeWord = null,
            recitePauseRemainingMs = null
          )
        }
      }

      ReelsPlaybackPhase.PAUSED -> {
        if (manageSystemMediaSession) {
          requestSystemAudioFocus()
          registerNoisyReceiver()
        }
        val queuedTarget = pendingPauseTarget
        if (queuedTarget != null) {
          pendingPauseTarget = null
          _state.update { it.copy(phase = ReelsPlaybackPhase.PLAYING, recitePauseRemainingMs = null) }
          playAyahInternal(
            sura = queuedTarget.first,
            ayah = queuedTarget.second,
            allowSeamlessGapless = queuedTarget.third
          )
          return
        }
        val player = exoPlayer ?: return
        runCatching { player.playWhenReady = true }
        _state.update { it.copy(phase = ReelsPlaybackPhase.PLAYING) }
        if (manageSystemMediaSession) {
          ReelsPlaybackMediaService.startOrSync(context)
        }
      }

      else -> Unit
    }
  }

  fun pauseIfPlaying() {
    when (_state.value.phase) {
      ReelsPlaybackPhase.PLAYING -> pauseFromSystem(abandonFocus = true)
      ReelsPlaybackPhase.LOADING -> stop(notify = false)
      else -> Unit
    }
  }

  private fun pauseFromSystem(abandonFocus: Boolean) {
    val current = _state.value
    if (current.phase == ReelsPlaybackPhase.PLAYING) {
      recitePauseJob?.cancel()
      recitePauseJob = null
      exoPlayer?.runCatching { playWhenReady = false }
      _state.update {
        it.copy(
          phase = ReelsPlaybackPhase.PAUSED,
          activeWord = null,
          recitePauseRemainingMs = null
        )
      }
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
    recitePauseJob?.cancel()
    recitePauseJob = null
    pendingPauseTarget = null
    _state.update { it.copy(recitePauseRemainingMs = null, currentAyahPlayIndex = 1) }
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
    val nextRepeat = ReelsAudioControls.nextRepeatValue(_state.value.repeatCount)
    val isCont = _state.value.isContinuous
    sessionAyahPlayCount = if (isCont) {
      when {
        nextRepeat == -1 -> -1
        nextRepeat > 0 -> nextRepeat + 1
        else -> 1
      }
    } else {
      1
    }
    sessionRangePlayCount = if (!isCont) {
      when {
        nextRepeat == -1 -> -1
        nextRepeat > 0 -> nextRepeat + 1
        else -> 1
      }
    } else {
      1
    }
    _state.update {
      it.copy(
        repeatCount = nextRepeat,
        ayahPlayCount = sessionAyahPlayCount,
        rangePlayCount = sessionRangePlayCount,
        currentAyahPlayIndex = 1,
        currentRangePlayIndex = 1
      )
    }
  }

  fun setInfiniteRepeat(enabled: Boolean) {
    itemRepeatsDone = 0
    rangeRepeatsDone = 0
    sessionAyahPlayCount = if (enabled && _state.value.isContinuous) -1 else 1
    sessionRangePlayCount = if (enabled && !_state.value.isContinuous) -1 else 1
    _state.update {
      it.copy(
        repeatCount = if (enabled) -1 else 0,
        ayahPlayCount = sessionAyahPlayCount,
        rangePlayCount = sessionRangePlayCount,
        currentAyahPlayIndex = 1,
        currentRangePlayIndex = 1
      )
    }
  }

  fun applyLearningSettings(
    ayahPlayCount: Int,
    rangePlayCount: Int,
    pauseMode: RepeatPauseMode,
    playbackSpeed: Float,
    newRangeStart: Int? = null,
    newRangeEnd: Int? = null,
    makeFullSurahContinuous: Boolean? = null,
    surahAyahCount: Int? = null
  ) {
    val normalizedAyah = if (ayahPlayCount == -1) -1 else ayahPlayCount.coerceIn(1, ReelsAudioControls.MAX_LEARNING_PLAY_COUNT)
    val normalizedRange = if (rangePlayCount == -1) -1 else rangePlayCount.coerceIn(1, ReelsAudioControls.MAX_LEARNING_PLAY_COUNT)
    val normalizedSpeed = ReelsPreferences.normalizePlaybackSpeed(playbackSpeed)
    ReelsPreferences.setPlaybackSpeed(context, normalizedSpeed)

    sessionAyahPlayCount = normalizedAyah
    sessionRangePlayCount = normalizedRange
    sessionPauseMode = pauseMode
    sessionPlaybackSpeed = normalizedSpeed

    itemRepeatsDone = 0
    rangeRepeatsDone = 0
    recitePauseJob?.cancel()
    recitePauseJob = null
    pendingPauseTarget = null
    exoPlayer?.runCatching { setPlaybackSpeed(normalizedSpeed) }

    val legacyRepeat = when {
      normalizedAyah == -1 || normalizedRange == -1 -> -1
      normalizedAyah > 1 -> normalizedAyah - 1
      normalizedRange > 1 -> normalizedRange - 1
      else -> 0
    }

    val current = _state.value
    val updatedStart = newRangeStart?.coerceAtLeast(1) ?: current.rangeStartAyah
    val updatedContinuous = makeFullSurahContinuous ?: current.isContinuous
    if (makeFullSurahContinuous != null) {
      continuousSurahAdvance = updatedContinuous
    }
    val maxBound = (surahAyahCount ?: current.rangeEndAyah).coerceAtLeast(updatedStart)
    val updatedEnd = if (updatedContinuous && surahAyahCount != null) {
      surahAyahCount.coerceAtLeast(updatedStart)
    } else {
      (newRangeEnd ?: current.rangeEndAyah).coerceIn(updatedStart, maxBound)
    }

    _state.update {
      it.copy(
        rangeStartAyah = updatedStart,
        rangeEndAyah = updatedEnd,
        isContinuous = updatedContinuous,
        repeatCount = legacyRepeat,
        ayahPlayCount = normalizedAyah,
        rangePlayCount = normalizedRange,
        pauseMode = pauseMode,
        playbackSpeed = normalizedSpeed,
        recitePauseRemainingMs = null,
        currentAyahPlayIndex = 1,
        currentRangePlayIndex = 1
      )
    }

    val sura = current.activeSura
    val activeAyah = current.activeAyah
    if (current.isActive && sura != null && activeAyah != null) {
      if (activeAyah < updatedStart || activeAyah > updatedEnd) {
        playAyahInternal(sura = sura, ayah = updatedStart, allowSeamlessGapless = false)
      }
    }
  }

  fun setPlaybackSpeed(speed: Float) {
    val normalizedSpeed = ReelsPreferences.normalizePlaybackSpeed(speed)
    ReelsPreferences.setPlaybackSpeed(context, normalizedSpeed)
    sessionPlaybackSpeed = normalizedSpeed
    exoPlayer?.runCatching { setPlaybackSpeed(normalizedSpeed) }
    _state.update { it.copy(playbackSpeed = normalizedSpeed) }
  }

  fun resetLearningSettings() {
    applyLearningSettings(
      ayahPlayCount = 1,
      rangePlayCount = 1,
      pauseMode = RepeatPauseMode.OFF,
      playbackSpeed = 1.0f
    )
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
    onCompletedCallback = null
    onErrorCallback = null
  }

  fun stop(notify: Boolean = true, onFinished: (() -> Unit)? = null) {
    val finishCb = onFinished ?: onFinishedCallback
    releasePlaybackJobs(resetMediaPlayer = true)
    sleepTimerJob?.cancel()
    sleepTimerJob = null
    itemRepeatsDone = 0
    rangeRepeatsDone = 0
    sessionAyahPlayCount = 1
    sessionRangePlayCount = 1
    sessionPauseMode = RepeatPauseMode.OFF
    pendingPauseTarget = null
    resumeOnAudioFocusGain = false
    if (manageSystemMediaSession) {
      unregisterNoisyReceiver()
      abandonSystemAudioFocus()
    }
    _state.value = ReelsPlaybackUiState(playbackSpeed = sessionPlaybackSpeed)
    onActiveAyahCallback = null
    onLoadingCallback = null
    onFinishedCallback = null
    onCompletedCallback = null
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

  private fun connectivity(): ConnectivityManager? =
    context.applicationContext.getSystemService(ConnectivityManager::class.java)

  private fun isOnline(): Boolean = context.isReelsOnline()

  private fun waitForNetworkThenRetry(sura: Int, ayah: Int) {
    cancelNetworkWait()
    val cm = connectivity()
    if (cm == null) {
      onErrorCallback?.invoke()
      stop(notify = true)
      return
    }
    _state.update {
      it.copy(
        phase = ReelsPlaybackPhase.LOADING,
        activeSura = sura,
        activeAyah = ayah,
        downloadPercent = null,
        downloadStatus = context.getString(R.string.reels_waiting_for_internet)
      )
    }
    val callback = object : ConnectivityManager.NetworkCallback() {
      override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) ||
          !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        ) return
        val self = this
        scope.launch(Dispatchers.Main) {
          if (networkWait !== self) return@launch
          cancelNetworkWait()
          playAyahInternal(sura = sura, ayah = ayah, allowSeamlessGapless = false)
        }
      }
    }
    networkWait = callback
    runCatching { cm.registerDefaultNetworkCallback(callback) }.onFailure {
      networkWait = null
      onErrorCallback?.invoke()
      stop(notify = true)
    }
  }

  private fun cancelNetworkWait() {
    val callback = networkWait ?: return
    networkWait = null
    runCatching { connectivity()?.unregisterNetworkCallback(callback) }
  }

  private fun releasePlaybackJobs(resetMediaPlayer: Boolean) {
    cancelNetworkWait()
    loadJob?.cancel()
    loadJob = null
    tickerJob?.cancel()
    tickerJob = null
    prefetchJob?.cancel()
    prefetchJob = null
    recitePauseJob?.cancel()
    recitePauseJob = null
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
