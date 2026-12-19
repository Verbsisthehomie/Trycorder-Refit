package com.trycorder.lcars.ui.screens.modules

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trycorder.lcars.R
import com.trycorder.lcars.model.LcarsColorVariant
import com.trycorder.lcars.model.SpectrumState
import com.trycorder.lcars.ui.components.BlinkingIndicatorDot
import com.trycorder.lcars.ui.components.LcarsButton
import com.trycorder.lcars.ui.components.LcarsCard
import com.trycorder.lcars.ui.components.LcarsDividerBar
import com.trycorder.lcars.ui.components.LcarsSegmentedMeter
import com.trycorder.lcars.ui.components.LcarsStatusChip
import com.trycorder.lcars.ui.theme.LcarsBlack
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

@Composable
fun SpectrumModuleScreen(
    spectrum: SpectrumState,
    onToggleAnalyzer: () -> Unit,
    onToggleFreeze: () -> Unit,
    onResetPeak: () -> Unit,
    onSetGainBoostDb: (Float) -> Unit,
    onOpenFreqGen: () -> Unit,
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
                text = stringResource(R.string.spectrum_header),
                style = MaterialTheme.typography.labelMedium,
                color = LcarsCyan
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                BlinkingIndicatorDot(
                    color = if (spectrum.isFrozen) LcarsGold else LcarsStatusGreen,
                    active = spectrum.isActive,
                    fast = true
                )
                Spacer(modifier = Modifier.width(6.dp))
                LcarsStatusChip(
                    label = when {
                        !spectrum.isActive -> "STANDBY"
                        spectrum.isFrozen -> "HOLD"
                        else -> "LIVE 44.1K"
                    },
                    color = when {
                        !spectrum.isActive -> LcarsMutedText
                        spectrum.isFrozen -> LcarsGold
                        else -> LcarsStatusGreen
                    }
                )
            }
        }

        // Control Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            LcarsButton(
                text = if (spectrum.isActive) "STOP FFT" else "START ANALYZER",
                onClick = onToggleAnalyzer,
                colorVariant = if (spectrum.isActive) LcarsColorVariant.MARS else LcarsColorVariant.BLUEY,
                modifier = Modifier.weight(1.6f),
                testTag = "spectrum_toggle_button"
            )
            LcarsButton(
                text = if (spectrum.isFrozen) "RESUME" else "HOLD",
                onClick = onToggleFreeze,
                enabled = spectrum.isActive,
                colorVariant = LcarsColorVariant.GOLD,
                compact = true,
                selected = spectrum.isFrozen,
                modifier = Modifier.weight(0.9f),
                testTag = "spectrum_freeze_button"
            )
            LcarsButton(
                text = "RST PK",
                onClick = onResetPeak,
                colorVariant = LcarsColorVariant.GRAY,
                compact = true,
                modifier = Modifier.weight(0.9f),
                testTag = "spectrum_reset_peak_button"
            )
        }

        // Acoustic SPL & Dominant Pitch Hero Telemetry
        LcarsCard(
            title = "ACOUSTIC LEVEL & DOMINANT FREQUENCY",
            accentColor = LcarsButterscotch,
            trailingBadge = {
                LcarsStatusChip(
                    label = spectrum.musicalNote,
                    color = LcarsViolet
                )
            }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column {
                    Text(
                        text = String.format(Locale.US, "%.1f dB", spectrum.estimatedDbSpl),
                        style = MaterialTheme.typography.headlineLarge,
                        color = when {
                            spectrum.estimatedDbSpl >= 90f -> LcarsMars
                            spectrum.estimatedDbSpl >= 75f -> LcarsGold
                            else -> LcarsStatusGreen
                        }
                    )
                    Text(
                        text = String.format(
                            Locale.US,
                            "RMS %.1f dBFS • PEAK %.1f dB",
                            spectrum.rmsDbfs,
                            spectrum.peakDbSpl
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = LcarsMutedText
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = if (spectrum.dominantHz > 0f) {
                            String.format(Locale.US, "%.1f Hz", spectrum.dominantHz)
                        } else {
                            "-- Hz"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        color = LcarsCyan
                    )
                    Text(
                        text = "DOMINANT PEAK",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = LcarsButterscotch
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            val splFraction = ((spectrum.estimatedDbSpl - 20f) / 95f).coerceIn(0.02f, 1f)
            LcarsSegmentedMeter(
                fraction = splFraction,
                activeColor = LcarsCyan,
                peakColor = LcarsMars,
                segments = 24,
                height = 10.dp
            )
        }

        // 48-Band Logarithmic FFT Bar + Peak Hold Analyzer
        LcarsCard(
            title = "48-BAND LOG FFT SPECTRUM (40 Hz – 18 kHz)",
            accentColor = LcarsCyan
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(145.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(LcarsBlack)
                    .border(1.dp, LcarsBorderSubtle, RoundedCornerShape(8.dp))
                    .padding(6.dp)
            ) {
                val w = size.width
                val h = size.height
                // Horizontal dB reference lines
                for (g in 1..3) {
                    val y = h * (g / 4f)
                    drawLine(
                        color = LcarsBorderSubtle.copy(alpha = 0.45f),
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = 1f
                    )
                }

                val count = spectrum.bands.size.coerceAtLeast(1)
                val slotW = w / count
                val barW = (slotW * 0.72f).coerceAtLeast(2f)

                for (i in 0 until count) {
                    val level = spectrum.bands[i].coerceIn(0f, 1f)
                    val peak = spectrum.peakHoldBands.getOrElse(i) { level }.coerceIn(0f, 1f)
                    val x = i * slotW + (slotW - barW) / 2f
                    val barH = level * h
                    val topY = h - barH

                    if (barH > 1f) {
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(LcarsMars, LcarsGold, LcarsButterscotch, LcarsCyan),
                                startY = 0f,
                                endY = h
                            ),
                            topLeft = Offset(x, topY),
                            size = Size(barW, barH)
                        )
                    }
                    if (peak > 0.02f) {
                        val py = (h - peak * h).coerceIn(1f, h - 2f)
                        drawLine(
                            color = LcarsGold,
                            start = Offset(x, py),
                            end = Offset(x + barW, py),
                            strokeWidth = 2.5f
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                listOf("40Hz", "125Hz", "500Hz", "2kHz", "6kHz", "18kHz").forEach { tick ->
                    Text(
                        text = tick,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = LcarsMutedText
                    )
                }
            }
        }

        // Scrolling Thermal Waterfall Spectrogram
        LcarsCard(
            title = "WATERFALL SPECTROGRAM (TIME × FREQUENCY)",
            accentColor = LcarsViolet
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(112.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(LcarsBlack)
                    .border(1.dp, LcarsBorderSubtle, RoundedCornerShape(8.dp))
            ) {
                val rows = spectrum.waterfall
                if (rows.isEmpty()) return@Canvas
                val maxRows = 36
                val rowH = size.height / maxRows
                val cols = rows.first().size.coerceAtLeast(1)
                val colW = size.width / cols

                rows.take(maxRows).forEachIndexed { rIdx, frame ->
                    val y = rIdx * rowH
                    for (cIdx in 0 until cols) {
                        val v = frame.getOrElse(cIdx) { 0f }.coerceIn(0f, 1f)
                        if (v > 0.03f) {
                            drawRect(
                                color = thermalWaterfallColor(v),
                                topLeft = Offset(cIdx * colW, y),
                                size = Size(colW + 0.6f, rowH + 0.6f)
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = spectrum.statusNote,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = LcarsMutedText
            )
        }

        // Live Oscilloscope + Floor Gain Calibration
        LcarsCard(
            title = "TIME-DOMAIN OSCILLOSCOPE & SENSITIVITY",
            accentColor = LcarsGold,
            trailingBadge = {
                LcarsButton(
                    text = "OPEN FREQGEN",
                    onClick = onOpenFreqGen,
                    colorVariant = LcarsColorVariant.BUTTERSCOTCH,
                    compact = true,
                    testTag = "spectrum_open_freqgen_button"
                )
            }
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(LcarsBlack)
                    .border(1.dp, LcarsBorderSubtle, RoundedCornerShape(6.dp))
            ) {
                val midY = size.height / 2f
                drawLine(
                    color = LcarsBorderSubtle.copy(alpha = 0.5f),
                    start = Offset(0f, midY),
                    end = Offset(size.width, midY),
                    strokeWidth = 1f
                )
                val samples = spectrum.oscilloscope
                if (samples.size >= 2) {
                    val path = Path()
                    val stepX = size.width / (samples.size - 1)
                    samples.forEachIndexed { idx, s ->
                        val x = idx * stepX
                        val y = midY - s * (size.height * 0.44f)
                        if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(
                        path = path,
                        color = LcarsStatusGreen,
                        style = Stroke(width = 2.4f, cap = StrokeCap.Round)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            LcarsDividerBar(primaryColor = LcarsCyan, secondaryColor = LcarsButterscotch)
            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "SPECTRAL FLOOR GAIN",
                    style = MaterialTheme.typography.labelSmall,
                    color = LcarsButterscotch
                )
                Text(
                    text = String.format(Locale.US, "%+.0f dB", spectrum.gainBoostDb),
                    style = MaterialTheme.typography.labelSmall,
                    color = LcarsCyan
                )
            }
            Slider(
                value = spectrum.gainBoostDb,
                onValueChange = onSetGainBoostDb,
                valueRange = -12f..24f,
                colors = SliderDefaults.colors(
                    thumbColor = LcarsCyan,
                    activeTrackColor = LcarsCyan,
                    inactiveTrackColor = LcarsTrackBg
                ),
                modifier = Modifier.testTag("spectrum_gain_slider")
            )
        }
    }
}

private fun thermalWaterfallColor(v: Float): Color {
    val t = v.coerceIn(0f, 1f)
    return when {
        t < 0.25f -> {
            val f = t / 0.25f
            Color(red = 0.04f, green = 0.12f * f, blue = 0.20f + 0.55f * f, alpha = 1f)
        }
        t < 0.55f -> {
            val f = (t - 0.25f) / 0.30f
            Color(red = 0.05f + 0.15f * f, green = 0.35f + 0.55f * f, blue = 0.78f + 0.18f * f, alpha = 1f)
        }
        t < 0.80f -> {
            val f = (t - 0.55f) / 0.25f
            Color(red = 0.20f + 0.80f * f, green = 0.90f - 0.25f * f, blue = 0.96f - 0.75f * f, alpha = 1f)
        }
        else -> {
            val f = (t - 0.80f) / 0.20f
            Color(red = 1.0f, green = 0.65f - 0.42f * f, blue = 0.21f - 0.10f * f, alpha = 1f)
        }
    }
}
