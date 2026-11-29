package com.quran.labs.androidquran.share

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.graphics.Typeface
import androidx.preference.PreferenceManager
import com.quran.labs.androidquran.BuildConfig
import com.quran.labs.androidquran.QuranApplication
import com.quran.labs.androidquran.R
import com.quran.labs.androidquran.data.Constants
import com.quran.labs.androidquran.database.SuraTimingDatabaseHandler
import com.quran.labs.androidquran.ui.util.TypefaceManager
import com.quran.labs.androidquran.util.AudioUtils
import com.quran.labs.androidquran.util.QuranFileUtils
import com.quran.mobile.di.qualifier.ApplicationContext
import com.quran.mobile.feature.sharestudio.ShareStudioDependencies
import com.quran.mobile.feature.sharestudio.ShareStudioQari
import okhttp3.OkHttpClient
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppShareStudioDependencies @Inject constructor(
  @ApplicationContext private val appContext: Context,
  private val audioUtils: AudioUtils,
  private val quranFileUtils: QuranFileUtils,
  override val okHttpClient: OkHttpClient
) : ShareStudioDependencies {

  override val fileProviderAuthority: String
    get() = appContext.getString(R.string.file_authority)

  override val useDebugBackgroundCatalog: Boolean = BuildConfig.DEBUG

  override val brandIconResId: Int = R.mipmap.ic_launcher
  override val brandDisplayName: String
    get() = appContext.getString(R.string.app_name)

  override fun getAvailableQaris(): List<ShareStudioQari> {
    return audioUtils.getQariList(appContext).map { qari ->
      val localDirPath = audioUtils.getLocalQariUrl(qari)
        ?: appContext.cacheDir.resolve("share_audio/${qari.path}").absolutePath + File.separator
      val dbName = qari.databaseName
      ShareStudioQari(
        id = qari.id,
        name = qari.name,
        url = audioUtils.getQariUrl(qari),
        localDirPath = localDirPath,
        isGapless = qari.isGapless,
        databaseName = dbName,
        databasePath = audioUtils.getQariDatabasePathIfGapless(qari),
        gaplessDatabaseZipUrl = dbName?.let {
          quranFileUtils.gaplessDatabaseRootUrl + it + AudioUtils.ZIP_EXTENSION
        }
      )
    }
  }

  override fun getDefaultQariId(): Int {
    val qaris = audioUtils.getQariList(appContext)
    val prefId = PreferenceManager.getDefaultSharedPreferences(appContext)
      .getInt(Constants.PREF_DEFAULT_QARI, 9)
    return qaris.firstOrNull { it.id == prefId }?.id
      ?: qaris.firstOrNull { it.id == 9 }?.id
      ?: qaris.firstOrNull()?.id
      ?: 9
  }

  override fun clearTimingDatabaseCache(dbPath: String) {
    SuraTimingDatabaseHandler.clearDatabaseHandlerIfExists(dbPath)
  }

  override fun queryGaplessAyahTimings(dbPath: String, sura: Int): List<Pair<Int, Long>>? {
    val handler = SuraTimingDatabaseHandler.getDatabaseHandler(dbPath)
    val cursor = handler.getAyahTimings(sura) ?: return null
    val rows = mutableListOf<Pair<Int, Long>>()
    cursor.use { c ->
      while (c.moveToNext()) {
        rows.add(c.getInt(1) to c.getLong(2))
      }
    }
    return rows.takeIf { it.isNotEmpty() }
  }

  override fun loadUthmaniFallbackTypeface(context: Context): Typeface =
    TypefaceManager.getUthmaniTypeface(context)

  override fun loadHafsAyahNumberTypeface(context: Context): Typeface =
    TypefaceManager.getHafsAyahNumberTypeface(context)

  override fun loadTafseerFallbackTypeface(context: Context): Typeface =
    TypefaceManager.getTafseerTypeface(context)

  override fun refreshLocale(activity: Activity) {
    (appContext as? QuranApplication)?.refreshLocale(activity, false)
  }

  override fun isDarkTheme(context: Context): Boolean {
    val prefTheme = PreferenceManager.getDefaultSharedPreferences(context)
      .getString(Constants.PREF_APP_THEME, "dark")
    return when (prefTheme) {
      "dark" -> true
      "light" -> false
      else -> {
        val nightFlags = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        nightFlags == Configuration.UI_MODE_NIGHT_YES
      }
    }
  }
}
