package com.quran.labs.androidquran.presenter.translation

import android.content.Context
import app.cash.turbine.test
import com.google.common.truth.Truth
import com.quran.labs.androidquran.dao.translation.Translation
import com.quran.labs.androidquran.dao.translation.TranslationItem
import com.quran.labs.androidquran.dao.translation.TranslationList
import com.quran.labs.androidquran.database.TranslationsDBAdapter
import com.quran.labs.androidquran.util.QuranFileUtils
import com.quran.labs.androidquran.util.QuranSettings
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import okio.source
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito
import org.mockito.Mockito.mock
import java.io.File
import java.io.IOException

class TranslationManagerPresenterTest {

  companion object {
    private const val CLI_ROOT_DIRECTORY = "src/test/resources"
  }

  private lateinit var mockWebServer: MockWebServer
  private val mockSettings = mock(QuranSettings::class.java)

  @Before
  fun setup() {
    mockWebServer = MockWebServer()
  }

  @After
  fun tearDown() {
    try {
      mockWebServer.shutdown()
    } catch (e: Exception) {
      // no op
    }
  }

  @Test
  fun testGetCachedTranslationList() = runTest {
    translationManager().cachedTranslationList().test {
      awaitComplete()
    }
  }

  @Test
  fun testGetTranslationsWhenStaleCache() = runTest {
    val translationManager = translationManager(true)
    Mockito.`when`(mockSettings.lastUpdatedTranslationDate).thenReturn(0)
    enqueueMockResponse()

    translationManager.getTranslations(false).test {
      val firstItem = awaitItem()
      val secondItem = awaitItem()
      // in this test, both the cache and the network return the same result
      Truth.assertThat(firstItem).isEqualTo(secondItem)
      awaitComplete()
    }
  }

  @Test
  fun testGetRemoteTranslationList() = runTest {
    enqueueMockResponse()
    translationManager().remoteTranslationList().test {
      val item = awaitItem()
      Truth.assertThat(item.translations).hasSize(57)
      awaitComplete()
    }
  }

  @Test
  fun testRemoteTranslationListServerIssue() = runTest {
    val mockResponse = MockResponse()
    mockResponse.setResponseCode(500)
    mockWebServer.enqueue(mockResponse)

    translationManager().remoteTranslationList().test {
      val throwable = awaitError()
      Truth.assertThat(throwable).isInstanceOf(IOException::class.java)
    }
  }

