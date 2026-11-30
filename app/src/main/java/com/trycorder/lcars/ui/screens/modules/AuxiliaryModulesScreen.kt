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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trycorder.lcars.R
import com.trycorder.lcars.model.LcarsColorVariant
import com.trycorder.lcars.model.RadarContact
import com.trycorder.lcars.model.SystemLogEntry
import com.trycorder.lcars.ui.components.LcarsButton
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
import com.trycorder.lcars.ui.theme.LcarsTrackBg
import com.trycorder.lcars.ui.theme.LcarsViolet
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun TransporterModuleScreen(
    locked: Boolean,
    active: Boolean,
    progress: Float,
    bufferIntegrity: Int,
    onToggleLock: () -> Unit,
    onEnergize: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(R.string.transp_header),
            style = MaterialTheme.typography.labelMedium,
            color = LcarsViolet
        )

        LcarsCard(
            title = "MOLECULAR PATTERN BUFFER",
            accentColor = LcarsViolet,
            trailingBadge = {
                LcarsStatusChip(
                    label = if (active) "ENERGIZING" else if (locked) "LOCKED" else "STANDBY",
                    color = if (active) LcarsCyan else if (locked) LcarsStatusGreen else LcarsAmber
                )
            }
        ) {
            TransporterBeamCanvas(
                active = active,
                progress = progress,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.transp_buffer_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = LcarsMutedText
                )
                Text(
                    text = "$bufferIntegrity%",
                    style = MaterialTheme.typography.labelMedium,
                    color = LcarsCyan
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            LcarsSegmentedMeter(
                fraction = if (active) progress else bufferIntegrity / 100f,
                activeColor = LcarsViolet,
                peakColor = LcarsCyan
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LcarsButton(
                text = stringResource(R.string.transp_btn_lock_pattern),
                onClick = onToggleLock,
                colorVariant = LcarsColorVariant.BLUEY,
                modifier = Modifier.weight(1f),
                testTag = "transp_lock_button"
            )
            LcarsButton(
                text = stringResource(R.string.transp_btn_energize),
                onClick = onEnergize,
                enabled = locked && !active,
                colorVariant = LcarsColorVariant.VIOLET,
                modifier = Modifier.weight(1f),
                testTag = "transp_energize_button"
            )
        }
    }
}

@Composable
private fun TransporterBeamCanvas(
    active: Boolean,
    progress: Float,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "transp")
    val shimmer by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (active) 400 else 1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "transp_shimmer"
    )

    Canvas(modifier = modifier) {
        val cols = 14
        val spacing = size.width / (cols + 1)
        for (i in 1..cols) {
            val x = i * spacing
            val alpha = if (active) 0.85f else 0.28f
            drawLine(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        LcarsViolet.copy(alpha = alpha * 0.2f),
                        LcarsCyan.copy(alpha = alpha),
                        LcarsButterscotch.copy(alpha = alpha * 0.4f)
                    )
                ),
                start = Offset(x, 0f),
                end = Offset(x, size.height),
                strokeWidth = if (active) 4.dp.toPx() else 2.dp.toPx(),
                cap = StrokeCap.Round
            )

            // Shimmer particles
            val offsetY = ((shimmer + i * 0.17f) % 1f) * size.height
            drawCircle(
                color = if (active) LcarsCyan else LcarsViolet.copy(alpha = 0.5f),
                radius = if (active) 4.dp.toPx() else 2.5.dp.toPx(),
                center = Offset(x, offsetY)
            )
        }

        if (active) {
            val scanY = size.height * (1f - progress)
            drawLine(
                color = LcarsButterscotch,
                start = Offset(0f, scanY),
                end = Offset(size.width, scanY),
                strokeWidth = 3.dp.toPx()
            )
        }
    }
}

@Composable
fun TractorModuleScreen(
    engaged: Boolean,
    output: Float,
    onToggleEngage: () -> Unit,
    onOutputChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(
                if (engaged) R.string.tractor_header_engaged else R.string.tractor_header_standby
            ),
            style = MaterialTheme.typography.labelMedium,
            color = if (engaged) LcarsCyan else LcarsMutedText
        )

        LcarsCard(
            title = "GRAVITON EMITTER ARRAY",
            accentColor = LcarsCyan
        ) {
            TractorBeamCanvas(
                engaged = engaged,
                intensity = output / 100f,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.tractor_emitter_output),
                    style = MaterialTheme.typography.labelSmall,
                    color = LcarsMutedText
                )
                Text(
                    text = "${output.toInt()}% MW",
                    style = MaterialTheme.typography.titleMedium,
                    color = LcarsButterscotch
                )
            }
            Slider(
                value = output,
                onValueChange = onOutputChange,
                valueRange = 10f..100f,
                colors = SliderDefaults.colors(
                    thumbColor = LcarsCyan,
                    activeTrackColor = LcarsCyan,
                    inactiveTrackColor = LcarsTrackBg
                )
            )
        }

        LcarsButton(
            text = stringResource(
                if (engaged) R.string.tractor_btn_disengage else R.string.tractor_btn_engage
            ),
            onClick = onToggleEngage,
            colorVariant = if (engaged) LcarsColorVariant.MARS else LcarsColorVariant.BLUE,
            modifier = Modifier.fillMaxWidth(),
            testTag = "tractor_toggle_button"
        )
    }
}

