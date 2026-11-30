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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trycorder.lcars.R
import com.trycorder.lcars.model.CommMessage
import com.trycorder.lcars.model.LanPeer
import com.trycorder.lcars.model.LcarsColorVariant
import com.trycorder.lcars.network.LanCommService
import com.trycorder.lcars.ui.components.BlinkingIndicatorDot
import com.trycorder.lcars.ui.components.LcarsButton
import com.trycorder.lcars.ui.components.LcarsCard
import com.trycorder.lcars.ui.components.LcarsDividerBar
import com.trycorder.lcars.ui.components.LcarsStatusChip
import com.trycorder.lcars.ui.theme.LcarsBorderSubtle
import com.trycorder.lcars.ui.theme.LcarsButterscotch
import com.trycorder.lcars.ui.theme.LcarsCyan
import com.trycorder.lcars.ui.theme.LcarsGold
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
fun CommModuleScreen(
    frequency: Float,
    isTransmitting: Boolean,
    lanEnabled: Boolean,
    callsign: String,
    localIpAddress: String,
    matchFrequencyOnly: Boolean,
    lanPeers: List<LanPeer>,
    messages: List<CommMessage>,
    onFrequencyChange: (Float) -> Unit,
    onCallsignChange: (String) -> Unit,
    onToggleLan: () -> Unit,
    onToggleSquelch: () -> Unit,
    onTransmitMessage: (String) -> Unit,
    onSendHail: () -> Unit,
    modifier: Modifier = Modifier
) {
    var draftMessage by remember { mutableStateOf("") }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = LcarsCyan,
        unfocusedBorderColor = LcarsBorderSubtle,
        focusedTextColor = LcarsButterscotch,
        unfocusedTextColor = LcarsSpaceWhite,
        cursorColor = LcarsButterscotch,
        focusedPlaceholderColor = LcarsMutedText,
        unfocusedPlaceholderColor = LcarsMutedText
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Wi-Fi LAN Subspace Link Control Card
        LcarsCard(
            title = stringResource(R.string.comm_lan_title),
            accentColor = if (lanEnabled) LcarsStatusGreen else LcarsMutedText,
            trailingBadge = {
                LcarsButton(
                    text = if (lanEnabled) "LAN ON" else "LAN OFF",
                    onClick = onToggleLan,
                    colorVariant = if (lanEnabled) LcarsColorVariant.BLUEY else LcarsColorVariant.GRAY,
                    compact = true,
                    selected = lanEnabled,
                    testTag = "comm_lan_toggle_button"
                )
            }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "NODE IP: $localIpAddress:${LanCommService.LAN_PORT}",
                        style = MaterialTheme.typography.labelSmall,
                        color = LcarsCyan
                    )
                    Text(
                        text = stringResource(
                            if (lanEnabled) R.string.comm_lan_active else R.string.comm_lan_offline
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (lanEnabled) LcarsStatusGreen else LcarsMutedText
                    )
                }
                LcarsButton(
                    text = stringResource(
                        if (matchFrequencyOnly) R.string.comm_squelch_match else R.string.comm_squelch_all
                    ),
                    onClick = onToggleSquelch,
                    colorVariant = if (matchFrequencyOnly) LcarsColorVariant.GOLD else LcarsColorVariant.VIOLET,
                    compact = true,
                    testTag = "comm_squelch_button"
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = callsign,
                onValueChange = onCallsignChange,
                label = {
                    Text(
                        text = stringResource(R.string.comm_lan_callsign_label),
                        style = MaterialTheme.typography.labelSmall
                    )
                },
                singleLine = true,
                colors = fieldColors,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("comm_callsign_input")
            )

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "${stringResource(R.string.comm_lan_peers)} (${lanPeers.size})",
                style = MaterialTheme.typography.labelSmall,
                color = LcarsButterscotch
            )
            Spacer(modifier = Modifier.height(6.dp))

            if (lanPeers.isEmpty()) {
                Text(
                    text = stringResource(R.string.comm_lan_no_peers),
                    style = MaterialTheme.typography.bodySmall,
                    color = LcarsMutedText
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    lanPeers.forEach { peer ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(LcarsPanelElevated)
                                .border(1.dp, LcarsCyan.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                                .clickable { onFrequencyChange(peer.frequency) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                BlinkingIndicatorDot(color = LcarsStatusGreen, active = true, size = 8.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = peer.callsign,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = LcarsButterscotch
                                    )
                                    Text(
                                        text = peer.ipAddress,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LcarsMutedText
                                    )
                                }
                            }
                            LcarsStatusChip(
                                label = String.format(Locale.US, "%.1f MHz", peer.frequency),
                                color = LcarsCyan
                            )
                        }
                    }
                }
            }
        }

        // Subspace Frequency Spectrum + Tuner
        LcarsCard(
            title = stringResource(R.string.comm_frequency_control),
            accentColor = if (isTransmitting) LcarsMars else LcarsCyan,
            trailingBadge = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BlinkingIndicatorDot(color = LcarsMars, active = isTransmitting, fast = true)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = String.format(Locale.US, "%.1f MHz", frequency),
                        style = MaterialTheme.typography.titleMedium,
                        color = LcarsButterscotch
                    )
                }
            }
        ) {
            FrequencySpectrumCanvas(
                frequency = frequency,
                transmitting = isTransmitting,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(62.dp)
            )
            Slider(
                value = frequency,
                onValueChange = onFrequencyChange,
                valueRange = 100f..300f,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("comm_frequency_slider"),
                colors = SliderDefaults.colors(
                    thumbColor = LcarsButterscotch,
                    activeTrackColor = LcarsCyan,
                    inactiveTrackColor = LcarsTrackBg
                )
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LcarsButton(
                    text = "121.5 DISTRESS",
                    onClick = { onFrequencyChange(121.5f) },
                    colorVariant = LcarsColorVariant.MARS,
                    compact = true,
                    selected = abs(frequency - 121.5f) < 0.5f,
                    modifier = Modifier.weight(1f),
                    testTag = "comm_preset_distress"
                )
                LcarsButton(
                    text = "168.4 FLEET",
                    onClick = { onFrequencyChange(168.4f) },
                    colorVariant = LcarsColorVariant.BLUEY,
                    compact = true,
                    selected = abs(frequency - 168.4f) < 0.5f,
                    modifier = Modifier.weight(1f),
                    testTag = "comm_preset_fleet"
                )
                LcarsButton(
                    text = "242.0 SUB",
                    onClick = { onFrequencyChange(242.0f) },
                    colorVariant = LcarsColorVariant.VIOLET,
                    compact = true,
                    selected = abs(frequency - 242.0f) < 0.5f,
                    modifier = Modifier.weight(1f),
                    testTag = "comm_preset_subspace"
                )
            }
        }

        // Message Composer + Transmit / Hail Buttons
        LcarsCard(
            title = "TRANSMIT TO WI-FI CHANNEL",
            accentColor = LcarsButterscotch
        ) {
            OutlinedTextField(
                value = draftMessage,
                onValueChange = { draftMessage = it },
                placeholder = { Text(stringResource(R.string.comm_lan_message_hint)) },
                singleLine = true,
                colors = fieldColors,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("comm_message_input")
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LcarsButton(
                    text = stringResource(R.string.comm_btn_transmit),
                    onClick = {
                        onTransmitMessage(draftMessage)
                        draftMessage = ""
                    },
                    enabled = !isTransmitting,
                    colorVariant = LcarsColorVariant.BLUEY,
                    modifier = Modifier.weight(1f),
                    testTag = "comm_transmit_button"
                )
                LcarsButton(
                    text = stringResource(R.string.comm_btn_hail),
                    onClick = onSendHail,
                    enabled = !isTransmitting,
                    colorVariant = LcarsColorVariant.GOLD,
                    modifier = Modifier.weight(1f),
                    testTag = "comm_hail_button"
                )
            }
        }

        LcarsDividerBar(primaryColor = LcarsCyan, secondaryColor = LcarsViolet)

        // Subspace & LAN Message Feed
        LcarsCard(
            title = stringResource(R.string.comm_message_log),
            accentColor = LcarsViolet
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                messages.asReversed().take(12).forEach { msg ->
                    val badgeColor = if (msg.isOutgoing) LcarsButterscotch else LcarsStatusGreen
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(LcarsPanelBg)
                            .border(1.dp, badgeColor.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                            .padding(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${if (msg.isOutgoing) "TX" else "RX"} // ${msg.sender}",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = badgeColor
                            )
                            Text(
                                text = "${String.format(Locale.US, "%.1f", msg.frequency)} MHz • ${msg.timestamp}",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                color = LcarsMutedText
                            )
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = msg.text,
                            style = MaterialTheme.typography.bodySmall,
                            color = LcarsSpaceWhite
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FrequencySpectrumCanvas(
    frequency: Float,
    transmitting: Boolean,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "spectrum")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 6.283f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (transmitting) 550 else 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "spectrum_phase"
    )

    Canvas(modifier = modifier) {
        val barCount = 24
        val gap = 4.dp.toPx()
        val barWidth = ((size.width - gap * (barCount - 1)) / barCount).coerceAtLeast(3f)
        val centerIdx = ((frequency - 100f) / 200f) * (barCount - 1)

        for (i in 0 until barCount) {
            val dist = abs(i - centerIdx)
            val focus = (1f - (dist / 6.5f)).coerceIn(0.15f, 1f)
            val anim = 0.55f + 0.45f * sin(phase + i * 0.7f)
            val boost = if (transmitting) 1.0f else 0.72f
            val ratio = (focus * anim * boost).coerceIn(0.12f, 1f)
            val barHeight = size.height * ratio
            val barColor = when {
                transmitting && dist < 3f -> LcarsMars
                dist < 2.2f -> LcarsButterscotch
                dist < 5f -> LcarsCyan
                else -> LcarsViolet.copy(alpha = 0.65f)
            }
            drawRoundRect(
                color = barColor,
                topLeft = Offset(i * (barWidth + gap), size.height - barHeight),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
            )
        }
    }
}
