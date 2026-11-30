package com.trycorder.lcars.ui.screens.modules

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trycorder.lcars.R
import com.trycorder.lcars.model.EqBandState
import com.trycorder.lcars.model.EqPreset
import com.trycorder.lcars.model.LcarsColorVariant
import com.trycorder.lcars.model.LocalAudioState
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
import com.trycorder.lcars.ui.theme.LcarsGray
import com.trycorder.lcars.ui.theme.LcarsMars
import com.trycorder.lcars.ui.theme.LcarsMutedText
import com.trycorder.lcars.ui.theme.LcarsPanelBg
import com.trycorder.lcars.ui.theme.LcarsPanelElevated
import com.trycorder.lcars.ui.theme.LcarsSpaceWhite
import com.trycorder.lcars.ui.theme.LcarsStatusGreen
import com.trycorder.lcars.ui.theme.LcarsTrackBg
import com.trycorder.lcars.ui.theme.LcarsViolet
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sin

@Composable
fun AudioModuleScreen(
    audioState: LocalAudioState,
    onPickAudioFiles: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onPlayTrackAt: (Int) -> Unit,
    onRemoveTrack: (Int) -> Unit,
    onClearQueue: () -> Unit,
    onToggleEq: () -> Unit,
    onApplyPreset: (EqPreset) -> Unit,
    onSetEqBand: (Int, Float) -> Unit,
    onSetBassBoost: (Float) -> Unit,
    onSetVirtualizer: (Float) -> Unit,
    onSetPreampDb: (Float) -> Unit,
    onSetSpeed: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var activeTab by remember { mutableIntStateOf(0) } // 0 = EQ DSP, 1 = TONE/GAIN, 2 = QUEUE
    val currentTrack = audioState.currentTrack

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
                text = stringResource(R.string.audio_header),
                style = MaterialTheme.typography.labelMedium,
                color = LcarsButterscotch,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            LcarsButton(
                text = stringResource(R.string.audio_btn_load),
                onClick = onPickAudioFiles,
                colorVariant = LcarsColorVariant.GOLD,
                compact = true,
                testTag = "audio_load_files_button"
            )
        }

        // Now Playing + Poweramp Spectrum Visualizer + Transport Deck
        LcarsCard(
            title = currentTrack?.formatInfo ?: "HI-FI DSP DECK",
            accentColor = if (audioState.isPlaying) LcarsCyan else LcarsButterscotch,
            trailingBadge = {
                LcarsStatusChip(
                    label = String.format(Locale.US, "%.2fx", audioState.playbackSpeed),
                    color = LcarsViolet
                )
            }
        ) {
            if (currentTrack == null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.LibraryMusic,
                        contentDescription = stringResource(R.string.audio_empty_title),
                        tint = LcarsButterscotch,
                        modifier = Modifier.size(36.dp)
                    )
                    Text(
                        text = stringResource(R.string.audio_empty_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = LcarsButterscotch
                    )
                    Text(
                        text = stringResource(R.string.audio_empty_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = LcarsMutedText
                    )
                }
            } else {
                Text(
                    text = currentTrack.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = LcarsSpaceWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${currentTrack.artist} • ${currentTrack.album}",
                    style = MaterialTheme.typography.bodySmall,
                    color = LcarsCyan,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Poweramp-Style 20-Band Peak-Hold Visualizer
            PowerampSpectrumCanvas(
                isPlaying = audioState.isPlaying,
                eqBands = audioState.eqBands,
                eqEnabled = audioState.eqEnabled,
                bassBoost = audioState.bassBoost,
                speed = audioState.playbackSpeed,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(74.dp)
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Seek Bar & Timecodes
            val maxDur = audioState.durationMs.coerceAtLeast(1L)
            Slider(
                value = (audioState.positionMs.toFloat() / maxDur.toFloat()).coerceIn(0f, 1f),
                onValueChange = { frac -> onSeek((frac * maxDur).toLong()) },
                enabled = currentTrack != null,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("audio_seek_slider"),
                colors = SliderDefaults.colors(
                    thumbColor = LcarsButterscotch,
                    activeTrackColor = LcarsCyan,
                    inactiveTrackColor = LcarsTrackBg
                )
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatTimeMs(audioState.positionMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = LcarsButterscotch
                )
                Text(
                    text = formatTimeMs(audioState.durationMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = LcarsMutedText
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Primary Transport Bar (Prev / Play-Pause / Next)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LcarsButton(
                    text = if (audioState.shuffleEnabled) "SHUF ON" else "SHUF",
                    onClick = onToggleShuffle,
                    colorVariant = if (audioState.shuffleEnabled) LcarsColorVariant.VIOLET else LcarsColorVariant.GRAY,
                    compact = true,
                    selected = audioState.shuffleEnabled,
                    testTag = "audio_shuffle_button"
                )

                IconButton(
                    onClick = onPrevious,
                    enabled = currentTrack != null,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(LcarsPanelElevated)
                        .border(1.dp, LcarsCyan, CircleShape)
                        .testTag("audio_prev_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.SkipPrevious,
                        contentDescription = "Previous track",
                        tint = if (currentTrack != null) LcarsCyan else LcarsGray
                    )
                }

                IconButton(
                    onClick = onTogglePlayPause,
                    enabled = currentTrack != null,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(if (currentTrack != null) LcarsButterscotch else LcarsGray.copy(alpha = 0.4f))
                        .testTag("audio_play_pause_button")
                ) {
                    Icon(
                        imageVector = if (audioState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (audioState.isPlaying) "Pause audio" else "Play audio",
                        tint = LcarsBlack,
                        modifier = Modifier.size(30.dp)
                    )
                }

                IconButton(
                    onClick = onNext,
                    enabled = currentTrack != null,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(LcarsPanelElevated)
                        .border(1.dp, LcarsCyan, CircleShape)
                        .testTag("audio_next_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.SkipNext,
                        contentDescription = "Next track",
                        tint = if (currentTrack != null) LcarsCyan else LcarsGray
                    )
                }

                LcarsButton(
                    text = audioState.repeatMode.label,
                    onClick = onCycleRepeat,
                    colorVariant = if (audioState.repeatMode.ordinal > 0) LcarsColorVariant.BLUEY else LcarsColorVariant.GRAY,
                    compact = true,
                    selected = audioState.repeatMode.ordinal > 0,
                    testTag = "audio_repeat_button"
                )
            }
        }

        // Poweramp Sub-Deck Mode Selector (EQ DSP | TONE / GAIN | QUEUE)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LcarsButton(
                text = stringResource(R.string.audio_btn_eq),
                onClick = { activeTab = 0 },
                colorVariant = LcarsColorVariant.BLUEY,
                compact = true,
                selected = activeTab == 0,
                modifier = Modifier.weight(1f),
                testTag = "audio_tab_eq"
            )
            LcarsButton(
                text = stringResource(R.string.audio_btn_tone),
                onClick = { activeTab = 1 },
                colorVariant = LcarsColorVariant.VIOLET,
                compact = true,
                selected = activeTab == 1,
                modifier = Modifier.weight(1f),
                testTag = "audio_tab_tone"
            )
            LcarsButton(
                text = "${stringResource(R.string.audio_btn_queue)} (${audioState.queue.size})",
                onClick = { activeTab = 2 },
                colorVariant = LcarsColorVariant.BUTTERSCOTCH,
                compact = true,
                selected = activeTab == 2,
                modifier = Modifier.weight(1f),
                testTag = "audio_tab_queue"
            )
        }

        when (activeTab) {
            0 -> EqualizerDspPanel(
                audioState = audioState,
                onToggleEq = onToggleEq,
                onApplyPreset = onApplyPreset,
                onSetEqBand = onSetEqBand
            )
            1 -> ToneAndTempoPanel(
                audioState = audioState,
                onSetBassBoost = onSetBassBoost,
                onSetVirtualizer = onSetVirtualizer,
                onSetPreampDb = onSetPreampDb,
                onSetSpeed = onSetSpeed
            )
            else -> AudioQueuePanel(
                audioState = audioState,
                onPlayTrackAt = onPlayTrackAt,
                onRemoveTrack = onRemoveTrack,
                onClearQueue = onClearQueue,
                onPickAudioFiles = onPickAudioFiles
            )
        }
    }
}

@Composable
private fun EqualizerDspPanel(
    audioState: LocalAudioState,
    onToggleEq: () -> Unit,
    onApplyPreset: (EqPreset) -> Unit,
    onSetEqBand: (Int, Float) -> Unit
) {
    LcarsCard(
        title = "GRAPHIC EQUALIZER DSP",
        accentColor = if (audioState.eqEnabled) LcarsCyan else LcarsGray,
        trailingBadge = {
            LcarsButton(
                text = if (audioState.eqEnabled) "EQ ON" else "BYPASS",
                onClick = onToggleEq,
                colorVariant = if (audioState.eqEnabled) LcarsColorVariant.GOLD else LcarsColorVariant.GRAY,
                compact = true,
                selected = audioState.eqEnabled,
                testTag = "audio_eq_toggle_button"
            )
        }
    ) {
        // Preset Chips Strip
        Text(
            text = stringResource(R.string.audio_eq_presets),
            style = MaterialTheme.typography.labelSmall,
            color = LcarsMutedText
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            EqPreset.entries.forEach { preset ->
                LcarsButton(
                    text = preset.label,
                    onClick = { onApplyPreset(preset) },
                    colorVariant = LcarsColorVariant.BLUEY,
                    compact = true,
                    selected = audioState.activePreset == preset && audioState.eqEnabled,
                    testTag = "audio_preset_${preset.name.lowercase()}"
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Live EQ Curve Preview Canvas
        EqResponseCurveCanvas(
            bands = audioState.eqBands,
            enabled = audioState.eqEnabled,
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Per-Band Sliders
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            audioState.eqBands.forEach { band ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = band.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = LcarsCyan,
                        modifier = Modifier.width(48.dp)
                    )
                    Slider(
                        value = band.levelDb,
                        onValueChange = { onSetEqBand(band.index, it) },
                        valueRange = band.minDb..band.maxDb,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("audio_eq_band_${band.index}"),
                        colors = SliderDefaults.colors(
                            thumbColor = if (audioState.eqEnabled) LcarsButterscotch else LcarsGray,
                            activeTrackColor = if (audioState.eqEnabled) LcarsCyan else LcarsGray,
                            inactiveTrackColor = LcarsTrackBg
                        )
                    )
                    val sign = if (band.levelDb >= 0f) "+" else ""
                    Text(
                        text = "$sign${String.format(Locale.US, "%.1f", band.levelDb)}dB",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (band.levelDb > 0.5f) LcarsButterscotch else LcarsMutedText,
                        modifier = Modifier.width(50.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ToneAndTempoPanel(
    audioState: LocalAudioState,
    onSetBassBoost: (Float) -> Unit,
    onSetVirtualizer: (Float) -> Unit,
    onSetPreampDb: (Float) -> Unit,
    onSetSpeed: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Bass & Stereo Expand Rotary-Style Arc Gauges
        LcarsCard(
            title = "POWERAMP TONE STAGE",
            accentColor = LcarsViolet
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                RotaryArcGauge(
                    label = stringResource(R.string.audio_bass_label),
                    valueText = "${(audioState.bassBoost * 100).toInt()}%",
                    fraction = audioState.bassBoost,
                    color = LcarsButterscotch,
                    modifier = Modifier.weight(1f)
                )
                RotaryArcGauge(
                    label = stringResource(R.string.audio_virtualizer_label),
                    valueText = "${(audioState.virtualizer * 100).toInt()}%",
                    fraction = audioState.virtualizer,
                    color = LcarsCyan,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "${stringResource(R.string.audio_bass_label)}: ${(audioState.bassBoost * 100).toInt()}%",
                style = MaterialTheme.typography.labelSmall,
                color = LcarsButterscotch
            )
            Slider(
                value = audioState.bassBoost,
                onValueChange = onSetBassBoost,
                valueRange = 0f..1f,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("audio_bass_slider"),
                colors = SliderDefaults.colors(
                    thumbColor = LcarsButterscotch,
                    activeTrackColor = LcarsButterscotch,
                    inactiveTrackColor = LcarsTrackBg
                )
            )

            Text(
                text = "${stringResource(R.string.audio_virtualizer_label)}: ${(audioState.virtualizer * 100).toInt()}%",
                style = MaterialTheme.typography.labelSmall,
                color = LcarsCyan
            )
            Slider(
                value = audioState.virtualizer,
                onValueChange = onSetVirtualizer,
                valueRange = 0f..1f,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("audio_virtualizer_slider"),
                colors = SliderDefaults.colors(
                    thumbColor = LcarsCyan,
                    activeTrackColor = LcarsCyan,
                    inactiveTrackColor = LcarsTrackBg
                )
            )
        }

        // Preamp Gain & Playback Speed
        LcarsCard(
            title = "PREAMP & TEMPO CONTROL",
            accentColor = LcarsGold
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.audio_preamp_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = LcarsGold
                )
                Text(
                    text = "+${String.format(Locale.US, "%.1f", audioState.preampDb)} dB",
                    style = MaterialTheme.typography.labelMedium,
                    color = LcarsButterscotch
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            LcarsSegmentedMeter(
                fraction = audioState.preampDb / 12f,
                activeColor = LcarsGold,
                peakColor = LcarsMars,
                segments = 16,
                height = 8.dp
            )
            Slider(
                value = audioState.preampDb,
                onValueChange = onSetPreampDb,
                valueRange = 0f..12f,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("audio_preamp_slider"),
                colors = SliderDefaults.colors(
                    thumbColor = LcarsGold,
                    activeTrackColor = LcarsGold,
                    inactiveTrackColor = LcarsTrackBg
                )
            )

            LcarsDividerBar(primaryColor = LcarsGold, secondaryColor = LcarsViolet)
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.audio_speed_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = LcarsViolet
                )
                Text(
                    text = String.format(Locale.US, "%.2fx", audioState.playbackSpeed),
                    style = MaterialTheme.typography.labelMedium,
                    color = LcarsCyan
                )
            }
            Slider(
                value = audioState.playbackSpeed,
                onValueChange = onSetSpeed,
                valueRange = 0.5f..2.0f,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("audio_speed_slider"),
                colors = SliderDefaults.colors(
                    thumbColor = LcarsViolet,
                    activeTrackColor = LcarsViolet,
                    inactiveTrackColor = LcarsTrackBg
                )
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(0.75f to "0.75x", 1.0f to "1.0x", 1.25f to "1.25x", 1.5f to "1.5x").forEach { (spd, lbl) ->
                    LcarsButton(
                        text = lbl,
                        onClick = { onSetSpeed(spd) },
                        colorVariant = LcarsColorVariant.VIOLET,
                        compact = true,
                        selected = abs(audioState.playbackSpeed - spd) < 0.03f,
                        modifier = Modifier.weight(1f),
                        testTag = "audio_speed_$lbl"
                    )
                }
            }
        }
    }
}

@Composable
private fun AudioQueuePanel(
    audioState: LocalAudioState,
    onPlayTrackAt: (Int) -> Unit,
    onRemoveTrack: (Int) -> Unit,
    onClearQueue: () -> Unit,
    onPickAudioFiles: () -> Unit
) {
    LcarsCard(
        title = "PLAYBACK QUEUE (${audioState.queue.size})",
        accentColor = LcarsButterscotch,
        trailingBadge = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LcarsButton(
                    text = "+ ADD",
                    onClick = onPickAudioFiles,
                    colorVariant = LcarsColorVariant.BLUEY,
                    compact = true,
                    testTag = "audio_queue_add_button"
                )
                if (audioState.queue.isNotEmpty()) {
                    LcarsButton(
                        text = stringResource(R.string.audio_btn_clear_queue),
                        onClick = onClearQueue,
                        colorVariant = LcarsColorVariant.MARS,
                        compact = true,
                        testTag = "audio_queue_clear_button"
                    )
                }
            }
        }
    ) {
        if (audioState.queue.isEmpty()) {
            Text(
                text = stringResource(R.string.audio_empty_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = LcarsMutedText,
                modifier = Modifier.padding(vertical = 14.dp)
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                audioState.queue.forEachIndexed { idx, track ->
                    val isCurrent = idx == audioState.currentIndex
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isCurrent) LcarsPanelElevated else LcarsPanelBg)
                            .border(
                                width = if (isCurrent) 1.5.dp else 1.dp,
                                color = if (isCurrent) LcarsCyan else LcarsBorderSubtle,
                                shape = RoundedCornerShape(8.dp)
                            )
                            .testTag("audio_track_$idx")
                            .clickable { onPlayTrackAt(idx) }
                            .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isCurrent) LcarsCyan else LcarsSpaceWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${track.artist} • ${formatTimeMs(track.durationMs)} • ${track.formatInfo}",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                                color = LcarsMutedText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { onRemoveTrack(idx) },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Remove ${track.title}",
                                tint = LcarsMars,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RotaryArcGauge(
    label: String,
    valueText: String,
    fraction: Float,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(LcarsPanelBg)
            .border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(72.dp)
        ) {
            Canvas(modifier = Modifier.size(72.dp)) {
                val stroke = 6.dp.toPx()
                val inset = stroke / 2f + 2.dp.toPx()
                val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                drawArc(
                    color = LcarsTrackBg,
                    startAngle = 135f,
                    sweepAngle = 270f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
                drawArc(
                    color = color,
                    startAngle = 135f,
                    sweepAngle = 270f * fraction.coerceIn(0f, 1f),
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
            Text(
                text = valueText,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                color = color
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = LcarsMutedText,
            maxLines = 1
        )
    }
}

@Composable
private fun PowerampSpectrumCanvas(
    isPlaying: Boolean,
    eqBands: List<EqBandState>,
    eqEnabled: Boolean,
    bassBoost: Float,
    speed: Float,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "poweramp_spec")
    val animDuration = (850 / speed.coerceIn(0.5f, 2.0f)).toInt().coerceIn(360, 1600)
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 6.28318f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (isPlaying) animDuration else 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "spec_phase"
    )

    Canvas(modifier = modifier) {
        val bars = 20
        val gap = 3.dp.toPx()
        val barWidth = ((size.width - gap * (bars - 1)) / bars).coerceAtLeast(3f)

        for (i in 0 until bars) {
            val bandIdx = ((i.toFloat() / bars) * eqBands.size).toInt().coerceIn(0, (eqBands.size - 1).coerceAtLeast(0))
            val eqGain = if (eqEnabled && eqBands.isNotEmpty()) {
                val b = eqBands[bandIdx]
                ((b.levelDb - b.minDb) / (b.maxDb - b.minDb).coerceAtLeast(1f)).coerceIn(0.1f, 1f)
            } else {
                0.5f
            }
            val bassLift = if (i < 5) bassBoost * 0.28f else 0f
            val wave = if (isPlaying) {
                (0.45f + 0.55f * abs(sin(phase + i * 0.55f) * sin(phase * 0.7f - i * 0.31f)))
            } else {
                0.14f
            }
            val level = ((wave * (0.55f + eqGain * 0.55f)) + bassLift).coerceIn(0.08f, 1f)
            val barHeight = size.height * level
            val x = i * (barWidth + gap)
            val color = when {
                level > 0.82f -> LcarsMars
                i < 6 -> LcarsButterscotch
                i < 13 -> LcarsCyan
                else -> LcarsViolet
            }
            drawRoundRect(
                color = color,
                topLeft = Offset(x, size.height - barHeight),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
            )
            // Peak-hold cap
            val capY = (size.height - barHeight - 4.dp.toPx()).coerceAtLeast(0f)
            drawRoundRect(
                color = LcarsStatusGreen.copy(alpha = if (isPlaying) 0.9f else 0.35f),
                topLeft = Offset(x, capY),
                size = Size(barWidth, 2.5.dp.toPx()),
                cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
            )
        }
    }
}

@Composable
private fun EqResponseCurveCanvas(
    bands: List<EqBandState>,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val midY = h / 2f

        // 0dB center reference line
        drawLine(
            color = LcarsBorderSubtle,
            start = Offset(0f, midY),
            end = Offset(w, midY),
            strokeWidth = 1.dp.toPx()
        )

        if (bands.isEmpty()) return@Canvas

        val points = bands.mapIndexed { idx, band ->
            val x = if (bands.size == 1) w / 2f else (idx.toFloat() / (bands.size - 1)) * w
            val norm = ((band.levelDb - band.minDb) / (band.maxDb - band.minDb).coerceAtLeast(1f)).coerceIn(0f, 1f)
            val y = h - (norm * (h * 0.82f) + h * 0.09f)
            Offset(x, y)
        }

        val path = Path().apply {
            moveTo(points.first().x, points.first().y)
            for (i in 0 until points.lastIndex) {
                val p0 = points[i]
                val p1 = points[i + 1]
                val midX = (p0.x + p1.x) / 2f
                cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
            }
        }

        val curveColor = if (enabled) LcarsCyan else LcarsGray
        drawPath(
            path = path,
            color = curveColor,
            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
        )
        points.forEach { pt ->
            drawCircle(
                color = if (enabled) LcarsButterscotch else LcarsGray,
                radius = 4.dp.toPx(),
                center = pt
            )
        }
    }
}

private fun formatTimeMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return String.format(Locale.US, "%02d:%02d", mins, secs)
}
