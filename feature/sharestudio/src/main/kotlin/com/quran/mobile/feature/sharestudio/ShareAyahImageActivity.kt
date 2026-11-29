package com.quran.mobile.feature.sharestudio

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber

class ShareAyahImageActivity : ComponentActivity() {

  internal var onVolumeUpAction: (() -> Unit)? = null

  override fun dispatchTouchEvent(ev: MotionEvent?): Boolean {
    RecitationMilestoneTracker.recordUserInteraction(this)
    return super.dispatchTouchEvent(ev)
  }

  override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
    if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
      onVolumeUpAction?.invoke()
    }
    return super.onKeyDown(keyCode, event)
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    val hostDeps = ShareStudioHostProvider.resolve(this)
    hostDeps.refreshLocale(this)
    val initialDarkTheme = hostDeps.isDarkTheme(this)
    enableEdgeToEdge(
      statusBarStyle = if (initialDarkTheme) {
        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
      } else {
        SystemBarStyle.light(
          android.graphics.Color.TRANSPARENT,
          android.graphics.Color.TRANSPARENT
        )
      },
      navigationBarStyle = if (initialDarkTheme) {
        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
      } else {
        SystemBarStyle.light(
          android.graphics.Color.TRANSPARENT,
          android.graphics.Color.argb(0x80, 0x1b, 0x1b, 0x1b)
        )
      }
    )
    super.onCreate(savedInstanceState)
    RecitationMilestoneTracker.resetSessionStudioChoices(this)
    window.decorView.setBackgroundColor(
      if (initialDarkTheme) {
        android.graphics.Color.rgb(0x12, 0x12, 0x12)
      } else {
        android.graphics.Color.rgb(0xF2, 0xF2, 0xF7)
      }
    )

    val cardData = readCardDataFromIntent(this, intent)
    val isVideoMode = intent.getBooleanExtra(EXTRA_IS_VIDEO_MODE, false)
    val initialQariId = intent.getIntExtra(EXTRA_INITIAL_QARI_ID, Int.MIN_VALUE)
      .takeIf { it != Int.MIN_VALUE }
    val initialBackgroundId = intent.getStringExtra(EXTRA_INITIAL_BACKGROUND_ID)
      ?.takeIf { it.isNotBlank() }

    setContent {
      val configuration = LocalConfiguration.current
      val isDarkTheme = remember(configuration) {
        hostDeps.isDarkTheme(this@ShareAyahImageActivity)
      }
      ShareStudioTheme(darkTheme = isDarkTheme) {
        ShareAyahImageScreen(
          initialData = cardData,
          isVideoMode = isVideoMode,
          initialQariId = initialQariId,
          initialBackgroundId = initialBackgroundId,
          onClose = { finish() }
        )
      }
    }
  }

  override fun onDestroy() {
    onVolumeUpAction = null
    if (isFinishing) {
      RecitationMilestoneTracker.resetSessionStudioChoices(this)
    }
    super.onDestroy()
  }

  companion object {
    private const val EXTRA_REFERENCE = "extra_reference"
    private const val EXTRA_ARABIC = "extra_arabic"
    private const val EXTRA_TRANSLATION = "extra_translation"
    private const val EXTRA_FOOTNOTES = "extra_footnotes"
    private const val EXTRA_IS_KANNADA = "extra_is_kannada"
    private const val EXTRA_IS_VIDEO_MODE = "extra_is_video_mode"
    private const val EXTRA_INITIAL_QARI_ID = "extra_initial_qari_id"
    private const val EXTRA_INITIAL_BACKGROUND_ID = "extra_initial_background_id"
    private const val EXTRA_START_SURA = "extra_start_sura"
    private const val EXTRA_START_AYAH = "extra_start_ayah"
    private const val EXTRA_END_SURA = "extra_end_sura"
    private const val EXTRA_END_AYAH = "extra_end_ayah"
    private const val EXTRA_AYAH_SLIDES_JSON = "extra_ayah_slides_json"
    private const val EXTRA_PAYLOAD_FILE = "extra_payload_file"
    private const val MAX_INLINE_INTENT_CHARS = 32_000
    private const val PENDING_PAYLOAD_FILENAME = "pending_share_card.json"

    internal fun encodeCardDataJson(data: AyahShareCardData): String {
      return JSONObject().apply {
        put("referenceText", data.referenceText)
        put("arabicText", data.arabicText)
        put("translationText", data.translationText)
        put("footnotes", JSONArray(data.footnotes))
        put("isKannada", data.isKannada)
        put("startSura", data.startSura)
        put("startAyah", data.startAyah)
        put("endSura", data.endSura)
        put("endAyah", data.endAyah)
        encodeAyahSlidesJson(data.ayahSlides)?.let { put("ayahSlidesJson", it) }
      }.toString()
    }

    internal fun decodeCardDataJson(json: String?): AyahShareCardData? {
      if (json.isNullOrBlank()) return null
      return try {
        val obj = JSONObject(json)
        val fnArr = obj.optJSONArray("footnotes")
        val footnotes = if (fnArr != null) {
          List(fnArr.length()) { idx -> fnArr.optString(idx) }
        } else {
          emptyList()
        }
        AyahShareCardData(
          referenceText = obj.optString("referenceText"),
          arabicText = obj.optString("arabicText"),
          translationText = obj.optString("translationText"),
          footnotes = footnotes,
          isKannada = obj.optBoolean("isKannada", false),
          startSura = obj.optInt("startSura", 0),
          startAyah = obj.optInt("startAyah", 0),
          endSura = obj.optInt("endSura", 0),
          endAyah = obj.optInt("endAyah", 0),
          ayahSlides = decodeAyahSlidesJson(
            obj.optString("ayahSlidesJson").takeIf { it.isNotEmpty() }
          )
        )
      } catch (_: Exception) {
        null
      }
    }

    internal fun readCardDataFromIntent(context: Context, intent: Intent): AyahShareCardData {
      val payloadPath = intent.getStringExtra(EXTRA_PAYLOAD_FILE)
      if (!payloadPath.isNullOrBlank()) {
        try {
          val file = java.io.File(payloadPath)
          if (file.exists() && file.canonicalFile.parentFile?.canonicalPath == context.cacheDir.canonicalPath) {
            decodeCardDataJson(file.readText())?.let { return it }
          }
        } catch (e: Exception) {
          Timber.e(e, "Failed to read share card payload file")
        }
      }
      return AyahShareCardData(
        referenceText = intent.getStringExtra(EXTRA_REFERENCE).orEmpty(),
        arabicText = intent.getStringExtra(EXTRA_ARABIC).orEmpty(),
        translationText = intent.getStringExtra(EXTRA_TRANSLATION).orEmpty(),
        footnotes = intent.getStringArrayListExtra(EXTRA_FOOTNOTES)?.toList().orEmpty(),
        isKannada = intent.getBooleanExtra(EXTRA_IS_KANNADA, false),
        startSura = intent.getIntExtra(EXTRA_START_SURA, 0),
        startAyah = intent.getIntExtra(EXTRA_START_AYAH, 0),
        endSura = intent.getIntExtra(EXTRA_END_SURA, 0),
        endAyah = intent.getIntExtra(EXTRA_END_AYAH, 0),
        ayahSlides = decodeAyahSlidesJson(intent.getStringExtra(EXTRA_AYAH_SLIDES_JSON))
      )
    }

    private fun encodeAyahSlidesJson(slides: List<AyahSlideData>): String? {
      if (slides.isEmpty()) return null
      val arr = JSONArray()
      for (slide in slides) {
        val obj = JSONObject().apply {
          put("sura", slide.sura)
          put("ayah", slide.ayah)
          put("ref", slide.referenceText)
          put("ar", slide.arabicText)
          put("tr", slide.translationText)
          put("fn", JSONArray(slide.footnotes))
        }
        arr.put(obj)
      }
      return arr.toString()
    }

    private fun decodeAyahSlidesJson(jsonStr: String?): List<AyahSlideData> {
      if (jsonStr.isNullOrBlank()) return emptyList()
      return try {
        val arr = JSONArray(jsonStr)
        List(arr.length()) { idx ->
          val obj = arr.getJSONObject(idx)
          val fnArr = obj.optJSONArray("fn")
          val footnotes = if (fnArr != null) {
            List(fnArr.length()) { fIdx -> fnArr.optString(fIdx) }
          } else {
            emptyList()
          }
          AyahSlideData(
            sura = obj.optInt("sura"),
            ayah = obj.optInt("ayah"),
            referenceText = obj.optString("ref"),
            arabicText = obj.optString("ar"),
            translationText = obj.optString("tr"),
            footnotes = footnotes
          )
        }
      } catch (_: Exception) {
        emptyList()
      }
    }

    fun createIntent(
      context: Context,
      data: AyahShareCardData,
      isVideoMode: Boolean = false,
      initialQariId: Int? = null,
      initialBackgroundId: String? = null
    ): Intent {
      val slidesJson = encodeAyahSlidesJson(data.ayahSlides)
      val estimatedChars = data.referenceText.length +
        data.arabicText.length +
        data.translationText.length +
        data.footnotes.sumOf { it.length } +
        (slidesJson?.length ?: 0)

      val payloadFilePath = if (estimatedChars > MAX_INLINE_INTENT_CHARS) {
        try {
          val target = java.io.File(context.cacheDir, PENDING_PAYLOAD_FILENAME)
          target.parentFile?.mkdirs()
          val temp = java.io.File(context.cacheDir, "$PENDING_PAYLOAD_FILENAME.part")
          temp.writeText(encodeCardDataJson(data))
          if (target.exists() && !target.delete()) {
            temp.copyTo(target, overwrite = true)
            temp.delete()
          } else if (!temp.renameTo(target)) {
            temp.copyTo(target, overwrite = true)
            temp.delete()
          }
          target.absolutePath
        } catch (e: Exception) {
          Timber.e(e, "Failed to spool large share card payload to cache")
          null
        }
      } else {
        null
      }

      return Intent(context, ShareAyahImageActivity::class.java).apply {
        putExtra(EXTRA_REFERENCE, data.referenceText)
        putExtra(EXTRA_IS_KANNADA, data.isKannada)
        putExtra(EXTRA_IS_VIDEO_MODE, isVideoMode)
        if (initialQariId != null) {
          putExtra(EXTRA_INITIAL_QARI_ID, initialQariId)
        }
        if (!initialBackgroundId.isNullOrBlank()) {
          putExtra(EXTRA_INITIAL_BACKGROUND_ID, initialBackgroundId)
        }
        putExtra(EXTRA_START_SURA, data.startSura)
        putExtra(EXTRA_START_AYAH, data.startAyah)
        putExtra(EXTRA_END_SURA, data.endSura)
        putExtra(EXTRA_END_AYAH, data.endAyah)
        if (payloadFilePath != null) {
          putExtra(EXTRA_PAYLOAD_FILE, payloadFilePath)
        } else {
          putExtra(EXTRA_ARABIC, data.arabicText)
          putExtra(EXTRA_TRANSLATION, data.translationText)
          putStringArrayListExtra(EXTRA_FOOTNOTES, ArrayList(data.footnotes))
          slidesJson?.let { putExtra(EXTRA_AYAH_SLIDES_JSON, it) }
        }
      }
    }
  }
}

