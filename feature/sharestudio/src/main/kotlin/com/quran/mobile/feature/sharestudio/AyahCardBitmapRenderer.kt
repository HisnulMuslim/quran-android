package com.quran.mobile.feature.sharestudio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.ForegroundColorSpan
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

object AyahCardBitmapRenderer {

  private const val BASE_WIDTH = 360f
  const val SHARE_URL = "https://quran.hisnulmuslimdua.com/"
  const val DISPLAY_URL = "https://quran.hisnulmuslimdua.com"

  internal fun formatMinimalCreditLabel(context: Context): String {
    val brandName = ShareStudioHostProvider.resolve(context).brandDisplayName.ifBlank { "Video Quran" }
    return "$brandName  •  $DISPLAY_URL"
  }

  private val FOOTNOTE_MARKER_REGEX = Regex(" *\\[\\d+\\]")
  private val MULTI_SPACE_REGEX = Regex(" {2,}")
  private val qrBitmapCache = java.util.concurrent.ConcurrentHashMap<String, Bitmap>()
  @Volatile private var cachedLogoBitmap: Bitmap? = null
  @Volatile private var cachedLogoResId: Int = 0

  private fun createFooterTextPaint(
    color: Int,
    textSize: Float,
    typeface: Typeface? = null
  ): TextPaint {
    return createTextPaint(
      color = color,
      textSize = textSize,
      typeface = typeface,
      addShadow = false,
      scale = 1f,
      useLinearText = false
    )
  }

  private fun createTextPaint(
    color: Int,
    textSize: Float,
    typeface: Typeface? = null,
    addShadow: Boolean = false,
    scale: Float = 1f,
    useLinearText: Boolean = true
  ): TextPaint {
    // Omit LINEAR_TEXT_FLAG on Latin/UI chrome so stem hinting stays crisp on video encoders;
    // keep it on Arabic script where smooth bezier ligatures matter more than grid hinting.
    val flags = if (useLinearText) {
      Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG
    } else {
      Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG
    }
    return TextPaint(flags).apply {
      this.color = color
      this.textSize = textSize
      if (typeface != null) {
        this.typeface = typeface
      }
      if (addShadow) {
        setShadowLayer(0.95f * scale, 0f, 0.55f * scale, Color.argb(120, 0, 0, 0))
      }
    }
  }

  private fun getLogoBitmap(context: Context): Bitmap? {
    val iconResId = (ShareStudioHostProvider.resolve(context).brandIconResId ?: context.applicationInfo.icon)
      .takeIf { it != 0 } ?: return null
    if (cachedLogoResId == iconResId) {
      cachedLogoBitmap?.takeIf { !it.isRecycled }?.let { return it }
    }
    return try {
      val drawable = androidx.core.content.ContextCompat.getDrawable(context, iconResId)
      val bmp = if (drawable != null) {
        val size = 192
        Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { target ->
          val c = Canvas(target)
          drawable.setBounds(0, 0, size, size)
          drawable.draw(c)
        }
      } else {
        BitmapFactory.decodeResource(context.resources, iconResId)
      }
      if (bmp != null) {
        cachedLogoBitmap = bmp
        cachedLogoResId = iconResId
      }
      bmp
    } catch (_: Exception) {
      null
    }
  }

  internal fun getCachedQrBitmap(content: String, sizePx: Int): Bitmap? {
    val safeSize = sizePx.coerceAtLeast(1)
    val key = "$content#$safeSize"
    qrBitmapCache[key]?.takeIf { !it.isRecycled }?.let { return it }
    return generateQrBitmap(content, safeSize)?.also { bmp ->
      if (qrBitmapCache.size >= 16) {
        qrBitmapCache.clear()
      }
      qrBitmapCache[key] = bmp
    }
  }

  private fun applyArabicWordHighlights(
    baseText: CharSequence,
    highlightRanges: List<IntRange>,
    theme: AyahCardTheme,
    baseArabicColor: Int
  ): CharSequence {
    if (highlightRanges.isEmpty() || baseText.isEmpty()) return baseText
    val textLen = baseText.length
    val fgColor = when {
      theme.isLight -> if (baseArabicColor == Color.rgb(13, 110, 82)) Color.rgb(166, 108, 12) else Color.rgb(13, 110, 82)
      baseArabicColor == Color.rgb(255, 235, 179) -> Color.WHITE
      // Higher-luminance gold preserves sharp 4:2:0 diacritic edges over dark scrims.
      else -> Color.rgb(255, 214, 79)
    }
    val builder = SpannableStringBuilder(baseText)
    for (range in highlightRanges) {
      val start = range.first.coerceIn(0, textLen)
      val endExclusive = (range.last + 1).coerceIn(start, textLen)
      if (start < endExclusive) {
        builder.setSpan(ForegroundColorSpan(fgColor), start, endExclusive, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
      }
    }
    return builder
  }

  fun stripFootnoteMarkers(text: String): String {
    return text
      .replace(FOOTNOTE_MARKER_REGEX, "")
      .replace(MULTI_SPACE_REGEX, " ")
      .trim()
  }

  fun formatNumberedFootnotes(footnotes: List<String>): String {
    return footnotes.mapIndexed { index, note ->
      val trimmed = note.trim()
      val prefix = "[${index + 1}]"
      if (trimmed.startsWith(prefix) || trimmed.startsWith("${index + 1}.")) {
        trimmed
      } else {
        "$prefix $trimmed"
      }
    }.joinToString("\n")
  }

  fun buildFullCaptionText(
    data: AyahShareCardData,
    showArabic: Boolean = true,
    showTranslation: Boolean = true,
    showFootnotes: Boolean = false
  ): String = buildString {
    if (showArabic && data.arabicText.isNotBlank()) {
      append(data.arabicText.trim())
      append("\n\n")
    }
    if (showTranslation && data.translationText.isNotBlank()) {
      val trans = if (showFootnotes && data.footnotes.isNotEmpty()) {
        data.translationText
      } else {
        stripFootnoteMarkers(data.translationText)
      }.trim()
      if (trans.isNotEmpty()) {
        append(trans)
        append("\n\n")
      }
    }
    if (showFootnotes && data.footnotes.isNotEmpty()) {
      append(formatNumberedFootnotes(data.footnotes))
      append("\n\n")
    }
    if (data.referenceText.isNotBlank()) {
      append("[${data.referenceText.trim()}]\n")
    }
    append(SHARE_URL)
  }

  private data class CardFrameShell(
    val bitmap: Bitmap,
    val canvas: Canvas,
    val scale: Float,
    val useDarkScrimOverlay: Boolean,
    val outerPadding: Float,
    val contentLeft: Float,
    val contentRight: Float,
    val contentWidth: Int,
    val headerBottom: Float,
    val middleTop: Float,
    val middleBottom: Float
  ) {
    val middleHeight: Float
      get() = (middleBottom - middleTop).coerceAtLeast(10f * scale)
  }

  internal fun resolveBottomPaddingPx(
    aspectRatio: AyahCardAspectRatio,
    scale: Float
  ): Float {
    return when (aspectRatio) {
      AyahCardAspectRatio.STORY -> 16f * scale
      AyahCardAspectRatio.PORTRAIT -> 13f * scale
      AyahCardAspectRatio.SQUARE -> 10f * scale
    }
  }

  private fun createCardFrameShell(
    context: Context,
    headerBadgeText: String,
    theme: AyahCardTheme,
    aspectRatio: AyahCardAspectRatio,
    headerColorScheme: AyahCardTextColorScheme,
    photoBackground: Bitmap?,
    photoScale: Float,
    transparentBackground: Boolean,
    backgroundTint: Float,
    cardWidthPx: Int,
    cardHeightPxOverride: Int?,
    watermarkMode: AyahCardWatermarkMode,
    drawChrome: Boolean = true
  ): CardFrameShell {
    val cardHeightPx = (cardHeightPxOverride ?: aspectRatio.heightFor(cardWidthPx.toFloat()).toInt())
      .coerceAtLeast(1)
    val scale = cardWidthPx / BASE_WIDTH
    val useDarkScrimOverlay = photoBackground != null || transparentBackground

    val bitmap = Bitmap.createBitmap(cardWidthPx, cardHeightPx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    // 1. Background (photo + scrim, scrim-only overlay over video, or theme gradient)
    drawBackground(
      canvas = canvas,
      width = cardWidthPx.toFloat(),
      height = cardHeightPx.toFloat(),
      theme = theme,
      photo = photoBackground,
      photoScale = photoScale,
      transparentBackground = transparentBackground,
      backgroundTint = backgroundTint
    )

    // 2. Inner ornate border (square-edged across both image & video exports)
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = 1f * scale
      color = theme.innerBorderColor
    }
    val innerMargin = 6f * scale
    canvas.drawRect(
      innerMargin,
      innerMargin,
      cardWidthPx - innerMargin,
      cardHeightPx - innerMargin,
      borderPaint
    )

    val outerPadding = when (aspectRatio) {
      AyahCardAspectRatio.STORY -> 28f * scale
      AyahCardAspectRatio.PORTRAIT -> 24f * scale
      AyahCardAspectRatio.SQUARE -> 22f * scale
    }
    val bottomPadding = resolveBottomPaddingPx(aspectRatio, scale)

    val contentLeft = outerPadding
    val contentRight = cardWidthPx - outerPadding
    val contentWidth = (contentRight - contentLeft).toInt().coerceAtLeast(10)

    // 3. Header pill badge (the app end card draws its own content instead of header and footer)
    val headerBottom = if (!drawChrome) outerPadding else drawHeaderBadge(
      canvas = canvas,
      text = headerBadgeText,
      theme = theme,
      textColorScheme = headerColorScheme,
      hasPhoto = useDarkScrimOverlay,
      centerX = cardWidthPx / 2f,
      topY = outerPadding + 2f * scale,
      scale = scale
    )

    // 4. Footer watermark positioned inside platform safe zone
    val footerTop = if (!drawChrome) cardHeightPx - bottomPadding else drawFooter(
      context = context,
      canvas = canvas,
      theme = theme,
      hasPhoto = useDarkScrimOverlay,
      left = contentLeft,
      right = contentRight,
      bottomY = cardHeightPx - bottomPadding,
      scale = scale,
      watermarkMode = watermarkMode
    )

    val middleTop = headerBottom + 4f * scale
    val middleBottom = (footerTop - 4f * scale).coerceAtLeast(middleTop + 10f * scale)
    return CardFrameShell(
      bitmap = bitmap,
      canvas = canvas,
      scale = scale,
      useDarkScrimOverlay = useDarkScrimOverlay,
      outerPadding = outerPadding,
      contentLeft = contentLeft,
      contentRight = contentRight,
      contentWidth = contentWidth,
      headerBottom = headerBottom,
      middleTop = middleTop,
      middleBottom = middleBottom
    )
  }

  private fun finishOuterBorder(
    canvas: Canvas,
    cardWidthPx: Int,
    cardHeightPx: Int,
    scale: Float,
    theme: AyahCardTheme,
    transparentBackground: Boolean
  ) {
    if (transparentBackground) return
    val outerStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = 1.5f * scale
      color = theme.borderColor
    }
    val halfStroke = 0.75f * scale
    canvas.drawRect(
      halfStroke,
      halfStroke,
      cardWidthPx - halfStroke,
      cardHeightPx - halfStroke,
      outerStrokePaint
    )
  }

