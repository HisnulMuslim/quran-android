package com.quran.mobile.feature.sharestudio

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import androidx.core.content.FileProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.roundToInt

/** Metadata record for a generated video stored inside the app's persistent gallery directory. */
data class GeneratedVideoItem(
  val id: String,
  val fileName: String,
  val thumbnailFileName: String? = null,
  val title: String,
  val sura: Int,
  val startAyah: Int,
  val endAyah: Int,
  val qariId: Int,
  val qariName: String,
  val durationMs: Long,
  val width: Int,
  val height: Int,
  val fileSizeBytes: Long,
  val wordHighlightEnabled: Boolean,
  val createdAtMs: Long,
  val savedMediaUri: String? = null
)

/**
 * Manages persistent generated MP4 videos inside `filesDir/shared_exports/gallery`, keeping
 * them independent of transient export cleanup and directly shareable via [FileProvider].
 */
object GeneratedVideoLibrary {

  private const val GALLERY_SUBDIR = "shared_exports/gallery"
  private const val INDEX_FILE_NAME = "index.json"
  private const val THUMB_MAX_WIDTH_PX = 360

  private val lock = Any()
  private var loaded = false
  private val _itemsFlow = MutableStateFlow<List<GeneratedVideoItem>>(emptyList())
  val itemsFlow: StateFlow<List<GeneratedVideoItem>> = _itemsFlow.asStateFlow()

  fun galleryDir(context: Context): File =
    File(context.applicationContext.filesDir, GALLERY_SUBDIR).apply { mkdirs() }

  fun videoFile(context: Context, item: GeneratedVideoItem): File =
    File(galleryDir(context), item.fileName)

  fun thumbnailFile(context: Context, item: GeneratedVideoItem): File? =
    item.thumbnailFileName?.takeIf { it.isNotBlank() }?.let { File(galleryDir(context), it) }

  fun listVideos(context: Context, forceReload: Boolean = false): List<GeneratedVideoItem> {
    val appCtx = context.applicationContext
    synchronized(lock) {
      if (!loaded || forceReload) {
        val dir = galleryDir(appCtx)
        val parsed = readIndexLocked(dir)
        val valid = parsed.filter { File(dir, it.fileName).let { f -> f.isFile && f.length() > 0L } }
          .sortedByDescending { it.createdAtMs }
        if (valid.size != parsed.size) {
          writeIndexLocked(dir, valid)
        }
        _itemsFlow.value = valid
        loaded = true
      }
      return _itemsFlow.value
    }
  }

  fun findById(context: Context, id: String): GeneratedVideoItem? =
    listVideos(context).firstOrNull { it.id == id }

  /**
   * Archives [sourceFile] into `shared_exports/gallery`, extracts thumbnail/duration metadata
   * safely, and updates [itemsFlow]. If [moveFile] is true, deletes [sourceFile] after copying
   * (or renames directly).
   */
  fun registerGeneratedVideo(
    context: Context,
    sourceFile: File,
    title: String,
    sura: Int,
    startAyah: Int,
    endAyah: Int,
    qariId: Int,
    qariName: String,
    wordHighlightEnabled: Boolean,
    moveFile: Boolean = true,
    createdAtMs: Long = System.currentTimeMillis()
  ): GeneratedVideoItem {
    require(sourceFile.exists() && sourceFile.length() > 0L) {
      "Cannot register missing or empty video file: ${sourceFile.absolutePath}"
    }
    val appCtx = context.applicationContext
    val dir = galleryDir(appCtx)
    val id = UUID.randomUUID().toString()
    val cleanBase = sourceFile.nameWithoutExtension.ifBlank { "quran_video" }
    val targetFileName = "${cleanBase}_${id.take(6)}.mp4"
    val targetFile = File(dir, targetFileName)

    if (moveFile) {
      if (!sourceFile.renameTo(targetFile)) {
        sourceFile.inputStream().use { input ->
          FileOutputStream(targetFile).use { output -> input.copyTo(output) }
        }
        sourceFile.delete()
      }
    } else {
      sourceFile.inputStream().use { input ->
        FileOutputStream(targetFile).use { output -> input.copyTo(output) }
      }
    }

    val (durationMs, width, height, thumbName) = extractVideoDetailsAndThumb(dir, id, targetFile)
    val item = GeneratedVideoItem(
      id = id,
      fileName = targetFileName,
      thumbnailFileName = thumbName,
      title = title.ifBlank { "Quran Video" },
      sura = sura,
      startAyah = startAyah,
      endAyah = endAyah,
      qariId = qariId,
      qariName = qariName,
      durationMs = durationMs,
      width = width,
      height = height,
      fileSizeBytes = targetFile.length(),
      wordHighlightEnabled = wordHighlightEnabled,
      createdAtMs = createdAtMs,
      savedMediaUri = null
    )

    synchronized(lock) {
      val current = if (loaded) _itemsFlow.value else readIndexLocked(dir)
      val next = (listOf(item) + current.filterNot { it.id == item.id })
        .filter { File(dir, it.fileName).let { f -> f.isFile && f.length() > 0L } }
        .sortedByDescending { it.createdAtMs }
      writeIndexLocked(dir, next)
      _itemsFlow.value = next
      loaded = true
    }
    return item
  }

