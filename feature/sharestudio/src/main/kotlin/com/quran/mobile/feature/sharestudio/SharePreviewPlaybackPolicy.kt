package com.quran.mobile.feature.sharestudio

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build

/**
 * Shared auto-play & crowded-place mute policy used across Share Video and Studio Preview.
 */
object SharePreviewPlaybackPolicy {
  const val PREFS_NAME = "share_studio_prefs"
  private const val KEY_SHARE_PREVIEW_MUTED = "share_preview_muted"

  /**
   * Returns true when audio can be auto-downloaded without unexpected large cellular transfers.
   * For gapless Qaris, only Al-Fatihah (1) and short end surahs (95..114, <= 7 ayahs) qualify;
   * for gapped per-ayah Qaris, <= 3 ayahs qualify.
   */
  fun shouldAutoPlayShareVideo(
    isCachedLocally: Boolean,
    isGapless: Boolean,
    suras: List<Int>,
    ayahCount: Int
  ): Boolean {
    if (isCachedLocally) return true
    val distinctSuras = suras.distinct()
    if (distinctSuras.size != 1) return false
    val singleSura = distinctSuras[0]
    if (!isGapless) {
      return ayahCount in 1..3
    }
    return singleSura == 1 || (singleSura >= 95 && ayahCount in 1..7)
  }

  /**
   * Pure mute check for auto-started previews:
   * respects explicit user mute preference AND protects users when the phone ringer is in
   * true Silent mode ([AudioManager.RINGER_MODE_SILENT]) with no private headset connected.
   * Normal Vibrate ([AudioManager.RINGER_MODE_VIBRATE]) is left audible because many Android
   * users keep calls/notifications on Vibrate daily while expecting media audio to play.
   */
  fun shouldStartPreviewMuted(
    savedUserMuted: Boolean,
    ringerMode: Int,
    hasPrivateAudioRoute: Boolean
  ): Boolean {
    if (savedUserMuted) return true
    if (!hasPrivateAudioRoute && ringerMode == AudioManager.RINGER_MODE_SILENT) {
      return true
    }
    return false
  }

  fun hasPrivateAudioRoute(context: Context): Boolean {
    val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
    val outputs = runCatching { audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS) }.getOrNull()
      ?: return false
    return outputs.any { isPrivateHeadsetDevice(it.type) }
  }

  private fun isPrivateHeadsetDevice(type: Int): Boolean {
    if (type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
      type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
      type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
      type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
      type == AudioDeviceInfo.TYPE_HEARING_AID
    ) {
      return true
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && type == AudioDeviceInfo.TYPE_USB_HEADSET) {
      return true
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && type == AudioDeviceInfo.TYPE_BLE_HEADSET) {
      return true
    }
    return false
  }

  fun shouldStartPreviewMuted(context: Context, savedUserMuted: Boolean): Boolean {
    val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    val ringerMode = runCatching { audioManager?.ringerMode }.getOrNull() ?: AudioManager.RINGER_MODE_NORMAL
    val mediaVolume = runCatching { audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) }.getOrNull() ?: 1
    val privateRoute = hasPrivateAudioRoute(context)
    return shouldStartPreviewMuted(
      savedUserMuted = savedUserMuted || (!privateRoute && mediaVolume == 0),
      ringerMode = ringerMode,
      hasPrivateAudioRoute = privateRoute
    )
  }

  fun isSharePreviewMuted(context: Context): Boolean =
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getBoolean(KEY_SHARE_PREVIEW_MUTED, false)

  fun setSharePreviewMuted(context: Context, muted: Boolean) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putBoolean(KEY_SHARE_PREVIEW_MUTED, muted)
      .apply()
  }
}
