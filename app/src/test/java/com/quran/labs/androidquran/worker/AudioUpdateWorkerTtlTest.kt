package com.quran.labs.androidquran.worker

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkerParameters
import com.google.common.truth.Truth.assertThat
import com.quran.labs.androidquran.base.TestApplication
import com.quran.labs.androidquran.data.Constants
import com.quran.labs.androidquran.feature.audio.api.AudioUpdateService
import com.quran.labs.androidquran.feature.audio.api.AudioUpdates
import com.quran.labs.androidquran.util.AudioUtils
import com.quran.labs.androidquran.util.QuranFileUtils
import com.quran.labs.androidquran.util.QuranSettings
import com.squareup.moshi.Moshi
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Response

@Config(application = TestApplication::class, sdk = [33])
@RunWith(RobolectricTestRunner::class)
class AudioUpdateWorkerTtlTest {

  @Test
  fun audioUpdatesMoshi_parsesOptionalCacheTtlHours() {
    val adapter = Moshi.Builder().build().adapter(AudioUpdates::class.java)
    val withTtl = adapter.fromJson("""{"current_revision":40,"cacheTtlHours":24,"updates":[]}""")
    assertThat(withTtl?.currentRevision).isEqualTo(40)
    assertThat(withTtl?.cacheTtlHours).isEqualTo(24)

    val withoutTtl = adapter.fromJson("""{"current_revision":40,"updates":[]}""")
    assertThat(withoutTtl?.currentRevision).isEqualTo(40)
    assertThat(withoutTtl?.cacheTtlHours).isNull()
  }

  @Test
  fun resolveTtlHours_clampsBoundsAndFallsBackTo168h() {
    assertThat(AudioUpdateWorker.resolveTtlHours(null))
      .isEqualTo(Constants.DEFAULT_AUDIO_UPDATE_CACHE_TTL_HOURS)
    assertThat(AudioUpdateWorker.resolveTtlHours(0))
      .isEqualTo(Constants.DEFAULT_AUDIO_UPDATE_CACHE_TTL_HOURS)
    assertThat(AudioUpdateWorker.resolveTtlHours(-12))
      .isEqualTo(Constants.DEFAULT_AUDIO_UPDATE_CACHE_TTL_HOURS)
    assertThat(AudioUpdateWorker.resolveTtlHours(24)).isEqualTo(24)
    assertThat(AudioUpdateWorker.resolveTtlHours(9999))
      .isEqualTo(Constants.MAX_AUDIO_UPDATE_CACHE_TTL_HOURS)
  }

  @Test
  fun updateCacheTtlIfChanged_persistsNewTtlInQuranSettings() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val settings = QuranSettings.getInstance(context)
    val previous = settings.audioUpdateCacheTtlHours
    try {
      settings.audioUpdateCacheTtlHours = 168

      val worker = AudioUpdateWorker(
        context = context,
        params = Mockito.mock(WorkerParameters::class.java),
        audioUpdateService = Mockito.mock(AudioUpdateService::class.java),
        audioUtils = Mockito.mock(AudioUtils::class.java),
        quranFileUtils = Mockito.mock(QuranFileUtils::class.java),
        quranSettings = settings,
        okHttpClient = OkHttpClient()
      )

      worker.updateCacheTtlIfChanged(24)
      assertThat(settings.audioUpdateCacheTtlHours).isEqualTo(24)

      worker.updateCacheTtlIfChanged(9999)
      assertThat(settings.audioUpdateCacheTtlHours).isEqualTo(Constants.MAX_AUDIO_UPDATE_CACHE_TTL_HOURS)
    } finally {
      settings.audioUpdateCacheTtlHours = previous
    }
  }

  @Test
  fun fetchAudioUpdates_fallsBackToProductionWhenTestManifestReturns404() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val settings = QuranSettings.getInstance(context)
    val service = Mockito.mock(AudioUpdateService::class.java)
    val expected = AudioUpdates(currentRevision = 41, updates = emptyList(), cacheTtlHours = 24)

    Mockito.`when`(service.getUpdatesAtUrl("/data/api-test/audio_updates/audio_updates_v40.json"))
      .thenReturn(Response.error(404, "Not Found".toResponseBody("text/plain".toMediaType())))
    Mockito.`when`(service.getUpdatesAtUrl("/data/api/audio_updates/audio_updates_v40.json"))
      .thenReturn(Response.success(expected))

    val worker = AudioUpdateWorker(
      context = context,
      params = Mockito.mock(WorkerParameters::class.java),
      audioUpdateService = service,
      audioUtils = Mockito.mock(AudioUtils::class.java),
      quranFileUtils = Mockito.mock(QuranFileUtils::class.java),
      quranSettings = settings,
      okHttpClient = OkHttpClient()
    )

    val result = worker.fetchAudioUpdates(40)
    assertThat(result).isEqualTo(expected)
  }

  @Test
  fun fetchAudioUpdates_returnsNullCleanlyOnSpaces403AccessDenied() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val settings = QuranSettings.getInstance(context)
    val service = Mockito.mock(AudioUpdateService::class.java)
    val xml403 = "<Error><Code>AccessDenied</Code></Error>"

    Mockito.`when`(service.getUpdatesAtUrl("/data/api-test/audio_updates/audio_updates_v40.json"))
      .thenReturn(Response.error(403, xml403.toResponseBody("application/xml".toMediaType())))
    Mockito.`when`(service.getUpdatesAtUrl("/data/api/audio_updates/audio_updates_v40.json"))
      .thenReturn(Response.error(403, xml403.toResponseBody("application/xml".toMediaType())))

    val worker = AudioUpdateWorker(
      context = context,
      params = Mockito.mock(WorkerParameters::class.java),
      audioUpdateService = service,
      audioUtils = Mockito.mock(AudioUtils::class.java),
      quranFileUtils = Mockito.mock(QuranFileUtils::class.java),
      quranSettings = settings,
      okHttpClient = OkHttpClient()
    )

    val result = worker.fetchAudioUpdates(40)
    assertThat(result).isNull()
  }
}
