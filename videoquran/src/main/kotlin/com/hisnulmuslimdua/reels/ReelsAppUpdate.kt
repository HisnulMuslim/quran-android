package com.hisnulmuslimdua.reels

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.edit
import androidx.core.content.pm.PackageInfoCompat
import androidx.core.net.toUri
import com.google.firebase.FirebaseApp
import com.google.firebase.ktx.Firebase
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.ktx.remoteConfig
import com.google.firebase.remoteconfig.ktx.remoteConfigSettings
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber

data class ReelsAppUpdatePrompt(
  val isForced: Boolean,
  val targetVersion: Int,
  val message: String?,
  val storeUrl: String?
)

/**
 * Optional and mandatory app update checks backed by Firebase Remote Config.
 *
 * Remote Config keys (shared Firebase project `com-quran-video`):
 * - `android_min_version` (Long): minimum supported versionCode; lower versions are blocked.
 * - `android_latest_version` (Long): latest published versionCode; lower versions get a postponable prompt.
 * - `update_postpone_days` (Long): days to snooze optional prompts (default 3, clamped 1..30).
 * - `update_message` (String): optional custom message shown in the prompt.
 * - `android_store_url` (String): optional Play Store URL override.
 */
object ReelsAppUpdate {

  internal const val KEY_ANDROID_MIN_VERSION = "android_min_version"
  internal const val KEY_ANDROID_LATEST_VERSION = "android_latest_version"
  internal const val KEY_POSTPONE_DAYS = "update_postpone_days"
  internal const val KEY_UPDATE_MESSAGE = "update_message"
  internal const val KEY_ANDROID_STORE_URL = "android_store_url"

  private const val PREFS_NAME = "reels_app_update_prefs"
  private const val PREF_POSTPONE_UNTIL = "postpone_until"
  private const val PREF_POSTPONED_VERSION = "postponed_version"

  internal const val DEFAULT_POSTPONE_DAYS = 3
  private const val MIN_POSTPONE_DAYS = 1
  private const val MAX_POSTPONE_DAYS = 30
  private const val RELEASE_FETCH_INTERVAL_SECONDS = 6L * 60L * 60L

  private val configured = AtomicBoolean(false)
  private val _prompt = MutableStateFlow<ReelsAppUpdatePrompt?>(null)
  val prompt: StateFlow<ReelsAppUpdatePrompt?> = _prompt.asStateFlow()

  internal fun clampPostponeDays(raw: Long): Int =
    if (raw <= 0L) DEFAULT_POSTPONE_DAYS else raw.coerceIn(MIN_POSTPONE_DAYS.toLong(), MAX_POSTPONE_DAYS.toLong()).toInt()

  internal fun evaluate(
    currentVersionCode: Int,
    minVersionCode: Int,
    latestVersionCode: Int,
    message: String?,
    storeUrl: String?,
    postponedVersion: Int,
    postponeUntilMillis: Long,
    nowMillis: Long
  ): ReelsAppUpdatePrompt? {
    val cleanMessage = message?.trim()?.takeIf { it.isNotEmpty() }
    val cleanStoreUrl = storeUrl?.trim()?.takeIf { it.isNotEmpty() }

    if (minVersionCode > 0 && currentVersionCode < minVersionCode) {
      return ReelsAppUpdatePrompt(
        isForced = true,
        targetVersion = minVersionCode,
        message = cleanMessage,
        storeUrl = cleanStoreUrl
      )
    }

    if (latestVersionCode > 0 && currentVersionCode < latestVersionCode) {
      val isSnoozed = postponedVersion == latestVersionCode && nowMillis < postponeUntilMillis
      if (!isSnoozed) {
        return ReelsAppUpdatePrompt(
          isForced = false,
          targetVersion = latestVersionCode,
          message = cleanMessage,
          storeUrl = cleanStoreUrl
        )
      }
    }

    return null
  }

  fun check(context: Context) {
    val appContext = context.applicationContext ?: context
    val hasFirebase = runCatching { FirebaseApp.getApps(appContext).isNotEmpty() }.getOrDefault(false)
    if (!hasFirebase) return

    val rc = runCatching {
      Firebase.remoteConfig.apply {
        if (configured.compareAndSet(false, true)) {
          val settings = remoteConfigSettings {
            minimumFetchIntervalInSeconds = if (BuildConfig.DEBUG) 0L else RELEASE_FETCH_INTERVAL_SECONDS
          }
          setConfigSettingsAsync(settings)
          setDefaultsAsync(
            mapOf(
              KEY_ANDROID_MIN_VERSION to 0L,
              KEY_ANDROID_LATEST_VERSION to 0L,
              KEY_POSTPONE_DAYS to DEFAULT_POSTPONE_DAYS.toLong(),
              KEY_UPDATE_MESSAGE to "",
              KEY_ANDROID_STORE_URL to ""
            )
          )
        }
      }
    }.getOrElse { error ->
      Timber.w(error, "FirebaseRemoteConfig unavailable")
      return
    }

    // Apply cached activated values immediately so mandatory updates can't be bypassed offline.
    applyConfig(appContext, rc)

    runCatching {
      rc.fetchAndActivate().addOnCompleteListener { task ->
        if (!task.isSuccessful) {
          Timber.w(task.exception, "Remote Config fetchAndActivate failed")
        }
        applyConfig(appContext, rc)
      }
    }.onFailure { error ->
      Timber.w(error, "Remote Config fetchAndActivate threw")
    }
  }

