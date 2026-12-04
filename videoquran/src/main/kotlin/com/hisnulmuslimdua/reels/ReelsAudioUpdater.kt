package com.hisnulmuslimdua.reels

import android.content.Context
import android.database.DefaultDatabaseErrorHandler
import android.database.sqlite.SQLiteDatabase
import com.quran.labs.androidquran.common.audio.model.QariItem
import com.quran.labs.androidquran.feature.audio.AudioUpdater
import com.quran.labs.androidquran.feature.audio.VersionableDatabaseChecker
import com.quran.labs.androidquran.feature.audio.api.AudioFileUpdate
import com.quran.labs.androidquran.feature.audio.api.AudioSetUpdate
import com.quran.labs.androidquran.feature.audio.api.AudioUpdates
import com.quran.labs.androidquran.feature.audio.util.AudioFileChecker
import com.quran.labs.androidquran.feature.audio.util.MD5Calculator
import com.quran.mobile.feature.sharestudio.ShareStudioQari
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import timber.log.Timber
import java.io.File
import java.util.Locale

data class AudioUpdateCheckResult(
  val checked: Boolean,
  val newRevision: Int,
  val removedDbCount: Int,
  val removedAudioFileCount: Int,
  val errorMessage: String? = null
) {
  val hasAnyUpdates: Boolean
    get() = removedDbCount > 0 || removedAudioFileCount > 0
}

/**
 * Reuses `:feature:audio`'s shared [AudioUpdater] and `audio_updates_v{revision}.json` CDN
 * manifest to invalidate stale timing SQLite DBs (`database_version`) and changed MP3s (`md5`)
 * across both `:app` and `:videoquran` without duplicating update diff logic.
 */
object ReelsAudioUpdater {
  private const val AUDIO_UPDATES_BASE_URL =
    "https://quran-files.hisnulmuslimdua.com/data/api/audio_updates/"
  private const val AUDIO_UPDATES_TEST_BASE_URL =
    "https://quran-files.hisnulmuslimdua.com/data/api-test/audio_updates/"
  private const val DEFAULT_CACHE_TTL_HOURS = ReelsApiCachePolicy.DEFAULT_TTL_HOURS
  private val SAFE_AUDIO_FILENAME_REGEX = Regex("^[A-Za-z0-9._-]+$")

  internal fun resolveCandidateBaseUrls(
    isDebug: Boolean,
    audioUpdatesBaseUrl: String? = null
  ): List<String> {
    if (!audioUpdatesBaseUrl.isNullOrBlank()) {
      return listOf(audioUpdatesBaseUrl)
    }
    return if (isDebug) {
      listOf(AUDIO_UPDATES_TEST_BASE_URL, AUDIO_UPDATES_BASE_URL)
    } else {
      listOf(AUDIO_UPDATES_BASE_URL)
    }
  }

  internal fun parseAudioUpdatesJson(jsonString: String): AudioUpdates? {
    if (jsonString.isBlank()) return null
    return try {
      val root = JSONObject(jsonString)
      val currentRevision = root.optInt("current_revision", -1)
      if (currentRevision < 0) return null
      val cacheTtlHours = ReelsApiCachePolicy.parseCacheTtlHours(
        root = root,
        defaultHours = DEFAULT_CACHE_TTL_HOURS,
        maxHours = ReelsApiCachePolicy.MAX_AUDIO_UPDATES_TTL_HOURS
      )
      val updatesArr = root.optJSONArray("updates")
      val updatesList = ArrayList<AudioSetUpdate>(updatesArr?.length() ?: 0)
      if (updatesArr != null) {
        for (i in 0 until updatesArr.length()) {
          val obj = updatesArr.optJSONObject(i) ?: continue
          val path = obj.optString("path").trim()
          if (path.isEmpty()) continue
          val dbVer = if (obj.has("database_version") && !obj.isNull("database_version")) {
            obj.optInt("database_version")
          } else {
            null
          }
          val filesArr = obj.optJSONArray("files")
          val filesList = ArrayList<AudioFileUpdate>(filesArr?.length() ?: 0)
          if (filesArr != null) {
            for (j in 0 until filesArr.length()) {
              val fObj = filesArr.optJSONObject(j) ?: continue
              val filename = fObj.optString("filename").trim()
              val md5 = fObj.optString("md5").trim()
              if (filename.isNotEmpty() && md5.isNotEmpty()) {
                filesList.add(AudioFileUpdate(filename = filename, md5sum = md5))
              }
            }
          }
          updatesList.add(
            AudioSetUpdate(
              path = path,
              databaseVersion = dbVer,
              files = filesList
            )
          )
        }
      }
      AudioUpdates(
        currentRevision = currentRevision,
        updates = updatesList,
        cacheTtlHours = cacheTtlHours
      )
    } catch (e: Exception) {
      Timber.w(e, "Failed parsing audio_updates JSON")
      null
    }
  }

