package com.quran.labs.androidquran.presenter.translation

import android.content.Context
import android.util.Pair
import com.quran.labs.androidquran.BuildConfig
import com.quran.labs.androidquran.dao.translation.Translation
import com.quran.labs.androidquran.dao.translation.TranslationItem
import com.quran.labs.androidquran.dao.translation.TranslationList
import com.quran.labs.androidquran.data.Constants
import com.quran.labs.androidquran.database.DatabaseHandler.Companion.getDatabaseHandler
import com.quran.labs.androidquran.database.TranslationsDBAdapter
import com.quran.labs.androidquran.util.QuranFileUtils
import com.quran.labs.androidquran.util.QuranSettings
import com.quran.mobile.di.qualifier.ApplicationContext
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okio.buffer
import okio.sink
import okio.source
import timber.log.Timber
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
open class TranslationManagerPresenter @Inject internal constructor(
  @ApplicationContext private val appContext: Context,
  private val okHttpClient: OkHttpClient,
  private val quranSettings: QuranSettings,
  private val translationsDBAdapter: TranslationsDBAdapter,
  private val quranFileUtils: QuranFileUtils
) {
  internal var host: String = Constants.HOST

  private val scope = MainScope()

  private val moshiTranslationListAdapter by lazy {
    val moshi = Moshi.Builder().build()
    moshi.adapter(TranslationList::class.java)
  }

  internal fun translationRefreshIntervalMs(): Long {
    val rawHours = quranSettings.translationCacheTtlHours
    val hours = (if (rawHours > 0) rawHours else Constants.DEFAULT_TRANSLATION_CACHE_TTL_HOURS)
      .coerceIn(Constants.MIN_API_CACHE_TTL_HOURS, Constants.MAX_TRANSLATION_CACHE_TTL_HOURS)
    return hours * 3_600_000L
  }

  fun checkForUpdates() {
    val isCacheStale = System.currentTimeMillis() -
        quranSettings.lastUpdatedTranslationDate > translationRefreshIntervalMs()
    if (isCacheStale) {
      getTranslations(true)
        .catch { Timber.e(it) }
        .launchIn(scope)
    }
  }

  fun getTranslations(forceDownload: Boolean): Flow<List<TranslationItem>> {
    val isCacheStale = System.currentTimeMillis() -
        quranSettings.lastUpdatedTranslationDate > translationRefreshIntervalMs()
    val flow = if (forceDownload) {
      remoteTranslationList()
    } else {
      val flow = merge(cachedTranslationList(), remoteTranslationList())
      if (isCacheStale) {
        flow
      } else {
        flow.take(1)
      }
    }

    return flow
      .map { mergeWithServerTranslations(it.translations) }
      .onEach { translations ->
        val updatedTranslations = translations.any { it.needsUpgrade() }
        quranSettings.setHaveUpdatedTranslations(updatedTranslations)
      }
  }

  suspend fun updateItem(item: TranslationItem) {
    withContext(Dispatchers.IO) {
      // for upgrades, remove the old file to stop the tafseer from showing up
      // twice. this happens because old and new tafaseer (ex ibn kathir) have
      // different ids when they target different schema versions, and so the
      // old file needs to be removed from the database explicitly
      val (_, minimumVersion, _, _, _, fileName) = item.translation
      if (minimumVersion >= 5) {
        translationsDBAdapter.deleteTranslationByFileName(fileName)
      }
      translationsDBAdapter.writeTranslationUpdates(listOf(item))
    }
  }

  suspend fun updateItemOrdering(items: List<TranslationItem>) {
    withContext(Dispatchers.IO) {
      translationsDBAdapter.writeTranslationUpdates(items)
    }
  }

  internal fun cachedTranslationList(): Flow<TranslationList> {
    return flow {
      try {
        val cachedFile = cachedFile
        if (cachedFile.exists()) {
          val list = moshiTranslationListAdapter.fromJson(cachedFile.source().buffer())
          if (list != null && list.translations.isNotEmpty()) {
            emit(list)
          }
        }
      } catch (e: Exception) {
        Timber.e(e)
      }
    }
    .flowOn(Dispatchers.IO)
  }

  internal fun remoteTranslationList(): Flow<TranslationList> {
    return flow {
      val endpoints = if (BuildConfig.DEBUG) {
        listOf(WEB_SERVICE_ENDPOINT_TEST, WEB_SERVICE_ENDPOINT)
      } else {
        listOf(WEB_SERVICE_ENDPOINT)
      }
      var lastError: IOException? = null
      for ((index, endpoint) in endpoints.withIndex()) {
        val url = host + endpoint
        val request: Request = Request.Builder().url(url).build()
        val hasFallback = index < endpoints.lastIndex
        try {
          okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
              val isMissingTestEndpoint = hasFallback && (response.code == 404 || response.code == 403)
              val message = "HTTP ${response.code} fetching $endpoint"
              if (isMissingTestEndpoint) {
                lastError = IOException(message)
                return@use
              }
              throw NonRetryableHttpException(message)
            }
            val responseBody = response.body
            val result = responseBody?.source()?.let { moshiTranslationListAdapter.fromJson(it) }
            if (result != null && result.translations.isNotEmpty()) {
              emit(result)
              return@flow
            }
            lastError = IOException("Empty translation list from $endpoint")
            if (!hasFallback) {
              throw lastError!!
            }
          }
        } catch (nonRetryable: NonRetryableHttpException) {
          throw nonRetryable
        } catch (ioe: IOException) {
          lastError = ioe
          if (!hasFallback) throw ioe
        }
      }
      throw lastError ?: IOException("Failed to fetch translation list")
    }
      .onEach { list -> writeTranslationList(list) }
      .flowOn(Dispatchers.IO)
  }

  open fun writeTranslationList(list: TranslationList) {
    val cacheFile = cachedFile
    try {
      val directory = cacheFile.getParentFile()
      val directoryExists = directory != null && (directory.mkdirs() || directory.isDirectory())
      if (directoryExists) {
        if (cacheFile.exists()) {
          cacheFile.delete()
        }
        val sink = cacheFile.sink().buffer()
        moshiTranslationListAdapter.toJson(sink, list)
        sink.close()
        val ttlHours = (list.cacheTtlHours ?: Constants.DEFAULT_TRANSLATION_CACHE_TTL_HOURS)
          .coerceIn(Constants.MIN_API_CACHE_TTL_HOURS, Constants.MAX_TRANSLATION_CACHE_TTL_HOURS)
        quranSettings.translationCacheTtlHours = ttlHours
        quranSettings.lastUpdatedTranslationDate = System.currentTimeMillis()
      }
    } catch (e: Exception) {
      cacheFile.delete()
      Timber.e(e)
    }
  }

  internal open val cachedFile: File
    get() {
      val dir = quranFileUtils.getQuranDatabaseDirectory()
      return File(dir, CACHED_RESPONSE_FILE_NAME)
    }

  internal open suspend fun mergeWithServerTranslations(serverTranslations: List<Translation>): List<TranslationItem> {
    val combinedServerTranslations =
      if (serverTranslations.any { it.fileName == ENGLISH_SAHIH_FILENAME }) {
        serverTranslations
      } else {
        serverTranslations + ENGLISH_SAHIH_TRANSLATION
      }
    val localTranslations = translationsDBAdapter.translationsHash()
    val databaseDir = quranFileUtils.getQuranDatabaseDirectory()
    val updates: MutableList<TranslationItem> = ArrayList()

    val results = combinedServerTranslations.mapIndexed { _, translation ->
      val local = localTranslations[translation.id]
      val dbFile = File(databaseDir, translation.fileName)
      val translationExists = dbFile.exists()
      var override: TranslationItem? = null

      val item: TranslationItem
      if (translationExists) {
        if (local == null) {
          // text version, schema version
          val versions = getVersionFromDatabase(translation.fileName)
          item = TranslationItem(translation, versions.first)
          if (versions.second != translation.minimumVersion) {
            // schema change, write downloaded schema version to the db and return server item
            override = TranslationItem(translation.withSchema(versions.second), versions.first)
          }
        } else {
          item = TranslationItem(translation, local.version, local.displayOrder)
        }
      } else {
        item = TranslationItem(translation)
      }

      val exists = if (translationExists && !item.exists()) {
        // delete the file, it has been corrupted
        dbFile.delete()
        false
      } else {
        translationExists
      }

      if (local == null && exists || local != null && !exists) {
        if (override != null && item.translation.minimumVersion >= 5) {
          // certain schema changes, especially those going to v5, keep the same filename while
          // changing the database entry id. this could cause duplicate entries in the database.
          // work around it by removing the existing entries before doing the updates.
          translationsDBAdapter.deleteTranslationByFileName(override.translation.fileName)
        }
        updates.add(override ?: item)
      } else if (local != null && local.languageCode == null) {
        // older items don't have a language code
        updates.add(item)
      }
      item
    }

    if (updates.isNotEmpty()) {
      translationsDBAdapter.writeTranslationUpdates(updates)
    }
    return results
  }

  private fun getVersionFromDatabase(filename: String): Pair<Int, Int> {
    try {
      val handler = getDatabaseHandler(appContext, filename, quranFileUtils)
      if (handler.validDatabase()) {
        return Pair(handler.getTextVersion(), handler.getSchemaVersion())
      }
    } catch (e: Exception) {
      Timber.d(e, "exception opening database: %s", filename)
    }
    return Pair(0, 0)
  }

  private class NonRetryableHttpException(message: String) : IOException(message)

  companion object {
    /*KQACR5*/
    private const val WEB_SERVICE_ENDPOINT = "data/api/translations.json"
    private const val WEB_SERVICE_ENDPOINT_TEST = "data/api-test/translations.json"
    private const val CACHED_RESPONSE_FILE_NAME = "translations.v6.cache"
    private const val ENGLISH_SAHIH_FILENAME = "quran.ensi.db"

    private val ENGLISH_SAHIH_TRANSLATION = Translation(
      id = 2,
      minimumVersion = 5,
      currentVersion = 6,
      displayName = "English Translation (Sahih International)",
      downloadType = "translation",
      fileName = ENGLISH_SAHIH_FILENAME,
      fileUrl = "${Constants.HOST}data/databases/quran.ensi.db.zip",
      saveTo = "databases",
      languageCode = "en",
      translator = "Sahih International"
    )
  }
}
