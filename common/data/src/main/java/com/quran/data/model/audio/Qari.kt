package com.quran.data.model.audio

import androidx.annotation.StringRes

data class Qari(
  val id: Int,
  @StringRes val nameResource: Int,
  val url: String,
  val path: String,
  val hasGaplessAlternative: Boolean,
  val db: String? = null,
  val customName: String? = null,
  val customDatabaseZipUrl: String? = null,
  val customUrlPattern: String? = null
) {
  val databaseName = if (db.isNullOrEmpty()) null else db
  val isGapless: Boolean = databaseName != null

  /** Returns the formatted audio URL pattern, preserving explicit `%d`/`%03d` templates. */
  fun urlPattern(): String {
    customUrlPattern?.takeIf { it.isNotBlank() }?.let { return it }
    return if (url.endsWith(".mp3", ignoreCase = true) || '%' in url) {
      url
    } else {
      val normalized = if (url.endsWith("/")) url else "$url/"
      normalized + if (isGapless) "%03d.mp3" else "%03d%03d.mp3"
    }
  }
}
