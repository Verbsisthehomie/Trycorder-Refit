package com.trycorder.lcars.ui.screens.modules

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trycorder.lcars.R
import com.trycorder.lcars.model.OrientationData
import com.trycorder.lcars.model.SensorReadings
import com.trycorder.lcars.ui.components.BlinkingText
import com.trycorder.lcars.ui.components.LcarsCard
import com.trycorder.lcars.ui.components.LcarsDividerBar
import com.trycorder.lcars.ui.components.LcarsSegmentedMeter
import com.trycorder.lcars.ui.components.LcarsStatusChip
import com.trycorder.lcars.ui.theme.LcarsAmber
import com.trycorder.lcars.ui.theme.LcarsBorderSubtle
import com.trycorder.lcars.ui.theme.LcarsButterscotch
import com.trycorder.lcars.ui.theme.LcarsCyan
import com.trycorder.lcars.ui.theme.LcarsGold
import com.trycorder.lcars.ui.theme.LcarsMars
import com.trycorder.lcars.ui.theme.LcarsMutedText
import com.trycorder.lcars.ui.theme.LcarsStatusGreen
import com.trycorder.lcars.ui.theme.LcarsViolet
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun SensorModuleScreen(
    sensors: SensorReadings,
    isScanning: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(
                    if (isScanning) R.string.sensor_array_active else R.string.sensor_array_paused
                ),
                style = MaterialTheme.typography.labelMedium,
                color = LcarsCyan
            )
            LcarsStatusChip(
                label = if (isScanning) "ACTIVE" else "STANDBY",
                color = if (isScanning) LcarsStatusGreen else LcarsAmber
            )
        }

        // Live Dual-Channel Subspace Oscilloscope
        LcarsCard(
            title = "SUBSPACE TELEMETRY WAVEFORM",
            accentColor = LcarsCyan,
            trailingBadge = {
                Text(
                    text = String.format(Locale.US, "%.2f m/s²", sensors.gravity),
                    style = MaterialTheme.typography.labelSmall,
                    color = LcarsButterscotch
                )
            }
        ) {
            SubspaceWaveformCanvas(
                magnetic = sensors.magnetic,
                light = sensors.light,
                active = isScanning,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(84.dp)
            )
        }

        // Environmental Sensor Telemetry Grid (2 columns)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SensorTile(
                label = stringResource(R.string.sensor_temperature),
                value = String.format(Locale.US, "%.1f", sensors.temperature),
                unit = "°C",
                fraction = ((sensors.temperature + 10f) / 60f).coerceIn(0.05f, 1f),
                accent = LcarsMars,
                isLive = sensors.tempLive,
                modifier = Modifier.weight(1f)
            )
            SensorTile(
                label = stringResource(R.string.sensor_pressure),
                value = String.format(Locale.US, "%.1f", sensors.pressure),
                unit = "kPa",
                fraction = ((sensors.pressure - 85f) / 30f).coerceIn(0.05f, 1f),
                accent = LcarsCyan,
                isLive = sensors.pressureLive,
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SensorTile(
                label = stringResource(R.string.sensor_light),
                value = String.format(Locale.US, "%.0f", sensors.light),
                unit = "lux",
                fraction = (sensors.light / 1000f).coerceIn(0.05f, 1f),
                accent = LcarsGold,
                isLive = sensors.lightLive,
                modifier = Modifier.weight(1f)
            )
            SensorTile(
                label = stringResource(R.string.sensor_magnetic),
                value = String.format(Locale.US, "%.1f", sensors.magnetic),
                unit = "μT",
                fraction = (sensors.magnetic / 100f).coerceIn(0.05f, 1f),
                accent = LcarsViolet,
                isLive = sensors.magneticLive,
                modifier = Modifier.weight(1f)
            )
        }

        LcarsDividerBar(primaryColor = LcarsButterscotch, secondaryColor = LcarsViolet)

        // 3-Axis Orientation Horizon & Readout
        LcarsCard(
            title = stringResource(R.string.sensor_orientation_title),
            accentColor = LcarsViolet,
            trailingBadge = {
                LcarsStatusChip(
                    label = stringResource(
                        if (sensors.orientationLive) R.string.sensor_live_badge else R.string.sensor_est_badge
                    ),
                    color = if (sensors.orientationLive) LcarsStatusGreen else LcarsAmber
                )
            }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                AttitudeGyroCanvas(
                    orientation = sensors.orientation,
                    modifier = Modifier.size(92.dp)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AxisReadoutRow(
                        label = stringResource(R.string.sensor_alpha),
                        value = String.format(Locale.US, "%.1f°", sensors.orientation.alpha),
                        color = LcarsButterscotch
                    )
                    AxisReadoutRow(
                        label = stringResource(R.string.sensor_beta),
                        value = String.format(Locale.US, "%.1f°", sensors.orientation.beta),
                        color = LcarsCyan
                    )
                    AxisReadoutRow(
                        label = stringResource(R.string.sensor_gamma),
                        value = String.format(Locale.US, "%.1f°", sensors.orientation.gamma),
                        color = LcarsViolet
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isScanning) {
                BlinkingText(
                    text = stringResource(R.string.sensor_footer_scanning),
                    color = LcarsButterscotch
                )
            } else {
                Text(
                    text = stringResource(R.string.sensor_footer_paused),
                    style = MaterialTheme.typography.labelMedium,
                    color = LcarsMutedText
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "| ${stringResource(R.string.sensor_footer_meta)}",
                style = MaterialTheme.typography.labelSmall,
                color = LcarsMutedText
            )
        }
    }
}

