package com.hisnulmuslimdua.reels

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import android.os.IBinder
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.quran.mobile.feature.sharestudio.ShareStudioHost
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch
import timber.log.Timber

/**
 * Foreground media playback service for `:videoquran` supporting both Reader Audio Mode and
 * Full-Quran Video Reading Mode with Lock Screen and Notification Shade controls.
 */
class ReelsPlaybackMediaService : Service() {

  companion object {
    const val CHANNEL_ID = "reels_media_playback_channel"
    const val NOTIFICATION_ID = 4108
    const val EXTRA_OPEN_ACTIVE_PLAYBACK = "extra_open_active_playback"

    private const val ACTION_SYNC = "com.hisnulmuslimdua.reels.action.MEDIA_SYNC"
    private const val ACTION_PREVIOUS = "com.hisnulmuslimdua.reels.action.MEDIA_PREVIOUS"
    private const val ACTION_TOGGLE_PLAY_PAUSE = "com.hisnulmuslimdua.reels.action.MEDIA_TOGGLE"
    private const val ACTION_NEXT = "com.hisnulmuslimdua.reels.action.MEDIA_NEXT"
    private const val ACTION_STOP = "com.hisnulmuslimdua.reels.action.MEDIA_STOP"

    @Volatile
    private var isServiceRunning = false

    fun startOrSync(context: Context) {
      val app = context.applicationContext as? ReelsApplication ?: return
      if (!app.reelsAudioPlayer.state.value.isActive) return
      val intent = Intent(app, ReelsPlaybackMediaService::class.java).setAction(ACTION_SYNC)
      try {
        if (isServiceRunning) {
          app.startService(intent)
        } else {
          ContextCompat.startForegroundService(app, intent)
        }
      } catch (e: Exception) {
        Timber.w(e, "Unable to start/sync foreground media service")
      }
    }
  }

  private data class RenderKey(
    val phase: ReelsPlaybackPhase,
    val activeSura: Int?,
    val activeAyah: Int?,
    val qariId: Int,
    val downloadBucket: Int?,
    val downloadStatus: String?
  )

  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
  private var observerJob: Job? = null
  private var mediaSession: MediaSessionCompat? = null
  private var surahNameByNumber: Map<Int, String> = emptyMap()
  private var cachedArtwork: Bitmap? = null

  private fun audioPlayer(): ReelsAudioPlayer? =
    (applicationContext as? ReelsApplication)?.reelsAudioPlayer

  override fun onCreate() {
    super.onCreate()
    isServiceRunning = true
    ensureNotificationChannel()
    surahNameByNumber = runCatching {
      ReelsQuranRepository.loadSurahList(this).associate { it.number to it.name }
    }.getOrDefault(emptyMap())
    cachedArtwork = loadLauncherArtwork()

    mediaSession = MediaSessionCompat(this, "ReelsPlaybackMediaSession").apply {
      setCallback(object : MediaSessionCompat.Callback() {
        override fun onPlay() {
          val player = audioPlayer() ?: return
          if (player.state.value.phase == ReelsPlaybackPhase.PAUSED) {
            player.togglePauseResume()
          }
        }

        override fun onPause() {
          val player = audioPlayer() ?: return
          if (player.state.value.phase == ReelsPlaybackPhase.PLAYING) {
            player.togglePauseResume()
          }
        }

        override fun onSkipToPrevious() {
          audioPlayer()?.skipPrevious()
        }

        override fun onSkipToNext() {
          audioPlayer()?.skipNext()
        }

        override fun onStop() {
          audioPlayer()?.stop(notify = true)
          stopForegroundAndSelf()
        }
      })
      isActive = true
    }
  }

  private fun ensureStateObserverStarted() {
    if (observerJob?.isActive == true) return
    val player = audioPlayer() ?: return
    observerJob = serviceScope.launch {
      player.state
        .distinctUntilChangedBy { st ->
          RenderKey(
            phase = st.phase,
            activeSura = st.activeSura,
            activeAyah = st.activeAyah,
            qariId = player.currentQariId(),
            downloadBucket = st.downloadPercent?.div(10),
            downloadStatus = st.downloadStatus
          )
        }
        .collect { st ->
          if (!st.isActive) {
            stopForegroundAndSelf()
          } else {
            publishNotificationAndSession(st, startForegroundNow = false)
          }
        }
    }
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    val player = audioPlayer()
    val currentState = player?.state?.value

    // Ensure startForeground is invoked synchronously inside onStartCommand before handling actions.
    val promoted = if (currentState != null && currentState.isActive) {
      publishNotificationAndSession(currentState, startForegroundNow = true)
    } else {
      val fallback = buildIdleFallbackNotification()
      promoteToForeground(fallback)
    }
    if (!promoted) {
      return START_NOT_STICKY
    }

    when (intent?.action) {
      ACTION_PREVIOUS -> player?.skipPrevious()
      ACTION_TOGGLE_PLAY_PAUSE -> player?.togglePauseResume()
      ACTION_NEXT -> player?.skipNext()
      ACTION_STOP -> {
        player?.stop(notify = true)
        stopForegroundAndSelf()
        return START_NOT_STICKY
      }
      else -> Unit
    }

    if (player == null || !player.state.value.isActive) {
      stopForegroundAndSelf()
      return START_NOT_STICKY
    }
    ensureStateObserverStarted()
    return START_NOT_STICKY
  }

