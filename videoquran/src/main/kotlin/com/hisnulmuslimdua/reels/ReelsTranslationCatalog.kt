package com.hisnulmuslimdua.reels

import android.content.Context
import android.database.DefaultDatabaseErrorHandler
import android.database.sqlite.SQLiteDatabase
import com.quran.mobile.translation.model.LocalTranslation
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import timber.log.Timber
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.zip.ZipInputStream

data class ReelsTranslationItem(
  val id: Int,
  val displayName: String,
  val translator: String,
  val languageCode: String,
  val languageNative: String,
  val languageEnglish: String,
  val fileUrl: String,
  val fileName: String,
  val currentVersion: Int,
  val minimumVersion: Int = 5,
  val bundled: Boolean = false
) {
  fun toLocalTranslation(displayOrder: Int): LocalTranslation {
    return LocalTranslation(
      id = id.toLong(),
      filename = fileName,
      name = displayName,
      translator = translator,
      translatorForeign = translator,
      url = fileUrl,
      languageCode = languageCode,
      version = currentVersion,
      minimumVersion = minimumVersion,
      displayOrder = displayOrder
    )
  }
}

object ReelsTranslationCatalog {
  const val BUNDLED_ENGLISH_DB = "quran.ensi.db"

  private const val MAX_ZIP_DECOMPRESSED_BYTES = 50L * 1024L * 1024L
  private val SAFE_DB_FILENAME_REGEX = Regex("^[A-Za-z0-9._-]+\\.db$")

  private const val CDN_RELEASE_CATALOG_URL =
    "https://quran-files.hisnulmuslimdua.com/data/api/translations_reels.json"
  private const val CDN_TEST_CATALOG_URL =
    "https://quran-files.hisnulmuslimdua.com/data/api-test/translations_reels.json"
  private const val CACHE_FILE_NAME = "translations_reels_cache.json"

  internal fun isSafeDatabaseFileName(fileName: String): Boolean {
    val clean = fileName.trim()
    return clean.isNotEmpty() && ".." !in clean && SAFE_DB_FILENAME_REGEX.matches(clean)
  }

  fun getDatabasesDir(context: Context): File =
    File(context.noBackupFilesDir, "databases").apply { mkdirs() }

  fun getDatabaseFile(context: Context, fileName: String): File {
    require(isSafeDatabaseFileName(fileName)) { "Unsafe database fileName: $fileName" }
    return File(getDatabasesDir(context), fileName)
  }

  fun ensureBundledTranslationExtracted(context: Context): File {
    val file = ReelsQuranRepository.ensureDatabaseAssetExtracted(context, BUNDLED_ENGLISH_DB)
    if (file.exists() && file.length() > 0L &&
      ReelsPreferences.getInstalledTranslationVersion(context, BUNDLED_ENGLISH_DB) <= 0
    ) {
      val bundledDefaultVersion = defaultCatalog()
        .firstOrNull { it.fileName == BUNDLED_ENGLISH_DB }
        ?.currentVersion ?: 5
      val dbVer = readDatabaseVersion(file).takeIf { it > 0 } ?: bundledDefaultVersion
      ReelsPreferences.setInstalledTranslationVersion(context, BUNDLED_ENGLISH_DB, dbVer)
    }
    return file
  }

  fun isTranslationInstalled(context: Context, fileName: String): Boolean {
    if (!isSafeDatabaseFileName(fileName)) return false
    if (fileName == BUNDLED_ENGLISH_DB) {
      return ensureBundledTranslationExtracted(context).let { it.exists() && it.length() > 0L }
    }
    val file = getDatabaseFile(context, fileName)
    return file.exists() && file.length() > 0L
  }

