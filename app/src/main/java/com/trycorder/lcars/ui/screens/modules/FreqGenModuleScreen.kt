package com.trycorder.lcars.ui.screens.modules

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.trycorder.lcars.R
import com.trycorder.lcars.model.FreqGenState
import com.trycorder.lcars.model.LcarsColorVariant
import com.trycorder.lcars.model.WaveformType
import com.trycorder.lcars.ui.components.LcarsButton
import com.trycorder.lcars.ui.components.LcarsCard
import com.trycorder.lcars.ui.components.LcarsDividerBar
import com.trycorder.lcars.ui.components.LcarsSegmentedMeter
import com.trycorder.lcars.ui.components.LcarsStatusChip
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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sin

@Composable
fun FreqGenModuleScreen(
    freqGen: FreqGenState,
    onToggleOutput: () -> Unit,
    onSetFrequency: (Float) -> Unit,
    onSetWaveform: (WaveformType) -> Unit,
    onSetAmplitude: (Float) -> Unit,
    onStartSweep: () -> Unit,
    onSetSweepStart: (Float) -> Unit,
    onSetSweepEnd: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    // Logarithmic slider mapping for smooth control from 20 Hz to 20,000 Hz
    val minLog = ln(20.0)
    val maxLog = ln(20000.0)
    val sliderPos = ((ln(freqGen.frequencyHz.coerceIn(20f, 20000f).toDouble()) - minLog) / (maxLog - minLog))
        .toFloat()
        .coerceIn(0f, 1f)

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
                text = stringResource(R.string.freqgen_header),
                style = MaterialTheme.typography.labelMedium,
                color = LcarsButterscotch
            )
            LcarsStatusChip(
                label = if (freqGen.isPlaying) "EMITTING" else "MUTED",
                color = if (freqGen.isPlaying) LcarsStatusGreen else LcarsMutedText
            )
        }

        // Main Frequency Readout + Waveform Oscilloscope
        LcarsCard(
            title = "${freqGen.waveform.label} OSCILLATOR OUTPUT",
            accentColor = if (freqGen.isPlaying) LcarsCyan else LcarsButterscotch,
            trailingBadge = {
                Text(
                    text = if (freqGen.frequencyHz >= 1000f) {
                        String.format(Locale.US, "%.2f kHz", freqGen.frequencyHz / 1000f)
                    } else {
                        String.format(Locale.US, "%.1f Hz", freqGen.frequencyHz)
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    color = if (freqGen.isPlaying) LcarsCyan else LcarsButterscotch
                )
            }
        ) {
            OscillatorWaveformCanvas(
                waveform = freqGen.waveform,
                frequencyHz = freqGen.frequencyHz,
                amplitude = freqGen.amplitude,
                active = freqGen.isPlaying,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(84.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))

            // Waveform selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                WaveformType.entries.forEach { wf ->
                    LcarsButton(
                        text = wf.label,
                        onClick = { onSetWaveform(wf) },
                        colorVariant = LcarsColorVariant.VIOLET,
                        compact = true,
                        selected = freqGen.waveform == wf,
                        modifier = Modifier.weight(1f),
                        testTag = "freqgen_wave_${wf.name.lowercase()}"
                    )
                }
            }
        }

        // Primary Emit / Stop Toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LcarsButton(
                text = if (freqGen.isPlaying) "STOP TONE" else "EMIT TONE",
                onClick = onToggleOutput,
                colorVariant = if (freqGen.isPlaying) LcarsColorVariant.MARS else LcarsColorVariant.GOLD,
                modifier = Modifier.weight(1.3f),
                testTag = "freqgen_toggle_button"
            )
            LcarsButton(
                text = if (freqGen.isSweeping) "SWEEPING..." else "RUN SWEEP",
                onClick = onStartSweep,
                colorVariant = LcarsColorVariant.BLUEY,
                modifier = Modifier.weight(1f),
                testTag = "freqgen_sweep_button"
            )
        }

        // Precision Tuning Card
        LcarsCard(
            title = "PRECISION TUNER (20 Hz – 20 kHz)",
            accentColor = LcarsCyan
        ) {
            Slider(
                value = sliderPos,
                onValueChange = { pos ->
                    val hz = exp(minLog + pos * (maxLog - minLog)).toFloat()
                    onSetFrequency(hz)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("freqgen_freq_slider"),
                colors = SliderDefaults.colors(
                    thumbColor = LcarsButterscotch,
                    activeTrackColor = LcarsCyan,
                    inactiveTrackColor = LcarsTrackBg
                )
            )

            // Fine-tune +/- step buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(-100f to "-100", -10f to "-10", -1f to "-1", 1f to "+1", 10f to "+10", 100f to "+100").forEach { (delta, lbl) ->
                    LcarsButton(
                        text = lbl,
                        onClick = { onSetFrequency(freqGen.frequencyHz + delta) },
                        colorVariant = LcarsColorVariant.GRAY,
                        compact = true,
                        modifier = Modifier.weight(1f),
                        testTag = "freqgen_step_$lbl"
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Quick Calibration Presets
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    60f to "60Hz",
                    174f to "174Hz",
                    432f to "432Hz",
                    440f to "440Hz A4",
                    528f to "528Hz",
                    1000f to "1kHz",
                    10000f to "10kHz",
                    15000f to "15kHz"
                ).forEach { (hz, lbl) ->
                    LcarsButton(
                        text = lbl,
                        onClick = { onSetFrequency(hz) },
                        colorVariant = LcarsColorVariant.BLUEY,
                        compact = true,
                        selected = abs(freqGen.frequencyHz - hz) < 1.5f,
                        testTag = "freqgen_preset_${hz.toInt()}"
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("OUTPUT AMPLITUDE", style = MaterialTheme.typography.labelSmall, color = LcarsMutedText)
                Text("${(freqGen.amplitude * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = LcarsGold)
            }
            Slider(
                value = freqGen.amplitude,
                onValueChange = onSetAmplitude,
                valueRange = 0f..1f,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("freqgen_amp_slider"),
                colors = SliderDefaults.colors(
                    thumbColor = LcarsGold,
                    activeTrackColor = LcarsGold,
                    inactiveTrackColor = LcarsTrackBg
                )
            )
        }

        LcarsDividerBar(primaryColor = LcarsButterscotch, secondaryColor = LcarsViolet)

        // Logarithmic Frequency Sweep Range Config
        LcarsCard(
            title = "LOGARITHMIC SWEEP RANGE (${freqGen.sweepDurationSec}s)",
            accentColor = LcarsViolet
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("START: ${freqGen.sweepStartHz.toInt()} Hz", style = MaterialTheme.typography.labelSmall, color = LcarsCyan)
                Text("END: ${freqGen.sweepEndHz.toInt()} Hz", style = MaterialTheme.typography.labelSmall, color = LcarsButterscotch)
            }
            Slider(
                value = freqGen.sweepStartHz,
                onValueChange = onSetSweepStart,
                valueRange = 20f..5000f,
                colors = SliderDefaults.colors(
                    thumbColor = LcarsCyan,
                    activeTrackColor = LcarsCyan,
                    inactiveTrackColor = LcarsTrackBg
                )
            )
            Slider(
                value = freqGen.sweepEndHz,
                onValueChange = onSetSweepEnd,
                valueRange = 100f..18000f,
                colors = SliderDefaults.colors(
                    thumbColor = LcarsButterscotch,
                    activeTrackColor = LcarsButterscotch,
                    inactiveTrackColor = LcarsTrackBg
                )
            )
            if (freqGen.isSweeping) {
                Spacer(modifier = Modifier.height(6.dp))
                LcarsSegmentedMeter(
                    fraction = freqGen.sweepProgress,
                    activeColor = LcarsViolet,
                    peakColor = LcarsCyan
                )
            }
        }
    }
}