  override fun onTaskRemoved(rootIntent: Intent?) {
    val player = audioPlayer()
    if (player?.state?.value?.phase != ReelsPlaybackPhase.PLAYING) {
      player?.stop(notify = false)
      stopForegroundAndSelf()
    }
    super.onTaskRemoved(rootIntent)
  }

  override fun onDestroy() {
    isServiceRunning = false
    observerJob?.cancel()
    observerJob = null
    serviceScope.cancel()
    mediaSession?.run {
      setCallback(null)
      isActive = false
      release()
    }
    mediaSession = null
    cachedArtwork = null
    super.onDestroy()
  }

  override fun onBind(intent: Intent?): IBinder? = null

  private fun stopForegroundAndSelf() {
    isServiceRunning = false
    mediaSession?.isActive = false
    ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    runCatching { NotificationManagerCompat.from(this).cancel(NOTIFICATION_ID) }
    stopSelf()
  }

  private fun publishNotificationAndSession(
    state: ReelsPlaybackUiState,
    startForegroundNow: Boolean
  ): Boolean {
    val player = audioPlayer() ?: return false
    val sura = state.activeSura ?: 1
    val ayah = state.activeAyah ?: 1
    val surahName = surahNameByNumber[sura] ?: "Surah $sura"
    val qariName = resolveQariName(player.currentQariId())
    val title = getString(R.string.reels_media_title_format, sura, surahName, ayah)
    val subtitle = when (state.phase) {
      ReelsPlaybackPhase.LOADING -> state.downloadStatus?.takeIf { it.isNotBlank() }
        ?: getString(R.string.reels_media_loading_status)
      else -> qariName
    }

    updateMediaSession(state, title, qariName)
    val notification = buildNotification(state, title, subtitle)
    if (startForegroundNow) {
      return promoteToForeground(notification)
    } else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
      ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    ) {
      runCatching { NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, notification) }
    }
    return true
  }

  private fun promoteToForeground(notification: Notification): Boolean {
    return try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        ServiceCompat.startForeground(
          this,
          NOTIFICATION_ID,
          notification,
          ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        )
      } else {
        startForeground(NOTIFICATION_ID, notification)
      }
      true
    } catch (e: Exception) {
      Timber.w(e, "Unable to promote media service to foreground")
      isServiceRunning = false
      stopSelf()
      false
    }
  }

  private fun updateMediaSession(
    state: ReelsPlaybackUiState,
    title: String,
    qariName: String
  ) {
    val session = mediaSession ?: return
    session.isActive = state.isActive

    val metadataBuilder = MediaMetadataCompat.Builder()
      .putString(MediaMetadataCompat.METADATA_KEY_TITLE, title)
      .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, qariName)
      .putString(MediaMetadataCompat.METADATA_KEY_ALBUM, getString(R.string.app_name))
    cachedArtwork?.takeIf { !it.isRecycled }?.let { art ->
      metadataBuilder.putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, art)
    }
    session.setMetadata(metadataBuilder.build())

    val playbackCompatState = when (state.phase) {
      ReelsPlaybackPhase.PLAYING -> PlaybackStateCompat.STATE_PLAYING
      ReelsPlaybackPhase.LOADING -> PlaybackStateCompat.STATE_BUFFERING
      ReelsPlaybackPhase.PAUSED -> PlaybackStateCompat.STATE_PAUSED
      ReelsPlaybackPhase.IDLE -> PlaybackStateCompat.STATE_NONE
    }
    val actions = PlaybackStateCompat.ACTION_PLAY or
      PlaybackStateCompat.ACTION_PAUSE or
      PlaybackStateCompat.ACTION_PLAY_PAUSE or
      PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or
      PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
      PlaybackStateCompat.ACTION_STOP

    val speed = if (state.phase == ReelsPlaybackPhase.PLAYING) 1.0f else 0f
    session.setPlaybackState(
      PlaybackStateCompat.Builder()
        .setActions(actions)
        .setState(playbackCompatState, PlaybackStateCompat.PLAYBACK_POSITION_UNKNOWN, speed)
        .build()
    )
  }

  private fun buildNotification(
    state: ReelsPlaybackUiState,
    title: String,
    subtitle: String
  ): Notification {
    val isPlayingOrLoading =
      state.phase == ReelsPlaybackPhase.PLAYING || state.phase == ReelsPlaybackPhase.LOADING

    val openIntent = Intent(this, ReelsMainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
      putExtra(EXTRA_OPEN_ACTIVE_PLAYBACK, true)
    }
    val contentPendingIntent = PendingIntent.getActivity(
      this,
      10,
      openIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    val prevIntent = serviceActionPendingIntent(11, ACTION_PREVIOUS)
    val toggleIntent = serviceActionPendingIntent(12, ACTION_TOGGLE_PLAY_PAUSE)
    val nextIntent = serviceActionPendingIntent(13, ACTION_NEXT)
    val stopIntent = serviceActionPendingIntent(14, ACTION_STOP)

    val playPauseIcon = if (isPlayingOrLoading) R.drawable.ic_media_pause else R.drawable.ic_media_play
    val playPauseLabel = getString(
      if (isPlayingOrLoading) R.string.reels_audio_pause else R.string.reels_audio_resume
    )

    val builder = NotificationCompat.Builder(this, CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_notif_daily_verse)
      .setContentTitle(title)
      .setContentText(subtitle)
      .setContentIntent(contentPendingIntent)
      .setDeleteIntent(stopIntent)
      .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
      .setOnlyAlertOnce(true)
      .setOngoing(isPlayingOrLoading)
      .addAction(
        R.drawable.ic_media_prev,
        getString(R.string.reels_audio_prev_ayah),
        prevIntent
      )
      .addAction(playPauseIcon, playPauseLabel, toggleIntent)
      .addAction(
        R.drawable.ic_media_next,
        getString(R.string.reels_audio_next_ayah),
        nextIntent
      )
      .addAction(
        R.drawable.ic_media_stop,
        getString(R.string.reels_stop_selection),
        stopIntent
      )

    cachedArtwork?.takeIf { !it.isRecycled }?.let { art ->
      builder.setLargeIcon(art)
    }

    val token = mediaSession?.sessionToken
    if (token != null) {
      builder.setStyle(
        androidx.media.app.NotificationCompat.MediaStyle()
          .setMediaSession(token)
          .setShowActionsInCompactView(0, 1, 2)
          .setShowCancelButton(true)
          .setCancelButtonIntent(stopIntent)
      )
    }
    return builder.build()
  }

  private fun buildIdleFallbackNotification(): Notification {
    return NotificationCompat.Builder(this, CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_notif_daily_verse)
      .setContentTitle(getString(R.string.app_name))
      .setContentText(getString(R.string.reels_media_loading_status))
      .setSilent(true)
      .build()
  }

  private fun serviceActionPendingIntent(requestCode: Int, action: String): PendingIntent {
    val intent = Intent(this, ReelsPlaybackMediaService::class.java).setAction(action)
    return PendingIntent.getService(
      this,
      requestCode,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
  }

  private fun resolveQariName(qariId: Int): String {
    val qaris = (applicationContext as? ShareStudioHost)
      ?.shareStudioDependencies
      ?.getAvailableQaris()
      .orEmpty()
    return qaris.firstOrNull { it.id == qariId }?.name
      ?: getString(R.string.reels_reciter_label)
  }

  private fun ensureNotificationChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val manager = getSystemService(NotificationManager::class.java) ?: return
      val existing = manager.getNotificationChannel(CHANNEL_ID)
      if (existing == null) {
        val channel = NotificationChannel(
          CHANNEL_ID,
          getString(R.string.reels_media_channel_name),
          NotificationManager.IMPORTANCE_LOW
        ).apply {
          description = getString(R.string.reels_media_channel_desc)
          setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
      }
    }
  }

  private fun loadLauncherArtwork(): Bitmap? {
    return runCatching {
      val drawable = ContextCompat.getDrawable(this, R.mipmap.ic_launcher) ?: return null
      val size = 192
      Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { bmp ->
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, size, size)
        drawable.draw(canvas)
      }
    }.getOrNull()
  }
}