  internal fun readDatabaseVersion(dbFile: File): Int {
    if (!dbFile.exists() || !dbFile.isFile || dbFile.length() == 0L) return 0
    return try {
      SQLiteDatabase.openDatabase(
        dbFile.absolutePath,
        null,
        SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
        DefaultDatabaseErrorHandler()
      ).use { db ->
        db.rawQuery("SELECT value FROM properties WHERE property = 'version' LIMIT 1", null)
          .use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0)?.trim()?.toIntOrNull() ?: 0 else 0
          }
      }
    } catch (_: Exception) {
      0
    }
  }

  fun getInstalledTranslationVersion(context: Context, fileName: String): Int {
    if (!isTranslationInstalled(context, fileName)) return 0
    val prefVersion = ReelsPreferences.getInstalledTranslationVersion(context, fileName)
    val dbVersion = readDatabaseVersion(getDatabaseFile(context, fileName))
    return maxOf(prefVersion, dbVersion)
  }

  fun hasTranslationUpdate(context: Context, item: ReelsTranslationItem): Boolean {
    if (item.currentVersion <= 0 || !isTranslationInstalled(context, item.fileName)) return false
    val installedVer = getInstalledTranslationVersion(context, item.fileName)
    if (installedVer <= 0) return false
    return item.currentVersion > installedVer
  }

  fun deleteDownloadedTranslation(context: Context, item: ReelsTranslationItem): Boolean {
    if (item.bundled || item.fileName == BUNDLED_ENGLISH_DB || !isSafeDatabaseFileName(item.fileName)) {
      return false
    }
    val file = getDatabaseFile(context, item.fileName)
    val deleted = if (file.exists()) file.delete() else false
    ReelsPreferences.clearInstalledTranslationVersion(context, item.fileName)
    val active = ReelsPreferences.getActiveTranslationFileNames(context).filterNot { it == item.fileName }
    if (active.isEmpty()) {
      ensureBundledTranslationExtracted(context)
      ReelsPreferences.setActiveTranslationFileNames(context, listOf(BUNDLED_ENGLISH_DB))
      ReelsPreferences.setSelectedLanguageCode(context, "en")
    } else {
      ReelsPreferences.setActiveTranslationFileNames(context, active)
    }
    return deleted
  }

  private fun loadCachedOnly(context: Context): List<ReelsTranslationItem>? {
    val cacheFile = File(context.filesDir, CACHE_FILE_NAME)
    if (cacheFile.exists() && cacheFile.length() > 0L) {
      try {
        val parsed = parseCatalogJson(cacheFile.readText())
        if (parsed.isNotEmpty()) return parsed
      } catch (e: Exception) {
        Timber.w(e, "Failed to read cached translation catalog")
      }
    }
    return null
  }

  fun loadCachedOrDefaultCatalog(context: Context): List<ReelsTranslationItem> {
    return loadCachedOnly(context) ?: defaultCatalog()
  }

  fun fetchAndCacheCatalog(
    context: Context,
    okHttpClient: OkHttpClient,
    forceRefresh: Boolean = false,
    nowMs: Long = System.currentTimeMillis(),
    urlsOverride: List<String>? = null
  ): List<ReelsTranslationItem> {
    if (!forceRefresh) {
      val cached = loadCachedOnly(context)
      if (cached != null && !ReelsApiCachePolicy.shouldFetch(
          context = context,
          apiKey = ReelsApiCachePolicy.KEY_TRANSLATIONS,
          forceRefresh = false,
          nowMs = nowMs
        )
      ) {
        return cached
      }
    }

    val urls = urlsOverride ?: if (BuildConfig.DEBUG) {
      listOf(CDN_TEST_CATALOG_URL, CDN_RELEASE_CATALOG_URL)
    } else {
      listOf(CDN_RELEASE_CATALOG_URL)
    }

    for (url in urls) {
      try {
        val request = Request.Builder().url(url).build()
        okHttpClient.newCall(request).execute().use { response ->
          if (response.isSuccessful) {
            val body = response.body?.string().orEmpty()
            val parsed = parseCatalogJson(body)
            if (parsed.isNotEmpty()) {
              writeCacheAtomically(File(context.filesDir, CACHE_FILE_NAME), body)
              val ttlHours = runCatching {
                ReelsApiCachePolicy.parseCacheTtlHours(JSONObject(body))
              }.getOrNull()
              ReelsApiCachePolicy.recordFetch(
                context = context,
                apiKey = ReelsApiCachePolicy.KEY_TRANSLATIONS,
                cacheTtlHours = ttlHours,
                nowMs = nowMs
              )
              return parsed
            }
          }
        }
      } catch (e: Exception) {
        Timber.w(e, "Failed fetching catalog from %s", url)
      }
    }
    return loadCachedOrDefaultCatalog(context)
  }

  fun downloadAndInstallTranslation(
    context: Context,
    okHttpClient: OkHttpClient,
    item: ReelsTranslationItem,
    forceReplace: Boolean = false,
    onProgress: (Float) -> Unit = {}
  ): Result<File> {
    if (!isSafeDatabaseFileName(item.fileName)) {
      return Result.failure(SecurityException("Unsafe translation fileName: ${item.fileName}"))
    }
    if (!item.fileUrl.startsWith("https://")) {
      return Result.failure(SecurityException("Insecure translation URL: ${item.fileUrl}"))
    }
    val updatePending = hasTranslationUpdate(context, item)
    if (item.bundled && item.fileName == BUNDLED_ENGLISH_DB && !forceReplace && !updatePending) {
      onProgress(1f)
      return Result.success(ensureBundledTranslationExtracted(context))
    }

    val dbDir = getDatabasesDir(context)
    val existing = File(dbDir, item.fileName)
    if (!forceReplace && !updatePending &&
      existing.exists() && existing.length() > 0L && hasValidVersesTable(existing)
    ) {
      if (ReelsPreferences.getInstalledTranslationVersion(context, item.fileName) <= 0 && item.currentVersion > 0) {
        val dbVer = readDatabaseVersion(existing).takeIf { it > 0 } ?: item.currentVersion
        ReelsPreferences.setInstalledTranslationVersion(context, item.fileName, dbVer)
      }
      onProgress(1f)
      return Result.success(existing)
    }

    val zipTmp = File(dbDir, "${item.fileName}.zip.tmp")
    return try {
      onProgress(0.05f)
      val request = Request.Builder().url(item.fileUrl).build()
      okHttpClient.newCall(request).execute().use { response ->
        if (!response.isSuccessful) {
          throw IOException("HTTP ${response.code} downloading ${item.fileName}")
        }
        val body = response.body ?: throw IOException("Empty response body for ${item.fileName}")
        val totalBytes = body.contentLength()
        body.byteStream().use { input ->
          FileOutputStream(zipTmp).use { output ->
            val buffer = ByteArray(16 * 1024)
            var downloaded = 0L
            while (true) {
              val read = input.read(buffer)
              if (read <= 0) break
              output.write(buffer, 0, read)
              downloaded += read
              if (totalBytes > 0L) {
                val fraction = (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                onProgress(0.05f + fraction * 0.8f)
              }
            }
          }
        }
      }

      onProgress(0.9f)
      val installed = extractAndVerifyTranslationZip(zipTmp, dbDir, item.fileName)
      val recordedVersion = maxOf(item.currentVersion, readDatabaseVersion(installed))
      if (recordedVersion > 0) {
        ReelsPreferences.setInstalledTranslationVersion(context, item.fileName, recordedVersion)
      }
      onProgress(1f)
      Result.success(installed)
    } catch (e: Exception) {
      Timber.w(e, "Failed to install translation %s", item.fileName)
      Result.failure(e)
    } finally {
      zipTmp.delete()
    }
  }

  fun updateAllOutdatedTranslations(
    context: Context,
    okHttpClient: OkHttpClient,
    catalog: List<ReelsTranslationItem>
  ): Int {
    val outdated = catalog.filter { hasTranslationUpdate(context, it) }
    var updated = 0
    for (item in outdated) {
      val result = downloadAndInstallTranslation(
        context = context,
        okHttpClient = okHttpClient,
        item = item,
        forceReplace = true
      )
      if (result.isSuccess) {
        updated++
      }
    }
    return updated
  }

  internal fun extractAndVerifyTranslationZip(
    zipFile: File,
    destinationDir: File,
    expectedFileName: String
  ): File {
    if (!isSafeDatabaseFileName(expectedFileName)) {
      throw SecurityException("Unsafe target filename: $expectedFileName")
    }
    destinationDir.mkdirs()
    val canonicalDestPrefix = destinationDir.canonicalPath + File.separator
    val targetFile = File(destinationDir, expectedFileName)
    if (!targetFile.canonicalPath.startsWith(canonicalDestPrefix)) {
      throw SecurityException("Unsafe target path outside destination: $expectedFileName")
    }
    val tmpDbFile = File.createTempFile("$expectedFileName.", ".tmp", destinationDir)

    var extracted = false
    try {
      ZipInputStream(FileInputStream(zipFile).buffered()).use { zis ->
        while (true) {
          val entry = zis.nextEntry ?: break
          val entryName = entry.name
          if (entry.isDirectory || entryName.startsWith("__MACOSX") || !entryName.endsWith(".db")) {
            runCatching { zis.closeEntry() }
            continue
          }
          val entryTarget = File(destinationDir, entryName)
          if (entryName.contains("..") || !entryTarget.canonicalPath.startsWith(canonicalDestPrefix)) {
            throw SecurityException("Unsafe zip entry outside destination: $entryName")
          }

          val isPreferredMatch = entryTarget.name == expectedFileName || !extracted
          if (isPreferredMatch) {
            var totalDecompressed = 0L
            FileOutputStream(tmpDbFile).use { out ->
              val buffer = ByteArray(16 * 1024)
              while (true) {
                val read = zis.read(buffer)
                if (read <= 0) break
                totalDecompressed += read
                if (totalDecompressed > MAX_ZIP_DECOMPRESSED_BYTES) {
                  throw IOException("Archive exceeded maximum decompressed size for $expectedFileName")
                }
                out.write(buffer, 0, read)
              }
            }
            extracted = true
          }
          runCatching { zis.closeEntry() }
          if (extracted && entryTarget.name == expectedFileName) break
        }
      }

      if (!extracted || !tmpDbFile.exists() || tmpDbFile.length() == 0L) {
        throw IOException("Archive did not contain a valid .db file for $expectedFileName")
      }
      if (!hasValidVersesTable(tmpDbFile)) {
        throw IOException("Downloaded database missing valid verses rows: $expectedFileName")
      }
      if (!tmpDbFile.renameTo(targetFile)) {
        if (targetFile.exists()) {
          targetFile.delete()
        }
        if (!tmpDbFile.renameTo(targetFile)) {
          tmpDbFile.copyTo(targetFile, overwrite = true)
        }
      }
      return targetFile
    } finally {
      tmpDbFile.delete()
    }
  }

  private fun writeCacheAtomically(targetFile: File, content: String) {
    targetFile.parentFile?.mkdirs()
    val tempFile = File.createTempFile("${targetFile.name}.", ".tmp", targetFile.parentFile)
    try {
      tempFile.writeText(content)
      if (!tempFile.renameTo(targetFile)) {
        targetFile.writeText(content)
      }
    } finally {
      tempFile.delete()
    }
  }

  internal fun hasValidVersesTable(dbFile: File): Boolean {
    return try {
      SQLiteDatabase.openDatabase(
        dbFile.absolutePath,
        null,
        SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
        DefaultDatabaseErrorHandler()
      ).use { db ->
        db.rawQuery("SELECT sura, ayah, text FROM verses LIMIT 1", null).use { cursor ->
          cursor.moveToFirst() && !cursor.getString(2).isNullOrBlank()
        }
      }
    } catch (_: Exception) {
      false
    }
  }

  fun parseCatalogJson(jsonString: String): List<ReelsTranslationItem> {
    if (jsonString.isBlank()) return emptyList()
    val root = JSONObject(jsonString)
    val data = root.optJSONArray("data") ?: return emptyList()
    val items = ArrayList<ReelsTranslationItem>(data.length())
    for (i in 0 until data.length()) {
      val obj = data.optJSONObject(i) ?: continue
      val fileName = obj.optString("fileName").trim()
      val fileUrl = obj.optString("fileUrl").trim()
      if (!isSafeDatabaseFileName(fileName) || !fileUrl.startsWith("https://")) continue
      items.add(
        ReelsTranslationItem(
          id = obj.optInt("id", i + 1),
          displayName = obj.optString("displayName", fileName),
          translator = obj.optString("translator"),
          languageCode = obj.optString("languageCode", "en"),
          languageNative = obj.optString("languageNative", obj.optString("languageCode", "")),
          languageEnglish = obj.optString("languageEnglish", obj.optString("languageCode", "")),
          fileUrl = fileUrl,
          fileName = fileName,
          currentVersion = obj.optInt("currentVersion", 1),
          minimumVersion = obj.optInt("minimumVersion", 5),
          bundled = obj.optBoolean("bundled", fileName == BUNDLED_ENGLISH_DB)
        )
      )
    }
    return items
  }

  fun defaultCatalog(): List<ReelsTranslationItem> = listOf(
    ReelsTranslationItem(
      id = 2,
      displayName = "English (Sahih International)",
      translator = "Sahih International",
      languageCode = "en",
      languageNative = "English",
      languageEnglish = "English",
      fileUrl = "https://quran-files.hisnulmuslimdua.com/data/databases/quran.ensi.db.zip",
      fileName = BUNDLED_ENGLISH_DB,
      currentVersion = 6,
      minimumVersion = 5,
      bundled = true
    ),
    ReelsTranslationItem(
      id = 3,
      displayName = "اردو (مولانا محمد جوناگڑھی)",
      translator = "مولانا محمد جوناگڑھی",
      languageCode = "ur",
      languageNative = "اردو",
      languageEnglish = "Urdu",
      fileUrl = "https://quran-files.hisnulmuslimdua.com/data/databases/quran.ur.junagarhi.db.zip",
      fileName = "quran.ur.junagarhi.db",
      currentVersion = 1,
      minimumVersion = 5,
      bundled = false
    ),
    ReelsTranslationItem(
      id = 4,
      displayName = "മലയാളം (അബ്ദുൽ ഹമീദ് & കുഞ്ഞി മുഹമ്മദ്)",
      translator = "ചെറിയമുണ്ടം അബ്ദുൽ ഹമീദ് & കുഞ്ഞി മുഹമ്മദ്",
      languageCode = "ml",
      languageNative = "മലയാളം",
      languageEnglish = "Malayalam",
      fileUrl = "https://quran-files.hisnulmuslimdua.com/data/databases/quran.ml.kunhi.db.zip",
      fileName = "quran.ml.kunhi.db",
      currentVersion = 1,
      minimumVersion = 5,
      bundled = false
    ),
    ReelsTranslationItem(
      id = 5,
      displayName = "தமிழ் (உமர் ஷரீஃப்)",
      translator = "உமர் ஷரீஃப்",
      languageCode = "ta",
      languageNative = "தமிழ்",
      languageEnglish = "Tamil",
      fileUrl = "https://quran-files.hisnulmuslimdua.com/data/databases/quran.ta.omar.db.zip",
      fileName = "quran.ta.omar.db",
      currentVersion = 1,
      minimumVersion = 5,
      bundled = false
    ),
    ReelsTranslationItem(
      id = 6,
      displayName = "हिन्दी (मौलाना अज़ीज़ुल हक़ अल-उमरी)",
      translator = "मौलाना अज़ीज़ुल हक़ अल-उमरी",
      languageCode = "hi",
      languageNative = "हिन्दी",
      languageEnglish = "Hindi",
      fileUrl = "https://quran-files.hisnulmuslimdua.com/data/databases/quran.hi.omari.db.zip",
      fileName = "quran.hi.omari.db",
      currentVersion = 1,
      minimumVersion = 5,
      bundled = false
    ),
    ReelsTranslationItem(
      id = 1,
      displayName = "ಕನ್ನಡ (ಹಂಝಾ ಪುತ್ತೂರು - ಕಿಂಗ್ ಫಹದ್ ಕಾಂಪ್ಲೆಕ್ಸ್)",
      translator = "ಹಂಝಾ ಪುತ್ತೂರು",
      languageCode = "kn",
      languageNative = "ಕನ್ನಡ",
      languageEnglish = "Kannada",
      fileUrl = "https://quran-files.hisnulmuslimdua.com/data/databases/quran.kannada.hamzah.db.zip",
      fileName = "quran.kannada.hamzah.db",
      currentVersion = 15,
      minimumVersion = 5,
      bundled = false
    ),
    ReelsTranslationItem(
      id = 7,
      displayName = "বাংলা (তাইসিরুল কুরআন)",
      translator = "তাইসিরুল কুরআন",
      languageCode = "bn",
      languageNative = "বাংলা",
      languageEnglish = "Bengali",
      fileUrl = "https://quran-files.hisnulmuslimdua.com/data/databases/quran.bn.taisirul.db.zip",
      fileName = "quran.bn.taisirul.db",
      currentVersion = 1,
      minimumVersion = 5,
      bundled = false
    ),
    ReelsTranslationItem(
      id = 8,
      displayName = "Bahasa Indonesia (King Fahd Complex)",
      translator = "King Fahd Complex (Madinah)",
      languageCode = "id",
      languageNative = "Bahasa Indonesia",
      languageEnglish = "Indonesian",
      fileUrl = "https://quran-files.hisnulmuslimdua.com/data/databases/quran.id.kingfahd.db.zip",
      fileName = "quran.id.kingfahd.db",
      currentVersion = 1,
      minimumVersion = 5,
      bundled = false
    ),
    ReelsTranslationItem(
      id = 9,
      displayName = "Türkçe (Rowwad Translation)",
      translator = "Rowwad Translation Center",
      languageCode = "tr",
      languageNative = "Türkçe",
      languageEnglish = "Turkish",
      fileUrl = "https://quran-files.hisnulmuslimdua.com/data/databases/quran.tr.rwwad.db.zip",
      fileName = "quran.tr.rwwad.db",
      currentVersion = 1,
      minimumVersion = 5,
      bundled = false
    )
  )
}
