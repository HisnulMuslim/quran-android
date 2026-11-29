package com.quran.mobile.feature.sharestudio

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
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Foreground service executing video renders safely even if the user navigates away, switches
 * tabs, or locks the screen, archiving finished MP4s into [GeneratedVideoLibrary].
 */
class VideoExportService : Service() {

  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private var workerJob: Job? = null

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onCreate() {
    super.onCreate()
    ensureNotificationChannels()
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    if (intent?.action == ACTION_CANCEL_EXPORT) {
      val jobId = intent.getStringExtra(EXTRA_JOB_ID)
      if (!jobId.isNullOrBlank()) {
        VideoExportCoordinator.cancelJob(jobId)
      }
      return START_NOT_STICKY
    }

    promoteForeground(
      jobId = (VideoExportCoordinator.state.value as? VideoExportJobState.Running)?.jobId,
      title = (VideoExportCoordinator.state.value as? VideoExportJobState.Running)?.title.orEmpty(),
      statusText = getString(R.string.share_preparing),
      percent = null
    )

    ensureWorkerRunning()
    return START_NOT_STICKY
  }

  override fun onDestroy() {
    serviceScope.cancel()
    super.onDestroy()
  }

  private fun ensureWorkerRunning() {
    if (workerJob?.isActive == true) return
    workerJob = serviceScope.launch {
      try {
        while (true) {
          val request = VideoExportCoordinator.pollNextPending() ?: break
          VideoExportCoordinator.updateProgress(
            request = request,
            statusText = getString(R.string.share_preparing),
            percent = null
          )
          updateProgressNotification(
            jobId = request.jobId,
            title = request.cardData.referenceText,
            statusText = getString(R.string.share_preparing),
            percent = null
          )

          var lastNotifMs = 0L
          var lastNotifPct = Int.MIN_VALUE
          val event = VideoExportCoordinator.executeExportRequest(
            appContext = applicationContext,
            request = request
          ) { statusText, percent ->
            VideoExportCoordinator.updateProgress(request, statusText, percent)
            val now = System.currentTimeMillis()
            val pctVal = percent ?: -1
            if (pctVal != lastNotifPct || now - lastNotifMs >= 450L) {
              lastNotifMs = now
              lastNotifPct = pctVal
              updateProgressNotification(
                jobId = request.jobId,
                title = request.cardData.referenceText,
                statusText = statusText,
                percent = percent
              )
            }
          }

          VideoExportCoordinator.emitEvent(event)
          handleCompletionNotification(event)
        }
      } finally {
        VideoExportCoordinator.markIdle()
        ServiceCompat.stopForeground(this@VideoExportService, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
      }
    }
  }

  private fun promoteForeground(
    jobId: String?,
    title: String,
    statusText: String,
    percent: Int?
  ) {
    val notification = buildProgressNotification(jobId, title, statusText, percent)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      ServiceCompat.startForeground(
        this,
        PROGRESS_NOTIFICATION_ID,
        notification,
        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
      )
    } else {
      startForeground(PROGRESS_NOTIFICATION_ID, notification)
    }
  }

