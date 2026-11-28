package com.quran.mobile.feature.sharestudio

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream

/** Shared MediaStore and gallery persistence helpers for PNG cards and exported MP4 videos. */
internal object ShareMediaStoreHelper {

  fun saveMediaToGallery(
    context: Context,
    collection: Uri,
    legacyDirectory: String,
    filename: String,
    mimeType: String,
    relativePath: String,
    logTag: String,
    writePayload: (OutputStream) -> Boolean
  ): String? {
    return try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
          put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
          put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
          put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
          put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values) ?: return null
        try {
          val written = resolver.openOutputStream(uri)?.use { out -> writePayload(out) } ?: false
          if (!written) {
            resolver.delete(uri, null, null)
            return null
          }
          values.clear()
          values.put(MediaStore.MediaColumns.IS_PENDING, 0)
          resolver.update(uri, values, null, null)
          uri.toString()
        } catch (e: Exception) {
          try {
            resolver.delete(uri, null, null)
          } catch (_: Exception) {
          }
          throw e
        }
      } else {
        val hasStoragePermission = ContextCompat.checkSelfPermission(
          context,
          Manifest.permission.WRITE_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasStoragePermission) return null

        @Suppress("DEPRECATION")
        val root = Environment.getExternalStoragePublicDirectory(legacyDirectory)
        val targetDir = File(root, "Quran")
        if (!targetDir.exists() && !targetDir.mkdirs()) return null
        val targetFile = File(targetDir, filename)
        val written = FileOutputStream(targetFile).use { out -> writePayload(out) }
        if (!written) {
          targetFile.delete()
          return null
        }
        MediaScannerConnection.scanFile(
          context.applicationContext,
          arrayOf(targetFile.absolutePath),
          arrayOf(mimeType),
          null
        )
        Uri.fromFile(targetFile).toString()
      }
    } catch (e: Exception) {
      Timber.e(e, "Failed to save %s to gallery", logTag)
      null
    }
  }

  fun saveBitmapToGallery(
    context: Context,
    bitmap: Bitmap,
    data: AyahShareCardData? = null
  ): Boolean {
    if (bitmap.isRecycled) return false
    val filename = AyahCardBitmapRenderer.buildExportFileName(
      extension = "png",
      startSura = data?.startSura ?: 0,
      startAyah = data?.startAyah ?: 0,
      endSura = data?.endSura ?: 0,
      endAyah = data?.endAyah ?: 0
    )
    return saveMediaToGallery(
      context = context,
      collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
      legacyDirectory = Environment.DIRECTORY_PICTURES,
      filename = filename,
      mimeType = "image/png",
      relativePath = "${Environment.DIRECTORY_PICTURES}/Quran",
      logTag = "image"
    ) { out ->
      bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
    } != null
  }

  fun saveVideoToGallery(context: Context, videoFile: File, displayName: String = videoFile.name): String? {
    if (!videoFile.exists() || videoFile.length() <= 0L) return null
    return saveMediaToGallery(
      context = context,
      collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
      legacyDirectory = Environment.DIRECTORY_MOVIES,
      filename = displayName,
      mimeType = "video/mp4",
      relativePath = "${Environment.DIRECTORY_MOVIES}/Quran",
      logTag = "video"
    ) { out ->
      videoFile.inputStream().use { input -> input.copyTo(out) > 0L }
    }
  }
}