  fun postpone(context: Context) {
    val current = _prompt.value ?: return
    if (current.isForced) return

    val appContext = context.applicationContext ?: context
    val rawDays = runCatching {
      if (FirebaseApp.getApps(appContext).isNotEmpty()) {
        Firebase.remoteConfig.getLong(KEY_POSTPONE_DAYS)
      } else {
        DEFAULT_POSTPONE_DAYS.toLong()
      }
    }.getOrDefault(DEFAULT_POSTPONE_DAYS.toLong())

    val days = clampPostponeDays(rawDays)
    val postponeUntil = System.currentTimeMillis() + days * 86_400_000L
    appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
      putInt(PREF_POSTPONED_VERSION, current.targetVersion)
      putLong(PREF_POSTPONE_UNTIL, postponeUntil)
    }
    _prompt.value = null
  }

  fun openStore(context: Context, storeUrl: String?) {
    val cleanUrl = storeUrl?.trim()?.takeIf { it.isNotEmpty() }
    if (cleanUrl != null && (cleanUrl.startsWith("https://") || cleanUrl.startsWith("http://") || cleanUrl.startsWith("market://"))) {
      val opened = runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, cleanUrl.toUri()))
      }.isSuccess
      if (opened) return
    }
    ReelsAppInfoActions.openRateApp(context)
  }

  private fun applyConfig(appContext: Context, rc: FirebaseRemoteConfig) {
    val minVersion = runCatching { rc.getLong(KEY_ANDROID_MIN_VERSION).toInt() }.getOrDefault(0)
    val latestVersion = runCatching { rc.getLong(KEY_ANDROID_LATEST_VERSION).toInt() }.getOrDefault(0)
    val message = runCatching { rc.getString(KEY_UPDATE_MESSAGE) }.getOrNull()
    val storeUrl = runCatching { rc.getString(KEY_ANDROID_STORE_URL) }.getOrNull()

    val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val postponedVersion = prefs.getInt(PREF_POSTPONED_VERSION, 0)
    val postponeUntil = prefs.getLong(PREF_POSTPONE_UNTIL, 0L)

    _prompt.value = evaluate(
      currentVersionCode = currentVersionCode(appContext),
      minVersionCode = minVersion,
      latestVersionCode = latestVersion,
      message = message,
      storeUrl = storeUrl,
      postponedVersion = postponedVersion,
      postponeUntilMillis = postponeUntil,
      nowMillis = System.currentTimeMillis()
    )
  }

  private fun currentVersionCode(context: Context): Int {
    val pi = runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull()
    return pi?.let { PackageInfoCompat.getLongVersionCode(it).toInt() } ?: BuildConfig.VERSION_CODE
  }
}

@Composable
fun ReelsAppUpdateHost() {
  val prompt by ReelsAppUpdate.prompt.collectAsState()
  val active = prompt ?: return
  val context = LocalContext.current

  ReelsAppTheme(
    darkTheme = ReelsPreferences.isAppDarkTheme(context),
    darkStyle = ReelsPreferences.getDarkThemeStyle(context)
  ) {
    val palette = LocalReelsPalette.current
    if (active.isForced) {
      Dialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)
      ) {
        Surface(
          shape = RoundedCornerShape(22.dp),
          color = palette.cardSurface,
          border = BorderStroke(1.dp, palette.cardStroke)
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 24.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            Icon(
              imageVector = Icons.Filled.SystemUpdate,
              contentDescription = null,
              tint = palette.accentFill,
              modifier = Modifier.size(36.dp)
            )
            Text(
              text = stringResource(R.string.reels_update_required_title),
              color = palette.textPrimary,
              fontSize = 19.sp,
              fontWeight = FontWeight.Bold,
              textAlign = TextAlign.Center
            )
            Text(
              text = active.message ?: stringResource(R.string.reels_update_required_message),
              color = palette.textSecondary,
              fontSize = 14.sp,
              lineHeight = 20.sp,
              textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Button(
              onClick = { ReelsAppUpdate.openStore(context, active.storeUrl) },
              colors = ButtonDefaults.buttonColors(
                containerColor = palette.accentFill,
                contentColor = palette.onAccentFill
              ),
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
            ) {
              Text(
                text = stringResource(R.string.reels_update_now),
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
              )
            }
          }
        }
      }
    } else {
      AlertDialog(
        onDismissRequest = { ReelsAppUpdate.postpone(context) },
        containerColor = palette.cardSurface,
        titleContentColor = palette.textPrimary,
        textContentColor = palette.textSecondary,
        title = {
          Text(
            text = stringResource(R.string.reels_update_available_title),
            fontWeight = FontWeight.Bold
          )
        },
        text = {
          Text(
            text = active.message ?: stringResource(R.string.reels_update_available_message),
            fontSize = 14.sp,
            lineHeight = 20.sp
          )
        },
        confirmButton = {
          Button(
            onClick = {
              ReelsAppUpdate.postpone(context)
              ReelsAppUpdate.openStore(context, active.storeUrl)
            },
            colors = ButtonDefaults.buttonColors(
              containerColor = palette.accentFill,
              contentColor = palette.onAccentFill
            )
          ) {
            Text(stringResource(R.string.reels_update_action), fontWeight = FontWeight.SemiBold)
          }
        },
        dismissButton = {
          TextButton(onClick = { ReelsAppUpdate.postpone(context) }) {
            Text(stringResource(R.string.reels_update_later), color = palette.textSecondary)
          }
        }
      )
    }
  }
}