@Composable
private fun SensorTile(
    label: String,
    value: String,
    unit: String,
    fraction: Float,
    accent: Color,
    isLive: Boolean,
    modifier: Modifier = Modifier
) {
    LcarsCard(
        modifier = modifier,
        accentColor = accent
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = accent,
                maxLines = 1
            )
            LcarsStatusChip(
                label = stringResource(if (isLive) R.string.sensor_live_badge else R.string.sensor_est_badge),
                color = if (isLive) LcarsStatusGreen else LcarsAmber
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                color = LcarsButterscotch
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = unit,
                style = MaterialTheme.typography.labelSmall,
                color = LcarsMutedText,
                modifier = Modifier.padding(bottom = 4.dp)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        LcarsSegmentedMeter(
            fraction = fraction,
            activeColor = accent,
            peakColor = LcarsCyan,
            segments = 12,
            height = 7.dp
        )
    }
}

@Composable
private fun AxisReadoutRow(
    label: String,
    value: String,
    color: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = LcarsMutedText
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = color
        )
    }
}

@Composable
private fun SubspaceWaveformCanvas(
    magnetic: Float,
    light: Float,
    active: Boolean,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "waveform")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (active) 1800 else 9000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val midY = h / 2f

        // Grid lines
        for (i in 1..3) {
            val y = h * (i / 4f)
            drawLine(
                color = LcarsBorderSubtle.copy(alpha = 0.55f),
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = 1f
            )
        }
        for (i in 1..7) {
            val x = w * (i / 8f)
            drawLine(
                color = LcarsBorderSubtle.copy(alpha = 0.35f),
                start = Offset(x, 0f),
                end = Offset(x, h),
                strokeWidth = 1f
            )
        }

        val amp1 = ((magnetic / 90f).coerceIn(0.2f, 0.85f)) * (h * 0.36f)
        val amp2 = ((light / 900f).coerceIn(0.18f, 0.8f)) * (h * 0.28f)
        val path1 = Path()
        val path2 = Path()
        val steps = 64

        for (i in 0..steps) {
            val x = w * (i.toFloat() / steps)
            val norm = (i.toFloat() / steps) * (4.0 * PI).toFloat()
            val y1 = midY + sin(norm + phase) * amp1 * cos(norm * 0.35f - phase * 0.5f)
            val y2 = midY + cos(norm * 1.4f - phase * 1.2f) * amp2
            if (i == 0) {
                path1.moveTo(x, y1)
                path2.moveTo(x, y2)
            } else {
                path1.lineTo(x, y1)
                path2.lineTo(x, y2)
            }
        }

        drawPath(
            path = path2,
            color = LcarsViolet.copy(alpha = 0.7f),
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
        )
        drawPath(
            path = path1,
            color = LcarsCyan,
            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

@Composable
private fun AttitudeGyroCanvas(
    orientation: OrientationData,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val radius = minOf(size.width, size.height) * 0.44f
        val center = Offset(size.width / 2f, size.height / 2f)

        drawCircle(
            color = LcarsViolet.copy(alpha = 0.35f),
            radius = radius,
            center = center,
            style = Stroke(width = 2.dp.toPx())
        )
        drawCircle(
            color = LcarsCyan.copy(alpha = 0.25f),
            radius = radius * 0.62f,
            center = center,
            style = Stroke(width = 1.dp.toPx())
        )

        // Artificial horizon line tilted by gamma and offset by beta
        val rollRad = Math.toRadians(orientation.gamma.toDouble())
        val pitchOffset = (orientation.beta / 90f).coerceIn(-0.6f, 0.6f) * radius
        val dx = (cos(rollRad) * radius * 0.82f).toFloat()
        val dy = (sin(rollRad) * radius * 0.82f).toFloat()

        drawLine(
            color = LcarsButterscotch,
            start = Offset(center.x - dx, center.y + pitchOffset - dy),
            end = Offset(center.x + dx, center.y + pitchOffset + dy),
            strokeWidth = 2.5.dp.toPx(),
            cap = StrokeCap.Round
        )

        // Azimuth compass marker on outer ring
        val azRad = Math.toRadians((orientation.alpha - 90f).toDouble())
        val dotPos = Offset(
            center.x + (cos(azRad) * radius).toFloat(),
            center.y + (sin(azRad) * radius).toFloat()
        )
        drawCircle(color = LcarsCyan, radius = 4.5.dp.toPx(), center = dotPos)
        drawCircle(color = LcarsButterscotch, radius = 3.dp.toPx(), center = center)
    }
}
