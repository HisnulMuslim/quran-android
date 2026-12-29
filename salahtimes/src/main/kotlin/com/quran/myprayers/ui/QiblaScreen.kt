package com.quran.myprayers.ui

import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quran.myprayers.R
import com.quran.myprayers.core.PrayerSettings
import com.quran.myprayers.core.QiblaCalculator
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun QiblaScreen(
  settings: PrayerSettings,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val qiblaBearing = remember(settings.latitude, settings.longitude) {
    QiblaCalculator.bearingDegrees(settings.latitude, settings.longitude).toFloat()
  }

  // Sensors point to magnetic north; the Qibla bearing is from true north.
  val declination = remember(settings.latitude, settings.longitude) {
    GeomagneticField(
      settings.latitude.toFloat(), settings.longitude.toFloat(), 0f, System.currentTimeMillis()
    ).declination
  }

  var rotationEnabled by remember { mutableStateOf(true) }
  var azimuthDeg by remember { mutableFloatStateOf(0f) }
  var hasSensor by remember { mutableStateOf(true) }

  DisposableEffect(context, rotationEnabled, declination) {
    val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    val rotationSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    val accelSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    val magSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

    if (sensorManager == null || (rotationSensor == null && (accelSensor == null || magSensor == null))) {
      hasSensor = false
      onDispose { }
    } else {
      hasSensor = true
      val rotationMatrix = FloatArray(9)
      val orientation = FloatArray(3)
      var lastGravity: FloatArray? = null
      var lastGeomagnetic: FloatArray? = null
      var smoothedAzimuth = azimuthDeg

      val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
          if (!rotationEnabled) return
          val rawAzimuth: Float? = when (event.sensor.type) {
            Sensor.TYPE_ROTATION_VECTOR -> {
              SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
              SensorManager.getOrientation(rotationMatrix, orientation)
              ((Math.toDegrees(orientation[0].toDouble()).toFloat() % 360f) + 360f) % 360f
            }
            Sensor.TYPE_ACCELEROMETER -> {
              lastGravity = event.values.clone()
              computeAccelMagAzimuth(lastGravity, lastGeomagnetic, rotationMatrix, orientation)
            }
            Sensor.TYPE_MAGNETIC_FIELD -> {
              lastGeomagnetic = event.values.clone()
              computeAccelMagAzimuth(lastGravity, lastGeomagnetic, rotationMatrix, orientation)
            }
            else -> null
          }
          if (rawAzimuth != null) {
            val delta = QiblaCalculator.shortestAngleDelta(smoothedAzimuth, rawAzimuth + declination)
            smoothedAzimuth = ((smoothedAzimuth + delta * 0.18f) % 360f + 360f) % 360f
            azimuthDeg = smoothedAzimuth
          }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
      }

      if (rotationEnabled) {
        if (rotationSensor != null) {
          sensorManager.registerListener(listener, rotationSensor, SensorManager.SENSOR_DELAY_UI)
        } else {
          sensorManager.registerListener(listener, accelSensor, SensorManager.SENSOR_DELAY_UI)
          sensorManager.registerListener(listener, magSensor, SensorManager.SENSOR_DELAY_UI)
        }
      }

      onDispose {
        sensorManager.unregisterListener(listener)
      }
    }
  }

  val effectiveAzimuth = if (rotationEnabled && hasSensor) azimuthDeg else 0f
  val isAligned = rotationEnabled && hasSensor &&
    QiblaCalculator.isAlignedWithQibla(effectiveAzimuth, qiblaBearing)

  val colors = MaterialTheme.colorScheme
  val ringColor = if (isAligned) colors.primary else colors.onBackground.copy(alpha = 0.88f)
  val northColor = Color(0xFFE09F8F)
  val goldColor = Color(0xFFD9B24C)

  val labelN = stringResource(R.string.compass_n)
  val labelE = stringResource(R.string.compass_e)
  val labelS = stringResource(R.string.compass_s)
  val labelW = stringResource(R.string.compass_w)

  BoxWithConstraints(modifier = modifier.fillMaxSize()) {
    val dialSize = minOf(
      290.dp,
      (maxWidth - 48.dp).coerceAtLeast(210.dp),
      (maxHeight - 190.dp).coerceAtLeast(210.dp)
    )

    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(horizontal = 24.dp, vertical = 20.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.SpaceBetween
    ) {
      // Top Toggle
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier.fillMaxWidth()
      ) {
        Text(
          text = stringResource(R.string.qibla_enable_rotation),
          style = MaterialTheme.typography.titleMedium,
          color = colors.onBackground
        )
        Spacer(modifier = Modifier.width(16.dp))
        Switch(
          checked = rotationEnabled && hasSensor,
          enabled = hasSensor,
          onCheckedChange = { rotationEnabled = it }
        )
      }

      // Center Compass Dial
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier.size(dialSize)
        ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
          val cx = size.width / 2f
          val cy = size.height / 2f
          val radius = size.minDimension * 0.40f
          val strokeWidth = 9.dp.toPx()

          rotate(degrees = -effectiveAzimuth, pivot = Offset(cx, cy)) {
            // Main outer ring
            drawCircle(
              color = ringColor,
              radius = radius,
              center = Offset(cx, cy),
              style = Stroke(width = strokeWidth)
            )

            // North pointer triangle outside the ring at 0° (top)
            val triTop = Offset(cx, cy - radius - strokeWidth * 1.45f)
            val triLeft = Offset(cx - 10.dp.toPx(), cy - radius - strokeWidth * 0.25f)
            val triRight = Offset(cx + 10.dp.toPx(), cy - radius - strokeWidth * 0.25f)
            val northPath = Path().apply {
              moveTo(triTop.x, triTop.y)
              lineTo(triLeft.x, triLeft.y)
              lineTo(triRight.x, triRight.y)
              close()
            }
            drawPath(northPath, color = northColor)

            // Cardinal letters inside the ring
            val textRadius = radius - 26.dp.toPx()
            val paint = android.graphics.Paint().apply {
              isAntiAlias = true
              textAlign = android.graphics.Paint.Align.CENTER
              textSize = 22.sp.toPx()
              typeface = android.graphics.Typeface.DEFAULT_BOLD
            }

            val cardinals = listOf(
              Triple(labelN, 0f, northColor),
              Triple(labelE, 90f, colors.onBackground),
              Triple(labelS, 180f, colors.onBackground),
              Triple(labelW, 270f, colors.onBackground)
            )
            cardinals.forEach { (label, deg, color) ->
              val rad = (deg - 90f) * PI / 180.0
              val tx = cx + (cos(rad) * textRadius).toFloat()
              val ty = cy + (sin(rad) * textRadius).toFloat() + (paint.textSize * 0.35f)
              paint.color = color.toArgb()
              drawContext.canvas.nativeCanvas.drawText(label, tx, ty, paint)
            }

            // Kaaba isometric 3D cube marker on the outer rim at qiblaBearing
            val qRad = (qiblaBearing - 90f) * PI / 180.0
            val markerDist = radius + 28.dp.toPx()
            val kx = cx + (cos(qRad) * markerDist).toFloat()
            val ky = cy + (sin(qRad) * markerDist).toFloat()

            // Small pointer tick on the ring edge toward the Kaaba
            val tickStart = Offset(
              cx + (cos(qRad) * (radius + strokeWidth * 0.45f)).toFloat(),
              cy + (sin(qRad) * (radius + strokeWidth * 0.45f)).toFloat()
            )
            val tickEnd = Offset(
              cx + (cos(qRad) * (radius + strokeWidth * 1.15f)).toFloat(),
              cy + (sin(qRad) * (radius + strokeWidth * 1.15f)).toFloat()
            )
            drawLine(
              color = if (isAligned) colors.primary else goldColor,
              start = tickStart,
              end = tickEnd,
              strokeWidth = 3.dp.toPx(),
              cap = StrokeCap.Round
            )

            // Keep the 3D Kaaba icon upright regardless of compass rotation
            rotate(degrees = effectiveAzimuth, pivot = Offset(kx, ky)) {
              drawIsometricKaaba(
                center = Offset(kx, ky),
                sizePx = 28.dp.toPx(),
                outlineColor = if (isAligned) colors.primary else colors.onBackground,
                goldColor = goldColor
              )
            }
          }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Text(
            text = "${qiblaBearing.roundToInt()}°",
            fontSize = 36.sp,
            fontWeight = FontWeight.Light,
            color = if (isAligned) colors.primary else colors.onBackground
          )
          if (isAligned) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = stringResource(R.string.qibla_aligned),
              style = MaterialTheme.typography.labelMedium,
              color = colors.primary
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(12.dp))

      Text(
        text = stringResource(R.string.qibla_bearing_from_north, qiblaBearing.roundToInt()),
        style = MaterialTheme.typography.bodyMedium,
        color = colors.onSurfaceVariant
      )
    }

      // Bottom Accuracy Hint
      Text(
        text = if (hasSensor) {
          stringResource(R.string.qibla_compass_warning)
        } else {
          stringResource(R.string.qibla_no_sensor)
        },
        style = MaterialTheme.typography.bodySmall,
        color = colors.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(bottom = 8.dp)
      )
    }
  }
}

