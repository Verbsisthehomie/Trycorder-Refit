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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trycorder.lcars.model.LcarsColorVariant
import com.trycorder.lcars.model.WardriveApEntry
import com.trycorder.lcars.model.WifiBand
import com.trycorder.lcars.ui.components.LcarsButton
import com.trycorder.lcars.ui.components.LcarsCard
import com.trycorder.lcars.ui.components.LcarsStatusChip
import com.trycorder.lcars.ui.theme.LcarsBlack
import com.trycorder.lcars.ui.theme.LcarsBorderSubtle
import com.trycorder.lcars.ui.theme.LcarsButterscotch
import com.trycorder.lcars.ui.theme.LcarsCyan
import com.trycorder.lcars.ui.theme.LcarsGold
import com.trycorder.lcars.ui.theme.LcarsMars
import com.trycorder.lcars.ui.theme.LcarsMutedText
import com.trycorder.lcars.ui.theme.LcarsStatusGreen
import kotlin.math.abs

/**
 * Live Wi-Fi Channel Congestion Analyzer plotting overlapping RF spectral lobes
 * for 2.4 GHz, 5 GHz, and 6 GHz access points captured during Wardriving.
 */
@Composable
fun WifiChannelAnalyzerCard(
    accessPoints: List<WardriveApEntry>,
    selectedBand: WifiBand,
    onSelectBand: (WifiBand) -> Unit,
    modifier: Modifier = Modifier
) {
    val bandAps = accessPoints.filter { ap ->
        when (selectedBand) {
            WifiBand.BAND_24 -> ap.frequencyMhz in 2400..2500
            WifiBand.BAND_5 -> ap.frequencyMhz in 5000..5925
            WifiBand.BAND_6 -> ap.frequencyMhz > 5925
        }
    }

    val minCh: Float
    val maxCh: Float
    val halfWidthCh: Float
    val axisLabels: List<String>
    val recommendedSummary: String

    when (selectedBand) {
        WifiBand.BAND_24 -> {
            minCh = 0f; maxCh = 15f; halfWidthCh = 2.2f
            axisLabels = listOf("CH 1", "CH 4", "CH 6", "CH 9", "CH 11", "CH 14")
            // Score non-overlapping 2.4 GHz channels 1, 6, 11 by overlapping AP interference
            val scores = listOf(1, 6, 11).associateWith { ch ->
                bandAps.sumOf { ap ->
                    val dist = abs(ap.channel - ch)
                    if (dist <= 3) ((ap.rssi + 105).coerceAtLeast(5) * (4 - dist)) else 0
                }
            }
            val best = scores.minByOrNull { it.value }?.key ?: 1
            recommendedSummary = if (bandAps.isEmpty()) "AWAITING 2.4 GHz SCAN" else "CLEANEST 2.4G: CH $best"
        }
        WifiBand.BAND_5 -> {
            minCh = 30f; maxCh = 172f; halfWidthCh = 4.5f
            axisLabels = listOf("36", "48", "64", "100", "149", "165")
            val candidates = listOf(36, 40, 44, 48, 149, 153, 157, 161)
            val best = candidates.minByOrNull { ch ->
                bandAps.count { abs(it.channel - ch) <= 4 }
            } ?: 36
            recommendedSummary = if (bandAps.isEmpty()) "AWAITING 5 GHz SCAN" else "CLEANEST 5G: CH $best"
        }
        WifiBand.BAND_6 -> {
            minCh = 1f; maxCh = 235f; halfWidthCh = 8f
            axisLabels = listOf("1", "37", "85", "133", "181", "229")
            val best = listOf(1, 37, 69, 101, 133, 165).minByOrNull { ch ->
                bandAps.count { abs(it.channel - ch) <= 8 }
            } ?: 37
            recommendedSummary = if (bandAps.isEmpty()) "AWAITING 6 GHz SCAN" else "CLEANEST 6G: CH $best"
        }
    }

    LcarsCard(
        title = "WI-FI CHANNEL CONGESTION ANALYZER (${bandAps.size})",
        accentColor = LcarsCyan,
        trailingBadge = {
            LcarsStatusChip(
                label = recommendedSummary,
                color = if (bandAps.isEmpty()) LcarsMutedText else LcarsStatusGreen
            )
        },
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            WifiBand.entries.forEach { band ->
                LcarsButton(
                    text = band.label,
                    onClick = { onSelectBand(band) },
                    colorVariant = LcarsColorVariant.BLUEY,
                    compact = true,
                    selected = selectedBand == band,
                    modifier = Modifier.weight(1f),
                    testTag = "wifi_band_${band.name.lowercase()}"
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(LcarsBlack)
                .border(1.dp, LcarsBorderSubtle, RoundedCornerShape(8.dp))
                .padding(horizontal = 6.dp, vertical = 8.dp)
        ) {
            val w = size.width
            val h = size.height

            // Horizontal RSSI grid (-40, -60, -80 dBm)
            for (g in 1..3) {
                val y = h * (g / 4f)
                drawLine(
                    color = LcarsBorderSubtle.copy(alpha = 0.45f),
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1f
                )
            }

            // Draw overlapping parabolic spectral lobes per AP
            val span = (maxCh - minCh).coerceAtLeast(1f)
            bandAps.take(40).forEach { ap ->
                val centerNorm = ((ap.channel - minCh) / span).coerceIn(0.02f, 0.98f)
                val halfNorm = (halfWidthCh / span).coerceAtLeast(0.03f)
                val heightFrac = ((ap.rssi + 100f) / 70f).coerceIn(0.08f, 0.96f)
                val peakY = h * (1f - heightFrac)

                val lobeColor: Color = when (ap.authSummary) {
                    "OPEN" -> LcarsMars
                    "WPA3" -> LcarsStatusGreen
                    "WEP", "WPA" -> LcarsGold
                    else -> LcarsCyan
                }

                val leftX = ((centerNorm - halfNorm) * w).coerceAtLeast(0f)
                val rightX = ((centerNorm + halfNorm) * w).coerceAtMost(w)
                val centerX = centerNorm * w

                val fillPath = Path().apply {
                    moveTo(leftX, h)
                    cubicTo(
                        leftX + (centerX - leftX) * 0.45f, peakY,
                        centerX + (rightX - centerX) * 0.55f, peakY,
                        rightX, h
                    )
                    close()
                }
                drawPath(path = fillPath, color = lobeColor.copy(alpha = 0.16f))

                val strokePath = Path().apply {
                    moveTo(leftX, h)
                    cubicTo(
                        leftX + (centerX - leftX) * 0.45f, peakY,
                        centerX + (rightX - centerX) * 0.55f, peakY,
                        rightX, h
                    )
                }
                drawPath(
                    path = strokePath,
                    color = lobeColor,
                    style = Stroke(width = 2.4f, cap = StrokeCap.Round)
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            axisLabels.forEach { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = LcarsMutedText
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "COLORS: RED=OPEN • CYAN=WPA2 • GREEN=WPA3 • GOLD=WEP/WPA  |  HEIGHT = RSSI (-100 to -30 dBm)",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
            color = LcarsButterscotch
        )
    }
}
