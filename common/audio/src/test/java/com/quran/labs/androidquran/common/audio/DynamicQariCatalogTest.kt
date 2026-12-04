package com.quran.labs.androidquran.common.audio

import android.content.Context
import android.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.quran.data.model.audio.Qari
import com.quran.data.source.DisplaySize
import com.quran.data.source.PageProvider
import com.quran.data.source.PageSizeCalculator
import com.quran.data.source.QuranDataSource
import com.quran.labs.androidquran.common.audio.model.QariItem
import com.quran.labs.androidquran.common.audio.repository.CurrentQariManager
import com.quran.labs.androidquran.common.audio.util.QariUtil
import com.quran.labs.androidquran.common.audio.util.resolveDisplayName
import com.quran.labs.androidquran.pages.data.madani.MadaniDataSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class DynamicQariCatalogTest {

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
      override fun getAudioDatabasesBaseUrl(): String = ""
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
    cleanupCatalogAndPrefs()
  }

  @After
  fun tearDown() {
    cleanupCatalogAndPrefs()
  }

  private fun cleanupCatalogAndPrefs() {
    DynamicQariCatalog.clearMemoryCacheForTesting()
    DynamicQariCatalog.resetFetchTimestampForTesting(context)
    File(context.filesDir, DynamicQariCatalog.CACHE_FILE_NAME).delete()
    PreferenceManager.getDefaultSharedPreferences(context)
      .edit()
      .remove(CurrentQariManager.PREF_DEFAULT_QARI)
      .commit()
  }

  @Test
  fun parseAndMerge_supportsUrlOverrideAddNewDisableReorderAndHttpsValidation() {
    val raw = """
      {
        "version": 1,
        "defaultQariId": 10,
        "videoDefaultQariId": 14,
        "defaultQariByPageType": {
          "madani": 10
        },
        "qaris": [
          {
            "id": 7,
            "targets": ["app", "video"],
            "urlPattern": "https://cdn.example.com/yasser/%03d.mp3",
            "databaseZipUrl": "https://cdn.example.com/db/yasser_custom.zip"
          },
          {
            "id": 2,
            "enabled": false,
            "targets": ["app"]
          },
          {
            "id": 5,
            "urlPattern": "http://insecure.example.com/%03d.mp3"
          },
          {
            "id": 99,
            "enabled": true,
            "targets": ["app"],
            "names": {
              "en": "New Dynamic Sheikh",
              "ar": "قارئ جديد"
            },
            "urlPattern": "https://cdn.example.com/new_qari/%d.mp3",
            "path": "new_qari",
            "db": "new_qari",
            "databaseZipUrl": "https://cdn.example.com/db/new_qari.zip",
            "sortOrder": 0
          },
          {
            "id": 100,
            "enabled": true,
            "targets": ["video"],
            "names": { "en": "Video Only Sheikh" },
            "urlPattern": "https://cdn.example.com/video_only/%03d.mp3",
            "path": "video_only",
            "db": "video_only"
          }
        ]
      }
    """.trimIndent()

    val snapshot = DynamicQariCatalog.parseCatalogJson(raw)
    assertThat(snapshot).isNotNull()

    val appMerged = DynamicQariCatalog.applyCatalogToBaseQaris(
      baseQaris = defaultQaris,
      snapshot = snapshot,
      target = DynamicQariCatalog.TARGET_APP,
      locale = Locale("ar")
    )

    // Added app-targeted qari id=99 sorted first via sortOrder=0, with Arabic name resolved
    assertThat(appMerged.first().id).isEqualTo(99)
    assertThat(appMerged.first().customName).isEqualTo("قارئ جديد")
    assertThat(appMerged.first().urlPattern()).isEqualTo("https://cdn.example.com/new_qari/%d.mp3")
    assertThat(appMerged.first().customDatabaseZipUrl)
      .isEqualTo("https://cdn.example.com/db/new_qari.zip")
    assertThat(appMerged.first().resolveDisplayName(context)).isEqualTo("قارئ جديد")

    // Qari id=2 disabled for "app" only, and video-only id=100 excluded from app list
    assertThat(appMerged.none { it.id == 2 }).isTrue()
    assertThat(appMerged.none { it.id == 100 }).isTrue()

    // Insecure http:// URL for id=5 was rejected so original https:// URL remained intact
    val maher = appMerged.first { it.id == 5 }
    assertThat(maher.url).startsWith("https://")

    // URL and databaseZipUrl overrides applied cleanly on id=7
    val yasser = appMerged.first { it.id == 7 }
    assertThat(yasser.urlPattern()).isEqualTo("https://cdn.example.com/yasser/%03d.mp3")
    assertThat(yasser.customDatabaseZipUrl).isEqualTo("https://cdn.example.com/db/yasser_custom.zip")

    // Video target still keeps id=2 (only disabled in app) and includes video-only id=100
    val videoMerged = DynamicQariCatalog.applyCatalogToBaseQaris(
      baseQaris = defaultQaris,
      snapshot = snapshot,
      target = DynamicQariCatalog.TARGET_VIDEO,
      locale = Locale.ENGLISH
    )
    assertThat(videoMerged.any { it.id == 2 }).isTrue()
    assertThat(videoMerged.any { it.id == 100 }).isTrue()
    assertThat(videoMerged.none { it.id == 99 }).isTrue()
  }

  @Test
  fun currentQariManager_honorsDynamicDefaultAndRecoversWhenSavedQariDisabled() = runBlocking {
    val qariUtil = QariUtil(pageProvider, context)
    val manager = CurrentQariManager(context, qariUtil)

    // Initially no saved preference -> uses compiled Madani default (9)
    assertThat(manager.currentQariId()).isEqualTo(9)

    val jsonChangingDefault = """
      {
        "version": 1,
        "defaultQariId": 10,
        "qaris": [
          {
            "id": 99,
            "enabled": true,
            "targets": ["app"],
            "names": { "en": "Dynamic App Qari" },
            "url": "https://cdn.example.com/dynamic/",
            "path": "dynamic_app",
            "db": "dynamic_app"
          }
        ]
      }
    """.trimIndent()

    val client1 = mockJsonClient(jsonChangingDefault)
    assertThat(
      DynamicQariCatalog.fetchAndCache(
        context = context,
        okHttpClient = client1,
        urlsOverride = listOf("https://example.com/data/api/qaris.json")
      )
    ).isTrue()

    // Unset user automatically switches to new remote default 10, and QariItem carries dynamic name/url
    assertThat(manager.currentQariId()).isEqualTo(10)
    assertThat(manager.flow().first().id).isEqualTo(10)
    val items = qariUtil.getQariList(context)
    val newItem: QariItem = items.first { it.id == 99 }
    assertThat(newItem.name).isEqualTo("Dynamic App Qari")
    assertThat(newItem.urlPattern).isEqualTo("https://cdn.example.com/dynamic/%03d.mp3")

    // User explicitly selects id=99 -> survives further remote default changes
    manager.setCurrentQari(99)
    assertThat(manager.currentQariId()).isEqualTo(99)

    // Later admin disables id=99 and changes defaultQariId to 8 -> user recovers cleanly to 8
    val jsonDisablingSaved = """
      {
        "version": 1,
        "defaultQariId": 8,
        "qaris": [
          {
            "id": 99,
            "enabled": false,
            "targets": ["app"]
          }
        ]
      }
    """.trimIndent()
    val client2 = mockJsonClient(jsonDisablingSaved)
    assertThat(
      DynamicQariCatalog.fetchAndCache(
        context = context,
        okHttpClient = client2,
        forceRefresh = true,
        urlsOverride = listOf("https://example.com/data/api/qaris.json")
      )
    ).isTrue()

    assertThat(qariUtil.getQariList().none { it.id == 99 }).isTrue()
    assertThat(manager.currentQariId()).isEqualTo(8)
    assertThat(manager.flow().first().id).isEqualTo(8)
  }

  @Test
  fun fetchAndCache_honorsCacheTtlAndForceRefresh() {
    val requests = AtomicInteger(0)
    val json = """{"version": 1, "cacheTtlHours": 2, "qaris": []}"""
    val client = OkHttpClient.Builder()
      .addInterceptor { chain ->
        requests.incrementAndGet()
        Response.Builder()
          .request(chain.request())
          .protocol(Protocol.HTTP_1_1)
          .code(200)
          .message("OK")
          .body(json.toResponseBody("application/json".toMediaType()))
          .build()
      }
      .build()

    val t0 = 1_700_000_000_000L
    assertThat(DynamicQariCatalog.shouldAutoFetch(context, nowMs = t0)).isTrue()

    assertThat(
      DynamicQariCatalog.fetchAndCache(
        context = context,
        okHttpClient = client,
        forceRefresh = false,
        nowMs = t0,
        urlsOverride = listOf("https://example.com/data/api/qaris.json")
      )
    ).isTrue()
    assertThat(requests.get()).isEqualTo(1)
    assertThat(DynamicQariCatalog.shouldAutoFetch(context, nowMs = t0 + 1_000L)).isFalse()

    // Within 2h TTL -> skips network when forceRefresh = false
    val beforeExpiryMs = t0 + 2L * 3_600_000L - 1L
    assertThat(
      DynamicQariCatalog.fetchAndCache(
        context = context,
        okHttpClient = client,
        forceRefresh = false,
        nowMs = beforeExpiryMs,
        urlsOverride = listOf("https://example.com/data/api/qaris.json")
      )
    ).isFalse()
    assertThat(requests.get()).isEqualTo(1)

    // After 2h TTL -> refreshes automatically
    val afterExpiryMs = t0 + 2L * 3_600_000L + 1L
    assertThat(
      DynamicQariCatalog.fetchAndCache(
        context = context,
        okHttpClient = client,
        forceRefresh = false,
        nowMs = afterExpiryMs,
        urlsOverride = listOf("https://example.com/data/api/qaris.json")
      )
    ).isTrue()
    assertThat(requests.get()).isEqualTo(2)

    // Manual forceRefresh bypasses cooldown immediately
    assertThat(
      DynamicQariCatalog.fetchAndCache(
        context = context,
        okHttpClient = client,
        forceRefresh = true,
        nowMs = afterExpiryMs + 1L,
        urlsOverride = listOf("https://example.com/data/api/qaris.json")
      )
    ).isTrue()
    assertThat(requests.get()).isEqualTo(3)

    // Bounds clamping: < 1h clamps to 1h, > 168h clamps to 168h
    val minSnapshot = DynamicQariCatalog.parseCatalogJson("""{"version":1,"cacheTtlHours":0,"qaris":[]}""")
    val maxSnapshot = DynamicQariCatalog.parseCatalogJson("""{"version":1,"cacheTtlHours":999,"qaris":[]}""")
    assertThat(DynamicQariCatalog.effectiveRefreshIntervalMs(minSnapshot)).isEqualTo(1L * 3_600_000L)
    assertThat(DynamicQariCatalog.effectiveRefreshIntervalMs(maxSnapshot)).isEqualTo(168L * 3_600_000L)
  }

  @Test
  fun applyCatalogToBaseQaris_supportsReplaceBaseListWithOfflineFallback() {
    val rawReplace = """
      {
        "version": 1,
        "replaceBaseList": true,
        "qaris": [
          {
            "id": 7,
            "targets": ["app"]
          },
          {
            "id": 5,
            "enabled": false,
            "targets": ["app"]
          },
          {
            "id": 99,
            "enabled": true,
            "targets": ["app"],
            "names": {"en": "Only New Sheikh"},
            "urlPattern": "https://cdn.example.com/new/%03d.mp3",
            "path": "new",
            "db": "new"
          }
        ]
      }
    """.trimIndent()

    val replaceSnapshot = DynamicQariCatalog.parseCatalogJson(rawReplace)
    assertThat(replaceSnapshot?.replaceBaseList).isTrue()

    val appReplaced = DynamicQariCatalog.applyCatalogToBaseQaris(
      baseQaris = defaultQaris,
      snapshot = replaceSnapshot,
      target = DynamicQariCatalog.TARGET_APP
    )
    assertThat(appReplaced.map { it.id }).containsExactly(7, 99).inOrder()
    // Omitted "names" preserves compiled readers.xml nameResource and multi-language localization.
    val builtin7 = appReplaced.first { it.id == 7 }
    assertThat(builtin7.customName).isNull()
    assertThat(builtin7.nameResource).isNotEqualTo(0)
    // Added reciter uses customName.
    assertThat(appReplaced.first { it.id == 99 }.customName).isEqualTo("Only New Sheikh")

    // Target with no matching entries in JSON falls back safely to compiled baseQaris.
    val videoFallback = DynamicQariCatalog.applyCatalogToBaseQaris(
      baseQaris = defaultQaris,
      snapshot = replaceSnapshot,
      target = DynamicQariCatalog.TARGET_VIDEO
    )
    assertThat(videoFallback.size).isEqualTo(defaultQaris.size)

    // Target whose matching entries are all disabled also falls back safely to compiled baseQaris.
    val allDisabled = DynamicQariCatalog.parseCatalogJson(
      """{"version":1,"replaceBaseList":true,"qaris":[{"id":5,"enabled":false,"targets":["app"]}]}"""
    )
    val appFallback = DynamicQariCatalog.applyCatalogToBaseQaris(
      baseQaris = defaultQaris,
      snapshot = allDisabled,
      target = DynamicQariCatalog.TARGET_APP
    )
    assertThat(appFallback.size).isEqualTo(defaultQaris.size)
  }

  private fun mockJsonClient(jsonBody: String): OkHttpClient {
    return OkHttpClient.Builder()
      .addInterceptor { chain ->
        Response.Builder()
          .request(chain.request())
          .protocol(Protocol.HTTP_1_1)
          .code(200)
          .message("OK")
          .body(jsonBody.toResponseBody("application/json".toMediaType()))
          .build()
      }
      .build()
  }
}