  fun markSavedToDevice(context: Context, id: String, savedMediaUri: String?): GeneratedVideoItem? {
    if (savedMediaUri.isNullOrBlank()) return findById(context, id)
    val appCtx = context.applicationContext
    synchronized(lock) {
      val dir = galleryDir(appCtx)
      val current = listVideos(appCtx)
      var updatedItem: GeneratedVideoItem? = null
      val next = current.map { existing ->
        if (existing.id == id) {
          existing.copy(savedMediaUri = savedMediaUri).also { updatedItem = it }
        } else {
          existing
        }
      }
      if (updatedItem != null) {
        writeIndexLocked(dir, next)
        _itemsFlow.value = next
      }
      return updatedItem
    }
  }

  fun saveToDevicePhotos(context: Context, id: String): Boolean {
    val item = findById(context, id) ?: return false
    val file = videoFile(context, item)
    if (!file.exists() || file.length() <= 0L) return false
    val displayName = AyahCardBitmapRenderer.buildExportFileName(
      extension = "mp4",
      startSura = item.sura,
      startAyah = item.startAyah,
      endSura = item.endAyah,
      endAyah = item.endAyah
    )
    val savedUri = ShareMediaStoreHelper.saveVideoToGallery(
      context = context,
      videoFile = file,
      displayName = displayName
    ) ?: return false
    markSavedToDevice(context, id, savedUri)
    return true
  }

  fun deleteVideo(context: Context, id: String): Boolean {
    val appCtx = context.applicationContext
    synchronized(lock) {
      val dir = galleryDir(appCtx)
      val current = listVideos(appCtx)
      val target = current.firstOrNull { it.id == id } ?: return false
      runCatching { File(dir, target.fileName).delete() }
      target.thumbnailFileName?.let { runCatching { File(dir, it).delete() } }
      val next = current.filterNot { it.id == id }
      writeIndexLocked(dir, next)
      _itemsFlow.value = next
      return true
    }
  }

  fun deleteAllVideos(context: Context): Int {
    val appCtx = context.applicationContext
    synchronized(lock) {
      val dir = galleryDir(appCtx)
      val current = listVideos(appCtx)
      current.forEach { target ->
        runCatching { File(dir, target.fileName).delete() }
        target.thumbnailFileName?.let { runCatching { File(dir, it).delete() } }
      }
      writeIndexLocked(dir, emptyList())
      _itemsFlow.value = emptyList()
      loaded = true
      return current.size
    }
  }

