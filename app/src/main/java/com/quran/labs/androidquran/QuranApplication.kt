package com.quran.labs.androidquran

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.res.Resources
import android.os.Bundle
import androidx.appcompat.app.AppCompatDelegate
import androidx.work.Configuration
import androidx.work.WorkManager
import com.quran.labs.androidquran.common.audio.DynamicQariCatalog
import com.quran.labs.androidquran.common.audio.model.playback.AudioStatus
import com.quran.labs.androidquran.common.audio.model.playback.PlaybackStatus
import com.quran.labs.androidquran.common.audio.repository.AudioStatusRepository
import com.quran.labs.androidquran.common.ui.LanguageEnforcer
import com.quran.labs.androidquran.core.worker.QuranWorkerFactory
import com.quran.labs.androidquran.di.component.application.ApplicationComponent
import com.quran.labs.androidquran.di.component.application.DaggerApplicationComponent
import com.quran.labs.androidquran.push.PushNotificationRouter
import com.quran.labs.androidquran.share.AppShareStudioDependencies
import com.quran.labs.androidquran.translation.AppTranslationViewDependencies
import com.quran.labs.androidquran.util.QuranSettings
import com.quran.labs.androidquran.util.RecordingLogTree
import com.quran.labs.androidquran.widget.BookmarksWidgetSubscriber
import com.quran.mobile.di.QuranApplicationComponent
import com.quran.mobile.di.QuranApplicationComponentProvider
import com.quran.mobile.feature.sharestudio.RecitationMilestoneTracker
import com.quran.mobile.feature.sharestudio.ShareStudioDependencies
import com.quran.mobile.feature.sharestudio.ShareStudioHost
import com.quran.mobile.feature.translationview.TranslationViewDependencies
import com.quran.mobile.feature.translationview.TranslationViewHost
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import timber.log.Timber
import java.util.Locale
import javax.inject.Inject

open class QuranApplication :
  Application(),
  QuranApplicationComponentProvider,
  LanguageEnforcer,
  ShareStudioHost,
  TranslationViewHost {
  lateinit var applicationComponent: ApplicationComponent

  @Inject lateinit var quranWorkerFactory: QuranWorkerFactory
  @Inject lateinit var bookmarksWidgetSubscriber: BookmarksWidgetSubscriber
  @Inject lateinit var appShareStudioDependencies: AppShareStudioDependencies
  @Inject lateinit var appTranslationViewDependencies: AppTranslationViewDependencies
  @Inject lateinit var audioStatusRepository: AudioStatusRepository
  @Inject lateinit var okHttpClient: OkHttpClient

  override val shareStudioDependencies: ShareStudioDependencies
    get() = appShareStudioDependencies

  override val translationViewDependencies: TranslationViewDependencies
    get() = appTranslationViewDependencies

  override fun provideQuranApplicationComponent(): QuranApplicationComponent {
    return applicationComponent
  }

  override fun onCreate() {
    super.onCreate()
    setupTimber()
    applicationComponent = initializeInjector()
    applicationComponent.inject(this)
    initializeWorkManager()
    setupRecitationMilestoneTracking()
    PushNotificationRouter.ensureNotificationChannel(this)
    PushNotificationRouter.initializeFirebaseMessaging()
    refreshDynamicQariCatalogAsync()
    bookmarksWidgetSubscriber.subscribeBookmarksWidgetIfNecessary()

    applyAppTheme(
      androidx.preference.PreferenceManager.getDefaultSharedPreferences(this)
        .getString(com.quran.labs.androidquran.data.Constants.PREF_APP_THEME, "dark")
    )

  }

  companion object {
    fun applyAppTheme(theme: String?) {
      val mode = when (theme) {
        "light" -> AppCompatDelegate.MODE_NIGHT_NO
        "dark" -> AppCompatDelegate.MODE_NIGHT_YES
        else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
      }
      AppCompatDelegate.setDefaultNightMode(mode)
    }
  }

  open fun setupTimber() {
    Timber.plant(RecordingLogTree())
  }

  open fun initializeInjector(): ApplicationComponent {
    return DaggerApplicationComponent.factory()
      .generate(this)
  }

  private fun setupRecitationMilestoneTracking() {
    RecitationMilestoneTracker.initialize(this)
    registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
      private var startedActivities = 0

      override fun onActivityStarted(activity: Activity) {
        if (startedActivities == 0) {
          RecitationMilestoneTracker.setAppForeground(this@QuranApplication, true)
        }
        startedActivities++
      }

      override fun onActivityStopped(activity: Activity) {
        startedActivities = (startedActivities - 1).coerceAtLeast(0)
        if (startedActivities == 0) {
          RecitationMilestoneTracker.setAppForeground(this@QuranApplication, false)
        }
      }

      override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
      override fun onActivityResumed(activity: Activity) {}
      override fun onActivityPaused(activity: Activity) {}
      override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
      override fun onActivityDestroyed(activity: Activity) {}
    })

    CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).launch {
      audioStatusRepository.audioPlaybackFlow.collect { status ->
        val isPlaying =
          status is AudioStatus.Playback && status.playbackStatus == PlaybackStatus.PLAYING
        RecitationMilestoneTracker.setAudioPlaying(this@QuranApplication, "quran_audio", isPlaying)
      }
    }
  }

  open fun refreshDynamicQariCatalogAsync() {
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
      DynamicQariCatalog.fetchAndCache(
        context = this@QuranApplication,
        okHttpClient = okHttpClient,
        isDebug = BuildConfig.DEBUG
      )
    }
  }

  open fun initializeWorkManager() {
    WorkManager.initialize(
      this,
      Configuration.Builder()
        .setWorkerFactory(quranWorkerFactory)
        .build()
    )
  }



  override fun refreshLocale(
    context: Context,
    force: Boolean
  ) {
    val language = QuranSettings.getInstance(this).interfaceLanguage().lowercase()
    /*KQACR6 start*/
    val locale: Locale = when (language){
      "ar", "en", "kn" -> {
        Locale(language)
      }
      else -> {
        if (force) {
          Resources.getSystem().configuration.locale
        } else {
          return
        }
      }
    }
    /*KQACR6 end*/
    updateLocale(context, locale)
    val appContext = context.applicationContext
    if (context !== appContext) {
      updateLocale(appContext, locale)
    }
  }

  private fun updateLocale(context: Context, locale: Locale) {
    val resources = context.resources
    val config = resources.configuration
    config.setLocale(locale)
    config.setLayoutDirection(locale)
    resources.updateConfiguration(config, resources.displayMetrics)
  }
}
