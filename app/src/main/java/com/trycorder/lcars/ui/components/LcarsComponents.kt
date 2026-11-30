package com.trycorder.lcars.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trycorder.lcars.model.LcarsColorVariant
import com.trycorder.lcars.ui.theme.LcarsAmber
import com.trycorder.lcars.ui.theme.LcarsBlack
import com.trycorder.lcars.ui.theme.LcarsBlue
import com.trycorder.lcars.ui.theme.LcarsBluey
import com.trycorder.lcars.ui.theme.LcarsBorderSubtle
import com.trycorder.lcars.ui.theme.LcarsButterscotch
import com.trycorder.lcars.ui.theme.LcarsCyan
import com.trycorder.lcars.ui.theme.LcarsGold
import com.trycorder.lcars.ui.theme.LcarsGray
import com.trycorder.lcars.ui.theme.LcarsMars
import com.trycorder.lcars.ui.theme.LcarsPanelBg
import com.trycorder.lcars.ui.theme.LcarsPanelElevated
import com.trycorder.lcars.ui.theme.LcarsSpaceWhite
import com.trycorder.lcars.ui.theme.LcarsTrackBg
import com.trycorder.lcars.ui.theme.LcarsViolet

fun LcarsColorVariant.containerColor(): Color = when (this) {
    LcarsColorVariant.BUTTERSCOTCH -> LcarsButterscotch
    LcarsColorVariant.BLUEY -> LcarsBluey
    LcarsColorVariant.VIOLET -> LcarsViolet
    LcarsColorVariant.GOLD -> LcarsGold
    LcarsColorVariant.MARS -> LcarsMars
    LcarsColorVariant.BLUE -> LcarsBlue
    LcarsColorVariant.GRAY -> LcarsGray
}

fun LcarsColorVariant.contentColor(): Color = when (this) {
    LcarsColorVariant.MARS, LcarsColorVariant.BLUE, LcarsColorVariant.GRAY -> LcarsSpaceWhite
    else -> LcarsBlack
}

enum class LcarsElbowPosition {
    TOP_LEFT,
    BOTTOM_LEFT
}

/**
 * Signature Modern 25th-Century LCARS Swept Elbow Frame
 * Draws a crisp outer radius sweep with a concave inner fillet connecting a left vertical pillar
 * into a horizontal command bar.
 */
@Composable
fun LcarsSweptElbow(
    color: Color,
    position: LcarsElbowPosition,
    pillarWidth: Dp = 84.dp,
    barHeight: Dp = 24.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val pW = pillarWidth.toPx().coerceAtMost(w * 0.7f)
        val bH = barHeight.toPx().coerceAtMost(h * 0.7f)
        val outerR = minOf(pW * 0.45f, h * 0.8f)
        val innerR = minOf((w - pW).coerceAtLeast(8f) * 0.45f, (h - bH).coerceAtLeast(8f) * 0.85f)

        val path = Path()
        if (position == LcarsElbowPosition.TOP_LEFT) {
            path.moveTo(0f, h)
            path.lineTo(0f, outerR)
            path.arcTo(
                rect = Rect(0f, 0f, outerR * 2f, outerR * 2f),
                startAngleDegrees = 180f,
                sweepAngleDegrees = 90f,
                forceMoveTo = false
            )
            path.lineTo(w, 0f)
            path.lineTo(w, bH)
            path.lineTo(pW + innerR, bH)
            path.arcTo(
                rect = Rect(pW, bH, pW + innerR * 2f, bH + innerR * 2f),
                startAngleDegrees = 270f,
                sweepAngleDegrees = -90f,
                forceMoveTo = false
            )
            path.lineTo(pW, h)
            path.close()
        } else {
            path.moveTo(0f, 0f)
            path.lineTo(pW, 0f)
            path.lineTo(pW, h - bH - innerR)
            path.arcTo(
                rect = Rect(pW, h - bH - innerR * 2f, pW + innerR * 2f, h - bH),
                startAngleDegrees = 180f,
                sweepAngleDegrees = -90f,
                forceMoveTo = false
            )
            path.lineTo(w, h - bH)
            path.lineTo(w, h)
            path.lineTo(outerR, h)
            path.arcTo(
                rect = Rect(0f, h - outerR * 2f, outerR * 2f, h),
                startAngleDegrees = 90f,
                sweepAngleDegrees = 90f,
                forceMoveTo = false
            )
            path.close()
        }
        drawPath(path = path, color = color)
    }
}

/**
 * Modern LCARS Pill Button with 48dp minimum touch target, crisp typography, and optional pulse.
 */
