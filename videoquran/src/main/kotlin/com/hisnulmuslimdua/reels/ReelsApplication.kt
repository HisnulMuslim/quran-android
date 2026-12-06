package com.hisnulmuslimdua.reels

import android.app.Application
import android.os.StrictMode
import com.quran.mobile.feature.sharestudio.RecitationMilestoneTracker
import com.quran.mobile.feature.sharestudio.ShareStudioDependencies
import com.quran.mobile.feature.sharestudio.ShareStudioHost
import com.quran.mobile.feature.sharestudio.VideoExportCoordinator
import com.quran.mobile.feature.translationview.TranslationViewDependencies
import com.quran.mobile.feature.translationview.TranslationViewHost
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import timber.log.Timber
import java.util.concurrent.TimeUnit

class ReelsApplication : Application(), ShareStudioHost, TranslationViewHost {

  val okHttpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .addInterceptor(ReelsWordTimingEngine.createTimingDbFallbackInterceptor())
      .connectTimeout(20, TimeUnit.SECONDS)
      .readTimeout(45, TimeUnit.SECONDS)
      .build()
  }

  override val shareStudioDependencies: ShareStudioDependencies by lazy {
    ReelsShareStudioDependencies(
      appContext = this,
      okHttpClient = okHttpClient
    )
  }

  val reelsTranslationViewDependencies: ReelsTranslationViewDependencies by lazy {
    ReelsTranslationViewDependencies()
  }

  override val translationViewDependencies: TranslationViewDependencies
    get() = reelsTranslationViewDependencies

  private val playbackScope by lazy {
    CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  }

  val reelsAudioPlayer: ReelsAudioPlayer by lazy {
    ReelsAudioPlayer(
      context = this,
      scope = playbackScope,
      manageSystemMediaSession = true
    )
  }

  override fun onCreate() {
    super.onCreate()
    ReelsPreferences.syncAppCompatNightMode(this)
    RecitationMilestoneTracker.initialize(this)
    ReelsAnalytics.initialize(this)
    ReelsPush.initialize(this)
    playbackScope.launch {
      VideoExportCoordinator.events.collect { event ->
        ReelsAnalytics.logVideoExportEvent(this@ReelsApplication, event)
      }
    }
    playbackScope.launch(Dispatchers.IO) {
      ReelsKhatmahStore.reloadFromPrefs(this@ReelsApplication)
      ReelsHasanat.load(this@ReelsApplication)
      ReelsKhatmahReminderManager.ensureScheduled(this@ReelsApplication)
    }
    if (BuildConfig.DEBUG && Timber.treeCount == 0) {
      Timber.plant(Timber.DebugTree())
    }
    if (BuildConfig.DEBUG) {
      StrictMode.setThreadPolicy(
        StrictMode.ThreadPolicy.Builder()
          .detectDiskReads()
          .detectDiskWrites()
          .detectNetwork()
          .penaltyLog()
          .build()
      )
      StrictMode.setVmPolicy(
        StrictMode.VmPolicy.Builder()
          .detectLeakedClosableObjects()
          .detectLeakedSqlLiteObjects()
          .detectActivityLeaks()
          .detectFileUriExposure()
          .penaltyLog()
          .build()
      )
    }
  }
}
