package com.hisnulmuslimdua.reels

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quran.labs.androidquran.common.audio.DynamicQariCatalog
import com.quran.mobile.feature.sharestudio.ShareStudioDependencies
import com.quran.mobile.feature.sharestudio.ShareStudioQari
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.ZipInputStream
import kotlin.math.max

data class QariAudioInventory(
  val qari: ShareStudioQari,
  val downloadedSurahBytes: Map<Int, Long>,
  val timingDbBytes: Long,
  val totalBytes: Long
) {
  val downloadedCount: Int
    get() = downloadedSurahBytes.size
}

/**
 * Inspects, downloads, and removes per-reciter offline surah audio stored inside
 * app-private `filesDir/audio/<qari>/` for Studio's lightweight Audio Manager.
 */
object ReelsAudioStorage {

  private val PER_AYAH_MP3_REGEX = Regex("^(\\d{3})(\\d{3})\\.mp3$", RegexOption.IGNORE_CASE)

  fun formatStorageSize(bytes: Long): String {
    val safe = bytes.coerceAtLeast(0L)
    return when {
      safe < 1024L -> "$safe B"
      safe < 1024L * 1024L -> "${max(1L, safe / 1024L)} KB"
      safe < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.1f MB", safe / (1024.0 * 1024.0))
      else -> String.format(Locale.US, "%.2f GB", safe / (1024.0 * 1024.0 * 1024.0))
    }
  }

  fun inspectQariInventory(
    qari: ShareStudioQari,
    surahs: List<ReelsSurahInfo>
  ): QariAudioInventory {
    val localDir = qari.localDirPath.takeIf { it.isNotBlank() }?.let(::File)
    if (localDir == null || !localDir.exists() || !localDir.isDirectory) {
      return QariAudioInventory(qari = qari, downloadedSurahBytes = emptyMap(), timingDbBytes = 0L, totalBytes = 0L)
    }

    val dbBytes = qari.databasePath?.takeIf { it.isNotBlank() }?.let(::File)
      ?.takeIf { it.exists() && it.isFile }?.length() ?: 0L

    val downloadedSurahBytes = LinkedHashMap<Int, Long>()
    var totalMp3Bytes = 0L

    if (qari.isGapless) {
      for (surah in surahs) {
        val file = File(localDir, String.format(Locale.US, "%03d.mp3", surah.number))
        if (file.exists() && file.isFile && file.length() > 4_096L) {
          val len = file.length()
          downloadedSurahBytes[surah.number] = len
          totalMp3Bytes += len
        }
      }
    } else {
      val ayahCounts = surahs.associate { it.number to it.ayahCount }
      val perSurahCounts = HashMap<Int, Int>()
      val perSurahSizes = HashMap<Int, Long>()
      localDir.listFiles()?.forEach { file ->
        if (!file.isFile) return@forEach
        val match = PER_AYAH_MP3_REGEX.matchEntire(file.name) ?: return@forEach
        val len = file.length()
        if (len <= 512L) return@forEach
        totalMp3Bytes += len
        val sura = match.groupValues[1].toIntOrNull() ?: return@forEach
        val ayah = match.groupValues[2].toIntOrNull() ?: return@forEach
        if (sura in 1..114 && ayah >= 1) {
          perSurahCounts[sura] = (perSurahCounts[sura] ?: 0) + 1
          perSurahSizes[sura] = (perSurahSizes[sura] ?: 0L) + len
        }
      }
      for (surah in surahs) {
        val count = perSurahCounts[surah.number] ?: 0
        val required = ayahCounts[surah.number] ?: surah.ayahCount
        if (required > 0 && count >= required) {
          downloadedSurahBytes[surah.number] = perSurahSizes[surah.number] ?: 0L
        }
      }
    }

    return QariAudioInventory(
      qari = qari,
      downloadedSurahBytes = downloadedSurahBytes,
      timingDbBytes = if (totalMp3Bytes > 0L) dbBytes else 0L,
      totalBytes = if (totalMp3Bytes > 0L) totalMp3Bytes + dbBytes else 0L
    )
  }

  fun inspectAllQaris(
    qaris: List<ShareStudioQari>,
    surahs: List<ReelsSurahInfo>
  ): List<QariAudioInventory> {
    val all = qaris.map { inspectQariInventory(it, surahs) }
    val withAudio = all.filter { it.downloadedCount > 0 || it.totalBytes > 0L }
    val withoutAudio = all.filter { it.downloadedCount == 0 && it.totalBytes == 0L }
    return withAudio + withoutAudio
  }

