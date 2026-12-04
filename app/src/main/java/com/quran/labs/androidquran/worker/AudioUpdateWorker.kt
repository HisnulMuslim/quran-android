package com.quran.labs.androidquran.worker

import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequest
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.quran.labs.androidquran.BuildConfig
import com.quran.labs.androidquran.R
import com.quran.labs.androidquran.common.audio.DynamicQariCatalog
import com.quran.labs.androidquran.core.worker.WorkerTaskFactory
import com.quran.labs.androidquran.data.Constants
import com.quran.labs.androidquran.database.AudioDatabaseVersionChecker
import com.quran.labs.androidquran.database.SuraTimingDatabaseHandler
import com.quran.labs.androidquran.feature.audio.AudioUpdater
import com.quran.labs.androidquran.feature.audio.api.AudioUpdateService
import com.quran.labs.androidquran.feature.audio.api.AudioUpdates
import com.quran.labs.androidquran.feature.audio.util.AudioFileCheckerImpl
import com.quran.labs.androidquran.feature.audio.util.MD5Calculator
import com.quran.labs.androidquran.util.AudioUtils
import com.quran.labs.androidquran.util.NotificationChannelUtil
import com.quran.labs.androidquran.util.QuranFileUtils
import com.quran.labs.androidquran.util.QuranSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.HttpException
import timber.log.Timber
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Inject