@Composable
private fun TractorBeamCanvas(
    engaged: Boolean,
    intensity: Float,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "tractor")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "tractor_pulse"
    )

    Canvas(modifier = modifier) {
        val origin = Offset(size.width * 0.12f, size.height / 2f)
        val spread = (size.height * 0.42f) * intensity.coerceIn(0.3f, 1f)
        val beamPath = Path().apply {
            moveTo(origin.x, origin.y)
            lineTo(size.width * 0.94f, origin.y - spread)
            lineTo(size.width * 0.94f, origin.y + spread)
            close()
        }

        drawPath(
            path = beamPath,
            brush = Brush.horizontalGradient(
                colors = listOf(
                    LcarsCyan.copy(alpha = if (engaged) 0.7f else 0.14f),
                    LcarsViolet.copy(alpha = if (engaged) 0.18f else 0.04f)
                )
            )
        )

        if (engaged) {
            for (ring in 0 until 4) {
                val frac = (pulse + ring * 0.25f) % 1f
                val x = origin.x + (size.width * 0.8f) * frac
                val halfH = spread * frac
                drawLine(
                    color = LcarsCyan.copy(alpha = 1f - frac),
                    start = Offset(x, origin.y - halfH),
                    end = Offset(x, origin.y + halfH),
                    strokeWidth = 2.5.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }
        drawCircle(color = LcarsButterscotch, radius = 6.dp.toPx(), center = origin)
    }
}

@Composable
fun MotorModuleScreen(
    warpFactor: Float,
    warpEngaged: Boolean,
    onSelectWarp: (Float) -> Unit,
    onEngage: () -> Unit,
    onAllStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(R.string.motor_header),
            style = MaterialTheme.typography.labelMedium,
            color = LcarsCyan
        )

        LcarsCard(
            title = stringResource(R.string.motor_warp_factor),
            accentColor = LcarsCyan,
            trailingBadge = {
                Text(
                    text = if (warpFactor > 0f) {
                        "WARP ${String.format(Locale.US, "%.1f", warpFactor)}"
                    } else {
                        "IMPULSE 0.0"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    color = if (warpEngaged) LcarsCyan else LcarsButterscotch
                )
            }
        ) {
            WarpCoreCanvas(
                warpFactor = warpFactor,
                engaged = warpEngaged,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(1.0f to "W-1", 4.0f to "W-4", 7.0f to "W-7", 9.9f to "W-9.9").forEach { (wf, lbl) ->
                    LcarsButton(
                        text = lbl,
                        onClick = { onSelectWarp(wf) },
                        colorVariant = LcarsColorVariant.BLUEY,
                        compact = true,
                        selected = warpFactor == wf,
                        modifier = Modifier.weight(1f),
                        testTag = "motor_warp_${lbl.lowercase()}"
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LcarsButton(
                text = stringResource(R.string.motor_btn_engage),
                onClick = onEngage,
                colorVariant = LcarsColorVariant.GOLD,
                modifier = Modifier.weight(1f),
                testTag = "motor_engage_button"
            )
            LcarsButton(
                text = stringResource(R.string.motor_btn_impulse),
                onClick = onAllStop,
                colorVariant = LcarsColorVariant.MARS,
                modifier = Modifier.weight(1f),
                testTag = "motor_stop_button"
            )
        }
    }
}

@Composable
private fun WarpCoreCanvas(
    warpFactor: Float,
    engaged: Boolean,
    modifier: Modifier = Modifier
) {
    val speedMs = if (engaged) (1400 - (warpFactor * 95f).toInt()).coerceIn(320, 1400) else 2200
    val transition = rememberInfiniteTransition(label = "warp")
    val flow by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(speedMs, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "warp_flow"
    )

    Canvas(modifier = modifier) {
        val midY = size.height / 2f
        drawLine(
            color = LcarsBorderSubtle,
            start = Offset(0f, midY),
            end = Offset(size.width, midY),
            strokeWidth = 14.dp.toPx(),
            cap = StrokeCap.Round
        )

        val pulses = 6
        for (i in 0 until pulses) {
            val frac = (flow + i.toFloat() / pulses) % 1f
            val x = size.width * frac
            val radius = if (engaged) 11.dp.toPx() else 6.dp.toPx()
            drawCircle(
                color = if (engaged) LcarsCyan.copy(alpha = 0.85f) else LcarsViolet.copy(alpha = 0.45f),
                radius = radius,
                center = Offset(x, midY)
            )
        }

        // Dilithium chamber center node
        drawCircle(
            color = if (engaged) LcarsButterscotch else LcarsCyan.copy(alpha = 0.6f),
            radius = 18.dp.toPx(),
            center = Offset(size.width / 2f, midY),
            style = Stroke(width = 3.dp.toPx())
        )
    }
}

@Composable
fun ViewerModuleScreen(
    contacts: List<RadarContact>,
    onSweepSector: () -> Unit,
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
                text = stringResource(R.string.viewer_header),
                style = MaterialTheme.typography.labelMedium,
                color = LcarsGold
            )
            LcarsButton(
                text = stringResource(R.string.viewer_btn_scan),
                onClick = onSweepSector,
                colorVariant = LcarsColorVariant.GOLD,
                compact = true,
                testTag = "viewer_sweep_button"
            )
        }

        LcarsCard(
            title = "ASTROMETRICS SECTOR 001G",
            accentColor = LcarsGold
        ) {
            AstrometricsRadarCanvas(
                contacts = contacts,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
            )
        }

        LcarsCard(
            title = stringResource(R.string.viewer_contacts),
            accentColor = LcarsCyan
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                contacts.forEach { c ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "${c.id} // ${c.label}",
                                style = MaterialTheme.typography.labelMedium,
                                color = LcarsButterscotch
                            )
                            Text(
                                text = "BEARING ${c.angleDeg.toInt()}° | DIST ${(c.distanceRatio * 90).toInt()}K km",
                                style = MaterialTheme.typography.bodySmall,
                                color = LcarsMutedText
                            )
                        }
                        LcarsStatusChip(label = c.classification, color = LcarsCyan)
                    }
                }
            }
        }
    }
}