  fun computeTotalOfflineBytes(qaris: List<ShareStudioQari>): Long {
    var total = 0L
    qaris.forEach { qari ->
      val dir = qari.localDirPath.takeIf { it.isNotBlank() }?.let(::File) ?: return@forEach
      if (!dir.exists() || !dir.isDirectory) return@forEach
      var mp3Bytes = 0L
      var dbBytes = 0L
      dir.listFiles()?.forEach { file ->
        if (!file.isFile) return@forEach
        if (file.name.endsWith(".mp3", ignoreCase = true) && file.length() > 512L) {
          mp3Bytes += file.length()
        } else if (file.name.endsWith(".db", ignoreCase = true)) {
          dbBytes += file.length()
        }
      }
      if (mp3Bytes > 0L) {
        total += mp3Bytes + dbBytes
      }
    }
    return total
  }

  suspend fun downloadSurah(
    deps: ShareStudioDependencies,
    qari: ShareStudioQari,
    sura: Int,
    ayahCount: Int,
    onProgress: (Int) -> Unit
  ) {
    val localDirPath = qari.localDirPath.takeIf { it.isNotBlank() }
      ?: throw IllegalStateException("Missing audio folder for ${qari.name}")
    val localDir = File(localDirPath).apply { mkdirs() }

    if (qari.isGapless) {
      ensureGaplessTimingDatabase(deps, qari, localDir)
      val fileName = String.format(Locale.US, "%03d.mp3", sura)
      val target = File(localDir, fileName)
      if (!target.exists() || target.length() <= 4_096L) {
        val url = PreviewAudioResolver.formatSurahMp3Url(qari.url, sura)
        downloadFileWithProgress(deps.okHttpClient, url, target, minBytes = 4_096L, onProgress = onProgress)
      }
      onProgress(100)
    } else {
      val clipsToFetch = ArrayList<Pair<File, String>>(ayahCount + 1)
      if (sura != 1 && sura != 9) {
        clipsToFetch.add(
          File(localDir, "001001.mp3") to PreviewAudioResolver.formatPerAyahMp3Url(qari.url, 1, 1)
        )
      }
      for (ayah in 1..ayahCount) {
        val name = String.format(Locale.US, "%03d%03d.mp3", sura, ayah)
        clipsToFetch.add(
          File(localDir, name) to PreviewAudioResolver.formatPerAyahMp3Url(qari.url, sura, ayah)
        )
      }
      val totalClips = clipsToFetch.size.coerceAtLeast(1)
      clipsToFetch.forEachIndexed { idx, (file, url) ->
        currentCoroutineContext().ensureActive()
        if (!file.exists() || file.length() <= 512L) {
          downloadFileWithProgress(deps.okHttpClient, url, file, minBytes = 512L)
        }
        onProgress((((idx + 1) * 100) / totalClips).coerceIn(0, 100))
      }
    }
  }

  fun deleteSurah(context: Context, qari: ShareStudioQari, sura: Int) {
    val localDir = qari.localDirPath.takeIf { it.isNotBlank() }?.let(::File)
    if (localDir != null && localDir.exists() && localDir.isDirectory) {
      if (qari.isGapless) {
        File(localDir, String.format(Locale.US, "%03d.mp3", sura)).delete()
        File(localDir, String.format(Locale.US, "%03d.mp3.tmp", sura)).delete()
      } else {
        val suraPrefix = String.format(Locale.US, "%03d", sura)
        localDir.listFiles()?.forEach { file ->
          val match = PER_AYAH_MP3_REGEX.matchEntire(file.name)
          if (file.isFile && match != null && match.groupValues[1] == suraPrefix) {
            file.delete()
          }
        }
      }
    }
    prunePreviewCacheForQariSurah(context.applicationContext.cacheDir, qari.id, sura)
  }

  fun deleteAllForQari(context: Context, qari: ShareStudioQari) {
    val localDir = qari.localDirPath.takeIf { it.isNotBlank() }?.let(::File)
    if (localDir != null && localDir.exists() && localDir.isDirectory) {
      localDir.listFiles()?.forEach { file ->
        if (file.isFile) {
          file.delete()
        }
      }
    }
    qari.databasePath?.takeIf { it.isNotBlank() }?.let { dbPath ->
      File(dbPath).delete()
      (context.applicationContext as? com.quran.mobile.feature.sharestudio.ShareStudioHost)
        ?.shareStudioDependencies
        ?.clearTimingDatabaseCache(dbPath)
    }
    File(context.applicationContext.cacheDir, "preview_ayah_audio/qari_${qari.id}").deleteRecursively()
    File(context.applicationContext.cacheDir, "preview_ayah_slices/qari_${qari.id}").deleteRecursively()
  }

