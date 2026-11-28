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

  private const val CDN_RELEASE_CATALOG_URL =
    "https://quran-files.hisnulmuslimdua.com/data/api/translations_reels.json"
  private const val CDN_TEST_CATALOG_URL =
    "https://quran-files.hisnulmuslimdua.com/data/api-test/translations_reels.json"
  private const val CACHE_FILE_NAME = "translations_reels_cache.json"

  fun getDatabasesDir(context: Context): File =
    File(context.noBackupFilesDir, "databases").apply { mkdirs() }

  fun getDatabaseFile(context: Context, fileName: String): File =
    File(getDatabasesDir(context), fileName)

  fun ensureBundledTranslationExtracted(context: Context): File {
    return ReelsQuranRepository.ensureDatabaseAssetExtracted(context, BUNDLED_ENGLISH_DB)
  }

  fun isTranslationInstalled(context: Context, fileName: String): Boolean {
    if (fileName == BUNDLED_ENGLISH_DB) {
      return ensureBundledTranslationExtracted(context).let { it.exists() && it.length() > 0L }
    }
    val file = getDatabaseFile(context, fileName)
    return file.exists() && file.length() > 0L
  }

  fun deleteDownloadedTranslation(context: Context, item: ReelsTranslationItem): Boolean {
    if (item.bundled || item.fileName == BUNDLED_ENGLISH_DB) return false
    val file = getDatabaseFile(context, item.fileName)
    val deleted = if (file.exists()) file.delete() else false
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

  fun loadCachedOrDefaultCatalog(context: Context): List<ReelsTranslationItem> {
    val cacheFile = File(context.filesDir, CACHE_FILE_NAME)
    if (cacheFile.exists() && cacheFile.length() > 0L) {
      try {
        val parsed = parseCatalogJson(cacheFile.readText())
        if (parsed.isNotEmpty()) return parsed
      } catch (e: Exception) {
        Timber.w(e, "Failed to read cached translation catalog")
      }
    }
    return defaultCatalog()
  }

  fun fetchAndCacheCatalog(
    context: Context,
    okHttpClient: OkHttpClient
  ): List<ReelsTranslationItem> {
    val urls = if (BuildConfig.DEBUG) {
      listOf(CDN_TEST_CATALOG_URL, CDN_RELEASE_CATALOG_URL)
    } else {
      listOf(CDN_RELEASE_CATALOG_URL, CDN_TEST_CATALOG_URL)
    }

    for (url in urls) {
      try {
        val request = Request.Builder().url(url).build()
        okHttpClient.newCall(request).execute().use { response ->
          if (response.isSuccessful) {
            val body = response.body?.string().orEmpty()
            val parsed = parseCatalogJson(body)
            if (parsed.isNotEmpty()) {
              File(context.filesDir, CACHE_FILE_NAME).writeText(body)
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
    onProgress: (Float) -> Unit = {}
  ): Result<File> {
    if (item.bundled && item.fileName == BUNDLED_ENGLISH_DB) {
      onProgress(1f)
      return Result.success(ensureBundledTranslationExtracted(context))
    }

    val dbDir = getDatabasesDir(context)
    val existing = File(dbDir, item.fileName)
    if (existing.exists() && existing.length() > 0L && hasValidVersesTable(existing)) {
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
      onProgress(1f)
      Result.success(installed)
    } catch (e: Exception) {
      Timber.w(e, "Failed to install translation %s", item.fileName)
      Result.failure(e)
    } finally {
      zipTmp.delete()
    }
  }

  internal fun extractAndVerifyTranslationZip(
    zipFile: File,
    destinationDir: File,
    expectedFileName: String
  ): File {
    destinationDir.mkdirs()
    val canonicalDestPrefix = destinationDir.canonicalPath + File.separator
    val targetFile = File(destinationDir, expectedFileName)
    val tmpDbFile = File(destinationDir, "$expectedFileName.tmp")
    tmpDbFile.delete()

    var extracted = false
    try {
      ZipInputStream(FileInputStream(zipFile).buffered()).use { zis ->
        while (true) {
          val entry = zis.nextEntry ?: break
          val entryName = entry.name
          if (entry.isDirectory || entryName.startsWith("__MACOSX") || !entryName.endsWith(".db")) {
            continue
          }
          val entryTarget = File(destinationDir, entryName)
          if (entryName.contains("..") || !entryTarget.canonicalPath.startsWith(canonicalDestPrefix)) {
            throw SecurityException("Unsafe zip entry outside destination: $entryName")
          }

          val isPreferredMatch = entryTarget.name == expectedFileName || !extracted
          if (isPreferredMatch) {
            FileOutputStream(tmpDbFile).use { out ->
              val buffer = ByteArray(16 * 1024)
              while (true) {
                val read = zis.read(buffer)
                if (read <= 0) break
                out.write(buffer, 0, read)
              }
            }
            extracted = true
            if (entryTarget.name == expectedFileName) break
          }
        }
      }

      if (!extracted || !tmpDbFile.exists() || tmpDbFile.length() == 0L) {
        throw IOException("Archive did not contain a valid .db file for $expectedFileName")
      }
      if (!hasValidVersesTable(tmpDbFile)) {
        throw IOException("Downloaded database missing valid verses rows: $expectedFileName")
      }
      if (targetFile.exists()) {
        targetFile.delete()
      }
      if (!tmpDbFile.renameTo(targetFile)) {
        tmpDbFile.copyTo(targetFile, overwrite = true)
      }
      return targetFile
    } finally {
      tmpDbFile.delete()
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
      if (fileName.isEmpty() || fileUrl.isEmpty()) continue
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
      displayName = "Bahasa Indonesia (Kemenag RI)",
      translator = "Kementerian Agama RI",
      languageCode = "id",
      languageNative = "Bahasa Indonesia",
      languageEnglish = "Indonesian",
      fileUrl = "https://quran-files.hisnulmuslimdua.com/data/databases/quran.id.kemenag.db.zip",
      fileName = "quran.id.kemenag.db",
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
