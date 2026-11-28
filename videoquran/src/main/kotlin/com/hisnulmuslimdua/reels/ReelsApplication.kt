package com.hisnulmuslimdua.reels

import android.app.Application
import com.quran.mobile.feature.sharestudio.ShareStudioDependencies
import com.quran.mobile.feature.sharestudio.ShareStudioHost
import com.quran.mobile.feature.translationview.TranslationViewDependencies
import com.quran.mobile.feature.translationview.TranslationViewHost
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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
    if (BuildConfig.DEBUG && Timber.treeCount == 0) {
      Timber.plant(Timber.DebugTree())
    }
  }
}
