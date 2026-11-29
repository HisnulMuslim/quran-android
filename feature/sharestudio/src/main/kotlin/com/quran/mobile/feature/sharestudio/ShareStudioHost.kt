package com.quran.mobile.feature.sharestudio

import android.app.Activity
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.res.Configuration
import android.graphics.Typeface
import android.text.TextPaint
import android.text.style.MetricAffectingSpan
import androidx.annotation.DrawableRes
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

data class ShareStudioQari(
  val id: Int,
  val name: String,
  val url: String,
  val localDirPath: String,
  val isGapless: Boolean,
  val databaseName: String?,
  val databasePath: String?,
  val gaplessDatabaseZipUrl: String?
)

data class StudioWordTimingSpan(
  val wordNumber: Int,
  val startMs: Long,
  val endMs: Long,
  val charRanges: List<IntRange>
)

data class ShareStudioSurah(
  val number: Int,
  val name: String,
  val arabicName: String = "",
  val ayahCount: Int
)

interface ShareStudioDependencies {
  val okHttpClient: OkHttpClient
  val fileProviderAuthority: String
  val useDebugBackgroundCatalog: Boolean
  @get:DrawableRes
  val brandIconResId: Int?
    get() = null
  val brandDisplayName: String
    get() = "Video Quran"

  fun getAvailableQaris(): List<ShareStudioQari>
  fun getDefaultQariId(): Int
  fun clearTimingDatabaseCache(dbPath: String)
  fun queryGaplessAyahTimings(dbPath: String, sura: Int): List<Pair<Int, Long>>?
  fun getSurahAyahCount(sura: Int): Int = 0
  fun getSurahCatalog(): List<ShareStudioSurah> = emptyList()
  fun getPreferredInitialVideoVerse(): Pair<Int, Int>? = null
  fun supportsWordHighlight(qariId: Int): Boolean = false
  fun queryAyahWordHighlightSpans(
    qariId: Int,
    sura: Int,
    ayah: Int,
    arabicText: String
  ): List<StudioWordTimingSpan> = emptyList()
  suspend fun loadAyahRangeCardData(
    context: Context,
    sura: Int,
    startAyah: Int,
    endAyah: Int
  ): AyahShareCardData? = null

  fun loadUthmaniFallbackTypeface(context: Context): Typeface = Typeface.DEFAULT
  fun loadHafsAyahNumberTypeface(context: Context): Typeface =
    loadFontFromAssetsOrDefault(context, "uthmanic_hafs_ver13.ttf")

  fun loadTafseerFallbackTypeface(context: Context): Typeface =
    loadFontFromAssetsOrDefault(context, "kitab.ttf")

  fun refreshLocale(activity: Activity) {}

  fun isDarkTheme(context: Context): Boolean {
    val nightFlags = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
    return nightFlags == Configuration.UI_MODE_NIGHT_YES
  }
}

interface ShareStudioHost {
  val shareStudioDependencies: ShareStudioDependencies
}

internal object ShareStudioHostProvider {
  @Volatile
  private var testOverrideDependencies: ShareStudioDependencies? = null

  private val fallbackClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .connectTimeout(15, TimeUnit.SECONDS)
      .readTimeout(30, TimeUnit.SECONDS)
      .build()
  }

  internal fun setTestDependencies(dependencies: ShareStudioDependencies?) {
    testOverrideDependencies = dependencies
  }

  fun resolve(context: Context): ShareStudioDependencies {
    testOverrideDependencies?.let { return it }
    val app = context.applicationContext
    if (app is ShareStudioHost) {
      return app.shareStudioDependencies
    }
    val isDebuggable = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    return object : ShareStudioDependencies {
      override val okHttpClient: OkHttpClient = fallbackClient
      override val fileProviderAuthority: String = "${context.packageName}.fileprovider"
      override val useDebugBackgroundCatalog: Boolean = isDebuggable
      override val brandIconResId: Int = context.applicationInfo.icon
      override fun getAvailableQaris(): List<ShareStudioQari> = emptyList()
      override fun getDefaultQariId(): Int = 0
      override fun clearTimingDatabaseCache(dbPath: String) {}
      override fun queryGaplessAyahTimings(dbPath: String, sura: Int): List<Pair<Int, Long>>? = null
    }
  }
}

internal fun loadFontFromAssetsOrDefault(context: Context, assetName: String): Typeface {
  return try {
    Typeface.createFromAsset(context.assets, assetName)
  } catch (_: Exception) {
    Typeface.DEFAULT
  }
}

class StudioHafsAyahNumberSpan(context: Context) : MetricAffectingSpan() {
  private val typeFace = ShareStudioHostProvider.resolve(context).loadHafsAyahNumberTypeface(context)

  override fun updateDrawState(ds: TextPaint) {
    ds.typeface = typeFace
  }

  override fun updateMeasureState(paint: TextPaint) {
    paint.typeface = typeFace
  }
}
