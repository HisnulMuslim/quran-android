package com.hisnulmuslimdua.reels

import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import java.util.Calendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * The widgets page (Home's More menu). Same layout as My Prayers' WidgetsScreen: one card per
 * widget with a live preview (the widget's own RemoteViews) and an Add button that asks the
 * launcher to place it. iOS: VQWidgetGuideSheet.
 */
@Composable
fun ReelsWidgetsScreen(onDismiss: () -> Unit) {
  val context = LocalContext.current
  val palette = LocalReelsPalette.current
  var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
  var theme by remember { mutableStateOf(ReelsWidgetTheme.get(context)) }
  LaunchedEffect(Unit) {
    while (true) {
      delay(15_000L)
      now = System.currentTimeMillis()
    }
  }
  BackHandler(onBack = onDismiss)

  val calendar = remember(now) { Calendar.getInstance().apply { timeInMillis = now } }
  val prayerViews = remember(now, theme) {
    ReelsPrayerTimesWidget.views(context, ReelsPrayerTimesWidget.computeState(context, calendar), ReelsPrayerTimesWidget.Size.LARGE, theme)
  }
  val todayState = remember(now) { ReelsTodayWidget.computeState(context, calendar) }
  val todayMedium = remember(todayState, theme) { ReelsTodayWidget.views(context, todayState, ReelsTodayWidget.Size.MEDIUM, theme) }
  val todaySmall = remember(todayState, theme) { ReelsTodayWidget.views(context, todayState, ReelsTodayWidget.Size.SMALL, theme) }
  val recitationsViews = remember(now, theme) {
    ReelsRecitationsWidget.views(context, ReelsRecitationsWidget.rows(context), ReelsTodayWidget.Size.MEDIUM, theme)
  }
  val dailyAyahState by produceState<DailyAyahWidgetState?>(initialValue = null, key1 = now) {
    value = withContext(Dispatchers.IO) { ReelsDailyAyahWidget.computeState(context, calendar) }
  }
  val dailyAyahViews = remember(dailyAyahState, theme) {
    dailyAyahState?.let { ReelsDailyAyahWidget.views(context, it, ReelsTodayWidget.Size.MEDIUM, theme) }
  }
  val journeyState = remember(now) { ReelsJourneyWidget.computeState(context, calendar) }
  val journeyViews = remember(journeyState, theme) {
    ReelsJourneyWidget.views(context, journeyState, ReelsTodayWidget.Size.MEDIUM, theme)
  }
  val pin: (() -> Boolean) -> Unit = { request ->
    if (!request()) Toast.makeText(context, R.string.reels_widget_pin_manual, Toast.LENGTH_LONG).show()
  }

  // A full page, like Prayer Times: Surface keeps taps from reaching whatever is underneath.
  Surface(modifier = Modifier.fillMaxSize(), color = palette.background, contentColor = palette.textPrimary) {
    Column(modifier = Modifier.fillMaxSize()) {
      Surface(color = palette.toolbarBg) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .height(56.dp)
            .padding(start = 6.dp, end = 12.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          IconButton(onClick = onDismiss, modifier = Modifier.size(40.dp)) {
            Icon(
              Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = stringResource(R.string.reels_about_close),
              tint = palette.textPrimary
            )
          }
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = stringResource(R.string.reels_widgets_title),
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = palette.textPrimary
          )
        }
      }
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .weight(1f)
          .navigationBarsPadding()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
      ) {
        WidgetStyleCard(selected = theme, palette = palette) {
          theme = it
          ReelsWidgetTheme.set(context, it)
        }

        WidgetCard(
          title = stringResource(R.string.reels_prayer_widget_name),
          description = stringResource(R.string.reels_prayer_widget_desc),
          palette = palette,
          onAdd = { pin { ReelsPrayerTimesWidget.requestPin(context) } }
        ) {
          WidgetPreview(prayerViews, width = 300.dp, height = 330.dp)
        }

        WidgetCard(
          title = stringResource(R.string.reels_widget_today_name),
          description = stringResource(R.string.reels_widget_today_desc),
          palette = palette,
          onAdd = { pin { ReelsTodayWidget.requestPin(context) } }
        ) {
          WidgetPreview(todayMedium, width = 340.dp, height = 160.dp)
          Spacer(modifier = Modifier.height(12.dp))
          WidgetPreview(todaySmall, width = 170.dp, height = 170.dp, fill = false)
        }

        WidgetCard(
          title = stringResource(R.string.reels_recitations_widget_name),
          description = stringResource(R.string.reels_recitations_widget_desc),
          palette = palette,
          onAdd = { pin { ReelsRecitationsWidget.requestPin(context) } }
        ) {
          WidgetPreview(recitationsViews, width = 340.dp, height = 160.dp)
        }

        if (dailyAyahViews != null) {
          WidgetCard(
            title = stringResource(R.string.reels_daily_ayah_widget_name),
            description = stringResource(R.string.reels_daily_ayah_widget_desc),
            palette = palette,
            onAdd = { pin { ReelsDailyAyahWidget.requestPin(context) } }
          ) {
            WidgetPreview(dailyAyahViews, width = 340.dp, height = 160.dp)
          }
        }

        WidgetCard(
          title = stringResource(R.string.reels_journey_widget_name),
          description = stringResource(R.string.reels_journey_widget_desc),
          palette = palette,
          onAdd = { pin { ReelsJourneyWidget.requestPin(context) } }
        ) {
          WidgetPreview(journeyViews, width = 340.dp, height = 160.dp)
        }

        Text(
          text = stringResource(R.string.reels_widgets_footer),
          fontSize = 12.sp,
          lineHeight = 16.sp,
          color = palette.textSecondary,
          modifier = Modifier.padding(horizontal = 4.dp)
        )
        Spacer(modifier = Modifier.height(12.dp))
      }
    }
  }
}