  private fun prunePreviewCacheForQariSurah(cacheRoot: File, qariId: Int, sura: Int) {
    val suraPrefix = String.format(Locale.US, "%03d", sura)
    File(cacheRoot, "preview_ayah_audio/qari_$qariId").listFiles()?.forEach { file ->
      if (file.isFile && file.name.startsWith(suraPrefix)) file.delete()
    }
    File(cacheRoot, "preview_ayah_slices/qari_$qariId").listFiles()?.forEach { file ->
      if (file.isFile && file.name.startsWith("${suraPrefix}_")) file.delete()
    }
  }

  private suspend fun ensureGaplessTimingDatabase(
    deps: ShareStudioDependencies,
    qari: ShareStudioQari,
    localDir: File
  ) {
    val dbName = qari.databaseName ?: "qari_${qari.id}"
    val dbPath = qari.databasePath?.takeIf { it.isNotBlank() }
      ?: File(localDir, "$dbName.db").absolutePath
    val dbFile = File(dbPath)
    val hasExistingDb = dbFile.exists() && dbFile.length() > 4_096L
    val needsUpgrade = hasExistingDb && ReelsWordTimingEngine.needsSchemaV2Upgrade(dbFile, dbName)
    if (hasExistingDb && !needsUpgrade) {
      return
    }

    val zipUrl = qari.gaplessDatabaseZipUrl
    if (zipUrl.isNullOrBlank()) {
      if (hasExistingDb) return
      throw IllegalStateException("Missing timing database URL for ${qari.name}")
    }
    localDir.mkdirs()
    val dbParentDir = (dbFile.parentFile ?: localDir).apply { mkdirs() }
    val zipTmp = File.createTempFile("$dbName.", ".zip.tmp", localDir)
    val dbTmp = File.createTempFile("${dbFile.name}.", ".tmp", dbParentDir)
    val maxDecompressedBytes = 50L * 1024L * 1024L
    try {
      downloadFileWithProgress(deps.okHttpClient, zipUrl, zipTmp, minBytes = 1_024L)
      var extracted = false
      ZipInputStream(zipTmp.inputStream().buffered()).use { zis ->
        var entry = zis.nextEntry
        while (entry != null) {
          currentCoroutineContext().ensureActive()
          val entryName = entry.name
          if (!entry.isDirectory &&
            !entryName.startsWith("__MACOSX") &&
            ".." !in entryName &&
            entryName.endsWith(".db", ignoreCase = true)
          ) {
            var totalDecompressed = 0L
            FileOutputStream(dbTmp).use { out ->
              val buffer = ByteArray(16 * 1024)
              while (true) {
                val read = zis.read(buffer)
                if (read <= 0) break
                totalDecompressed += read
                if (totalDecompressed > maxDecompressedBytes) {
                  throw IllegalStateException("Timing database zip exceeds max decompressed size")
                }
                out.write(buffer, 0, read)
              }
            }
            extracted = dbTmp.length() > 4_096L
          }
          runCatching { zis.closeEntry() }
          if (extracted) break
          entry = zis.nextEntry
        }
      }
      if (!extracted) throw IllegalStateException("Invalid timing database archive for ${qari.name}")
      val saved = dbTmp.renameTo(dbFile) || runCatching {
        dbTmp.copyTo(dbFile, overwrite = true)
        true
      }.getOrDefault(false)
      if (!saved) {
        throw IllegalStateException("Could not save timing database for ${qari.name}")
      }
      deps.clearTimingDatabaseCache(dbPath)
      ReelsWordTimingEngine.clearInMemoryCaches()
    } catch (t: Throwable) {
      if (t is kotlinx.coroutines.CancellationException) throw t
      if (hasExistingDb && needsUpgrade && dbFile.exists() && dbFile.length() > 4_096L) {
        Timber.w(t, "Keeping existing v1 timing database for %s after upgrade failure", qari.name)
        return
      }
      throw t
    } finally {
      zipTmp.delete()
      if (dbTmp.exists()) dbTmp.delete()
    }
  }