@Composable
private fun OscillatorWaveformCanvas(
    waveform: WaveformType,
    frequencyHz: Float,
    amplitude: Float,
    active: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val midY = h / 2f
        val maxAmp = (h * 0.42f) * amplitude.coerceIn(0.15f, 1f)

        drawLine(LcarsBorderSubtle, Offset(0f, midY), Offset(w, midY), 1.dp.toPx())

        // Visual cycle density scales logarithmically with frequency
        val cycles = (2.0 + (ln(frequencyHz.coerceIn(20f, 20000f).toDouble()) - ln(20.0)) * 1.4).toFloat()
        val steps = 160
        val path = Path()

        for (i in 0..steps) {
            val frac = i.toFloat() / steps
            val x = frac * w
            val cycPos = (frac * cycles) % 1f
            val v = when (waveform) {
                WaveformType.SINE -> sin(cycPos * 2.0 * PI).toFloat()
                WaveformType.SQUARE -> if (cycPos < 0.5f) 0.9f else -0.9f
                WaveformType.TRIANGLE -> 1f - 4f * abs(cycPos - 0.5f)
                WaveformType.SAWTOOTH -> 2f * cycPos - 1f
            }
            val y = midY - v * maxAmp
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }

        drawPath(
            path = path,
            color = if (active) LcarsCyan else LcarsButterscotch.copy(alpha = 0.7f),
            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}
