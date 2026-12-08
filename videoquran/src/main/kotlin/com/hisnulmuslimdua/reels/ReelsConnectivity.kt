package com.hisnulmuslimdua.reels

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/** Whether the device has a validated internet connection right now. */
internal fun Context.isReelsOnline(): Boolean {
  val cm = applicationContext.getSystemService(ConnectivityManager::class.java) ?: return true
  val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
  return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}

/**
 * Online state that recomposes when the connection comes and goes, so loads that failed offline
 * (For You audio, backdrops, the background catalog) can key on it and run again once it is back.
 */
@Composable
internal fun rememberReelsOnline(): State<Boolean> {
  val context = LocalContext.current.applicationContext
  val online = remember { mutableStateOf(context.isReelsOnline()) }
  DisposableEffect(context) {
    val cm = context.getSystemService(ConnectivityManager::class.java)
    val callback = object : ConnectivityManager.NetworkCallback() {
      override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
        online.value = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
          caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
      }

      override fun onLost(network: Network) {
        online.value = context.isReelsOnline()
      }
    }
    val registered = runCatching { cm?.registerDefaultNetworkCallback(callback) }.isSuccess && cm != null
    onDispose { if (registered) runCatching { cm?.unregisterNetworkCallback(callback) } }
  }
  return online
}