  private suspend fun downloadFileWithProgress(
    client: OkHttpClient,
    url: String,
    target: File,
    minBytes: Long,
    onProgress: ((Int) -> Unit)? = null
  ) {
    target.parentFile?.mkdirs()
    val tmp = File(target.parentFile, "${target.name}.tmp")
    try {
      val req = Request.Builder().url(url).build()
      client.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) {
          throw IllegalStateException("HTTP ${resp.code} downloading audio")
        }
        val body = resp.body ?: throw IllegalStateException("Empty response body")
        val contentLength = body.contentLength()
        val buffer = ByteArray(16_384)
        var downloaded = 0L
        var lastPct = -1
        FileOutputStream(tmp).use { out ->
          body.byteStream().use { input ->
            while (true) {
              currentCoroutineContext().ensureActive()
              val read = input.read(buffer)
              if (read <= 0) break
              out.write(buffer, 0, read)
              downloaded += read
              if (contentLength > 0L && onProgress != null) {
                val pct = ((downloaded * 100L) / contentLength).toInt().coerceIn(0, 99)
                if (pct != lastPct) {
                  lastPct = pct
                  onProgress(pct)
                }
              }
            }
          }
        }
        if (tmp.length() <= minBytes) {
          throw IllegalStateException("Downloaded audio file incomplete")
        }
        if (target.exists()) target.delete()
        if (!tmp.renameTo(target)) {
          throw IllegalStateException("Could not finalize ${target.name}")
        }
      }
    } finally {
      if (tmp.exists()) tmp.delete()
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioManagerSheet(
  surahs: List<ReelsSurahInfo>,
  onAudioChanged: () -> Unit,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val palette = LocalReelsPalette.current
  val scope = rememberCoroutineScope()
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val deps = remember(context) {
    (context.applicationContext as? com.quran.mobile.feature.sharestudio.ShareStudioHost)?.shareStudioDependencies
      ?: ReelsShareStudioDependencies(context.applicationContext, okhttp3.OkHttpClient())
  }
  var inventoryRevision by remember { mutableIntStateOf(0) }
  val allQaris = remember(deps, inventoryRevision) { deps.getAvailableQaris() }
  var selectedQariId by remember { mutableStateOf<Int?>(null) }
  var qariQuery by remember { mutableStateOf("") }
  var surahQuery by remember { mutableStateOf("") }

  var downloadJob by remember { mutableStateOf<Job?>(null) }
  var activeDownloadLabel by remember { mutableStateOf<String?>(null) }
  var activeDownloadPercent by remember { mutableIntStateOf(0) }
  var activeDownloadSura by remember { mutableIntStateOf(-1) }
  var isBulkDownloading by remember { mutableStateOf(false) }
  var isCheckingUpdates by remember { mutableStateOf(false) }
  var errorMessage by remember { mutableStateOf<String?>(null) }
  var confirmDeleteQari by remember { mutableStateOf<QariAudioInventory?>(null) }

  val inventories = remember(allQaris, surahs, inventoryRevision) {
    ReelsAudioStorage.inspectAllQaris(allQaris, surahs)
  }
  val activeInventory = selectedQariId?.let { id -> inventories.firstOrNull { it.qari.id == id } }
  val totalOfflineBytes = inventories.sumOf { it.totalBytes }
  val totalDownloadedSurahs = inventories.sumOf { it.downloadedCount }

  val isDownloading = downloadJob?.isActive == true

  BackHandler(enabled = activeInventory != null) {
    if (!isDownloading) {
      selectedQariId = null
      surahQuery = ""
      errorMessage = null
    }
  }

  val cancelActiveDownload: () -> Unit = {
    downloadJob?.cancel()
    downloadJob = null
    activeDownloadLabel = null
    activeDownloadPercent = 0
    activeDownloadSura = -1
    isBulkDownloading = false
  }

  val startSurahDownload: (ShareStudioQari, ReelsSurahInfo) -> Unit = { qari, surah ->
    if (!isDownloading) {
      errorMessage = null
      isBulkDownloading = false
      activeDownloadSura = surah.number
      activeDownloadPercent = 0
      activeDownloadLabel = context.getString(R.string.reels_audio_mgr_downloading_surah, surah.name)
      downloadJob = scope.launch {
        try {
          withContext(Dispatchers.IO) {
            ReelsAudioStorage.downloadSurah(
              deps = deps,
              qari = qari,
              sura = surah.number,
              ayahCount = surah.ayahCount
            ) { pct ->
              scope.launch { activeDownloadPercent = pct }
            }
          }
          inventoryRevision++
          onAudioChanged()
        } catch (_: CancellationException) {
          // Cancelled cleanly by user
        } catch (t: Throwable) {
          errorMessage = t.message ?: context.getString(R.string.reels_download_failed)
        } finally {
          downloadJob = null
          activeDownloadLabel = null
          activeDownloadPercent = 0
          activeDownloadSura = -1
        }
      }
    }
  }

  val startDownloadAll: (QariAudioInventory) -> Unit = { inventory ->
    if (!isDownloading) {
      val missingSurahs = surahs.filter { !inventory.downloadedSurahBytes.containsKey(it.number) }
      if (missingSurahs.isEmpty()) {
        Toast.makeText(context, R.string.reels_audio_mgr_all_downloaded, Toast.LENGTH_SHORT).show()
      } else {
        errorMessage = null
        isBulkDownloading = true
        downloadJob = scope.launch {
          try {
            missingSurahs.forEachIndexed { idx, surah ->
              activeDownloadSura = surah.number
              activeDownloadPercent = 0
              activeDownloadLabel = context.getString(
                R.string.reels_audio_mgr_downloading_all_progress,
                idx + 1,
                missingSurahs.size,
                surah.name
              )
              withContext(Dispatchers.IO) {
                ReelsAudioStorage.downloadSurah(
                  deps = deps,
                  qari = inventory.qari,
                  sura = surah.number,
                  ayahCount = surah.ayahCount
                ) { pct ->
                  scope.launch { activeDownloadPercent = pct }
                }
              }
              inventoryRevision++
            }
            onAudioChanged()
          } catch (_: CancellationException) {
            // Cancelled cleanly by user
          } catch (t: Throwable) {
            errorMessage = t.message ?: context.getString(R.string.reels_download_failed)
          } finally {
            downloadJob = null
            activeDownloadLabel = null
            activeDownloadPercent = 0
            activeDownloadSura = -1
            isBulkDownloading = false
          }
        }
      }
    }
  }

  ModalBottomSheet(
    onDismissRequest = {
      if (!isDownloading) onDismiss()
    },
    sheetState = sheetState,
    containerColor = palette.cardSurface
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp)
        .navigationBarsPadding()
    ) {
      if (activeInventory == null) {
        // Level 1: Reciters List
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = stringResource(R.string.reels_audio_mgr_title),
              fontSize = 19.sp,
              fontWeight = FontWeight.Bold,
              color = palette.textPrimary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              text = if (totalDownloadedSurahs > 0 || totalOfflineBytes > 0L) {
                val formattedTotal = ReelsAudioStorage.formatStorageSize(totalOfflineBytes)
                if (totalDownloadedSurahs == 1) {
                  stringResource(R.string.reels_audio_mgr_summary_one, formattedTotal)
                } else {
                  stringResource(R.string.reels_audio_mgr_summary, totalDownloadedSurahs, formattedTotal)
                }
              } else {
                stringResource(R.string.reels_audio_mgr_subtitle_empty)
              },
              fontSize = 12.sp,
              color = palette.textSecondary
            )
          }
          IconButton(
            enabled = !isDownloading && !isCheckingUpdates,
            onClick = {
              isCheckingUpdates = true
              errorMessage = null
              scope.launch {
                val res = withContext(Dispatchers.IO) {
                  DynamicQariCatalog.fetchAndCache(
                    context = context,
                    okHttpClient = deps.okHttpClient,
                    isDebug = BuildConfig.DEBUG,
                    forceRefresh = true
                  )
                  val refreshedQaris = deps.getAvailableQaris()
                  ReelsAudioUpdater.checkAndApplyUpdates(
                    context = context,
                    okHttpClient = deps.okHttpClient,
                    qaris = refreshedQaris,
                    forceCheck = true
                  )
                }
                inventoryRevision++
                isCheckingUpdates = false
                if (res.hasAnyUpdates) {
                  inventoryRevision++
                  onAudioChanged()
                  val totalCleared = res.removedDbCount + res.removedAudioFileCount
                  Toast.makeText(
                    context,
                    context.getString(R.string.reels_audio_updates_applied, totalCleared),
                    Toast.LENGTH_LONG
                  ).show()
                } else if (res.errorMessage != null) {
                  errorMessage = res.errorMessage
                } else {
                  Toast.makeText(
                    context,
                    R.string.reels_audio_up_to_date,
                    Toast.LENGTH_SHORT
                  ).show()
                }
              }
            }
          ) {
            Icon(
              Icons.Filled.Refresh,
              contentDescription = stringResource(R.string.reels_audio_check_updates),
              tint = palette.emeraldAccent
            )
          }
        }
        Spacer(modifier = Modifier.height(10.dp))

        AudioManagerSearchField(
          query = qariQuery,
          placeholder = stringResource(R.string.reels_audio_mgr_search_reciter),
          palette = palette,
          onQueryChange = { qariQuery = it }
        )

        Spacer(modifier = Modifier.height(10.dp))

        val filteredInventories = remember(inventories, qariQuery) {
          val q = qariQuery.trim()
          if (q.isEmpty()) inventories
          else inventories.filter { it.qari.name.contains(q, ignoreCase = true) }
        }

        LazyColumn(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 460.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          items(filteredInventories, key = { it.qari.id }) { inv ->
            val hasAudio = inv.downloadedCount > 0 || inv.totalBytes > 0L
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = if (hasAudio) palette.continueBg else palette.surfaceElevated,
              border = BorderStroke(
                1.dp,
                if (hasAudio) palette.emeraldAccent else palette.cardStroke
              ),
              modifier = Modifier
                .fillMaxWidth()
                .clickable {
                  selectedQariId = inv.qari.id
                  surahQuery = ""
                  errorMessage = null
                }
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = inv.qari.name,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                  Spacer(modifier = Modifier.height(2.dp))
                  val statusText = if (hasAudio) {
                    val formattedSize = ReelsAudioStorage.formatStorageSize(inv.totalBytes)
                    if (inv.downloadedCount == 1) {
                      stringResource(R.string.reels_audio_mgr_reciter_stats_one, formattedSize)
                    } else {
                      stringResource(R.string.reels_audio_mgr_reciter_stats, inv.downloadedCount, formattedSize)
                    }
                  } else {
                    stringResource(
                      if (inv.qari.isGapless) R.string.reels_audio_gapless else R.string.reels_audio_ayah_by_ayah
                    )
                  }
                  Text(
                    text = statusText,
                    fontSize = 11.5.sp,
                    fontWeight = if (hasAudio) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (hasAudio) palette.emeraldAccent else palette.textSecondary
                  )
                }

                if (hasAudio) {
                  IconButton(
                    onClick = { confirmDeleteQari = inv },
                    modifier = Modifier.size(36.dp)
                  ) {
                    Icon(
                      imageVector = Icons.Filled.DeleteOutline,
                      contentDescription = stringResource(R.string.reels_delete_pack),
                      tint = MaterialTheme.colorScheme.error,
                      modifier = Modifier.size(19.dp)
                    )
                  }
                }
                Icon(
                  imageVector = Icons.Filled.ChevronRight,
                  contentDescription = null,
                  tint = palette.textSecondary,
                  modifier = Modifier.size(20.dp)
                )
              }
            }
          }
        }
      } else {
        // Level 2: Surahs for Selected Reciter
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          IconButton(
            enabled = !isDownloading,
            onClick = {
              selectedQariId = null
              surahQuery = ""
              errorMessage = null
            },
            modifier = Modifier.size(36.dp)
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = stringResource(R.string.reels_audio_mgr_back_reciters),
              tint = if (isDownloading) palette.textSecondary.copy(alpha = 0.4f) else palette.textPrimary
            )
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = activeInventory.qari.name,
              fontSize = 17.5.sp,
              fontWeight = FontWeight.Bold,
              color = palette.textPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            Text(
              text = stringResource(
                R.string.reels_audio_mgr_qari_detail_stats,
                activeInventory.downloadedCount,
                surahs.size,
                ReelsAudioStorage.formatStorageSize(activeInventory.totalBytes)
              ),
              fontSize = 11.5.sp,
              color = palette.textSecondary
            )
          }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          val allDone = activeInventory.downloadedCount >= surahs.size
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (isDownloading && isBulkDownloading) {
              MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
            } else if (allDone) {
              palette.surfaceElevated
            } else {
              palette.emeraldAccent
            },
            border = if (allDone) BorderStroke(1.dp, palette.cardStroke) else null,
            modifier = Modifier
              .weight(1f)
              .clickable(enabled = (isDownloading && isBulkDownloading) || (!isDownloading && !allDone)) {
                if (isDownloading && isBulkDownloading) {
                  cancelActiveDownload()
                } else {
                  startDownloadAll(activeInventory)
                }
              }
          ) {
            val onAccent = if (palette.isDark) Color(0xFF02241C) else Color.White
            Box(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
              contentAlignment = Alignment.Center
            ) {
              Text(
                text = when {
                  isDownloading && isBulkDownloading -> stringResource(R.string.reels_preview_cancel)
                  allDone -> stringResource(R.string.reels_audio_mgr_all_downloaded)
                  else -> stringResource(R.string.reels_audio_mgr_download_all)
                },
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = when {
                  isDownloading && isBulkDownloading -> MaterialTheme.colorScheme.error
                  allDone -> palette.textSecondary
                  else -> onAccent
                }
              )
            }
          }

          if (activeInventory.totalBytes > 0L) {
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = palette.surfaceElevated,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
              modifier = Modifier.clickable(enabled = !isDownloading) {
                confirmDeleteQari = activeInventory
              }
            ) {
              Text(
                text = stringResource(R.string.reels_audio_mgr_remove_all),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (isDownloading) palette.textSecondary.copy(alpha = 0.4f) else MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
              )
            }
          }
        }

        if (activeDownloadLabel != null) {
          Spacer(modifier = Modifier.height(10.dp))
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = palette.badgeBg,
            border = BorderStroke(1.dp, palette.emeraldAccent.copy(alpha = 0.45f))
          ) {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
              verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text(
                  text = activeDownloadLabel.orEmpty(),
                  fontSize = 11.5.sp,
                  fontWeight = FontWeight.SemiBold,
                  color = palette.textPrimary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                  text = "$activeDownloadPercent%",
                  fontSize = 11.5.sp,
                  fontWeight = FontWeight.Bold,
                  color = palette.emeraldAccent
                )
                if (!isBulkDownloading) {
                  Spacer(modifier = Modifier.width(8.dp))
                  Text(
                    text = stringResource(R.string.reels_preview_cancel),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.clickable(onClick = cancelActiveDownload)
                  )
                }
              }
              LinearProgressIndicator(
                progress = { (activeDownloadPercent / 100f).coerceIn(0f, 1f) },
                modifier = Modifier
                  .fillMaxWidth()
                  .height(3.dp),
                color = palette.emeraldAccent,
                trackColor = palette.cardStroke
              )
            }
          }
        }

        if (errorMessage != null) {
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = errorMessage.orEmpty(),
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.error
          )
        }

        Spacer(modifier = Modifier.height(10.dp))

        AudioManagerSearchField(
          query = surahQuery,
          placeholder = stringResource(R.string.reels_audio_mgr_search_surah),
          palette = palette,
          onQueryChange = { surahQuery = it }
        )

        Spacer(modifier = Modifier.height(8.dp))

        val filteredSurahs = remember(surahs, surahQuery) {
          val q = surahQuery.trim()
          if (q.isEmpty()) surahs
          else surahs.filter { surah ->
            ReelsQuranRepository.matchesSurahQuery(surah, q)
          }
        }

        LazyColumn(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 390.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          items(filteredSurahs, key = { it.number }) { surah ->
            val downloadedSize = activeInventory.downloadedSurahBytes[surah.number]
            val isThisDownloaded = downloadedSize != null
            val isThisDownloading = isDownloading && activeDownloadSura == surah.number
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = if (isThisDownloaded) palette.continueBg else palette.surfaceElevated,
              border = BorderStroke(
                1.dp,
                if (isThisDownloaded) palette.emeraldAccent else palette.cardStroke
              ),
              modifier = Modifier.fillMaxWidth()
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                Surface(
                  shape = RoundedCornerShape(8.dp),
                  color = palette.badgeBg
                ) {
                  Text(
                    text = surah.number.toString(),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.emeraldAccent,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                  )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = surah.name,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                  Text(
                    text = if (isThisDownloaded) {
                      stringResource(
                        R.string.reels_audio_mgr_surah_downloaded_size,
                        ReelsAudioStorage.formatStorageSize(downloadedSize)
                      )
                    } else {
                      stringResource(R.string.reels_verses_count, surah.ayahCount)
                    },
                    fontSize = 11.sp,
                    fontWeight = if (isThisDownloaded) FontWeight.Medium else FontWeight.Normal,
                    color = if (isThisDownloaded) palette.emeraldAccent else palette.textSecondary
                  )
                }
                if (surah.arabicName.isNotBlank()) {
                  Text(
                    text = surah.arabicName,
                    fontSize = 15.sp,
                    color = palette.textPrimary,
                    modifier = Modifier.padding(end = 6.dp)
                  )
                }
                when {
                  isThisDownloading -> {
                    Box(
                      modifier = Modifier.size(34.dp),
                      contentAlignment = Alignment.Center
                    ) {
                      CircularProgressIndicator(
                        progress = { (activeDownloadPercent / 100f).coerceIn(0.05f, 1f) },
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = palette.emeraldAccent
                      )
                    }
                  }
                  isThisDownloaded -> {
                    IconButton(
                      enabled = !isDownloading,
                      onClick = {
                        ReelsAudioStorage.deleteSurah(context, activeInventory.qari, surah.number)
                        inventoryRevision++
                        onAudioChanged()
                      },
                      modifier = Modifier.size(34.dp)
                    ) {
                      Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = stringResource(R.string.reels_delete_pack),
                        tint = if (isDownloading) palette.textSecondary.copy(alpha = 0.4f) else MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                      )
                    }
                  }
                  else -> {
                    IconButton(
                      enabled = !isDownloading,
                      onClick = { startSurahDownload(activeInventory.qari, surah) },
                      modifier = Modifier.size(34.dp)
                    ) {
                      Icon(
                        imageVector = Icons.Filled.CloudDownload,
                        contentDescription = stringResource(R.string.reels_download_badge),
                        tint = if (isDownloading) palette.textSecondary.copy(alpha = 0.4f) else palette.emeraldAccent,
                        modifier = Modifier.size(18.dp)
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }
      Spacer(modifier = Modifier.height(14.dp))
    }
  }

  val pendingDelete = confirmDeleteQari
  if (pendingDelete != null) {
    AlertDialog(
      onDismissRequest = { confirmDeleteQari = null },
      containerColor = palette.surfaceElevated,
      title = {
        Text(
          text = stringResource(R.string.reels_audio_mgr_confirm_remove_title),
          color = palette.textPrimary,
          fontWeight = FontWeight.Bold
        )
      },
      text = {
        Text(
          text = stringResource(
            R.string.reels_audio_mgr_confirm_remove_body,
            pendingDelete.qari.name,
            ReelsAudioStorage.formatStorageSize(pendingDelete.totalBytes)
          ),
          color = palette.textSecondary
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            ReelsAudioStorage.deleteAllForQari(context, pendingDelete.qari)
            confirmDeleteQari = null
            inventoryRevision++
            onAudioChanged()
          }
        ) {
          Text(
            text = stringResource(R.string.reels_delete_pack),
            color = MaterialTheme.colorScheme.error,
            fontWeight = FontWeight.Bold
          )
        }
      },
      dismissButton = {
        TextButton(onClick = { confirmDeleteQari = null }) {
          Text(
            text = stringResource(R.string.reels_preview_cancel),
            color = palette.textSecondary
          )
        }
      }
    )
  }
}

