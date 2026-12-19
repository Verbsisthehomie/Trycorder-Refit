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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trycorder.lcars.R
import com.trycorder.lcars.model.LcarsColorVariant
import com.trycorder.lcars.model.NetMonState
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
import com.trycorder.lcars.ui.theme.LcarsSpaceWhite
import com.trycorder.lcars.ui.theme.LcarsStatusGreen
import com.trycorder.lcars.ui.theme.LcarsViolet
import java.util.Locale

@Composable
fun NetMonModuleScreen(
    netMon: NetMonState,
    onProbeTargetChange: (String) -> Unit,
    onRunProbe: () -> Unit,
    onSweepLan: () -> Unit,
    modifier: Modifier = Modifier
) {
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = LcarsCyan,
        unfocusedBorderColor = LcarsBorderSubtle,
        focusedTextColor = LcarsButterscotch,
        unfocusedTextColor = LcarsSpaceWhite,
        cursorColor = LcarsButterscotch
    )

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
                text = stringResource(R.string.netmon_header),
                style = MaterialTheme.typography.labelMedium,
                color = LcarsCyan
            )
            LcarsStatusChip(
                label = if (netMon.isConnected) netMon.transportType else "OFFLINE",
                color = if (netMon.isConnected) LcarsStatusGreen else LcarsMars
            )
        }

        // Live Bandwidth Throughput Oscilloscope
        LcarsCard(
            title = "REAL-TIME THROUGHPUT (RX / TX)",
            accentColor = LcarsCyan,
            trailingBadge = {
                Text(
                    text = "↓${String.format(Locale.US, "%.1f", netMon.rxRateKbps)} / ↑${String.format(Locale.US, "%.1f", netMon.txRateKbps)} KB/s",
                    style = MaterialTheme.typography.labelSmall,
                    color = LcarsButterscotch
                )
            }
        ) {
            BandwidthGraphCanvas(
                rxHistory = netMon.rxHistory,
                txHistory = netMon.txHistory,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(82.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MetricCol("LINK DOWN", "${netMon.linkDownMbps} Mbps", LcarsCyan)
                MetricCol("LINK UP", "${netMon.linkUpMbps} Mbps", LcarsViolet)
                MetricCol("SESSION RX", String.format(Locale.US, "%.1f MB", netMon.totalRxMb), LcarsButterscotch)
                MetricCol("SESSION TX", String.format(Locale.US, "%.1f MB", netMon.totalTxMb), LcarsGold)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LcarsStatusChip(
                    label = if (netMon.isValidated) "INTERNET OK" else "UNVALIDATED",
                    color = if (netMon.isValidated) LcarsStatusGreen else LcarsGold
                )
                LcarsStatusChip(
                    label = if (netMon.isUnmetered) "UNMETERED" else "METERED",
                    color = if (netMon.isUnmetered) LcarsCyan else LcarsButterscotch
                )
            }
        }

        // Active Interfaces & DNS
        LcarsCard(
            title = "ACTIVE INTERFACES & DNS",
            accentColor = LcarsButterscotch
        ) {
            if (netMon.dnsServers.isNotEmpty()) {
                Text(
                    text = "DNS: ${netMon.dnsServers.joinToString(", ")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = LcarsCyan
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
            if (netMon.interfaces.isEmpty()) {
                Text(
                    text = "NO ACTIVE NETWORK INTERFACES DETECTED",
                    style = MaterialTheme.typography.bodySmall,
                    color = LcarsMutedText
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    netMon.interfaces.forEach { iface ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(LcarsPanelBg)
                                .border(1.dp, LcarsBorderSubtle, RoundedCornerShape(8.dp))
                                .padding(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = iface.name.uppercase(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = LcarsButterscotch
                                )
                                Text(
                                    text = "MTU ${iface.mtu}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LcarsMutedText
                                )
                            }
                            Text(
                                text = "IPv4: ${iface.ipv4}",
                                style = MaterialTheme.typography.bodySmall,
                                color = LcarsSpaceWhite
                            )
                            iface.ipv6?.let { v6 ->
                                Text(
                                    text = "IPv6: $v6",
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                                    color = LcarsMutedText
                                )
                            }
                        }
                    }
                }
            }
        }

        // Latency & DNS Probe
        LcarsCard(
            title = "HOST LATENCY & DNS PROBE",
            accentColor = LcarsViolet
        ) {
            OutlinedTextField(
                value = netMon.probeTarget,
                onValueChange = onProbeTargetChange,
                placeholder = { Text("Host or IP (e.g. 8.8.8.8, google.com)") },
                singleLine = true,
                colors = fieldColors,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("netmon_probe_input")
            )
            Spacer(modifier = Modifier.height(8.dp))
            LcarsButton(
                text = if (netMon.isProbing) "PROBING..." else "RUN LATENCY PROBE",
                onClick = onRunProbe,
                enabled = !netMon.isProbing,
                colorVariant = LcarsColorVariant.VIOLET,
                compact = true,
                modifier = Modifier.fillMaxWidth(),
                testTag = "netmon_probe_button"
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = netMon.probeResult,
                style = MaterialTheme.typography.bodySmall,
                color = LcarsCyan
            )
        }

        LcarsDividerBar(primaryColor = LcarsCyan, secondaryColor = LcarsGold)

        // Local Subnet /24 Host Sweep
        LcarsCard(
            title = "LOCAL SUBNET HOST SWEEP (${netMon.lanHosts.size})",
            accentColor = LcarsGold,
            trailingBadge = {
                LcarsButton(
                    text = if (netMon.isSweepingLan) "SWEEPING..." else "SWEEP /24",
                    onClick = onSweepLan,
                    enabled = !netMon.isSweepingLan,
                    colorVariant = LcarsColorVariant.GOLD,
                    compact = true,
                    testTag = "netmon_sweep_lan_button"
                )
            }
        ) {
            if (netMon.lanHosts.isEmpty()) {
                Text(
                    text = "Tap SWEEP /24 to discover active hosts on your Wi-Fi subnet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LcarsMutedText
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    netMon.lanHosts.forEach { host ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(LcarsPanelBg)
                                .border(1.dp, LcarsBorderSubtle, RoundedCornerShape(6.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = host.ip,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = LcarsButterscotch
                                )
                                Text(
                                    text = host.hostname,
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                                    color = LcarsMutedText
                                )
                            }
                            LcarsStatusChip(label = "${host.latencyMs} ms", color = LcarsStatusGreen)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricCol(label: String, value: String, color: androidx.compose.ui.graphics.Color) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
            color = LcarsMutedText
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = color
        )
    }
}

@Composable
private fun BandwidthGraphCanvas(
    rxHistory: List<Float>,
    txHistory: List<Float>,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val maxVal = maxOf(
            rxHistory.maxOrNull() ?: 10f,
            txHistory.maxOrNull() ?: 10f,
            10f
        )

        for (i in 1..3) {
            val y = h * (i / 4f)
            drawLine(LcarsBorderSubtle.copy(alpha = 0.45f), Offset(0f, y), Offset(w, y), 1f)
        }

        fun drawSeries(data: List<Float>, color: androidx.compose.ui.graphics.Color) {
            if (data.size < 2) return
            val path = Path()
            data.forEachIndexed { idx, value ->
                val x = (idx.toFloat() / (data.size - 1)) * w
                val y = h - ((value / maxVal).coerceIn(0f, 1f) * (h * 0.88f) + h * 0.06f)
                if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, color = color, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
        }

        drawSeries(txHistory, LcarsButterscotch)
        drawSeries(rxHistory, LcarsCyan)
    }
}