  fun render(
    context: Context,
    data: AyahShareCardData,
    theme: AyahCardTheme,
    aspectRatio: AyahCardAspectRatio,
    arabicFont: AyahCardArabicFont,
    translationFont: AyahCardTranslationFont = AyahCardTranslationFont.SERIF,
    textColorScheme: AyahCardTextColorScheme,
    customArabicColor: Int? = null,
    translationTextColorScheme: AyahCardTextColorScheme = AyahCardTextColorScheme.THEME_DEFAULT,
    customTranslationColor: Int? = null,
    fontSizeScale: Float,
    translationSizeScale: Float = fontSizeScale,
    showArabic: Boolean,
    showTranslation: Boolean,
    showFootnotes: Boolean,
    photoBackground: Bitmap? = null,
    photoScale: Float = 1.0f,
    transparentBackground: Boolean = false,
    backgroundTint: Float = 0.5f,
    cardWidthPx: Int = 1080,
    cardHeightPxOverride: Int? = null,
    highlightCharRanges: List<IntRange> = emptyList(),
    watermarkMode: AyahCardWatermarkMode = AyahCardWatermarkMode.FULL_BADGE
  ): Bitmap {
    val shell = createCardFrameShell(
      context = context,
      headerBadgeText = data.referenceText,
      theme = theme,
      aspectRatio = aspectRatio,
      headerColorScheme = textColorScheme,
      photoBackground = photoBackground,
      photoScale = photoScale,
      transparentBackground = transparentBackground,
      backgroundTint = backgroundTint,
      cardWidthPx = cardWidthPx,
      cardHeightPxOverride = cardHeightPxOverride,
      watermarkMode = watermarkMode
    )

    shell.canvas.save()
    shell.canvas.clipRect(shell.contentLeft, shell.middleTop, shell.contentRight, shell.middleBottom)

    drawMiddleContent(
      context = context,
      canvas = shell.canvas,
      data = data,
      theme = theme,
      arabicFont = arabicFont,
      translationFont = translationFont,
      textColorScheme = textColorScheme,
      customArabicColor = customArabicColor,
      translationTextColorScheme = translationTextColorScheme,
      customTranslationColor = customTranslationColor,
      fontSizeScale = fontSizeScale,
      translationSizeScale = translationSizeScale,
      showArabic = showArabic,
      showTranslation = showTranslation,
      showFootnotes = showFootnotes,
      hasPhoto = shell.useDarkScrimOverlay,
      left = shell.contentLeft,
      width = shell.contentWidth,
      middleTop = shell.middleTop,
      middleHeight = shell.middleHeight,
      scale = shell.scale,
      highlightCharRanges = highlightCharRanges
    )

    shell.canvas.restore()

    finishOuterBorder(
      canvas = shell.canvas,
      cardWidthPx = cardWidthPx,
      cardHeightPx = shell.bitmap.height,
      scale = shell.scale,
      theme = theme,
      transparentBackground = transparentBackground
    )

    return shell.bitmap
  }

  /**
   * Split long ayahs (Studio video slides): how many parts [data]'s Arabic needs so each part is
   * drawn at the chosen text size instead of shrinking the whole card. Measured on a small card of
   * the same shape (everything scales with the card width), with the sizes [render] draws at; the
   * translation shows with the last part. 1 when it fits.
   */
  fun requiredPartCount(
    context: Context,
    data: AyahShareCardData,
    theme: AyahCardTheme,
    aspectRatio: AyahCardAspectRatio,
    arabicFont: AyahCardArabicFont,
    translationFont: AyahCardTranslationFont,
    fontSizeScale: Float,
    translationSizeScale: Float = fontSizeScale,
    showArabic: Boolean,
    showTranslation: Boolean,
    showFootnotes: Boolean,
    cardHeightRatio: Float? = null,
    watermarkMode: AyahCardWatermarkMode = AyahCardWatermarkMode.FULL_BADGE
  ): Int {
    if (!showArabic || data.arabicText.isBlank()) return 1
    val measureWidth = 540
    val shell = createCardFrameShell(
      context = context,
      headerBadgeText = data.referenceText,
      theme = theme,
      aspectRatio = aspectRatio,
      headerColorScheme = AyahCardTextColorScheme.THEME_DEFAULT,
      photoBackground = null,
      photoScale = 1f,
      transparentBackground = false,
      backgroundTint = 0.5f,
      cardWidthPx = measureWidth,
      cardHeightPxOverride = cardHeightRatio?.let { (measureWidth * it).toInt() },
      watermarkMode = watermarkMode
    )
    try {
      val scale = shell.scale
      val layoutWidth = (shell.contentWidth - (12f * scale).toInt()).coerceAtLeast(10)
      val arabicText = arabicFont.formatArabicSpannable(context, data.arabicText)
      val arabicPaint = createTextPaint(
        color = Color.WHITE,
        textSize = (if (arabicFont == AyahCardArabicFont.UTHMANIC) 24f else 22f) * scale * fontSizeScale,
        typeface = arabicFont.typeface(context),
        addShadow = false,
        scale = scale
      )
      val arabicHeight = StaticLayout.Builder
        .obtain(arabicText, 0, arabicText.length, arabicPaint, layoutWidth)
        .setAlignment(Layout.Alignment.ALIGN_CENTER)
        .setLineSpacing(6f * scale * fontSizeScale, 1.15f)
        .build()
        .height.toFloat()
      val translation = if (showTranslation && data.translationText.isNotBlank()) {
        if (showFootnotes && data.footnotes.isNotEmpty()) data.translationText else stripFootnoteMarkers(data.translationText)
      } else {
        ""
      }
      val translationHeight = if (translation.isNotEmpty()) {
        val transPaint = createTextPaint(
          color = Color.WHITE,
          textSize = 15f * scale * translationSizeScale,
          typeface = translationFont.typeface(),
          addShadow = false,
          scale = scale,
          useLinearText = false
        )
        18f * scale + StaticLayout.Builder
          .obtain(translation, 0, translation.length, transPaint, layoutWidth)
          .setAlignment(Layout.Alignment.ALIGN_CENTER)
          .setLineSpacing(4f * scale * translationSizeScale, 1.12f)
          .build()
          .height
      } else {
        0f
      }
      return AyahPartSplit.partCount(arabicHeight, translationHeight, shell.middleHeight * 0.95f)
    } finally {
      shell.bitmap.recycle()
    }
  }