  internal fun readTimingDatabaseVersion(dbPath: String): Int {
    val file = File(dbPath)
    if (!file.exists() || !file.isFile || file.length() == 0L) return -1
    return try {
      SQLiteDatabase.openDatabase(
        file.absolutePath,
        null,
        SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
        DefaultDatabaseErrorHandler()
      ).use { db ->
        db.rawQuery("SELECT value FROM properties WHERE property = 'version' LIMIT 1", null)
          .use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0)?.trim()?.toIntOrNull() ?: -1 else -1
          }
      }
    } catch (_: Exception) {
      -1
    }
  }

  internal fun applyAudioUpdates(
    context: Context,
    updates: AudioUpdates,
    qaris: List<ShareStudioQari>,
    previewTimingCacheDir: File = File(context.cacheDir, "preview_timing_dbs"),
    previewAudioCacheDir: File = File(context.cacheDir, "preview_ayah_audio"),
    previewSlicesCacheDir: File = File(context.cacheDir, "preview_ayah_slices")
  ): AudioUpdateCheckResult {
    val qariById = qaris.associateBy { it.id }
    val qariItems = qaris.mapNotNull { qari ->
      val folderPath = qari.localDirPath.takeIf { it.isNotBlank() }?.let { File(it).name }
        ?: return@mapNotNull null
      QariItem(
        id = qari.id,
        name = qari.name,
        url = qari.url,
        path = folderPath,
        hasGaplessAlternative = false,
        db = qari.databaseName
      )
    }

    val checker = object : AudioFileChecker {
      private fun qariFor(qari: QariItem): ShareStudioQari? = qariById[qari.id]

      override fun isQariOnFilesystem(qari: QariItem): Boolean {
        val sq = qariFor(qari) ?: return false
        val localDir = sq.localDirPath.takeIf { it.isNotBlank() }?.let(::File)
        if (localDir != null && localDir.exists() && localDir.isDirectory) return true
        if (resolveTimingDbFileForQari(sq, previewTimingCacheDir) != null) return true
        if (File(previewAudioCacheDir, "qari_${qari.id}").exists()) return true
        if (File(previewSlicesCacheDir, "qari_${qari.id}").exists()) return true
        return false
      }

      override fun doesFileExistForQari(qari: QariItem, file: String): Boolean =
        resolveLocalAudioFile(qariFor(qari), file)?.exists() == true

      override fun doesHashMatchForQariFile(
        qari: QariItem,
        file: String,
        hash: String
      ): Boolean {
        val target = resolveLocalAudioFile(qariFor(qari), file) ?: return true
        if (!target.exists()) return true
        return runCatching {
          MD5Calculator.calculateHash(target).equals(hash, ignoreCase = true)
        }.getOrDefault(!target.exists())
      }

      override fun getDatabasePathForQari(qari: QariItem): String? {
        val sq = qariFor(qari) ?: return null
        return resolveTimingDbFileForQari(sq, previewTimingCacheDir)?.absolutePath
      }

      override fun doesDatabaseExist(path: String): Boolean = File(path).exists()
    }

    val dbChecker = object : VersionableDatabaseChecker {
      override fun getVersionForDatabase(path: String): Int = readTimingDatabaseVersion(path)
    }
    val localUpdates = AudioUpdater.computeUpdates(updates.updates, qariItems, checker, dbChecker)

    var removedDbCount = 0
    var removedAudioCount = 0

    for (localUpdate in localUpdates) {
      val qari = qariById[localUpdate.qari.id] ?: continue
      if (localUpdate.needsDatabaseUpgrade) {
        qari.databasePath?.takeIf { it.isNotBlank() }?.let(::File)
          ?.takeIf { it.exists() }
          ?.let { if (it.delete()) removedDbCount++ }
        val dbName = qari.databaseName?.takeIf { it.isNotBlank() }
        if (dbName != null && qari.localDirPath.isNotBlank()) {
          File(qari.localDirPath, "$dbName.db")
            .takeIf { it.exists() }
            ?.let { if (it.delete()) removedDbCount++ }
        }
        File(previewTimingCacheDir, "qari_${qari.id}.db")
          .takeIf { it.exists() }
          ?.let { if (it.delete()) removedDbCount++ }
        val slicesQariDir = File(previewSlicesCacheDir, "qari_${qari.id}")
        if (slicesQariDir.exists() && slicesQariDir.isDirectory) {
          slicesQariDir.listFiles()?.forEach { sliceFile ->
            if (sliceFile.isFile) sliceFile.delete()
          }
        }
      }

      for (filename in localUpdate.files) {
        resolveLocalAudioFile(qari, filename)
          ?.takeIf { it.exists() }
          ?.let { if (it.delete()) removedAudioCount++ }
        extractSuraNumberFromFilename(filename)?.let { sura ->
          purgePreviewCacheForSurah(previewAudioCacheDir, previewSlicesCacheDir, qari.id, sura)
        }
      }
    }

    if (removedDbCount > 0) {
      ReelsWordTimingEngine.clearInMemoryCaches()
    }
    ReelsPreferences.setAudioUpdateRevision(context, updates.currentRevision)
    return AudioUpdateCheckResult(
      checked = true,
      newRevision = updates.currentRevision,
      removedDbCount = removedDbCount,
      removedAudioFileCount = removedAudioCount
    )
  }

  fun checkAndApplyUpdates(
    context: Context,
    okHttpClient: OkHttpClient,
    qaris: List<ShareStudioQari>,
    forceCheck: Boolean = false,
    nowMs: Long = System.currentTimeMillis(),
    audioUpdatesBaseUrl: String? = null
  ): AudioUpdateCheckResult {
    val currentRev = ReelsPreferences.getAudioUpdateRevision(context)
    if (!ReelsApiCachePolicy.shouldFetch(
        context = context,
        apiKey = ReelsApiCachePolicy.KEY_AUDIO_UPDATES,
        defaultHours = DEFAULT_CACHE_TTL_HOURS,
        maxHours = ReelsApiCachePolicy.MAX_AUDIO_UPDATES_TTL_HOURS,
        forceRefresh = forceCheck,
        nowMs = nowMs
      )
    ) {
      return AudioUpdateCheckResult(
        checked = false,
        newRevision = currentRev,
        removedDbCount = 0,
        removedAudioFileCount = 0
      )
    }

    val baseUrls = resolveCandidateBaseUrls(
      isDebug = BuildConfig.DEBUG,
      audioUpdatesBaseUrl = audioUpdatesBaseUrl
    )

    var lastError: String? = null
    for ((index, base) in baseUrls.withIndex()) {
      val normalizedBase = if (base.endsWith('/')) base else "$base/"
      val url = "${normalizedBase}audio_updates_v${currentRev}.json"
      val isLastCandidate = index == baseUrls.lastIndex
      try {
        val request = Request.Builder().url(url).build()
        okHttpClient.newCall(request).execute().use { response ->
          val isUnpublishedManifest = response.code == 304 ||
            response.code == 404 ||
            (response.code == 403 && isSpacesMissingObjectResponse(response))
          if (isUnpublishedManifest) {
            if (!isLastCandidate) {
              return@use
            }
            ReelsPreferences.setAudioUpdateLastCheckMs(context, nowMs)
            ReelsApiCachePolicy.recordFetch(
              context = context,
              apiKey = ReelsApiCachePolicy.KEY_AUDIO_UPDATES,
              cacheTtlHours = null,
              defaultHours = DEFAULT_CACHE_TTL_HOURS,
              maxHours = ReelsApiCachePolicy.MAX_AUDIO_UPDATES_TTL_HOURS,
              preserveExistingTtlWhenNull = true,
              nowMs = nowMs
            )
            return AudioUpdateCheckResult(
              checked = true,
              newRevision = currentRev,
              removedDbCount = 0,
              removedAudioFileCount = 0
            )
          }
          if (!response.isSuccessful) {
            lastError = "HTTP ${response.code}"
            return@use
          }
          val body = response.body?.string().orEmpty()
          val parsed = parseAudioUpdatesJson(body)
          ReelsPreferences.setAudioUpdateLastCheckMs(context, nowMs)
          if (parsed == null) {
            ReelsApiCachePolicy.recordFetch(
              context = context,
              apiKey = ReelsApiCachePolicy.KEY_AUDIO_UPDATES,
              cacheTtlHours = null,
              defaultHours = DEFAULT_CACHE_TTL_HOURS,
              maxHours = ReelsApiCachePolicy.MAX_AUDIO_UPDATES_TTL_HOURS,
              preserveExistingTtlWhenNull = true,
              nowMs = nowMs
            )
            return AudioUpdateCheckResult(
              checked = true,
              newRevision = currentRev,
              removedDbCount = 0,
              removedAudioFileCount = 0
            )
          }
          ReelsApiCachePolicy.recordFetch(
            context = context,
            apiKey = ReelsApiCachePolicy.KEY_AUDIO_UPDATES,
            cacheTtlHours = parsed.cacheTtlHours,
            defaultHours = DEFAULT_CACHE_TTL_HOURS,
            maxHours = ReelsApiCachePolicy.MAX_AUDIO_UPDATES_TTL_HOURS,
            nowMs = nowMs
          )
          if (parsed.currentRevision <= currentRev) {
            return AudioUpdateCheckResult(
              checked = true,
              newRevision = currentRev,
              removedDbCount = 0,
              removedAudioFileCount = 0
            )
          }
          return applyAudioUpdates(context = context, updates = parsed, qaris = qaris)
        }
      } catch (e: Exception) {
        lastError = e.message ?: "Request failed"
        Timber.w(e, "Audio update check failed from %s", url)
      }
    }

    return AudioUpdateCheckResult(
      checked = false,
      newRevision = currentRev,
      removedDbCount = 0,
      removedAudioFileCount = 0,
      errorMessage = lastError
    )
  }

  private fun isSpacesMissingObjectResponse(response: okhttp3.Response): Boolean {
    val bodySnippet = runCatching { response.peekBody(1024L).string() }.getOrDefault("")
    return "<Code>AccessDenied</Code>" in bodySnippet || "<Code>NoSuchKey</Code>" in bodySnippet
  }

  internal fun resolveLocalAudioFile(qari: ShareStudioQari?, filename: String): File? {
    val cleanName = filename.trim()
    if (cleanName.isEmpty() ||
      '/' in cleanName ||
      '\\' in cleanName ||
      ".." in cleanName ||
      !SAFE_AUDIO_FILENAME_REGEX.matches(cleanName)
    ) {
      return null
    }
    val localDir = qari?.localDirPath?.takeIf { it.isNotBlank() }?.let(::File) ?: return null
    val canonicalBasePrefix = runCatching { localDir.canonicalPath + File.separator }.getOrNull()
      ?: return null
    fun File.isInsideLocalDir(): Boolean =
      runCatching { canonicalPath.startsWith(canonicalBasePrefix) }.getOrDefault(false)

    val direct = File(localDir, cleanName)
    if (!direct.isInsideLocalDir()) return null
    if (direct.exists() || qari.isGapless || cleanName.length < 6) {
      return direct
    }
    val sura = cleanName.substring(0, 3).toIntOrNull()?.toString() ?: return direct
    val ayah = cleanName.substring(3, 6).toIntOrNull()?.toString() ?: return direct
    val nested = File(File(localDir, sura), "$ayah.mp3")
    if (!nested.isInsideLocalDir()) return null
    return if (nested.exists()) nested else direct
  }

  private fun resolveTimingDbFileForQari(
    qari: ShareStudioQari,
    previewTimingCacheDir: File
  ): File? {
    if (!qari.isGapless) return null
    val configured = qari.databasePath?.takeIf { it.isNotBlank() }?.let(::File)
    if (configured != null && configured.exists() && configured.isFile) return configured
    val dbName = qari.databaseName?.takeIf { it.isNotBlank() }
    if (dbName != null && qari.localDirPath.isNotBlank()) {
      val local = File(qari.localDirPath, "$dbName.db")
      if (local.exists() && local.isFile) return local
    }
    val preview = File(previewTimingCacheDir, "qari_${qari.id}.db")
    if (preview.exists() && preview.isFile) return preview
    return null
  }

  private fun extractSuraNumberFromFilename(filename: String): Int? {
    if (filename.length < 3) return null
    return filename.substring(0, 3).toIntOrNull()?.takeIf { it in 1..114 }
  }

  private fun purgePreviewCacheForSurah(
    previewAudioCacheDir: File,
    previewSlicesCacheDir: File,
    qariId: Int,
    sura: Int
  ) {
    val suraPrefix = String.format(Locale.US, "%03d", sura)
    val qariAudioDir = File(previewAudioCacheDir, "qari_$qariId")
    if (qariAudioDir.exists() && qariAudioDir.isDirectory) {
      qariAudioDir.listFiles()?.forEach { file ->
        if (file.isFile && file.name.startsWith(suraPrefix)) {
          file.delete()
        }
      }
    }
    val qariSlicesDir = File(previewSlicesCacheDir, "qari_$qariId")
    if (qariSlicesDir.exists() && qariSlicesDir.isDirectory) {
      val slicePrefix = "${suraPrefix}_"
      qariSlicesDir.listFiles()?.forEach { file ->
        if (file.isFile && file.name.startsWith(slicePrefix)) {
          file.delete()
        }
      }
    }
    if (previewAudioCacheDir.exists() && previewAudioCacheDir.isDirectory) {
      val legacyPrefix = "q${qariId}_s${sura}_"
      previewAudioCacheDir.listFiles()?.forEach { file ->
        if (file.isFile && file.name.startsWith(legacyPrefix)) {
          file.delete()
        }
      }
    }
  }
}
