package com.trycorder.lcars.ui.screens.modules

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trycorder.lcars.R
import com.trycorder.lcars.model.LcarsColorVariant
import com.trycorder.lcars.model.ShieldSector
import com.trycorder.lcars.ui.components.LcarsButton
import com.trycorder.lcars.ui.components.LcarsCard
import com.trycorder.lcars.ui.components.LcarsDividerBar
import com.trycorder.lcars.ui.components.LcarsSegmentedMeter
import com.trycorder.lcars.ui.components.LcarsStatusChip
import com.trycorder.lcars.ui.theme.LcarsBorderSubtle
import com.trycorder.lcars.ui.theme.LcarsButterscotch
import com.trycorder.lcars.ui.theme.LcarsCyan
import com.trycorder.lcars.ui.theme.LcarsGold
import com.trycorder.lcars.ui.theme.LcarsGray
import com.trycorder.lcars.ui.theme.LcarsMars
import com.trycorder.lcars.ui.theme.LcarsMutedText
import com.trycorder.lcars.ui.theme.LcarsPanelBg
import com.trycorder.lcars.ui.theme.LcarsStatusGreen
import com.trycorder.lcars.ui.theme.LcarsViolet
import java.util.Locale

@Composable
fun ShieldModuleScreen(
    shieldStrength: Int,
    shieldsActive: Boolean,
    shieldFrequency: Float,
    powerDraw: Float,
    sectors: List<ShieldSector>,
    onToggleShields: () -> Unit,
    onModulate: () -> Unit,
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
                    if (shieldsActive) R.string.shield_system_active else R.string.shield_system_standby
                ),
                style = MaterialTheme.typography.labelMedium,
                color = if (shieldsActive) LcarsCyan else LcarsMars
            )
            LcarsStatusChip(
                label = if (shieldsActive) "ONLINE" else "OFFLINE",
                color = if (shieldsActive) LcarsStatusGreen else LcarsMars
            )
        }

        // Elliptical Deflector Shield Matrix Visualizer
        LcarsCard(
            title = stringResource(R.string.shield_status_title),
            accentColor = if (shieldsActive) LcarsCyan else LcarsMars
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(126.dp)
                ) {
                    ShieldMatrixCanvas(
                        sectors = sectors,
                        active = shieldsActive,
                        modifier = Modifier.size(126.dp)
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "$shieldStrength%",
                            style = MaterialTheme.typography.headlineMedium,
                            color = if (shieldsActive) LcarsButterscotch else LcarsGray
                        )
                        Text(
                            text = "GRID",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            color = LcarsMutedText
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.shield_structural_integrity),
                        style = MaterialTheme.typography.labelSmall,
                        color = LcarsMutedText
                    )
                    LcarsSegmentedMeter(
                        fraction = shieldStrength / 100f,
                        activeColor = if (shieldStrength > 50) LcarsCyan else LcarsMars,
                        peakColor = LcarsStatusGreen,
                        segments = 14,
                        height = 10.dp
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = stringResource(R.string.shield_frequency),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = LcarsMutedText
                            )
                            Text(
                                text = String.format(Locale.US, "%.1f MHz", shieldFrequency),
                                style = MaterialTheme.typography.titleMedium,
                                color = LcarsButterscotch
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = stringResource(R.string.shield_power_draw),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = LcarsMutedText
                            )
                            Text(
                                text = String.format(Locale.US, "%.1f%%", powerDraw),
                                style = MaterialTheme.typography.titleMedium,
                                color = LcarsGold
                            )
                        }
                    }
                }
            }
        }

        // Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LcarsButton(
                text = stringResource(if (shieldsActive) R.string.shield_btn_lower else R.string.shield_btn_raise),
                onClick = onToggleShields,
                colorVariant = if (shieldsActive) LcarsColorVariant.MARS else LcarsColorVariant.BLUEY,
                modifier = Modifier.weight(1f),
                testTag = "shield_toggle_button"
            )
            LcarsButton(
                text = stringResource(R.string.shield_btn_modulate),
                onClick = onModulate,
                colorVariant = LcarsColorVariant.GOLD,
                modifier = Modifier.weight(1f),
                testTag = "shield_modulate_button"
            )
        }

        LcarsDividerBar(primaryColor = LcarsMars, secondaryColor = LcarsCyan)

        // 6 Shield Sectors Readout
        LcarsCard(
            title = stringResource(R.string.shield_sectors_title),
            accentColor = LcarsViolet
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                sectors.chunked(3).forEach { rowSectors ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowSectors.forEach { sector ->
                            val sectorColor = when {
                                !shieldsActive -> LcarsGray
                                sector.strength >= 80 -> LcarsCyan
                                sector.strength >= 60 -> LcarsButterscotch
                                else -> LcarsMars
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(LcarsPanelBg)
                                    .border(1.dp, sectorColor.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                                    .padding(vertical = 8.dp, horizontal = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = sector.name,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = LcarsMutedText
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "${sector.strength}%",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = sectorColor
                                )
                            }
                        }
                    }
                }
            }
        }

        Text(
            text = stringResource(R.string.shield_footer),
            style = MaterialTheme.typography.labelSmall,
            color = LcarsMutedText,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
    }
}

@Composable
private fun ShieldMatrixCanvas(
    sectors: List<ShieldSector>,
    active: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val strokePx = 6.dp.toPx()
        val inset = strokePx + 4.dp.toPx()
        val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
        val topLeft = Offset(inset, inset)

        // Inner hull ring
        drawCircle(
            color = LcarsBorderSubtle,
            radius = arcSize.minDimension * 0.34f,
            center = Offset(size.width / 2f, size.height / 2f),
            style = Stroke(width = 1.5.dp.toPx())
        )

        val count = sectors.size.coerceAtLeast(6)
        val segmentSweep = 360f / count
        val gapDeg = 10f

        sectors.forEachIndexed { idx, sector ->
            val startAngle = -90f - (segmentSweep / 2f) + idx * segmentSweep + (gapDeg / 2f)
            val sweep = segmentSweep - gapDeg
            val alpha = if (active) (sector.strength / 100f).coerceIn(0.25f, 1f) else 0.15f
            val color = when {
                !active -> LcarsGray
                sector.strength >= 80 -> LcarsCyan
                sector.strength >= 65 -> LcarsButterscotch
                else -> LcarsMars
            }
            drawArc(
                color = color.copy(alpha = alpha),
                startAngle = startAngle,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
        }
    }
}