  fun renderClosingDuaFrame(
    context: Context,
    config: ClosingDuaConfig,
    isKannada: Boolean,
    theme: AyahCardTheme,
    aspectRatio: AyahCardAspectRatio,
    arabicFont: AyahCardArabicFont = AyahCardArabicFont.UTHMANIC,
    translationFont: AyahCardTranslationFont = AyahCardTranslationFont.SERIF,
    fontSizeScale: Float = 1.0f,
    translationSizeScale: Float = fontSizeScale,
    photoBackground: Bitmap? = null,
    photoScale: Float = 1.0f,
    transparentBackground: Boolean = false,
    backgroundTint: Float = 0.5f,
    cardWidthPx: Int = 1080,
    cardHeightPxOverride: Int? = null,
    watermarkMode: AyahCardWatermarkMode = AyahCardWatermarkMode.FULL_BADGE
  ): Bitmap {
    val lines = config.buildLines(context, isKannada) ?: ClosingDuaConfig(
      mode = ClosingDuaMode.PARENTS_AND_ALL
    ).buildLines(context, isKannada)!!

    val shell = createCardFrameShell(
      context = context,
      headerBadgeText = lines.headerLabel,
      theme = theme,
      aspectRatio = aspectRatio,
      headerColorScheme = AyahCardTextColorScheme.THEME_DEFAULT,
      photoBackground = photoBackground,
      photoScale = photoScale,
      transparentBackground = transparentBackground,
      backgroundTint = backgroundTint,
      cardWidthPx = cardWidthPx,
      cardHeightPxOverride = cardHeightPxOverride,
      watermarkMode = watermarkMode
    )

    val scale = shell.scale
    val hasPhoto = shell.useDarkScrimOverlay
    val arabicColor = when {
      hasPhoto -> Color.rgb(245, 224, 152)
      theme.isLight -> Color.rgb(13, 59, 46)
      else -> Color.rgb(245, 224, 152)
    }
    val translationColor = if (hasPhoto) {
      Color.WHITE
    } else {
      theme.translationTextColor
    }
    val ameenColor = Color.argb(
      195,
      Color.red(arabicColor),
      Color.green(arabicColor),
      Color.blue(arabicColor)
    )
    val dividerColor = if (hasPhoto) Color.argb(140, 255, 255, 255) else theme.dividerColor

    val useUthmaniMushafFont =
      lines.isQuranicScript && (arabicFont == AyahCardArabicFont.UTHMANIC || arabicFont == AyahCardArabicFont.CLASSIC)
    val arabicTypeface = if (useUthmaniMushafFont) {
      arabicFont.typeface(context)
    } else {
      when (arabicFont) {
        AyahCardArabicFont.KITAB,
        AyahCardArabicFont.NASKH,
        AyahCardArabicFont.SYSTEM -> arabicFont.typeface(context)
        else -> ShareStudioHostProvider.resolve(context).loadTafseerFallbackTypeface(context)
      }
    }
    val arabicRenderText = if (useUthmaniMushafFont) lines.arabicText else lines.composeArabicText
    val transTypeface = translationFont.typeface()
    val maxWidth = (shell.contentWidth - (16f * scale).toInt()).coerceAtLeast(10)

    shell.canvas.save()
    shell.canvas.clipRect(shell.contentLeft, shell.middleTop, shell.contentRight, shell.middleBottom)

    fun buildDuaBlocks(candidateScale: Float): Pair<Float, List<Pair<Float, (Canvas, Float) -> Unit>>> {
      val shrinkRatio = if (fontSizeScale > 0f) (candidateScale / fontSizeScale).coerceIn(0.45f, 1f) else 1f
      // The translation keeps its own size, shrinking in step with the Arabic when the card is full.
      val transScale = if (fontSizeScale > 0f) candidateScale * translationSizeScale / fontSizeScale else candidateScale
      val blocks = mutableListOf<Pair<Float, (Canvas, Float) -> Unit>>()

      // Top ornament line separating Du'a frame visually
      val topRuleH = 8f * scale * shrinkRatio
      blocks.add(topRuleH to { c, y ->
        val rulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
          color = dividerColor
          strokeWidth = 1f * scale
        }
        val cx = shell.contentLeft + shell.contentWidth / 2f
        val cy = y + topRuleH / 2f
        val halfW = 24f * scale
        c.drawLine(cx - halfW, cy, cx + halfW, cy, rulePaint)
      })
      blocks.add((10f * scale * shrinkRatio) to { _, _ -> })

      val arabicPaint = createTextPaint(
        color = arabicColor,
        textSize = 20f * scale * candidateScale,
        typeface = arabicTypeface,
        addShadow = hasPhoto,
        scale = scale
      )
      val arabicLayout = StaticLayout.Builder
        .obtain(arabicRenderText, 0, arabicRenderText.length, arabicPaint, maxWidth)
        .setAlignment(Layout.Alignment.ALIGN_CENTER)
        .setLineSpacing(5f * scale * candidateScale, 1.15f)
        .build()
      blocks.add(arabicLayout.height.toFloat() to { c, y ->
        c.save()
        c.translate(kotlin.math.round(shell.contentLeft + 8f * scale), kotlin.math.round(y))
        arabicLayout.draw(c)
        c.restore()
      })

      if (lines.translationText.isNotBlank()) {
        blocks.add((10f * scale * shrinkRatio) to { _, _ -> })
        val transPaint = createTextPaint(
          color = translationColor,
          textSize = 14f * scale * transScale,
          typeface = transTypeface,
          addShadow = hasPhoto,
          scale = scale,
          useLinearText = false
        )
        val transLayout = StaticLayout.Builder
          .obtain(lines.translationText, 0, lines.translationText.length, transPaint, maxWidth)
          .setAlignment(Layout.Alignment.ALIGN_CENTER)
          .setLineSpacing(4f * scale * transScale, 1.15f)
          .build()
        blocks.add(transLayout.height.toFloat() to { c, y ->
          c.save()
          c.translate(kotlin.math.round(shell.contentLeft + 8f * scale), kotlin.math.round(y))
          transLayout.draw(c)
          c.restore()
        })
      }

      blocks.add((10f * scale * shrinkRatio) to { _, _ -> })
      val ameenPaint = createTextPaint(
        color = ameenColor,
        textSize = 11.5f * scale * transScale,
        typeface = Typeface.create(transTypeface, Typeface.ITALIC),
        addShadow = hasPhoto,
        scale = scale,
        useLinearText = false
      )
      val ameenLayout = StaticLayout.Builder
        .obtain(lines.ameenLabel, 0, lines.ameenLabel.length, ameenPaint, maxWidth)
        .setAlignment(Layout.Alignment.ALIGN_CENTER)
        .build()
      blocks.add(ameenLayout.height.toFloat() to { c, y ->
        c.save()
        c.translate(kotlin.math.round(shell.contentLeft + 8f * scale), kotlin.math.round(y))
        ameenLayout.draw(c)
        c.restore()
      })

      return blocks.sumOf { it.first.toDouble() }.toFloat() to blocks
    }

    val (totalHeight, blocks) = fitContentWithinHeight(
      maxHeight = shell.middleHeight,
      requestedScale = fontSizeScale,
      minScale = 0.35f,
      buildAtScale = ::buildDuaBlocks
    )
    var drawY = shell.middleTop + max(0f, (shell.middleHeight - totalHeight) / 2f)
    for ((blockHeight, drawer) in blocks) {
      drawer(shell.canvas, drawY)
      drawY += blockHeight
    }

    shell.canvas.restore()

    finishOuterBorder(
      canvas = shell.canvas,
      cardWidthPx = cardWidthPx,
      cardHeightPx = shell.bitmap.height,
      scale = scale,
      theme = theme,
      transparentBackground = transparentBackground
    )