@Composable
private fun ShareAyahImageScreen(
  initialData: AyahShareCardData,
  isVideoMode: Boolean = false,
  initialQariId: Int? = null,
  initialBackgroundId: String? = null,
  onClose: () -> Unit
) {
  val context = LocalContext.current
  val palette = LocalShareStudioPalette.current
  val scope = rememberCoroutineScope()
  val snackbarHostState = remember { SnackbarHostState() }
  val hostDeps = remember { ShareStudioHostProvider.resolve(context) }
  val repository = remember { RemoteBackgroundRepository(context) }
  val activeJobIdState: MutableState<String?> = rememberSaveable { mutableStateOf(null) }
  val promptedNotifState: MutableState<Boolean> = rememberSaveable { mutableStateOf(false) }

  val controller = remember(initialData, isVideoMode, initialQariId, initialBackgroundId) {
    ShareStudioController(
      context = context,
      initialData = initialData,
      isVideoMode = isVideoMode,
      initialQariId = initialQariId,
      initialBackgroundId = initialBackgroundId,
      scope = scope,
      snackbarHostState = snackbarHostState,
      hostDeps = hostDeps,
      repository = repository,
      activeStudioJobIdState = activeJobIdState,
      promptedExportNotifPermissionState = promptedNotifState,
      onClose = onClose
    )
  }

  val notifPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission()
  ) {}
  val storagePermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission()
  ) { granted ->
    if (granted) {
      controller.performSaveToPhotos()
    } else {
      scope.launch {
        snackbarHostState.showSnackbar(context.getString(R.string.share_error_save))
      }
    }
  }
  SideEffect {
    controller.notifPermissionLauncher = notifPermissionLauncher
    controller.storagePermissionLauncher = storagePermissionLauncher
    controller.onClose = onClose
  }

  ShareStudioEffects(controller)

  Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
      containerColor = palette.windowBackground,
      snackbarHost = { SnackbarHost(snackbarHostState) },
      topBar = { StudioTopBar(controller) },
      bottomBar = { StudioBottomBar(controller) }
    ) { innerPadding ->
      StudioScaffoldBody(
        controller = controller,
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding)
      )
    }

    StudioModalOverlays(controller)
  }
}