class AudioUpdateWorker(
  private val context: Context,
  params: WorkerParameters,
  private val audioUpdateService: AudioUpdateService,
  private val audioUtils: AudioUtils,
  private val quranFileUtils: QuranFileUtils,
  private val quranSettings: QuranSettings,
  private val okHttpClient: OkHttpClient
) : CoroutineWorker(context, params) {

  override suspend fun doWork(): Result = coroutineScope {
    withContext(Dispatchers.IO) {
      DynamicQariCatalog.fetchAndCache(
        context = context,
        okHttpClient = okHttpClient,
        isDebug = BuildConfig.DEBUG
      )
    }
    val audioPathRoot = quranFileUtils.getQuranAudioDirectory(context)
    if (audioPathRoot != null) {
      val currentVersion = quranSettings.currentAudioRevision
      val updates = fetchAudioUpdates(currentVersion)

      if (updates != null) {
        updateCacheTtlIfChanged(updates.cacheTtlHours)
      }

      if (updates != null && currentVersion != updates.currentRevision) {
        Timber.d("local version: %d - server version: %d",
          currentVersion, updates.currentRevision)

        val localFilesToDelete = AudioUpdater.computeUpdates(
            updates.updates, audioUtils.getQariList(context),
            AudioFileCheckerImpl(MD5Calculator, audioPathRoot),
            AudioDatabaseVersionChecker()
        )

        Timber.d("update count: %d", localFilesToDelete.size)
        if (localFilesToDelete.isNotEmpty()) {
          localFilesToDelete.forEach { localUpdate ->
            if (localUpdate.needsDatabaseUpgrade) {
              // delete the database
              val dbPath = audioUtils.getQariDatabasePathIfGapless(localUpdate.qari)
              dbPath?.let { SuraTimingDatabaseHandler.clearDatabaseHandlerIfExists(it) }
              Timber.d("would remove %s", dbPath)
              File(dbPath).delete()
            }

            val qari = localUpdate.qari
            val path = audioUtils.getLocalQariUrl(qari)
            localUpdate.files.forEach {
              // delete the file
              val filePath = if (qari.isGapless) {
                path + File.separator + it
              } else {
                // this is a hack to drop the leading 0s in the file name
                val sura = it.substring(0, 3).toInt().toString()
                val ayah = it.substring(3, 6).toInt().toString()
                path + File.separator + sura + File.separator + ayah + ".mp3"
              }
              Timber.d("would remove %s", filePath)
              File(filePath).delete()
            }
          }

          // push a notification to inform the person that some files
          // have been deleted.
          sendNotification(context)
        }
        Timber.d("updating audio to revision: %d", updates.currentRevision)
        quranSettings.currentAudioRevision = updates.currentRevision
      } else {
        Timber.d("no audio updates found")
      }
    }
    Result.success()
  }

  private fun sendNotification(context: Context) {
    val notificationColor = ContextCompat.getColor(context, R.color.notification_color)
    val notification =
      NotificationCompat.Builder(context.applicationContext, Constants.DOWNLOAD_CHANNEL)
          .setSmallIcon(R.drawable.ic_notification)
          .setColor(notificationColor)
          .setContentTitle(context.getString(R.string.audio_updated_title))
          .setContentText(context.getString(R.string.audio_updated_text))
          .setStyle(
              NotificationCompat.BigTextStyle()
                  .bigText(context.getString(R.string.audio_updated_text))
          )
          .build()

    val notificationManager =
      context.applicationContext.getSystemService(Context.NOTIFICATION_SERVICE)
          as NotificationManager

    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N || notificationManager.areNotificationsEnabled()) {
      NotificationChannelUtil.setupNotificationChannel(
        notificationManager,
        Constants.DOWNLOAD_CHANNEL, context.getString(R.string.notification_channel_download)
      )
      notificationManager.notify(Constants.NOTIFICATION_ID_AUDIO_UPDATE, notification)
    }
  }

  internal suspend fun fetchAudioUpdates(currentVersion: Int): AudioUpdates? {
    val endpoints = if (BuildConfig.DEBUG) {
      listOf(
        "/data/api-test/audio_updates/audio_updates_v$currentVersion.json",
        "/data/api/audio_updates/audio_updates_v$currentVersion.json"
      )
    } else {
      listOf("/data/api/audio_updates/audio_updates_v$currentVersion.json")
    }

    for (endpoint in endpoints) {
      try {
        val response: retrofit2.Response<AudioUpdates>? = audioUpdateService.getUpdatesAtUrl(endpoint)
        if (response != null) {
          if (response.isSuccessful) {
            return response.body()
          }
          val code = response.code()
          val isUnpublished = code == 304 || code == 404 ||
            (code == 403 && isSpacesMissingObjectBody(response.errorBody()?.string()))
          if (!isUnpublished) {
            Timber.w("AudioUpdateWorker: HTTP %d from %s", code, endpoint)
          }
          continue
        }
        // Fallback for unit-test mocks stubbing only getUpdates(revision)
        return audioUpdateService.getUpdates(currentVersion)
      } catch (e: HttpException) {
        val code = e.code()
        if (code != 304 && code != 404 && code != 403) {
          Timber.w(e, "AudioUpdateWorker: HTTP %d from %s", code, endpoint)
        }
      } catch (e: Exception) {
        Timber.w(e, "AudioUpdateWorker: failed fetching %s", endpoint)
      }
    }
    return null
  }

  private fun isSpacesMissingObjectBody(body: String?): Boolean {
    if (body.isNullOrBlank()) return true
    return "<Code>AccessDenied</Code>" in body || "<Code>NoSuchKey</Code>" in body
  }

  internal fun updateCacheTtlIfChanged(remoteCacheTtlHours: Int?) {
    val resolvedHours = resolveTtlHours(remoteCacheTtlHours)
    val previousHours = resolveTtlHours(quranSettings.audioUpdateCacheTtlHours)
    if (resolvedHours != previousHours) {
      quranSettings.audioUpdateCacheTtlHours = resolvedHours
      runCatching {
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
          Constants.AUDIO_UPDATE_UNIQUE_WORK,
          ExistingPeriodicWorkPolicy.UPDATE,
          buildPeriodicWorkRequest(resolvedHours)
        )
      }
    }
  }

  class Factory @Inject constructor(
    private val audioUpdateService: AudioUpdateService,
    private val audioUtils: AudioUtils,
    private val quranFileUtils: QuranFileUtils,
    private val quranSettings: QuranSettings,
    private val okHttpClient: OkHttpClient
  ) : WorkerTaskFactory {
    override fun makeWorker(
      appContext: Context,
      workerParameters: WorkerParameters
    ): ListenableWorker {
      return AudioUpdateWorker(
          appContext, workerParameters, audioUpdateService, audioUtils, quranFileUtils,
          quranSettings, okHttpClient
      )
    }
  }

  companion object {
    internal fun resolveTtlHours(rawHours: Int?): Int {
      val candidate = rawHours ?: Constants.DEFAULT_AUDIO_UPDATE_CACHE_TTL_HOURS
      return (if (candidate > 0) candidate else Constants.DEFAULT_AUDIO_UPDATE_CACHE_TTL_HOURS)
        .coerceIn(Constants.MIN_API_CACHE_TTL_HOURS, Constants.MAX_AUDIO_UPDATE_CACHE_TTL_HOURS)
    }

    internal fun buildPeriodicWorkRequest(ttlHours: Int): PeriodicWorkRequest {
      val resolvedHours = resolveTtlHours(ttlHours)
      val constraints = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()
      return PeriodicWorkRequestBuilder<AudioUpdateWorker>(resolvedHours.toLong(), TimeUnit.HOURS)
        .setConstraints(constraints)
        .build()
    }
  }
}
