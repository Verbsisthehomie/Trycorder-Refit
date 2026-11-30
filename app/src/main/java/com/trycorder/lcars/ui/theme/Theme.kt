package com.trycorder.lcars.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import com.trycorder.lcars.model.AlertLevel

private val ModernLcarsDarkScheme = darkColorScheme(
    primary = LcarsButterscotch,
    onPrimary = LcarsBlack,
    primaryContainer = LcarsAmber,
    onPrimaryContainer = LcarsBlack,
    secondary = LcarsCyan,
    onSecondary = LcarsBlack,
    secondaryContainer = LcarsBlue,
    onSecondaryContainer = LcarsSpaceWhite,
    tertiary = LcarsViolet,
    onTertiary = LcarsBlack,
    error = LcarsMars,
    onError = LcarsSpaceWhite,
    background = LcarsVoid,
    onBackground = LcarsSpaceWhite,
    surface = LcarsPanelBg,
    onSurface = LcarsSpaceWhite,
    surfaceVariant = LcarsPanelElevated,
    onSurfaceVariant = LcarsMutedText,
    outline = LcarsBorderSubtle,
    outlineVariant = LcarsGray
)

@Composable
fun TrycorderTheme(
    alertLevel: AlertLevel = AlertLevel.NORMAL,
    content: @Composable () -> Unit
) {
    val scheme = when (alertLevel) {
        AlertLevel.NORMAL -> ModernLcarsDarkScheme
        AlertLevel.YELLOW -> ModernLcarsDarkScheme.copy(
            primary = LcarsGold,
            secondary = LcarsButterscotch,
            outline = LcarsGold.copy(alpha = 0.55f)
        )
        AlertLevel.RED -> ModernLcarsDarkScheme.copy(
            primary = LcarsMars,
            secondary = LcarsPeach,
            outline = LcarsMars.copy(alpha = 0.65f)
        )
    }

    MaterialTheme(
        colorScheme = scheme,
        typography = TrycorderTypography,
        content = content
    )
}