/** Same as My Prayers' style switcher: a swatch and name per theme, for every Video Quran widget at once. */
@Composable
private fun WidgetStyleCard(selected: ReelsWidgetTheme, palette: ReelsUiPalette, onSelect: (ReelsWidgetTheme) -> Unit) {
  val scroll = rememberScrollState()
  val density = LocalDensity.current
  // The saved style may be past the screen edge: start with it in view.
  LaunchedEffect(Unit) {
    val index = ReelsWidgetTheme.entries.indexOf(selected)
    scroll.scrollTo(with(density) { (index * 130).dp.roundToPx() } - with(density) { 100.dp.roundToPx() })
  }
  Surface(
    shape = RoundedCornerShape(18.dp),
    color = palette.cardSurface,
    border = BorderStroke(1.dp, palette.cardStroke),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(modifier = Modifier.padding(vertical = 14.dp)) {
      Text(
        text = stringResource(R.string.reels_widget_style_title),
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold,
        color = palette.textPrimary,
        modifier = Modifier.padding(horizontal = 16.dp)
      )
      Spacer(modifier = Modifier.height(10.dp))
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(scroll)
          .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        ReelsWidgetTheme.entries.forEach { theme ->
          val colors = theme.colors
          val isSelected = theme == selected
          val accent = palette.emeraldAccent
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = if (isSelected) accent.copy(alpha = 0.16f) else palette.textSecondary.copy(alpha = 0.08f),
            border = BorderStroke(
              if (isSelected) 1.5.dp else 1.dp,
              if (isSelected) accent else palette.cardStroke
            ),
            modifier = Modifier
              .clip(RoundedCornerShape(999.dp))
              .clickable { onSelect(theme) }
              .semantics { this.selected = isSelected }
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
              val rim = palette.textSecondary.copy(alpha = 0.5f)
              Canvas(modifier = Modifier.size(16.dp)) {
                drawArc(color = Color(colors.swatch), startAngle = 90f, sweepAngle = 180f, useCenter = true)
                drawArc(color = Color(colors.accent), startAngle = 270f, sweepAngle = 180f, useCenter = true)
                drawCircle(color = rim, style = Stroke(width = 1.dp.toPx()))
              }
              Text(
                text = stringResource(theme.labelRes),
                fontSize = 14.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = if (isSelected) accent else palette.textPrimary,
                maxLines = 1
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun WidgetCard(
  title: String,
  description: String,
  palette: ReelsUiPalette,
  onAdd: () -> Unit,
  preview: @Composable () -> Unit
) {
  Surface(
    shape = RoundedCornerShape(18.dp),
    color = palette.cardSurface,
    border = BorderStroke(1.dp, palette.cardStroke),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      Text(text = title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
      Spacer(modifier = Modifier.height(2.dp))
      Text(text = description, fontSize = 12.sp, lineHeight = 16.sp, color = palette.textSecondary)
      Spacer(modifier = Modifier.height(14.dp))
      Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        preview()
      }
      Spacer(modifier = Modifier.height(14.dp))
      Button(
        onClick = onAdd,
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.buttonColors(containerColor = palette.accentFill, contentColor = palette.onAccentFill)
      ) {
        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(stringResource(R.string.reels_widgets_add_button))
      }
    }
  }
}

/**
 * The widget's own layout, drawn in the page. A picture, not a link: an empty layer on top takes
 * the taps (without consuming them, so the page still scrolls).
 */
@Composable
private fun WidgetPreview(views: RemoteViews, width: Dp, height: Dp, fill: Boolean = true) {
  Box(
    modifier = (if (fill) Modifier.fillMaxWidth().widthIn(max = width) else Modifier.width(width))
      .height(height)
      .clip(RoundedCornerShape(22.dp))
  ) {
    AndroidView(
      factory = { ctx -> FrameLayout(ctx) },
      update = { frame ->
        frame.removeAllViews()
        // Inflate like the launcher does: the Activity's AppCompat inflater swaps in AppCompat
        // views, which refuse RemoteViews calls such as setBackgroundResource.
        frame.addView(
          views.apply(frame.context.applicationContext, frame),
          FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        )
      },
      modifier = Modifier.fillMaxSize()
    )
    Box(
      modifier = Modifier
        .matchParentSize()
        .pointerInput(Unit) {
          awaitPointerEventScope {
            while (true) awaitPointerEvent()
          }
        }
    )
  }
}