  private fun updateProgressNotification(
    jobId: String,
    title: String,
    statusText: String,
    percent: Int?
  ) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
      ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    ) {
      return
    }
    runCatching {
      val notification = buildProgressNotification(jobId, title, statusText, percent)
      NotificationManagerCompat.from(this).notify(PROGRESS_NOTIFICATION_ID, notification)
    }
  }

  private fun buildProgressNotification(
    jobId: String?,
    title: String,
    statusText: String,
    percent: Int?
  ): Notification {
    val smallIcon = ShareStudioHostProvider.resolve(this).brandIconResId
      .takeIf { it != 0 } ?: android.R.drawable.stat_sys_download
    val displayTitle = if (title.isNotBlank()) {
      getString(R.string.share_export_creating_video_title, title)
    } else {
      getString(R.string.share_export_bg_notif_title)
    }

    val openGalleryIntent = PendingIntent.getActivity(
      this,
      REQUEST_OPEN_GALLERY,
      GeneratedVideosActivity.createIntent(this),
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    val builder = NotificationCompat.Builder(this, CHANNEL_PROGRESS_ID)
      .setSmallIcon(smallIcon)
      .setContentTitle(displayTitle)
      .setContentText(statusText)
      .setOnlyAlertOnce(true)
      .setOngoing(true)
      .setContentIntent(openGalleryIntent)
      .setProgress(100, percent ?: 0, percent == null)

    if (!jobId.isNullOrBlank()) {
      val cancelIntent = PendingIntent.getService(
        this,
        jobId.hashCode(),
        Intent(this, VideoExportService::class.java).apply {
          action = ACTION_CANCEL_EXPORT
          putExtra(EXTRA_JOB_ID, jobId)
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
      )
      builder.addAction(0, getString(R.string.share_cancel), cancelIntent)
    }

    return builder.build()
  }

  private fun handleCompletionNotification(event: VideoExportEvent) {
    when (event) {
      is VideoExportEvent.Completed -> {
        // Post a completion notification whenever the user moved the export to background or used ARCHIVE_ONLY.
        if (!event.wasBackgrounded && event.action != VideoExportAction.ARCHIVE_ONLY) return
        postReadyNotification(event.item, event.shareCaptionText)
      }
      is VideoExportEvent.Failed -> {
        if (!event.wasBackgrounded) return
        val smallIcon = ShareStudioHostProvider.resolve(this).brandIconResId
          .takeIf { it != 0 } ?: android.R.drawable.stat_notify_error
        val openGalleryIntent = PendingIntent.getActivity(
          this,
          REQUEST_OPEN_GALLERY,
          GeneratedVideosActivity.createIntent(this),
          PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(this, CHANNEL_READY_ID)
          .setSmallIcon(smallIcon)
          .setContentTitle(getString(R.string.share_export_bg_notif_failed))
          .setContentText(event.message)
          .setAutoCancel(true)
          .setContentIntent(openGalleryIntent)
          .build()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
          ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        ) {
          runCatching {
            NotificationManagerCompat.from(this).notify(event.jobId.hashCode(), notif)
          }
        }
      }
      is VideoExportEvent.Cancelled -> Unit
    }
  }

  private fun postReadyNotification(item: GeneratedVideoItem, shareCaptionText: String?) {
    val smallIcon = ShareStudioHostProvider.resolve(this).brandIconResId
      .takeIf { it != 0 } ?: android.R.drawable.stat_sys_download_done
    val viewIntent = PendingIntent.getActivity(
      this,
      item.id.hashCode(),
      GeneratedVideosActivity.createIntent(this, highlightVideoId = item.id),
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    val shareActivityIntent = PendingIntent.getActivity(
      this,
      (item.id.hashCode() * 31) + 1,
      GeneratedVideosActivity.createIntent(
        context = this,
        highlightVideoId = item.id,
        autoShareVideoId = item.id,
        autoShareCaption = shareCaptionText
      ),
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    val notif = NotificationCompat.Builder(this, CHANNEL_READY_ID)
      .setSmallIcon(smallIcon)
      .setContentTitle(getString(R.string.share_export_bg_notif_ready_title))
      .setContentText(getString(R.string.share_export_bg_notif_ready_body, item.title))
      .setAutoCancel(true)
      .setContentIntent(viewIntent)
      .addAction(0, getString(R.string.share_gallery_action_share), shareActivityIntent)
      .build()
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
      ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    ) {
      runCatching {
        NotificationManagerCompat.from(this).notify(item.id.hashCode(), notif)
      }
    }
  }

  private fun ensureNotificationChannels() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val nm = getSystemService(NotificationManager::class.java) ?: return
    val progressChannel = NotificationChannel(
      CHANNEL_PROGRESS_ID,
      getString(R.string.share_export_bg_notif_channel),
      NotificationManager.IMPORTANCE_LOW
    ).apply {
      setShowBadge(false)
    }
    val readyChannel = NotificationChannel(
      CHANNEL_READY_ID,
      getString(R.string.share_export_bg_notif_ready_title),
      NotificationManager.IMPORTANCE_DEFAULT
    )
    nm.createNotificationChannel(progressChannel)
    nm.createNotificationChannel(readyChannel)
  }

  companion object {
    private const val CHANNEL_PROGRESS_ID = "share_studio_video_export"
    private const val CHANNEL_READY_ID = "share_studio_video_ready"
    private const val PROGRESS_NOTIFICATION_ID = 4401
    private const val REQUEST_OPEN_GALLERY = 4402
    private const val ACTION_CANCEL_EXPORT = "com.quran.mobile.feature.sharestudio.CANCEL_EXPORT"
    private const val EXTRA_JOB_ID = "extra_job_id"

    fun createStartIntent(context: Context): Intent =
      Intent(context.applicationContext, VideoExportService::class.java)
  }
}
