package com.hisnulmuslimdua.reels

import android.content.Context
import com.quran.mobile.feature.sharestudio.RemoteBackgroundRepository
import java.io.File
import java.util.Locale

/**
 * Calculates and clears transient on-disk and in-memory caches (`cacheDir`, `externalCacheDir`,
 * stray temp files under `filesDir/shared_exports`) without removing persisted My Videos,
 * downloaded translations, or Offline Audio Manager surahs.
 */
object ReelsCacheManager {

  private const val SHARED_EXPORTS_DIR = "shared_exports"
  private const val PRESERVED_GALLERY_DIR = "gallery"
  private const val PRESERVED_JOBS_DIR = "jobs"

  fun calculateCacheSizeBytes(context: Context): Long {
    val appCtx = context.applicationContext
    var total = 0L
    total += directorySizeBytes(appCtx.cacheDir)
    appCtx.externalCacheDir?.let { ext ->
      if (ext.canonicalPathSafe() != appCtx.cacheDir.canonicalPathSafe()) {
        total += directorySizeBytes(ext)
      }
    }
    val sharedExports = File(appCtx.filesDir, SHARED_EXPORTS_DIR)
    if (sharedExports.isDirectory) {
      sharedExports.listFiles()?.forEach { child ->
        if (child.name != PRESERVED_GALLERY_DIR && child.name != PRESERVED_JOBS_DIR) {
          total += directorySizeBytes(child)
        }
      }
    }
    return total
  }

  fun clearAppCache(context: Context): Long {
    val appCtx = context.applicationContext
    val before = calculateCacheSizeBytes(appCtx)

    RemoteBackgroundRepository.clearMemoryCache()
    ReelsWordTimingEngine.clearInMemoryCaches()

    deleteChildren(appCtx.cacheDir)
    appCtx.externalCacheDir?.let { ext ->
      if (ext.canonicalPathSafe() != appCtx.cacheDir.canonicalPathSafe()) {
        deleteChildren(ext)
      }
    }
    val sharedExports = File(appCtx.filesDir, SHARED_EXPORTS_DIR)
    if (sharedExports.isDirectory) {
      sharedExports.listFiles()?.forEach { child ->
        if (child.name != PRESERVED_GALLERY_DIR && child.name != PRESERVED_JOBS_DIR) {
          runCatching { child.deleteRecursively() }
        }
      }
    }

    val after = calculateCacheSizeBytes(appCtx)
    return (before - after).coerceAtLeast(0L)
  }

  fun formatCacheSize(bytes: Long): String {
    if (bytes <= 0L) return "0 KB"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb.coerceAtLeast(1.0))
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
    val gb = mb / 1024.0
    return String.format(Locale.US, "%.2f GB", gb)
  }

  private fun directorySizeBytes(root: File?): Long {
    if (root == null || !root.exists()) return 0L
    if (root.isFile) return root.length()
    var sum = 0L
    root.listFiles()?.forEach { child ->
      sum += directorySizeBytes(child)
    }
    return sum
  }

  private fun deleteChildren(dir: File?) {
    if (dir == null || !dir.isDirectory) return
    dir.listFiles()?.forEach { child ->
      runCatching { child.deleteRecursively() }
    }
  }

  private fun File.canonicalPathSafe(): String =
    runCatching { canonicalPath }.getOrDefault(absolutePath)
}