private fun DrawScope.drawIsometricKaaba(
  center: Offset,
  sizePx: Float,
  outlineColor: Color,
  goldColor: Color
) {
  val rx = sizePx * 0.48f
  val ry = sizePx * 0.25f
  val h = sizePx * 0.54f

  val top = Offset(center.x, center.y - h * 0.55f - ry)
  val leftTop = Offset(center.x - rx, center.y - h * 0.55f)
  val rightTop = Offset(center.x + rx, center.y - h * 0.55f)
  val frontTop = Offset(center.x, center.y - h * 0.55f + ry)

  val leftBottom = Offset(leftTop.x, leftTop.y + h)
  val rightBottom = Offset(rightTop.x, rightTop.y + h)
  val frontBottom = Offset(frontTop.x, frontTop.y + h)

  // Top roof face
  val roofPath = Path().apply {
    moveTo(top.x, top.y)
    lineTo(rightTop.x, rightTop.y)
    lineTo(frontTop.x, frontTop.y)
    lineTo(leftTop.x, leftTop.y)
    close()
  }
  drawPath(roofPath, color = Color(0xFF42454E))

  // Left Kiswah face (darker)
  val leftFace = Path().apply {
    moveTo(leftTop.x, leftTop.y)
    lineTo(frontTop.x, frontTop.y)
    lineTo(frontBottom.x, frontBottom.y)
    lineTo(leftBottom.x, leftBottom.y)
    close()
  }
  drawPath(leftFace, color = Color(0xFF1A1B20))

  // Right Kiswah face (slightly lighter for 3D depth)
  val rightFace = Path().apply {
    moveTo(frontTop.x, frontTop.y)
    lineTo(rightTop.x, rightTop.y)
    lineTo(rightBottom.x, rightBottom.y)
    lineTo(frontBottom.x, frontBottom.y)
    close()
  }
  drawPath(rightFace, color = Color(0xFF282A31))

  // Golden Kiswah Hizam band wrapping around both front faces
  val bandY = h * 0.28f
  val bandStroke = sizePx * 0.095f
  drawLine(
    color = goldColor,
    start = Offset(leftTop.x, leftTop.y + bandY),
    end = Offset(frontTop.x, frontTop.y + bandY),
    strokeWidth = bandStroke
  )
  drawLine(
    color = goldColor,
    start = Offset(frontTop.x, frontTop.y + bandY),
    end = Offset(rightTop.x, rightTop.y + bandY),
    strokeWidth = bandStroke
  )

  // Golden Kaaba door on the right face
  val doorPath = Path().apply {
    val dL = 0.42f
    val dR = 0.68f
    val dTop = 0.48f
    val dBot = 0.88f
    fun pt(u: Float, v: Float) = Offset(
      frontTop.x + (rightTop.x - frontTop.x) * u,
      frontTop.y + (rightTop.y - frontTop.y) * u + h * v
    )
    moveTo(pt(dL, dTop).x, pt(dL, dTop).y)
    lineTo(pt(dR, dTop).x, pt(dR, dTop).y)
    lineTo(pt(dR, dBot).x, pt(dR, dBot).y)
    lineTo(pt(dL, dBot).x, pt(dL, dBot).y)
    close()
  }
  drawPath(doorPath, color = goldColor)

  // Crisp outer silhouette stroke
  val border = Path().apply {
    moveTo(top.x, top.y)
    lineTo(rightTop.x, rightTop.y)
    lineTo(rightBottom.x, rightBottom.y)
    lineTo(frontBottom.x, frontBottom.y)
    lineTo(leftBottom.x, leftBottom.y)
    lineTo(leftTop.x, leftTop.y)
    close()
  }
  drawPath(
    border,
    color = outlineColor.copy(alpha = 0.85f),
    style = Stroke(width = 1.4.dp.toPx(), join = StrokeJoin.Round)
  )
}

private fun computeAccelMagAzimuth(
  gravity: FloatArray?,
  geomagnetic: FloatArray?,
  rotationMatrix: FloatArray,
  orientation: FloatArray
): Float? {
  if (gravity == null || geomagnetic == null) return null
  if (!SensorManager.getRotationMatrix(rotationMatrix, null, gravity, geomagnetic)) return null
  SensorManager.getOrientation(rotationMatrix, orientation)
  return ((Math.toDegrees(orientation[0].toDouble()).toFloat() % 360f) + 360f) % 360f
}
