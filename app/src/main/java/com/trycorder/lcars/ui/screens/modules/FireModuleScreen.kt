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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.trycorder.lcars.R
import com.trycorder.lcars.model.LcarsColorVariant
import com.trycorder.lcars.ui.components.BlinkingIndicatorDot
import com.trycorder.lcars.ui.components.BlinkingText
import com.trycorder.lcars.ui.components.LcarsButton
import com.trycorder.lcars.ui.components.LcarsCard
import com.trycorder.lcars.ui.components.LcarsDividerBar
import com.trycorder.lcars.ui.components.LcarsSegmentedMeter
import com.trycorder.lcars.ui.theme.LcarsButterscotch
import com.trycorder.lcars.ui.theme.LcarsCyan
import com.trycorder.lcars.ui.theme.LcarsGold
import com.trycorder.lcars.ui.theme.LcarsGray
import com.trycorder.lcars.ui.theme.LcarsMars
import com.trycorder.lcars.ui.theme.LcarsMutedText
import com.trycorder.lcars.ui.theme.LcarsViolet
import java.text.NumberFormat
import java.util.Locale

@Composable
fun FireModuleScreen(
    phaserCharge: Int,
    torpedoCount: Int,
    targetLocked: Boolean,
    targetRangeKm: Int,
    targetBearing: String,
    onToggleLock: () -> Unit,
    onFirePhasers: () -> Unit,
    onLaunchTorpedo: () -> Unit,
    onRecharge: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(R.string.fire_weapons_armed),
            style = MaterialTheme.typography.labelMedium,
            color = LcarsMars
        )

        // Tactical Reticle + Target Acquisition Card
        LcarsCard(
            title = stringResource(R.string.fire_target_acquisition),
            accentColor = if (targetLocked) LcarsMars else LcarsViolet,
            trailingBadge = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BlinkingIndicatorDot(color = LcarsMars, active = targetLocked, fast = true)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(
                            if (targetLocked) R.string.fire_target_locked else R.string.fire_no_target
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (targetLocked) LcarsMars else LcarsMutedText
                    )
                }
            }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                TacticalReticleCanvas(
                    locked = targetLocked,
                    modifier = Modifier.size(96.dp)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TacticalReadoutRow(
                        label = stringResource(R.string.fire_range_label),
                        value = "${NumberFormat.getNumberInstance(Locale.US).format(targetRangeKm)} km"
                    )
                    TacticalReadoutRow(
                        label = stringResource(R.string.fire_bearing_label),
                        value = targetBearing
                    )
                    TacticalReadoutRow(
                        label = stringResource(R.string.fire_lock_time_label),
                        value = if (targetLocked) "0.4 seconds" else "3.2 seconds"
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    LcarsButton(
                        text = stringResource(
                            if (targetLocked) R.string.fire_btn_release else R.string.fire_btn_lock
                        ),
                        onClick = onToggleLock,
                        colorVariant = if (targetLocked) LcarsColorVariant.GOLD else LcarsColorVariant.VIOLET,
                        compact = true,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "fire_lock_target_button"
                    )
                }
            }
        }

        // Phaser & Torpedo Status Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LcarsCard(
                title = stringResource(R.string.fire_phaser_array),
                accentColor = LcarsMars,
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = "$phaserCharge%",
                    style = MaterialTheme.typography.headlineMedium,
                    color = LcarsButterscotch
                )
                Spacer(modifier = Modifier.height(6.dp))
                LcarsSegmentedMeter(
                    fraction = phaserCharge / 100f,
                    activeColor = LcarsButterscotch,
                    peakColor = LcarsMars,
                    segments = 10,
                    height = 8.dp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.fire_charge_status),
                    style = MaterialTheme.typography.labelSmall,
                    color = LcarsMutedText
                )
            }

            LcarsCard(
                title = stringResource(R.string.fire_photon_torpedoes),
                accentColor = LcarsGold,
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = torpedoCount.toString(),
                    style = MaterialTheme.typography.headlineMedium,
                    color = LcarsGold
                )
                Spacer(modifier = Modifier.height(6.dp))
                LcarsSegmentedMeter(
                    fraction = (torpedoCount / 12f).coerceIn(0f, 1f),
                    activeColor = LcarsGold,
                    peakColor = LcarsMars,
                    segments = 12,
                    height = 8.dp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.fire_ready_to_fire),
                    style = MaterialTheme.typography.labelSmall,
                    color = LcarsMutedText
                )
            }
        }

        LcarsDividerBar(primaryColor = LcarsMars, secondaryColor = LcarsGold)

        // Primary Weapons Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LcarsButton(
                text = stringResource(R.string.fire_btn_phasers),
                onClick = onFirePhasers,
                enabled = phaserCharge >= 20,
                colorVariant = LcarsColorVariant.MARS,
                modifier = Modifier.weight(1f),
                testTag = "fire_phasers_button"
            )
            LcarsButton(
                text = stringResource(R.string.fire_btn_torpedo),
                onClick = onLaunchTorpedo,
                enabled = torpedoCount > 0,
                colorVariant = LcarsColorVariant.BUTTERSCOTCH,
                modifier = Modifier.weight(1f),
                testTag = "fire_torpedo_button"
            )
        }

        if (phaserCharge < 50 || torpedoCount < 6) {
            LcarsButton(
                text = stringResource(R.string.fire_btn_recharge),
                onClick = onRecharge,
                colorVariant = LcarsColorVariant.BLUEY,
                compact = true,
                modifier = Modifier.fillMaxWidth(),
                testTag = "fire_recharge_button"
            )
        }

        BlinkingText(
            text = stringResource(R.string.fire_warning_armed),
            color = LcarsMars,
            durationMs = 1100,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
    }
}

@Composable
private fun TacticalReadoutRow(
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = LcarsMutedText
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = LcarsButterscotch
        )
    }
}

@Composable
private fun TacticalReticleCanvas(
    locked: Boolean,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "reticle")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (locked) 2600 else 8000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "reticle_rot"
    )

    Canvas(modifier = modifier) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val r = minOf(size.width, size.height) * 0.42f
        val accent = if (locked) LcarsMars else LcarsCyan

        // Crosshairs
        drawLine(accent.copy(alpha = 0.5f), Offset(c.x - r, c.y), Offset(c.x + r, c.y), 1.5.dp.toPx())
        drawLine(accent.copy(alpha = 0.5f), Offset(c.x, c.y - r), Offset(c.x, c.y + r), 1.5.dp.toPx())

        // Rotating outer lock arcs
        rotate(degrees = angle, pivot = c) {
            val arcInset = 6.dp.toPx()
            val arcSize = Size(size.width - arcInset * 2, size.height - arcInset * 2)
            for (i in 0 until 4) {
                drawArc(
                    color = accent,
                    startAngle = i * 90f + 15f,
                    sweepAngle = 55f,
                    useCenter = false,
                    topLeft = Offset(arcInset, arcInset),
                    size = arcSize,
                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }

        drawCircle(
            color = if (locked) LcarsMars else LcarsGray,
            radius = r * 0.28f,
            center = c,
            style = Stroke(width = 2.dp.toPx())
        )
        drawCircle(
            color = if (locked) LcarsGold else LcarsCyan,
            radius = 3.5.dp.toPx(),
            center = c
        )
    }
}