@Composable
private fun AudioManagerSearchField(
  query: String,
  placeholder: String,
  palette: ReelsUiPalette,
  onQueryChange: (String) -> Unit
) {
  TextField(
    value = query,
    onValueChange = onQueryChange,
    singleLine = true,
    placeholder = {
      Text(
        text = placeholder,
        fontSize = 13.sp,
        color = palette.textSecondary
      )
    },
    leadingIcon = {
      Icon(
        imageVector = Icons.Filled.Search,
        contentDescription = null,
        tint = palette.textSecondary,
        modifier = Modifier.size(18.dp)
      )
    },
    trailingIcon = if (query.isNotEmpty()) {
      {
        IconButton(onClick = { onQueryChange("") }) {
          Icon(
            imageVector = Icons.Filled.Close,
            contentDescription = null,
            tint = palette.textSecondary,
            modifier = Modifier.size(18.dp)
          )
        }
      }
    } else {
      null
    },
    shape = RoundedCornerShape(12.dp),
    colors = TextFieldDefaults.colors(
      focusedContainerColor = palette.surfaceElevated,
      unfocusedContainerColor = palette.surfaceElevated,
      focusedIndicatorColor = Color.Transparent,
      unfocusedIndicatorColor = Color.Transparent,
      focusedTextColor = palette.textPrimary,
      unfocusedTextColor = palette.textPrimary
    ),
    modifier = Modifier.fillMaxWidth()
  )
}