@Composable
fun LcarsButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    colorVariant: LcarsColorVariant = LcarsColorVariant.BUTTERSCOTCH,
    enabled: Boolean = true,
    selected: Boolean = false,
    compact: Boolean = false,
    testTag: String? = null
) {
    val bgColor by animateColorAsState(
        targetValue = if (enabled) colorVariant.containerColor() else LcarsGray.copy(alpha = 0.35f),
        animationSpec = tween(180),
        label = "lcars_btn_bg"
    )
    val fgColor = if (enabled) colorVariant.contentColor() else LcarsSpaceWhite.copy(alpha = 0.45f)
    val shape = CircleShape
    val interactionSource = remember { MutableInteractionSource() }

    Surface(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = if (compact) 44.dp else 48.dp)
            .clip(shape)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = ripple(color = LcarsSpaceWhite),
                onClick = onClick
            ),
        shape = shape,
        color = bgColor,
        border = if (selected) BorderStroke(2.dp, LcarsSpaceWhite) else null
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(
                horizontal = if (compact) 12.dp else 16.dp,
                vertical = if (compact) 8.dp else 10.dp
            )
        ) {
            Text(
                text = text.uppercase(),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = if (compact) 12.sp else 14.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = fgColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Modern 25th-Century LCARS Rail Module Tab with numeric prefix and inner luminous bar.
 */
@Composable
fun LcarsRailButton(
    indexLabel: String,
    label: String,
    colorVariant: LcarsColorVariant,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val accent = colorVariant.containerColor()
    val bgColor by animateColorAsState(
        targetValue = if (selected) accent else accent.copy(alpha = 0.22f),
        animationSpec = tween(180),
        label = "rail_bg"
    )
    val textColor = if (selected) colorVariant.contentColor() else accent
    val shape = RoundedCornerShape(topStart = 2.dp, bottomStart = 2.dp, topEnd = 16.dp, bottomEnd = 16.dp)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(shape)
            .background(bgColor)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) LcarsSpaceWhite.copy(alpha = 0.85f) else accent.copy(alpha = 0.55f),
                shape = shape
            )
            .testTag(testTag)
            .clickable(onClick = onClick)
            .padding(end = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left structural indicator bar
        Box(
            modifier = Modifier
                .width(5.dp)
                .fillMaxHeight()
                .background(if (selected) LcarsSpaceWhite else accent)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.End
        ) {
            Text(
                text = indexLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = textColor.copy(alpha = 0.8f),
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Modern Luminous Segmented LCARS Divider Bar
 */
@Composable
fun LcarsDividerBar(
    primaryColor: Color = MaterialTheme.colorScheme.primary,
    secondaryColor: Color = LcarsCyan,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(5.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .width(28.dp)
                .fillMaxHeight()
                .clip(CircleShape)
                .background(primaryColor)
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(CircleShape)
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(primaryColor, secondaryColor, LcarsViolet)
                    )
                )
        )
        Box(
            modifier = Modifier
                .width(14.dp)
                .fillMaxHeight()
                .clip(CircleShape)
                .background(LcarsViolet)
        )
    }
}

/**
 * Modern 25th-Century Holographic LCARS Telemetry Card/Panel
 */
@Composable
fun LcarsCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    accentColor: Color = LcarsCyan,
    trailingBadge: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(LcarsPanelElevated.copy(alpha = 0.88f), LcarsPanelBg)
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(accentColor.copy(alpha = 0.75f), LcarsBorderSubtle, accentColor.copy(alpha = 0.35f))
                ),
                shape = RoundedCornerShape(12.dp)
            )
            .padding(14.dp)
    ) {
        if (title != null || trailingBadge != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (title != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .width(10.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(accentColor)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = title.uppercase(),
                            style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
                            color = accentColor
                        )
                    }
                }
                if (trailingBadge != null) {
                    trailingBadge()
                }
            }
        }
        content()
    }
}

/**
 * Modern Trek Segmented LED Telemetry Bar (replaces generic flat progress bars)
 */
@Composable
fun LcarsSegmentedMeter(
    fraction: Float,
    activeColor: Color = LcarsButterscotch,
    peakColor: Color = LcarsCyan,
    segments: Int = 18,
    height: Dp = 10.dp,
    modifier: Modifier = Modifier
) {
    val clamped = fraction.coerceIn(0f, 1f)
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        val gap = 3.dp.toPx()
        val totalGaps = gap * (segments - 1)
        val segWidth = ((size.width - totalGaps) / segments).coerceAtLeast(2f)
        val litCount = (clamped * segments).toInt()

        for (i in 0 until segments) {
            val left = i * (segWidth + gap)
            val isLit = i < litCount
            val color = if (isLit) {
                val ratio = i.toFloat() / (segments - 1).coerceAtLeast(1)
                if (ratio > 0.75f) peakColor else activeColor
            } else {
                LcarsTrackBg
            }
            drawRoundRect(
                color = color,
                topLeft = Offset(left, 0f),
                size = Size(segWidth, size.height),
                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
            )
        }
    }
}

@Composable
fun BlinkingIndicatorDot(
    color: Color,
    active: Boolean,
    fast: Boolean = false,
    size: Dp = 10.dp
) {
    val alpha = if (active) {
        val transition = rememberInfiniteTransition(label = "dot_blink")
        val value by transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.2f,
            animationSpec = infiniteRepeatable(
                animation = tween(if (fast) 350 else 800),
                repeatMode = RepeatMode.Reverse
            ),
            label = "dot_alpha"
        )
        value
    } else {
        1f
    }

    Box(
        modifier = Modifier
            .size(size)
            .alpha(alpha)
            .clip(CircleShape)
            .background(if (active) color else LcarsGray)
    )
}

@Composable
fun BlinkingText(
    text: String,
    color: Color,
    durationMs: Int = 900,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "text_blink")
    val alpha by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMs),
            repeatMode = RepeatMode.Reverse
        ),
        label = "text_alpha"
    )

    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = color,
        modifier = modifier.alpha(alpha)
    )
}

@Composable
fun LcarsStatusChip(
    label: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.16f))
            .border(1.dp, color.copy(alpha = 0.7f), CircleShape)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = color
        )
    }
}