  fun buildShareIntent(
    context: Context,
    item: GeneratedVideoItem,
    captionText: String? = null
  ): Intent? {
    val file = videoFile(context, item)
    if (!file.exists() || file.length() <= 0L) return null
    val authority = ShareStudioHostProvider.resolve(context).fileProviderAuthority
    val uri = FileProvider.getUriForFile(context, authority, file)
    return Intent(Intent.ACTION_SEND).apply {
      type = "video/mp4"
      putExtra(Intent.EXTRA_STREAM, uri)
      if (!captionText.isNullOrBlank()) {
        putExtra(Intent.EXTRA_TEXT, captionText)
      }
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
  }

  internal fun resetMemoryCacheForTests() {
    synchronized(lock) {
      loaded = false
      _itemsFlow.value = emptyList()
    }
  }

  private data class ExtractedVideoDetails(
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val thumbFileName: String?
  )

  private fun extractVideoDetailsAndThumb(
    dir: File,
    id: String,
    videoFile: File
  ): ExtractedVideoDetails {
    val retriever = MediaMetadataRetriever()
    return try {
      retriever.setDataSource(videoFile.absolutePath)
      val dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
        ?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
      val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
        ?.toIntOrNull()?.coerceAtLeast(0) ?: 0
      val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
        ?.toIntOrNull()?.coerceAtLeast(0) ?: 0
      val thumbName = runCatching {
        val raw = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
          ?: return@runCatching null
        val scaled = if (raw.width > THUMB_MAX_WIDTH_PX) {
          val ratio = THUMB_MAX_WIDTH_PX.toFloat() / raw.width.toFloat()
          val dstH = (raw.height * ratio).roundToInt().coerceAtLeast(1)
          Bitmap.createScaledBitmap(raw, THUMB_MAX_WIDTH_PX, dstH, true)
        } else {
          raw
        }
        try {
          val fileName = "thumb_${id.take(12)}.jpg"
          val out = File(dir, fileName)
          FileOutputStream(out).use { stream ->
            scaled.compress(Bitmap.CompressFormat.JPEG, 84, stream)
          }
          if (out.exists() && out.length() > 0L) fileName else null
        } finally {
          if (scaled !== raw) scaled.recycle()
          raw.recycle()
        }
      }.getOrNull()
      ExtractedVideoDetails(dur, w, h, thumbName)
    } catch (t: Throwable) {
      Timber.d(t, "Could not inspect video metadata cleanly for %s", videoFile.name)
      ExtractedVideoDetails(0L, 0, 0, null)
    } finally {
      runCatching { retriever.release() }
    }
  }

  private fun readIndexLocked(dir: File): List<GeneratedVideoItem> {
    val file = File(dir, INDEX_FILE_NAME)
    if (!file.exists() || file.length() <= 0L) return emptyList()
    return runCatching {
      val arr = JSONArray(file.readText())
      buildList(arr.length()) {
        for (i in 0 until arr.length()) {
          val obj = arr.optJSONObject(i) ?: continue
          val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
          val fileName = obj.optString("fileName").takeIf { it.isNotBlank() } ?: continue
          add(
            GeneratedVideoItem(
              id = id,
              fileName = fileName,
              thumbnailFileName = obj.optString("thumbnailFileName").takeIf { it.isNotBlank() },
              title = obj.optString("title", "Quran Video"),
              sura = obj.optInt("sura", 0),
              startAyah = obj.optInt("startAyah", 0),
              endAyah = obj.optInt("endAyah", 0),
              qariId = obj.optInt("qariId", 0),
              qariName = obj.optString("qariName", ""),
              durationMs = obj.optLong("durationMs", 0L),
              width = obj.optInt("width", 0),
              height = obj.optInt("height", 0),
              fileSizeBytes = obj.optLong("fileSizeBytes", 0L),
              wordHighlightEnabled = obj.optBoolean("wordHighlightEnabled", false),
              createdAtMs = obj.optLong("createdAtMs", 0L),
              savedMediaUri = obj.optString("savedMediaUri").takeIf { it.isNotBlank() }
            )
          )
        }
      }
    }.getOrElse {
      Timber.e(it, "Failed to read generated video gallery index")
      emptyList()
    }
  }

  private fun writeIndexLocked(dir: File, items: List<GeneratedVideoItem>) {
    val arr = JSONArray()
    items.forEach { item ->
      arr.put(
        JSONObject().apply {
          put("id", item.id)
          put("fileName", item.fileName)
          item.thumbnailFileName?.let { put("thumbnailFileName", it) }
          put("title", item.title)
          put("sura", item.sura)
          put("startAyah", item.startAyah)
          put("endAyah", item.endAyah)
          put("qariId", item.qariId)
          put("qariName", item.qariName)
          put("durationMs", item.durationMs)
          put("width", item.width)
          put("height", item.height)
          put("fileSizeBytes", item.fileSizeBytes)
          put("wordHighlightEnabled", item.wordHighlightEnabled)
          put("createdAtMs", item.createdAtMs)
          item.savedMediaUri?.let { put("savedMediaUri", it) }
        }
      )
    }
    val target = File(dir, INDEX_FILE_NAME)
    val tmp = File(dir, "$INDEX_FILE_NAME.tmp")
    tmp.writeText(arr.toString())
    if (target.exists()) target.delete()
    if (!tmp.renameTo(target)) {
      target.writeText(arr.toString())
      tmp.delete()
    }
  }
}