@Composable
private fun AstrometricsRadarCanvas(
    contacts: List<RadarContact>,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "radar")
    val sweepAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "radar_sweep"
    )

    Canvas(modifier = modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val maxR = minOf(size.width, size.height) * 0.45f

        for (i in 1..3) {
            drawCircle(
                color = LcarsCyan.copy(alpha = 0.25f),
                radius = maxR * (i / 3f),
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )
        }
        drawLine(LcarsBorderSubtle, Offset(center.x - maxR, center.y), Offset(center.x + maxR, center.y), 1f)
        drawLine(LcarsBorderSubtle, Offset(center.x, center.y - maxR), Offset(center.x, center.y + maxR), 1f)

        val sweepRad = Math.toRadians(sweepAngle.toDouble())
        val end = Offset(
            center.x + (cos(sweepRad) * maxR).toFloat(),
            center.y + (sin(sweepRad) * maxR).toFloat()
        )
        drawLine(
            color = LcarsCyan,
            start = center,
            end = end,
            strokeWidth = 2.5.dp.toPx(),
            cap = StrokeCap.Round
        )

        contacts.forEach { contact ->
            val rad = Math.toRadians(contact.angleDeg.toDouble())
            val pos = Offset(
                center.x + (cos(rad) * maxR * contact.distanceRatio).toFloat(),
                center.y + (sin(rad) * maxR * contact.distanceRatio).toFloat()
            )
            val color = when (contact.classification) {
                "SUBSPACE" -> LcarsViolet
                "RELAY" -> LcarsGold
                else -> LcarsStatusGreen
            }
            drawCircle(color = color.copy(alpha = 0.28f), radius = 10.dp.toPx(), center = pos)
            drawCircle(color = color, radius = 4.dp.toPx(), center = pos)
        }

        drawCircle(color = LcarsButterscotch, radius = 3.5.dp.toPx(), center = center)
    }
}

@Composable
fun LogsModuleScreen(
    logs: List<SystemLogEntry>,
    onClearLogs: () -> Unit,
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
                text = stringResource(R.string.logs_header),
                style = MaterialTheme.typography.labelMedium,
                color = LcarsButterscotch
            )
            LcarsButton(
                text = stringResource(R.string.logs_btn_clear),
                onClick = onClearLogs,
                colorVariant = LcarsColorVariant.MARS,
                compact = true,
                testTag = "logs_clear_button"
            )
        }

        LcarsDividerBar(primaryColor = LcarsButterscotch, secondaryColor = LcarsCyan)

        LcarsCard(
            title = "CHRONOLOGICAL MISSION LOG (${logs.size})",
            accentColor = LcarsButterscotch
        ) {
            if (logs.isEmpty()) {
                Text(
                    text = stringResource(R.string.logs_empty),
                    style = MaterialTheme.typography.labelMedium,
                    color = LcarsMutedText,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(vertical = 20.dp)
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    logs.forEach { entry ->
                        val catColor = when (entry.category) {
                            "TACTICAL", "SHIELD" -> LcarsMars
                            "VOICE", "COMM" -> LcarsViolet
                            "SNAPSHOT", "REC", "SENSORS" -> LcarsCyan
                            "SERVER" -> LcarsGold
                            else -> LcarsButterscotch
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = entry.timestamp,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = LcarsMutedText,
                                modifier = Modifier.width(58.dp)
                            )
                            LcarsStatusChip(
                                label = entry.category,
                                color = catColor
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = entry.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = LcarsButterscotch,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}
