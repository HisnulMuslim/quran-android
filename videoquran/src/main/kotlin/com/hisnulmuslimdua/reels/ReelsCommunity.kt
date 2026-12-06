package com.hisnulmuslimdua.reels

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

/** The brand gold (iOS vqGold), and a darker gold that reads on light backgrounds. */
val ReelsGold = Color(0xFFE8C987)
fun reelsGoldText(palette: ReelsUiPalette): Color = if (palette.isDark) ReelsGold else Color(0xFF8A6A1F)

/**
 * Anonymous community counts from the Hisnul Muslim Laravel backend (VideoQuranCommunity module):
 * "N reading the Qur'an now", "Together today: N ayahs read" and Al-Kahf on Friday. Sends only a
 * random install id it made itself. Numbers are always real: when the server is unreachable or
 * the count is small, the line is hidden. Port of iOS VQCommunity.
 */
object ReelsCommunity {
  data class Stats(val readingNow: Int, val ayahsToday: Int, val kahfToday: Int)

  /** Below these the line stays hidden, so it never reads as "only 2 people". */
  private const val MIN_READING_NOW = 20
  private const val MIN_AYAHS_TODAY = 500
  private const val MIN_KAHF_TODAY = 10

  private const val BASE_URL = "https://api.hisnulmuslimdua.com/api/vq/"
  private const val HEARTBEAT_MS = 60_000L
  private const val MAX_AYAHS_PER_REPORT = 700
  private const val PREFS = "reels_community"

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val lock = Mutex()
  private val _stats = MutableStateFlow<Stats?>(null)
  val stats: StateFlow<Stats?> = _stats.asStateFlow()

  private var installId: String? = null
  private var lastFetchMillis = 0L
  private var presence = 0
  private var heartbeat: Job? = null
  private var pendingAyahs = 0
  private var pendingKahf = false

  private fun installId(context: Context): String {
    installId?.let { return it }
    val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    val id = prefs.getString("install_id", null) ?: UUID.randomUUID().toString().also {
      prefs.edit().putString("install_id", it).apply()
    }
    installId = id
    return id
  }

  // region Lines

  fun homeLine(stats: Stats?): String? = when {
    stats == null -> null
    stats.readingNow >= MIN_READING_NOW -> "${ReelsHasanat.format(stats.readingNow)} reading the Qur’an now"
    stats.ayahsToday >= MIN_AYAHS_TODAY -> "Together today: ${ReelsHasanat.format(stats.ayahsToday)} ayahs read"
    else -> null
  }

  fun isLive(stats: Stats?): Boolean = (stats?.readingNow ?: 0) >= MIN_READING_NOW

  fun kahfLine(stats: Stats?): String? {
    val count = stats?.kahfToday ?: return null
    return if (count >= MIN_KAHF_TODAY) "${ReelsHasanat.format(count)} read Al-Kahf today" else null
  }

  // endregion

  // region Presence

  /** The Reader or Video Mode came on screen. */
  @Synchronized
  fun enter(context: Context) {
    val app = context.applicationContext
    presence++
    if (heartbeat != null) return
    heartbeat = scope.launch {
      while (isActive) {
        beat(app)
        delay(HEARTBEAT_MS)
      }
    }
  }

  /** The Reader or Video Mode left the screen: stop the heartbeat and send what was read. */
  @Synchronized
  fun leave(context: Context) {
    presence = (presence - 1).coerceAtLeast(0)
    if (presence > 0) return
    heartbeat?.cancel()
    heartbeat = null
    val app = context.applicationContext
    scope.launch { flush(app) }
  }

  // endregion

  // region Reading

  @Synchronized
  fun recordAyahs(count: Int) {
    if (count > 0) pendingAyahs += count
  }

  fun recordKahfComplete(context: Context) {
    synchronized(this) { pendingKahf = true }
    val app = context.applicationContext
    scope.launch { flush(app) }
  }

  /** Home appeared: refresh the counts if they are more than a minute old. */
  fun refreshIfStale() {
    if (System.currentTimeMillis() - lastFetchMillis < 60_000L) return
    scope.launch { send("stats", null) }
  }

  // endregion

  // region Network

  private suspend fun beat(context: Context) {
    flush(context)
    send("heartbeat", JSONObject().put("install_id", installId(context)).put("platform", "android"))
  }

  private suspend fun flush(context: Context) = lock.withLock {
    val (count, kahf) = synchronized(this) {
      if (pendingAyahs <= 0 && !pendingKahf) return@withLock
      val count = pendingAyahs.coerceAtMost(MAX_AYAHS_PER_REPORT)
      val kahf = pendingKahf
      pendingAyahs -= count
      pendingKahf = false
      count to kahf
    }
    val body = JSONObject().put("install_id", installId(context)).put("count", count).put("kahf_complete", kahf)
    if (!send("ayahs-read", body)) {
      synchronized(this) { // keep it for the next try
        pendingAyahs += count
        pendingKahf = pendingKahf || kahf
      }
    }
  }

  private fun send(path: String, body: JSONObject?): Boolean = runCatching {
    val connection = (URL(BASE_URL + path).openConnection() as HttpURLConnection).apply {
      connectTimeout = 15_000
      readTimeout = 15_000
      setRequestProperty("Accept", "application/json")
      if (body != null) {
        requestMethod = "POST"
        doOutput = true
        setRequestProperty("Content-Type", "application/json")
        outputStream.use { it.write(body.toString().toByteArray()) }
      }
    }
    try {
      if (connection.responseCode != 200) return@runCatching false
      val data = JSONObject(connection.inputStream.bufferedReader().use { it.readText() }).getJSONObject("data")
      _stats.value = Stats(data.optInt("reading_now"), data.optInt("ayahs_today"), data.optInt("kahf_today"))
      lastFetchMillis = System.currentTimeMillis()
      true
    } finally {
      connection.disconnect()
    }
  }.getOrDefault(false)

  // endregion
}

/** A quiet line with a live dot; hidden when there is nothing real to show. */
@Composable
fun ReelsCommunityLine(palette: ReelsUiPalette, kahf: Boolean = false) {
  val stats by ReelsCommunity.stats.collectAsState()
  val line = (if (kahf) ReelsCommunity.kahfLine(stats) else ReelsCommunity.homeLine(stats)) ?: return
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Box(
      modifier = Modifier
        .size(7.dp)
        .clip(CircleShape)
        .background(if (kahf || ReelsCommunity.isLive(stats)) Color(0xFF1C9C7B) else ReelsGold)
    )
    Text(text = line, color = palette.textSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
  }
}