    return shell.bitmap
  }

  /**
   * The video's last frame: tells viewers they can make videos like this themselves with the
   * app, 100% free, with the logo, QR code, store badges and URL (iOS appEndCardContent).
   */
  fun renderAppEndCardFrame(
    context: Context,
    theme: AyahCardTheme,
    aspectRatio: AyahCardAspectRatio,
    photoBackground: Bitmap? = null,
    photoScale: Float = 1.0f,
    transparentBackground: Boolean = false,
    backgroundTint: Float = 0.5f,
    cardWidthPx: Int = 1080,
    cardHeightPxOverride: Int? = null
  ): Bitmap {
    val shell = createCardFrameShell(
      context = context,
      headerBadgeText = "",
      theme = theme,
      aspectRatio = aspectRatio,
      headerColorScheme = AyahCardTextColorScheme.THEME_DEFAULT,
      photoBackground = photoBackground,
      photoScale = photoScale,
      transparentBackground = transparentBackground,
      backgroundTint = backgroundTint,
      cardWidthPx = cardWidthPx,
      cardHeightPxOverride = cardHeightPxOverride,
      watermarkMode = AyahCardWatermarkMode.NONE,
      drawChrome = false
    )
    val isStory = aspectRatio == AyahCardAspectRatio.STORY
    val compact = aspectRatio == AyahCardAspectRatio.SQUARE
    val hasPhoto = shell.useDarkScrimOverlay
    val darkText = !hasPhoto && theme.isLight

    // Cinematic Minimal palette (matched to iOS AyahShareCardView)
    val promoBgDeep = Color.rgb(6, 17, 14)
    val promoTitleLight = Color.rgb(18, 56, 43)
    val promoTitleDark = Color.rgb(247, 244, 236)
    val promoGoldLight = Color.rgb(156, 115, 34)
    val promoGoldDark = Color.rgb(223, 193, 123)
    val promoSubLight = Color.rgb(22, 51, 41)

    fun withAlpha(color: Int, alpha: Int) =
      Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    val titleColor = if (darkText) promoTitleLight else promoTitleDark
    val accentGold = if (darkText) promoGoldLight else promoGoldDark
    val subColor = if (darkText) withAlpha(promoSubLight, 184) else withAlpha(promoTitleDark, 179)
    val mutedColor = if (darkText) withAlpha(promoSubLight, 138) else withAlpha(promoTitleDark, 128)

    // Calm vignette + subtle warm-gold ambient glow (no boxes, no dashed/rotated geometry).
    val cardW = shell.bitmap.width.toFloat()
    val cardH = shell.bitmap.height.toFloat()
    val baseScale = shell.scale * 1.09f // match iOS 330pt coordinate scale
    run {
      val c = shell.canvas
      if (!darkText) {
        val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
          shader = LinearGradient(
            0f, 0f, 0f, cardH,
            intArrayOf(withAlpha(promoBgDeep, 199), withAlpha(promoBgDeep, 173), withAlpha(promoBgDeep, 219)),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
          )
        }
        c.drawRect(0f, 0f, cardW, cardH, scrimPaint)
      }

      val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
          cardW * 0.5f, cardH * 0.35f, cardW * 0.68f,
          intArrayOf(withAlpha(accentGold, 21), Color.TRANSPARENT),
          floatArrayOf(0f, 1f),
          Shader.TileMode.CLAMP
        )
      }
      c.drawRect(0f, 0f, cardW, cardH, glowPaint)
    }

    val bold = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    val semibold = Typeface.create("sans-serif-medium", Typeface.BOLD)
    val medium = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    val regular = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)

    val headline = context.getString(R.string.share_end_card_headline)
    val subline = context.getString(R.string.share_end_card_subline)
    val freeDetail = context.getString(R.string.share_end_card_free_detail)
    val scanLabel = context.getString(R.string.share_end_card_scan)
    val brandName = ShareStudioHostProvider.resolve(context).brandDisplayName.ifBlank { "Video Quran" }
    val logo = getLogoBitmap(context)

    fun layout(text: String, paint: TextPaint, width: Int): StaticLayout =
      StaticLayout.Builder.obtain(text, 0, text.length, paint, width.coerceAtLeast(10))
        .setAlignment(Layout.Alignment.ALIGN_CENTER)
        .setLineSpacing(0f, 1.10f)
        .setMaxLines(2)
        .setEllipsize(android.text.TextUtils.TruncateAt.END)
        .build()

    fun fitText(paint: TextPaint, text: String, maxWidth: Float) {
      val w = paint.measureText(text)
      if (w > maxWidth && w > 0f) paint.textSize *= maxWidth / w
    }

    fun drawLogo(c: Canvas, rect: RectF, s: Float) {
      if (logo == null) return
      val corner = rect.width() * 0.23f
      val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(if (darkText) 36 else 107, 0, 0, 0)
        setShadowLayer(8f * s, 0f, 4f * s, Color.argb(if (darkText) 36 else 115, 0, 0, 0))
      }
      c.drawRoundRect(rect, corner, corner, shadowPaint)
      drawRoundedBitmap(c, logo, rect, corner)
      val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 0.9f * s
        color = withAlpha(accentGold, 72)
      }
      c.drawRoundRect(rect, corner, corner, rimPaint)
    }

    // Builds the upper editorial lockup + lower horizontal action lockup at scale factor `k`.
    fun buildAt(k: Float): Triple<Float, Float, Pair<(Canvas, Float) -> Unit, (Canvas, Float) -> Unit>> {
      val s = baseScale * k
      val width = shell.contentWidth.toFloat()
      val left = shell.contentLeft
      val centerX = left + width / 2f

      // --- 1. Upper / Center Editorial Lockup ---
      val logoSize = (if (isStory) 56f else if (compact) 38f else 48f) * s
      val logoBrandGap = (if (compact) 6f else 8f) * s
      val brandPaint = createTextPaint(titleColor, (if (isStory) 22f else if (compact) 16f else 19f) * s, semibold, false, s, false).apply {
        letterSpacing = -0.015f
      }
      fitText(brandPaint, brandName, width)
      val brandFm = brandPaint.fontMetrics
      val brandH = brandFm.descent - brandFm.ascent

      val lockupGap = (if (compact) 8f else 11f) * s
      val divH = 1.0f * s
      val divW = 28f * s

      val textPad = 12f * s
      val innerW = (width - textPad * 2f).toInt().coerceAtLeast(10)
      val headPaint = createTextPaint(accentGold, (if (isStory) 17f else if (compact) 13.5f else 15f) * s, semibold, false, s, false)
      val headLayout = layout(headline, headPaint, innerW)
      val subGap = (if (compact) 3f else 4f) * s
      val subPaint = createTextPaint(subColor, (if (isStory) 12f else if (compact) 10f else 11f) * s, regular, false, s, false)
      val subLayout = layout(subline, subPaint, innerW)

      val upperH = (if (logo != null) logoSize + logoBrandGap else 0f) + brandH +
        lockupGap + divH + lockupGap + headLayout.height + subGap + subLayout.height

      val drawUpper: (Canvas, Float) -> Unit = { c, startY ->
        var curY = startY
        if (logo != null) {
          drawLogo(c, RectF(centerX - logoSize / 2f, curY, centerX + logoSize / 2f, curY + logoSize), s)
          curY += logoSize + logoBrandGap
        }
        c.drawText(brandName, centerX - brandPaint.measureText(brandName) / 2f, curY - brandFm.ascent, brandPaint)
        curY += brandH + lockupGap

        c.drawRect(centerX - divW / 2f, curY, centerX + divW / 2f, curY + divH, Paint(Paint.ANTI_ALIAS_FLAG).apply {
          color = withAlpha(accentGold, 77)
        })
        curY += divH + lockupGap

        c.save(); c.translate(left + textPad, curY); headLayout.draw(c); c.restore()
        curY += headLayout.height + subGap
        c.save(); c.translate(left + textPad, curY); subLayout.draw(c); c.restore()
      }

      // --- 2. Lower Action Lockup (Horizontal QR + Download Stack + Quiet Trust Line) ---
      val qrSize = (if (isStory) 54f else if (compact) 44f else 50f) * s
      val qrPad = 4f * s
      val qrBox = qrSize + qrPad * 2f
      val rowGap = (if (compact) 10f else 12f) * s

      val scanPaint = createTextPaint(titleColor, (if (isStory) 11.5f else if (compact) 9.5f else 10.5f) * s, semibold, false, s, false)
      val urlPaint = createTextPaint(accentGold, (if (isStory) 11.0f else if (compact) 9.2f else 10.0f) * s, medium, false, s, false)
      val storeSize = (if (isStory) 9.8f else if (compact) 8.4f else 9.2f) * s
      val storePaint = createTextPaint(subColor, storeSize, medium, false, s, false)
      val storeIcon = storeSize + 1.0f * s
      val storeSpace = 4f * s
      val storeRowW = storeIcon + storeSpace + storePaint.measureText("App Store") +
        storeSpace + storePaint.measureText("·") + storeSpace +
        storeIcon + storeSpace + storePaint.measureText("Google Play")

      val maxTextColW = (width - qrBox - rowGap).coerceAtLeast(20f)
      fitText(scanPaint, scanLabel, maxTextColW)
      fitText(urlPaint, DISPLAY_URL, maxTextColW)
      if (storeRowW > maxTextColW && storeRowW > 0f) {
        storePaint.textSize *= maxTextColW / storeRowW
      }

      val scanFm = scanPaint.fontMetrics
      val urlFm = urlPaint.fontMetrics
      val storeFm = storePaint.fontMetrics
      val scanH = scanFm.descent - scanFm.ascent
      val urlH = urlFm.descent - urlFm.ascent
      val storeH = max(storeIcon, storeFm.descent - storeFm.ascent)
      val stackGap = 2.5f * s
      val rightStackH = scanH + stackGap + urlH + stackGap + 1f * s + storeH

      val measuredRightW = max(
        max(scanPaint.measureText(scanLabel), urlPaint.measureText(DISPLAY_URL)),
        kotlin.math.min(storeRowW, maxTextColW)
      )
      val actionRowW = qrBox + rowGap + measuredRightW
      val actionRowH = max(qrBox, rightStackH)

      val trustGap = (if (compact) 8f else 11f) * s
      val trustPaint = createTextPaint(mutedColor, (if (isStory) 10.5f else if (compact) 8.8f else 9.6f) * s, medium, false, s, false)
      fitText(trustPaint, freeDetail, width)
      val trustFm = trustPaint.fontMetrics
      val trustH = trustFm.descent - trustFm.ascent
      val botPad = (if (compact) 4f else 8f) * s

      val lowerH = actionRowH + trustGap + trustH + botPad

      val drawLower: (Canvas, Float) -> Unit = { c, startY ->
        val rowX = centerX - actionRowW / 2f
        val qrTop = startY + (actionRowH - qrBox) / 2f
        val qrRadius = 8f * s
        val qrRect = RectF(rowX, qrTop, rowX + qrBox, qrTop + qrBox)
        c.drawRoundRect(qrRect, qrRadius, qrRadius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
          color = Color.WHITE
          setShadowLayer(6f * s, 0f, 3f * s, Color.argb(if (darkText) 20 else 77, 0, 0, 0))
        })
        c.drawRoundRect(qrRect, qrRadius, qrRadius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
          style = Paint.Style.STROKE
          strokeWidth = 0.75f * s
          color = if (darkText) Color.argb(20, 0, 0, 0) else Color.argb(38, 255, 255, 255)
        })
        val qrBmp = getCachedQrBitmap(SHARE_URL, kotlin.math.round(qrSize).toInt())
        if (qrBmp != null) {
          val dst = Rect(
            kotlin.math.round(rowX + qrPad).toInt(),
            kotlin.math.round(qrTop + qrPad).toInt(),
            kotlin.math.round(rowX + qrPad + qrSize).toInt(),
            kotlin.math.round(qrTop + qrPad + qrSize).toInt()
          )
          c.drawBitmap(qrBmp, null, dst, Paint().apply { isFilterBitmap = false; isAntiAlias = false })
        }

        val textX = rowX + qrBox + rowGap
        var curY = startY + (actionRowH - rightStackH) / 2f
        c.drawText(scanLabel, textX, curY - scanFm.ascent, scanPaint)
        curY += scanH + stackGap
        c.drawText(DISPLAY_URL, textX, curY - urlFm.ascent, urlPaint)
        curY += urlH + stackGap + 1f * s

        var sx = textX
        val iconSz = storePaint.textSize + 1.0f * s
        val sCy = curY + storeH / 2f
        val sTy = sCy - (storeFm.ascent + storeFm.descent) / 2f
        drawAppleIcon(c, sx, sCy - iconSz / 2f - 0.3f * s, iconSz, subColor)
        sx += iconSz + storeSpace
        c.drawText("App Store", sx, sTy, storePaint)
        sx += storePaint.measureText("App Store") + storeSpace
        val dotPaint = TextPaint(storePaint).apply { alpha = (Color.alpha(subColor) * 0.55f).toInt() }
        c.drawText("·", sx, sTy, dotPaint)
        sx += storePaint.measureText("·") + storeSpace
        drawGooglePlayIcon(c, sx, sCy - iconSz / 2f, iconSz)
        sx += iconSz + storeSpace
        c.drawText("Google Play", sx, sTy, storePaint)

        val trustY = startY + actionRowH + trustGap - trustFm.ascent
        c.drawText(freeDetail, centerX - trustPaint.measureText(freeDetail) / 2f, trustY, trustPaint)
      }

      return Triple(upperH, lowerH, drawUpper to drawLower)
    }

    val minGap = (if (compact) 10f else 18f) * baseScale
    var k = 1f
    var built = buildAt(k)
    while (built.first + built.second + minGap > shell.middleHeight && k > 0.5f) {
      k *= 0.92f
      built = buildAt(k)
    }
    val (upperH, lowerH, drawers) = built
    val freeSpace = max(0f, shell.middleHeight - upperH - lowerH)
    val upperY = shell.middleTop + freeSpace * 0.44f
    val lowerY = shell.middleTop + shell.middleHeight - lowerH
    drawers.first(shell.canvas, upperY)
    drawers.second(shell.canvas, lowerY)

    finishOuterBorder(
      canvas = shell.canvas,
      cardWidthPx = cardWidthPx,
      cardHeightPx = shell.bitmap.height,
      scale = shell.scale,
      theme = theme,
      transparentBackground = transparentBackground
    )
    return shell.bitmap
  }

  private const val DISPLAY_URL_SHORT = "quran.hisnulmuslimdua.com"

  private fun drawQrBox(canvas: Canvas, left: Float, top: Float, qrSize: Float, scale: Float) {
    val pad = 3.5f * scale
    val box = RectF(left, top, left + qrSize + pad * 2f, top + qrSize + pad * 2f)
    canvas.drawRoundRect(box, 7f * scale, 7f * scale, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
    val qr = getCachedQrBitmap(SHARE_URL, kotlin.math.round(qrSize).toInt()) ?: return
    val dst = Rect(
      kotlin.math.round(left + pad).toInt(),
      kotlin.math.round(top + pad).toInt(),
      kotlin.math.round(left + pad + qrSize).toInt(),
      kotlin.math.round(top + pad + qrSize).toInt()
    )
    canvas.drawBitmap(qr, null, dst, Paint().apply { isFilterBitmap = false; isAntiAlias = false })
  }

  /** Width and height of the [App Store | Google Play] capsule at this text size. */
  private fun measureStorePill(textSize: Float, scale: Float): Pair<Float, Float> {
    val paint = createFooterTextPaint(Color.WHITE, textSize, Typeface.create(Typeface.DEFAULT, Typeface.BOLD))
    val icon = textSize * 1.17f
    val gap = textSize * 0.4f
    val w = icon + gap + paint.measureText("App Store") + paint.measureText("  |  ") +
      icon + gap + paint.measureText("Google Play") + 2f * 7f * scale
    return w to (icon + 2f * 3.5f * scale)
  }

  private fun drawStorePill(canvas: Canvas, left: Float, top: Float, textSize: Float, scale: Float, darkText: Boolean, color: Int) {
    val (w, h) = measureStorePill(textSize, scale)
    val rect = RectF(left, top, left + w, top + h)
    canvas.drawRoundRect(rect, h / 2f, h / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
      this.color = if (darkText) Color.argb(24, 15, 23, 42) else Color.argb(148, 0, 0, 0)
    })
    canvas.drawRoundRect(rect, h / 2f, h / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = 0.75f * scale
      this.color = if (darkText) Color.argb(52, 15, 23, 42) else Color.argb(88, 255, 255, 255)
    })
    val textPaint = createFooterTextPaint(color, textSize, Typeface.create(Typeface.DEFAULT, Typeface.BOLD))
    val sepPaint = createFooterTextPaint(Color.argb(150, Color.red(color), Color.green(color), Color.blue(color)), textSize)
    val icon = textSize * 1.17f
    val gap = textSize * 0.4f
    val cy = top + h / 2f
    val fm = textPaint.fontMetrics
    val ty = kotlin.math.round(cy - (fm.ascent + fm.descent) / 2f)
    var x = left + 7f * scale
    drawAppleIcon(canvas, x, cy - icon / 2f - 0.3f * scale, icon, color)
    x += icon + gap
    canvas.drawText("App Store", x, ty, textPaint)
    x += textPaint.measureText("App Store")
    canvas.drawText("  |  ", x, ty, sepPaint)
    x += sepPaint.measureText("  |  ")
    drawGooglePlayIcon(canvas, x, cy - icon / 2f, icon)
    x += icon + gap
    canvas.drawText("Google Play", x, ty, textPaint)
  }

  fun resolveBackgroundScrimAlphas(tint: Float): Triple<Int, Int, Int> {
    val t = tint.coerceIn(0f, 1f)
    val top = if (t <= 0.5f) {
      0.06f + (t / 0.5f) * 0.50f
    } else {
      0.56f + ((t - 0.5f) / 0.5f) * 0.34f
    }
    val mid = if (t <= 0.5f) {
      (t / 0.5f) * 0.45f
    } else {
      0.45f + ((t - 0.5f) / 0.5f) * 0.43f
    }
    val bottom = if (t <= 0.5f) {
      0.10f + (t / 0.5f) * 0.58f
    } else {
      0.68f + ((t - 0.5f) / 0.5f) * 0.26f
    }
    return Triple(
      (top * 255f + 0.5f).toInt().coerceIn(0, 255),
      (mid * 255f + 0.5f).toInt().coerceIn(0, 255),
      (bottom * 255f + 0.5f).toInt().coerceIn(0, 255)
    )
  }

  private fun drawBackground(
    canvas: Canvas,
    width: Float,
    height: Float,
    theme: AyahCardTheme,
    photo: Bitmap?,
    photoScale: Float,
    transparentBackground: Boolean,
    backgroundTint: Float = 0.5f
  ) {
    if (transparentBackground || (photo != null && !photo.isRecycled)) {
      if (photo != null && !photo.isRecycled) {
        val baseScale = max(width / photo.width, height / photo.height) * photoScale
        val drawW = photo.width * baseScale
        val drawH = photo.height * baseScale
        val left = (width - drawW) / 2f
        val top = (height - drawH) / 2f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(photo, null, RectF(left, top, left + drawW, top + drawH), paint)
      }

      // Dark gradient scrim for crisp text legibility over photo/video
      val (topAlpha, midAlpha, bottomAlpha) = resolveBackgroundScrimAlphas(backgroundTint)
      val scrimPaint = Paint(Paint.DITHER_FLAG).apply {
        shader = LinearGradient(
          0f, 0f, 0f, height,
          intArrayOf(
            Color.argb(topAlpha, 0, 0, 0),
            Color.argb(midAlpha, 0, 0, 0),
            Color.argb(bottomAlpha, 0, 0, 0)
          ),
          floatArrayOf(0f, 0.5f, 1f),
          Shader.TileMode.CLAMP
        )
      }
      canvas.drawRect(0f, 0f, width, height, scrimPaint)
    } else {
      val bgPaint = Paint(Paint.DITHER_FLAG).apply {
        shader = LinearGradient(
          0f, 0f, width, height,
          theme.gradientStart,
          theme.gradientEnd,
          Shader.TileMode.CLAMP
        )
      }
      canvas.drawRect(0f, 0f, width, height, bgPaint)
    }
  }

  private fun drawHeaderBadge(
    canvas: Canvas,
    text: String,
    theme: AyahCardTheme,
    textColorScheme: AyahCardTextColorScheme,
    hasPhoto: Boolean,
    centerX: Float,
    topY: Float,
    scale: Float
  ): Float {
    val textColor = when {
      textColorScheme.colorInt != null -> textColorScheme.colorInt
      hasPhoto -> Color.WHITE
      else -> theme.badgeTextColor
    }
    val textPaint = createTextPaint(
      color = textColor,
      textSize = 13f * scale,
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD),
      addShadow = hasPhoto,
      scale = scale,
      useLinearText = false
    )
    val textWidth = textPaint.measureText(text)
    val fm = textPaint.fontMetrics
    val textHeight = fm.descent - fm.ascent

    val padH = 14f * scale
    val padV = 6f * scale
    val pillW = textWidth + padH * 2f
    val pillH = textHeight + padV * 2f
    val pillRect = RectF(centerX - pillW / 2f, topY, centerX + pillW / 2f, topY + pillH)

    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = if (hasPhoto) Color.argb(70, 0, 0, 0) else theme.badgeBackground
    }
    canvas.drawRoundRect(pillRect, pillH / 2f, pillH / 2f, bgPaint)

    val baselineY = kotlin.math.round(pillRect.centerY() - (fm.ascent + fm.descent) / 2f)
    canvas.drawText(text, kotlin.math.round(centerX - textWidth / 2f), baselineY, textPaint)
    return pillRect.bottom
  }

  private fun resolveSchemeColor(
    scheme: AyahCardTextColorScheme,
    customColor: Int?
  ): Int? {
    return when {
      scheme == AyahCardTextColorScheme.CUSTOM && customColor != null -> customColor
      scheme.colorInt != null -> scheme.colorInt
      else -> null
    }
  }

  private fun drawMiddleContent(
    context: Context,
    canvas: Canvas,
    data: AyahShareCardData,
    theme: AyahCardTheme,
    arabicFont: AyahCardArabicFont,
    translationFont: AyahCardTranslationFont,
    textColorScheme: AyahCardTextColorScheme,
    customArabicColor: Int?,
    translationTextColorScheme: AyahCardTextColorScheme,
    customTranslationColor: Int?,
    fontSizeScale: Float,
    translationSizeScale: Float = fontSizeScale,
    showArabic: Boolean,
    showTranslation: Boolean,
    showFootnotes: Boolean,
    hasPhoto: Boolean,
    left: Float,
    width: Int,
    middleTop: Float,
    middleHeight: Float,
    scale: Float,
    highlightCharRanges: List<IntRange> = emptyList()
  ) {
    val resolvedArabicOverride = resolveSchemeColor(textColorScheme, customArabicColor)
    val arabicColor = when {
      resolvedArabicOverride != null -> resolvedArabicOverride
      hasPhoto -> Color.WHITE
      else -> theme.arabicTextColor
    }
    val resolvedTransOverride = resolveSchemeColor(translationTextColorScheme, customTranslationColor)
    val translationColor = when {
      resolvedTransOverride != null -> resolvedTransOverride
      hasPhoto -> Color.WHITE
      else -> theme.translationTextColor
    }
    val dividerColor = when {
      resolvedArabicOverride != null -> Color.argb(
        120,
        Color.red(resolvedArabicOverride),
        Color.green(resolvedArabicOverride),
        Color.blue(resolvedArabicOverride)
      )
      hasPhoto -> Color.argb(140, 255, 255, 255)
      else -> theme.dividerColor
    }

    val formattedArabicText = if (showArabic && data.arabicText.isNotBlank()) {
      val base = arabicFont.formatArabicSpannable(context, data.arabicText)
      applyArabicWordHighlights(
        baseText = base,
        highlightRanges = highlightCharRanges,
        theme = theme,
        baseArabicColor = arabicColor
      )
    } else {
      null
    }
    val displayTranslation = if (showTranslation && data.translationText.isNotBlank()) {
      if (showFootnotes && data.footnotes.isNotEmpty()) {
        data.translationText
      } else {
        stripFootnoteMarkers(data.translationText)
      }
    } else {
      ""
    }
    val notesText = if (showFootnotes && data.footnotes.isNotEmpty()) {
      formatNumberedFootnotes(data.footnotes)
    } else {
      ""
    }
    val arabicTypeface = arabicFont.typeface(context)
    val transTypeface = translationFont.typeface()

    fun buildBlocks(candidateScale: Float): Pair<Float, List<Pair<Float, (Canvas, Float) -> Unit>>> {
      val shrinkRatio = if (fontSizeScale > 0f) (candidateScale / fontSizeScale).coerceIn(0.45f, 1f) else 1f
      // The translation keeps its own size, shrinking in step with the Arabic when the card is full.
      val transScale = if (fontSizeScale > 0f) candidateScale * translationSizeScale / fontSizeScale else candidateScale
      val blocks = mutableListOf<Pair<Float, (Canvas, Float) -> Unit>>()

      if (formattedArabicText != null) {
        val arabicPaint = createTextPaint(
          color = arabicColor,
          textSize = (if (arabicFont == AyahCardArabicFont.UTHMANIC) 24f else 22f) * scale * candidateScale,
          typeface = arabicTypeface,
          addShadow = false,
          scale = scale
        )
        val layout = StaticLayout.Builder
          .obtain(formattedArabicText, 0, formattedArabicText.length, arabicPaint, (width - (12f * scale).toInt()).coerceAtLeast(10))
          .setAlignment(Layout.Alignment.ALIGN_CENTER)
          .setLineSpacing(6f * scale * candidateScale, 1.15f)
          .build()
        val h = layout.height.toFloat()
        blocks.add(h to { c, y ->
          c.save()
          c.translate(kotlin.math.round(left + 6f * scale), kotlin.math.round(y))
          layout.draw(c)
          c.restore()
        })
      }

      if (formattedArabicText != null && displayTranslation.isNotEmpty()) {
        val divH = 18f * scale * shrinkRatio
        blocks.add(divH to { c, y ->
          drawDecorativeDivider(c, left + width / 2f, y + divH / 2f, width * 0.45f, dividerColor, scale)
        })
      }

      if (displayTranslation.isNotEmpty()) {
        val transPaint = createTextPaint(
          color = translationColor,
          textSize = 15f * scale * transScale,
          typeface = transTypeface,
          addShadow = hasPhoto,
          scale = scale,
          useLinearText = false
        )
        val layout = StaticLayout.Builder
          .obtain(displayTranslation, 0, displayTranslation.length, transPaint, (width - (12f * scale).toInt()).coerceAtLeast(10))
          .setAlignment(Layout.Alignment.ALIGN_CENTER)
          .setLineSpacing(4f * scale * transScale, 1.12f)
          .build()
        val h = layout.height.toFloat()
        blocks.add(h to { c, y ->
          c.save()
          c.translate(kotlin.math.round(left + 6f * scale), kotlin.math.round(y))
          layout.draw(c)
          c.restore()
        })
      }

      if (notesText.isNotEmpty()) {
        val gap = 8f * scale * shrinkRatio
        blocks.add(gap to { _, _ -> })

        val notePaint = createTextPaint(
          color = Color.argb(
            235,
            Color.red(translationColor),
            Color.green(translationColor),
            Color.blue(translationColor)
          ),
          textSize = 10.5f * scale * transScale,
          typeface = Typeface.DEFAULT,
          addShadow = hasPhoto,
          scale = scale,
          useLinearText = false
        )
        val boxPad = 9f * scale * shrinkRatio
        val innerW = (width - (boxPad * 2 + 12f * scale).toInt()).coerceAtLeast(10)
        val layout = StaticLayout.Builder
          .obtain(notesText, 0, notesText.length, notePaint, innerW)
          .setAlignment(Layout.Alignment.ALIGN_NORMAL)
          .setLineSpacing(2f * scale * shrinkRatio, 1.05f)
          .build()
        val boxH = layout.height + boxPad * 2f
        blocks.add(boxH to { c, y ->
          val rect = RectF(left + 6f * scale, y, left + width - 6f * scale, y + boxH)
          val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (hasPhoto) Color.argb(80, 0, 0, 0) else theme.badgeBackground
          }
          val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f * scale
            color = theme.innerBorderColor
          }
          c.drawRoundRect(rect, 10f * scale, 10f * scale, fillPaint)
          c.drawRoundRect(rect, 10f * scale, 10f * scale, strokePaint)
          c.save()
          c.translate(kotlin.math.round(rect.left + boxPad), kotlin.math.round(rect.top + boxPad))
          layout.draw(c)
          c.restore()
        })
      }

      val totalH = blocks.sumOf { it.first.toDouble() }.toFloat()
      return totalH to blocks
    }

    val maxContentHeight = middleHeight * 0.95f
    val (totalHeight, blocks) = fitContentWithinHeight(
      maxHeight = maxContentHeight,
      requestedScale = fontSizeScale,
      buildAtScale = ::buildBlocks
    )

    var currentY = middleTop + max(0f, (middleHeight - totalHeight) / 2f)
    for ((blockH, drawer) in blocks) {
      drawer(canvas, currentY)
      currentY += blockH
    }
  }

  internal inline fun <T> fitContentWithinHeight(
    maxHeight: Float,
    requestedScale: Float,
    minScale: Float = 0.22f,
    buildAtScale: (Float) -> Pair<Float, T>
  ): Pair<Float, T> {
    val initial = buildAtScale(requestedScale)
    if (initial.first <= maxHeight || maxHeight <= 0f || requestedScale <= minScale) {
      return initial
    }
    var low = minScale
    var high = requestedScale
    var best = buildAtScale(minScale)
    if (best.first > maxHeight) {
      return best
    }
    repeat(7) {
      val mid = (low + high) / 2f
      val attempt = buildAtScale(mid)
      if (attempt.first <= maxHeight) {
        best = attempt
        low = mid
      } else {
        high = mid
      }
    }
    return best
  }

  private fun drawDecorativeDivider(
    canvas: Canvas,
    centerX: Float,
    centerY: Float,
    lineSpan: Float,
    color: Int,
    scale: Float
  ) {
    val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      this.color = color
      strokeWidth = 1f * scale
    }
    val halfSpan = lineSpan / 2f
    val diamondRadius = 3.5f * scale
    canvas.drawLine(centerX - halfSpan, centerY, centerX - diamondRadius * 2.2f, centerY, linePaint)
    canvas.drawLine(centerX + diamondRadius * 2.2f, centerY, centerX + halfSpan, centerY, linePaint)

    val diamond = Path().apply {
      moveTo(centerX, centerY - diamondRadius)
      lineTo(centerX + diamondRadius, centerY)
      lineTo(centerX, centerY + diamondRadius)
      lineTo(centerX - diamondRadius, centerY)
      close()
    }
    val diamondPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      this.color = color
      style = Paint.Style.FILL
    }
    canvas.drawPath(diamond, diamondPaint)
  }

  private fun drawFooter(
    context: Context,
    canvas: Canvas,
    theme: AyahCardTheme,
    hasPhoto: Boolean,
    left: Float,
    right: Float,
    bottomY: Float,
    scale: Float,
    watermarkMode: AyahCardWatermarkMode
  ): Float {
    if (watermarkMode == AyahCardWatermarkMode.NONE) {
      return bottomY
    }

    val footerColor = if (hasPhoto) Color.WHITE else theme.footerTextColor
    val isDarkFooterText =
      (Color.red(footerColor) + Color.green(footerColor) + Color.blue(footerColor)) < 384

    if (watermarkMode == AyahCardWatermarkMode.MINIMAL_TEXT) {
      val label = formatMinimalCreditLabel(context)
      val minimalColor = if (isDarkFooterText) {
        Color.argb(190, Color.red(footerColor), Color.green(footerColor), Color.blue(footerColor))
      } else {
        Color.argb(195, 255, 255, 255)
      }
      val minimalPaint = createTextPaint(
        color = minimalColor,
        textSize = 8.8f * scale,
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD),
        addShadow = hasPhoto,
        scale = scale,
        useLinearText = false
      )
      // "Brand • URL" then small App Store and Google Play marks: available on both stores, on every frame.
      val maxTextWidth = (right - left - 16f * scale).coerceAtLeast(80f * scale)
      fun storeMarksWidth(textSize: Float): Float {
        val icon = textSize * 1.15f
        return textSize * 0.9f + icon + textSize * 0.45f + icon
      }
      val measuredW = minimalPaint.measureText(label) + storeMarksWidth(minimalPaint.textSize)
      if (measuredW > maxTextWidth) {
        minimalPaint.textSize *= (maxTextWidth / measuredW)
      }
      val fm = minimalPaint.fontMetrics
      val textW = minimalPaint.measureText(label)
      val totalW = textW + storeMarksWidth(minimalPaint.textSize)
      val centerX = (left + right) / 2f
      val textH = fm.descent - fm.ascent
      val textY = kotlin.math.round(bottomY - fm.descent - 2f * scale)
      val startX = kotlin.math.round(centerX - totalW / 2f)
      canvas.drawText(label, startX, textY, minimalPaint)
      val icon = minimalPaint.textSize * 1.15f
      val iconTop = textY + (fm.ascent + fm.descent) / 2f - icon / 2f
      var iconX = startX + textW + minimalPaint.textSize * 0.9f
      drawAppleIcon(canvas, iconX, iconTop - 0.3f * scale, icon, minimalColor)
      iconX += icon + minimalPaint.textSize * 0.45f
      drawGooglePlayIcon(canvas, iconX, iconTop, icon)
      return bottomY - textH - 6f * scale
    }

    val logoBitmap = getLogoBitmap(context)

    val logoSize = 27f * scale
    val qrSize = 33f * scale
    val qrPad = 2.5f * scale
    val qrBoxSize = qrSize + qrPad * 2f

    val rowHeight = max(logoSize, qrBoxSize)
    val rowTop = bottomY - rowHeight
    val qrLeft = right - 4f * scale - qrBoxSize

    // Left: Square App Logo + Store Badge Pill (App Store | Google Play) + Domain Sub-caption
    var cursorX = left + 4f * scale
    if (logoBitmap != null) {
      val logoPx = kotlin.math.round(logoSize).toFloat()
      val logoLeft = kotlin.math.round(cursorX).toFloat()
      val logoTop = kotlin.math.round(rowTop + (rowHeight - logoPx) / 2f).toFloat()
      val logoRect = RectF(logoLeft, logoTop, logoLeft + logoPx, logoTop + logoPx)
      drawRoundedBitmap(canvas, logoBitmap, logoRect, 5.5f * scale)
      val logoBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 0.75f * scale
        color = if (isDarkFooterText) Color.argb(45, 0, 0, 0) else Color.argb(95, 255, 255, 255)
      }
      canvas.drawRoundRect(logoRect, 5.5f * scale, 5.5f * scale, logoBorder)
      cursorX += logoSize + 7.5f * scale
    }

    val maxLeftWidth = (qrLeft - 8f * scale - cursorX).coerceAtLeast(80f * scale)

    val pillColorPrimary = if (isDarkFooterText) footerColor else Color.WHITE
    val storeTextPaint = createFooterTextPaint(
      color = pillColorPrimary,
      textSize = 8.2f * scale,
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    )
    val sepPaint = createFooterTextPaint(
      color = Color.argb(
        150,
        Color.red(pillColorPrimary),
        Color.green(pillColorPrimary),
        Color.blue(pillColorPrimary)
      ),
      textSize = 8.2f * scale,
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
    )
    val urlColor = if (isDarkFooterText) {
      Color.argb(240, Color.red(footerColor), Color.green(footerColor), Color.blue(footerColor))
    } else {
      Color.WHITE
    }
    val urlPaint = createFooterTextPaint(
      color = urlColor,
      textSize = 8.8f * scale,
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    ).apply {
      letterSpacing = 0.015f
    }
    val measuredUrlW = urlPaint.measureText(DISPLAY_URL)
    if (measuredUrlW > maxLeftWidth) {
      urlPaint.textSize *= (maxLeftWidth / measuredUrlW)
    }

    val iconSize = 9.6f * scale
    val iconLabelGap = 3.2f * scale
    val dividerStr = "  |  "
    val appStoreLabel = "App Store"
    val playStoreLabel = "Google Play"

    val appStoreTextW = storeTextPaint.measureText(appStoreLabel)
    val playStoreTextW = storeTextPaint.measureText(playStoreLabel)
    val dividerW = sepPaint.measureText(dividerStr)
    val pillPadH = 7f * scale
    val pillPadV = 3.5f * scale

    val pillContentW = iconSize + iconLabelGap + appStoreTextW + dividerW + iconSize + iconLabelGap + playStoreTextW
    val rawPillW = pillContentW + pillPadH * 2f
    val pillScale = if (rawPillW > maxLeftWidth) (maxLeftWidth / rawPillW) else 1f

    val pillHeight = (iconSize + pillPadV * 2f) * pillScale + 2.5f * scale
    val urlFm = urlPaint.fontMetrics
    val urlHeight = urlFm.descent - urlFm.ascent
    val stackGap = 3.2f * scale
    val totalStackH = pillHeight + stackGap + urlHeight
    val stackTop = rowTop + (rowHeight - totalStackH) / 2f

    // Draw Store Pill
    val drawnPillW = rawPillW * pillScale
    val pillRect = RectF(cursorX, stackTop, cursorX + drawnPillW, stackTop + pillHeight)
    val pillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = if (isDarkFooterText) Color.argb(24, 15, 23, 42) else Color.argb(148, 0, 0, 0)
    }
    val pillStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = 0.75f * scale
      color = if (isDarkFooterText) Color.argb(52, 15, 23, 42) else Color.argb(88, 255, 255, 255)
    }
    val pillRadius = pillHeight / 2f
    canvas.drawRoundRect(pillRect, pillRadius, pillRadius, pillBgPaint)
    canvas.drawRoundRect(pillRect, pillRadius, pillRadius, pillStrokePaint)

    canvas.save()
    if (pillScale < 1f) {
      canvas.translate(cursorX, stackTop)
      canvas.scale(pillScale, pillScale)
      canvas.translate(-cursorX, -stackTop)
    }
    var innerX = cursorX + pillPadH
    val pillCenterY = stackTop + pillHeight / pillScale / 2f

    // Apple Icon + "App Store"
    drawAppleIcon(canvas, innerX, pillCenterY - iconSize / 2f - 0.3f * scale, iconSize, pillColorPrimary)
    innerX += iconSize + iconLabelGap
    val storeFm = storeTextPaint.fontMetrics
    val storeTextY = kotlin.math.round(pillCenterY - (storeFm.ascent + storeFm.descent) / 2f)
    canvas.drawText(appStoreLabel, innerX, storeTextY, storeTextPaint)
    innerX += appStoreTextW

    // Hairline divider
    canvas.drawText(dividerStr, innerX, storeTextY, sepPaint)
    innerX += dividerW

    // Google Play 4-color Icon + "Google Play"
    drawGooglePlayIcon(canvas, innerX, pillCenterY - iconSize / 2f, iconSize)
    innerX += iconSize + iconLabelGap
    canvas.drawText(playStoreLabel, innerX, storeTextY, storeTextPaint)
    canvas.restore()

    // Draw clean domain sub-caption underneath the store pill
    val urlY = kotlin.math.round(stackTop + pillHeight + stackGap - urlFm.ascent)
    canvas.drawText(DISPLAY_URL, kotlin.math.round(cursorX + 1.5f * scale), urlY, urlPaint)

    // Right: Permanent white padded QR Code (exact integer module grid drawn 1:1 when fitting inside box)
    val targetQrPx = kotlin.math.round(qrSize).toInt().coerceAtLeast(1)
    val qrBitmap = getCachedQrBitmap(SHARE_URL, targetQrPx)
    if (qrBitmap != null) {
      val qrBoxRect = RectF(qrLeft, rowTop, qrLeft + qrBoxSize, rowTop + qrBoxSize)
      val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
      canvas.drawRoundRect(qrBoxRect, 5f * scale, 5f * scale, whitePaint)
      if (isDarkFooterText) {
        val qrBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
          style = Paint.Style.STROKE
          strokeWidth = 0.65f * scale
          color = Color.argb(42, 15, 23, 42)
        }
        canvas.drawRoundRect(qrBoxRect, 5f * scale, 5f * scale, qrBorderPaint)
      }
      val maxInnerPx = kotlin.math.round(qrBoxSize - qrPad).toInt().coerceAtLeast(1)
      val qrDrawRect = if (qrBitmap.width <= maxInnerPx && qrBitmap.height <= maxInnerPx) {
        val drawLeft = kotlin.math.round(qrBoxRect.centerX() - qrBitmap.width / 2f).toInt()
        val drawTop = kotlin.math.round(qrBoxRect.centerY() - qrBitmap.height / 2f).toInt()
        Rect(drawLeft, drawTop, drawLeft + qrBitmap.width, drawTop + qrBitmap.height)
      } else {
        Rect(
          kotlin.math.round(qrLeft + qrPad).toInt(),
          kotlin.math.round(rowTop + qrPad).toInt(),
          kotlin.math.round(qrLeft + qrPad + qrSize).toInt(),
          kotlin.math.round(rowTop + qrPad + qrSize).toInt()
        )
      }
      val qrDrawPaint = Paint().apply {
        isFilterBitmap = qrBitmap.width > qrDrawRect.width()
        isAntiAlias = false
      }
      canvas.drawBitmap(qrBitmap, null, qrDrawRect, qrDrawPaint)
    }

    return rowTop
  }

  private fun drawAppleIcon(canvas: Canvas, x: Float, y: Float, size: Float, color: Int) {
    val s = size / 24f
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      this.color = color
      style = Paint.Style.FILL
    }
    canvas.save()
    canvas.translate(x, y)
    canvas.scale(s, s)

    // Tilted leaf
    val leaf = Path().apply {
      moveTo(15.6f, 1.4f)
      cubicTo(14.15f, 1.55f, 12.65f, 2.55f, 12.15f, 4.95f)
      cubicTo(13.8f, 5.05f, 15.35f, 3.85f, 15.6f, 1.4f)
      close()
    }
    canvas.drawPath(leaf, paint)

    // Bitten apple silhouette
    val body = Path().apply {
      moveTo(12.1f, 6.2f)
      cubicTo(13.5f, 6.2f, 14.95f, 5.25f, 16.5f, 5.35f)
      cubicTo(17.95f, 5.45f, 19.35f, 6.2f, 20.15f, 7.5f)
      cubicTo(17.1f, 9.35f, 17.6f, 13.75f, 20.6f, 15.0f)
      cubicTo(19.95f, 16.75f, 18.8f, 18.95f, 17.35f, 20.4f)
      cubicTo(16.15f, 21.6f, 15.05f, 21.65f, 13.65f, 21.05f)
      cubicTo(12.6f, 20.6f, 11.75f, 20.6f, 10.6f, 21.05f)
      cubicTo(9.15f, 21.65f, 8.2f, 21.55f, 7.05f, 20.35f)
      cubicTo(4.65f, 17.75f, 3.35f, 13.3f, 4.75f, 9.5f)
      cubicTo(5.65f, 7.0f, 7.7f, 5.55f, 9.8f, 5.55f)
      cubicTo(11.05f, 5.55f, 11.45f, 6.2f, 12.1f, 6.2f)
      close()
    }
    canvas.drawPath(body, paint)
    canvas.restore()
  }

  private fun drawGooglePlayIcon(canvas: Canvas, x: Float, y: Float, size: Float) {
    val s = size / 24f
    canvas.save()
    canvas.translate(x, y)
    canvas.scale(s, s)

    // Outer slightly-rounded play triangle clip
    val clip = Path().apply {
      moveTo(3.5f, 3.0f)
      quadTo(3.5f, 1.5f, 4.8f, 2.2f)
      lineTo(20.6f, 11.2f)
      quadTo(21.9f, 12.0f, 20.6f, 12.8f)
      lineTo(4.8f, 21.8f)
      quadTo(3.5f, 22.5f, 3.5f, 21.0f)
      close()
    }
    canvas.clipPath(clip)

    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    // Left blue/cyan facet
    paint.color = Color.rgb(0, 210, 255)
    canvas.drawPath(Path().apply {
      moveTo(3.5f, 1.5f)
      lineTo(13.5f, 12.0f)
      lineTo(3.5f, 22.5f)
      close()
    }, paint)

    // Top green facet
    paint.color = Color.rgb(0, 240, 118)
    canvas.drawPath(Path().apply {
      moveTo(3.5f, 1.5f)
      lineTo(16.6f, 9.1f)
      lineTo(13.5f, 12.0f)
      close()
    }, paint)

    // Right amber/yellow facet
    paint.color = Color.rgb(255, 196, 0)
    canvas.drawPath(Path().apply {
      moveTo(13.5f, 12.0f)
      lineTo(16.6f, 9.1f)
      lineTo(22.0f, 12.0f)
      lineTo(16.6f, 14.9f)
      close()
    }, paint)

    // Bottom red/coral facet
    paint.color = Color.rgb(255, 58, 68)
    canvas.drawPath(Path().apply {
      moveTo(3.5f, 22.5f)
      lineTo(13.5f, 12.0f)
      lineTo(16.6f, 14.9f)
      close()
    }, paint)

    canvas.restore()
  }

  /** Progressive halving preserves fine calligraphy edges when shrinking large icon bitmaps. */
  internal fun scaleBitmapProgressive(source: Bitmap, targetWidth: Int, targetHeight: Int): Bitmap {
    val dstW = targetWidth.coerceAtLeast(1)
    val dstH = targetHeight.coerceAtLeast(1)
    if (source.width == dstW && source.height == dstH) return source
    var current = source
    val temps = mutableListOf<Bitmap>()
    return try {
      while (current.width / 2 >= dstW && current.height / 2 >= dstH) {
        val next = Bitmap.createScaledBitmap(current, current.width / 2, current.height / 2, true)
        if (next !== current) {
          temps.add(next)
          current = next
        } else {
          break
        }
      }
      if (current.width != dstW || current.height != dstH) {
        Bitmap.createScaledBitmap(current, dstW, dstH, true)
      } else {
        temps.remove(current)
        current
      }
    } finally {
      for (temp in temps) {
        if (!temp.isRecycled) temp.recycle()
      }
    }
  }

  private fun drawRoundedBitmap(canvas: Canvas, bitmap: Bitmap, rect: RectF, radius: Float) {
    val targetW = kotlin.math.round(rect.width()).toInt().coerceAtLeast(1)
    val targetH = kotlin.math.round(rect.height()).toInt().coerceAtLeast(1)
    val scaled = scaleBitmapProgressive(bitmap, targetW, targetH)
    canvas.save()
    try {
      val path = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
      canvas.clipPath(path)
      canvas.drawBitmap(scaled, null, rect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    } finally {
      canvas.restore()
      if (scaled !== bitmap && !scaled.isRecycled) {
        scaled.recycle()
      }
    }
  }

  fun generateQrBitmap(content: String, sizePx: Int): Bitmap? {
    return try {
      val safeTarget = sizePx.coerceAtLeast(1)
      val hints = mapOf(EncodeHintType.MARGIN to 0)
      val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, 0, 0, hints)
      val modW = matrix.width.coerceAtLeast(1)
      val modH = matrix.height.coerceAtLeast(1)
      val modulePx = (safeTarget / maxOf(modW, modH)).coerceAtLeast(1)
      val width = modW * modulePx
      val height = modH * modulePx
      val pixels = IntArray(width * height)
      for (my in 0 until modH) {
        val rowStart = my * modulePx * width
        for (mx in 0 until modW) {
          val color = if (matrix.get(mx, my)) Color.BLACK else Color.WHITE
          val colStart = mx * modulePx
          for (dy in 0 until modulePx) {
            val offset = rowStart + dy * width + colStart
            java.util.Arrays.fill(pixels, offset, offset + modulePx, color)
          }
        }
      }
      Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
        setPixels(pixels, 0, width, 0, 0, width, height)
      }
    } catch (_: Exception) {
      null
    }
  }

  fun buildExportFileName(
    extension: String,
    startSura: Int = 0,
    startAyah: Int = 0,
    endSura: Int = 0,
    endAyah: Int = 0,
    timestampMs: Long = System.currentTimeMillis()
  ): String {
    val refToken = when {
      startSura > 0 && startAyah > 0 && endSura > startSura ->
        "${startSura}_${startAyah}-${endSura}_${maxOf(1, endAyah)}"
      startSura > 0 && startAyah > 0 && endAyah > startAyah ->
        "${startSura}_${startAyah}-${endAyah}"
      startSura > 0 && startAyah > 0 ->
        "${startSura}_${startAyah}"
      else -> "Ayah"
    }
    val cleanExt = extension.trim().trimStart('.').lowercase(java.util.Locale.US).ifEmpty { "dat" }
    return "AlQuranStudio_${refToken}_${timestampMs}.${cleanExt}"
  }

  fun savePngToShareCache(
    context: Context,
    bitmap: Bitmap,
    startSura: Int = 0,
    startAyah: Int = 0,
    endSura: Int = 0,
    endAyah: Int = 0
  ): File {
    val dir = File(context.cacheDir, "shared_cards").apply { mkdirs() }
    val outFile = File(
      dir,
      buildExportFileName(
        extension = "png",
        startSura = startSura,
        startAyah = startAyah,
        endSura = endSura,
        endAyah = endAyah
      )
    )
    // Clean older files so cache stays tidy
    dir.listFiles()?.filter {
      it.name.startsWith("AlQuranStudio_") || it.name.startsWith("ayah_card_")
    }?.forEach {
      if (it.absolutePath != outFile.absolutePath) it.delete()
    }
    FileOutputStream(outFile).use { fos ->
      bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
    }
    return outFile
  }
}
