package com.quran.labs.androidquran.util

import android.content.Context
import android.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.quran.data.core.QuranInfo
import com.quran.data.model.audio.Qari
import com.quran.data.source.DisplaySize
import com.quran.data.source.PageProvider
import com.quran.data.source.PageSizeCalculator
import com.quran.data.source.QuranDataSource
import com.quran.labs.androidquran.base.TestApplication
import com.quran.labs.androidquran.common.audio.DynamicQariCatalog
import com.quran.labs.androidquran.common.audio.defaultQaris
import com.quran.labs.androidquran.common.audio.repository.CurrentQariManager
import com.quran.labs.androidquran.common.audio.util.QariUtil
import com.quran.labs.androidquran.pages.data.madani.MadaniDataSource
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito
import org.mockito.Mockito.`when` as whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@Config(application = TestApplication::class, sdk = [33])
@RunWith(RobolectricTestRunner::class)
class DynamicQariAppTest {

  private lateinit var context: Context
  private lateinit var pageProvider: PageProvider

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    pageProvider = object : PageProvider {
      private val ds = MadaniDataSource()
      override fun getDataSource(): QuranDataSource = ds
      override fun getPageSizeCalculator(displaySize: DisplaySize): PageSizeCalculator =
        throw UnsupportedOperationException()
      override fun getImageVersion(): Int = 8
      override fun getImagesBaseUrl(): String = ""
      override fun getImagesZipBaseUrl(): String = ""
      override fun getPatchBaseUrl(): String = ""
      override fun getAyahInfoBaseUrl(): String = ""
      override fun getDatabasesBaseUrl(): String = ""
      override fun getAudioDatabasesBaseUrl(): String = "https://cdn.example.com/db/"
      override fun getAudioDirectoryName(): String = "audio"
      override fun getDatabaseDirectoryName(): String = "databases"
      override fun getAyahInfoDirectoryName(): String = "databases"
      override fun getImagesDirectoryName(): String = ""
      override fun getPreviewTitle(): Int = 0
      override fun getPreviewDescription(): Int = 0
      override fun getQaris(): List<Qari> = defaultQaris
      override fun getDefaultQariId(): Int = 9
      override fun pageType(): String = "madani"
    }
    cleanup()
  }

  @After
  fun tearDown() {
    cleanup()
  }

  private fun cleanup() {
    DynamicQariCatalog.clearMemoryCacheForTesting()
    DynamicQariCatalog.resetFetchTimestampForTesting(context)
    File(context.filesDir, DynamicQariCatalog.CACHE_FILE_NAME).delete()
    PreferenceManager.getDefaultSharedPreferences(context)
      .edit()
      .remove(CurrentQariManager.PREF_DEFAULT_QARI)
      .commit()
  }

  @Test
  fun appAudioUtilsAndQuranFileUtils_respectDynamicUrlPatternZipAndDisabledQaris() {
    val json = """
      {
        "version": 1,
        "defaultQariId": 10,
        "qaris": [
          {
            "id": 1,
            "targets": ["app"],
            "urlPattern": "https://download.quranicaudio.com/qdc/khalil_al_husary/murattal/%d.mp3",
            "databaseZipUrl": "https://cdn.example.com/custom/husary_v5.zip"
          },
          {
            "id": 2,
            "enabled": false,
            "targets": ["app"]
          },
          {
            "id": 55,
            "enabled": true,
            "targets": ["app"],
            "names": { "en": "Dynamic App Sheikh" },
            "urlPattern": "https://cdn.example.com/dynamic55/%03d.mp3",
            "path": "dynamic55",
            "db": "dynamic55",
            "databaseZipUrl": "https://cdn.example.com/db/dynamic55.zip"
          }
        ]
      }
    """.trimIndent()

    val client = OkHttpClient.Builder()
      .addInterceptor { chain ->
        Response.Builder()
          .request(chain.request())
          .protocol(Protocol.HTTP_1_1)
          .code(200)
          .message("OK")
          .body(json.toResponseBody("application/json".toMediaType()))
          .build()
      }
      .build()

    assertThat(
      DynamicQariCatalog.fetchAndCache(
        context = context,
        okHttpClient = client,
        urlsOverride = listOf("https://example.com/data/api/qaris.json")
      )
    ).isTrue()

    val qariUtil = QariUtil(pageProvider, context)
    val quranFileUtils = Mockito.mock(QuranFileUtils::class.java)
    whenever(quranFileUtils.gaplessDatabaseRootUrl).thenReturn("https://cdn.example.com/db/")
    val audioUtils = AudioUtils(QuranInfo(MadaniDataSource()), quranFileUtils, qariUtil)

    val list = audioUtils.getQariList(context)
    // Disabled Qari id=2 is excluded
    assertThat(list.none { it.id == 2 }).isTrue()

    // Qari id=1 preserves `%d.mp3` template & custom timing zip override
    val husaryItem = list.first { it.id == 1 }
    assertThat(audioUtils.getQariUrl(husaryItem))
      .isEqualTo("https://download.quranicaudio.com/qdc/khalil_al_husary/murattal/%d.mp3")
    val husaryQari = qariUtil.getQariList().first { it.id == 1 }
    assertThat(audioUtils.getQariUrl(husaryQari))
      .isEqualTo("https://download.quranicaudio.com/qdc/khalil_al_husary/murattal/%d.mp3")
    assertThat(husaryQari.customDatabaseZipUrl)
      .isEqualTo("https://cdn.example.com/custom/husary_v5.zip")
    assertThat(husaryItem.databaseZipUrl)
      .isEqualTo("https://cdn.example.com/custom/husary_v5.zip")

    // Brand-new Qari id=55 appears cleanly with custom name, URL pattern, and zip URL
    val addedItem = list.first { it.id == 55 }
    assertThat(addedItem.name).isEqualTo("Dynamic App Sheikh")
    assertThat(audioUtils.getQariUrl(addedItem))
      .isEqualTo("https://cdn.example.com/dynamic55/%03d.mp3")
    assertThat(addedItem.databaseZipUrl)
      .isEqualTo("https://cdn.example.com/db/dynamic55.zip")
  }
}