  @Test
  fun testCacheTtlHoursParsedAndRespected() = runTest {
    val jsonWithTtl = """
      {
        "cacheTtlHours": 2,
        "data": [
          {
            "id": 2,
            "displayName": "English Translation (Sahih International)",
            "translator": "Sahih International",
            "languageCode": "en",
            "fileUrl": "https://example.com/quran.ensi.db.zip",
            "fileName": "quran.ensi.db",
            "saveTo": "databases",
            "downloadType": "translation",
            "minimumVersion": 5,
            "currentVersion": 6
          }
        ]
      }
    """.trimIndent()
    mockWebServer.enqueue(MockResponse().setBody(jsonWithTtl))

    var capturedTtlHours = -1
    val mockAppContext = mock(Context::class.java)
    val presenter = object : TranslationManagerPresenter(
      mockAppContext,
      OkHttpClient.Builder().build(),
      mockSettings,
      mock(TranslationsDBAdapter::class.java),
      mock(QuranFileUtils::class.java)
    ) {
      override val cachedFile: File = File(CLI_ROOT_DIRECTORY, "translations.json")

      override suspend fun mergeWithServerTranslations(serverTranslations: List<Translation>): List<TranslationItem> {
        return serverTranslations.map { TranslationItem(it, 0) }
      }

      override fun writeTranslationList(list: TranslationList) {
        val raw = list.cacheTtlHours ?: 24
        capturedTtlHours = raw.coerceIn(1, 168)
      }
    }.apply {
      host = mockWebServer.url("").toString()
    }

    presenter.remoteTranslationList().test {
      val item = awaitItem()
      Truth.assertThat(item.cacheTtlHours).isEqualTo(2)
      awaitComplete()
    }
    Truth.assertThat(capturedTtlHours).isEqualTo(2)

    Mockito.`when`(mockSettings.translationCacheTtlHours).thenReturn(2)
    Truth.assertThat(presenter.translationRefreshIntervalMs()).isEqualTo(2L * 3_600_000L)

    // Within 2h TTL (checked 1h ago): checkForUpdates() skips network, and getTranslations(false) takes 1 item.
    Mockito.`when`(mockSettings.lastUpdatedTranslationDate)
      .thenReturn(System.currentTimeMillis() - 3_600_000L)
    val requestsBefore = mockWebServer.requestCount
    presenter.checkForUpdates()
    Truth.assertThat(mockWebServer.requestCount).isEqualTo(requestsBefore)

    mockWebServer.enqueue(MockResponse().setBody(jsonWithTtl))
    presenter.getTranslations(false).test {
      val item = awaitItem()
      Truth.assertThat(item).isNotEmpty()
      awaitComplete()
    }

    // After 2h TTL (checked 3h ago): getTranslations(false) keeps both cache and network emissions.
    mockWebServer.enqueue(MockResponse().setBody(jsonWithTtl))
    Mockito.`when`(mockSettings.lastUpdatedTranslationDate)
      .thenReturn(System.currentTimeMillis() - 3L * 3_600_000L)
    presenter.getTranslations(false).test {
      awaitItem()
      awaitItem()
      awaitComplete()
    }

    // Unstubbed / 0 falls back safely to 24h; values > 168 clamp to 168h.
    Mockito.`when`(mockSettings.translationCacheTtlHours).thenReturn(0)
    Truth.assertThat(presenter.translationRefreshIntervalMs()).isEqualTo(24L * 3_600_000L)
    Mockito.`when`(mockSettings.translationCacheTtlHours).thenReturn(999)
    Truth.assertThat(presenter.translationRefreshIntervalMs()).isEqualTo(168L * 3_600_000L)
  }

  @Test
  fun testRemoteTranslationList_fallsBackFromTestToProductionOn404And403() = runTest {
    // 404 on api-test -> succeeds on api
    mockWebServer.enqueue(MockResponse().setResponseCode(404).setBody("Not Found"))
    enqueueMockResponse()

    translationManager().remoteTranslationList().test {
      val item = awaitItem()
      Truth.assertThat(item.translations).hasSize(57)
      awaitComplete()
    }
    val req1 = mockWebServer.takeRequest()
    val req2 = mockWebServer.takeRequest()
    Truth.assertThat(req1.path).contains("data/api-test/translations.json")
    Truth.assertThat(req2.path).contains("data/api/translations.json")

    // 403 on api-test -> succeeds on api
    mockWebServer.enqueue(MockResponse().setResponseCode(403).setBody("<Error><Code>AccessDenied</Code></Error>"))
    enqueueMockResponse()

    translationManager().remoteTranslationList().test {
      val item = awaitItem()
      Truth.assertThat(item.translations).hasSize(57)
      awaitComplete()
    }
  }

  private fun enqueueMockResponse() {
    val mockResponse = MockResponse()
    val file = File(CLI_ROOT_DIRECTORY, "translations.json")
    val buffer = Buffer()
    buffer.writeAll(file.source())
    mockResponse.setBody(buffer)
    mockWebServer.enqueue(mockResponse)
  }

  private fun translationManager(withCache: Boolean = false): TranslationManagerPresenter {
    val mockAppContext = mock(Context::class.java)
    val mockOkHttp = OkHttpClient.Builder().build()

    return object : TranslationManagerPresenter(
      mockAppContext, mockOkHttp, mockSettings, mock(TranslationsDBAdapter::class.java),
      mock(QuranFileUtils::class.java)
    ) {
      override val cachedFile: File =
        if (withCache) File(CLI_ROOT_DIRECTORY, "translations.json") else super.cachedFile

      // TODO: this is necessary because we don't have a way to mock the database adapter yet
      override suspend fun mergeWithServerTranslations(serverTranslations: List<Translation>): List<TranslationItem> {
        return serverTranslations.map {
          TranslationItem(it, 0)
        }
      }

      override fun writeTranslationList(list: TranslationList) {
        // no op
      }
    }.apply {
      host = mockWebServer.url("").toString()
    }
  }
}
