package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val HubDarkColorScheme = darkColorScheme(
    primary = HubPrimary,
    onPrimary = HubTextWhite,
    primaryContainer = HubPrimaryContainer,
    onPrimaryContainer = HubPrimaryLight,
    secondary = HubSuccess,
    onSecondary = HubBackground,
    secondaryContainer = HubSuccessContainer,
    onSecondaryContainer = HubSuccess,
    tertiary = HubWarning,
    onTertiary = HubBackground,
    tertiaryContainer = HubWarningContainer,
    onTertiaryContainer = HubWarning,
    background = HubBackground,
    onBackground = HubTextWhite,
    surface = HubSidebar,
    onSurface = HubTextWhite,
    surfaceVariant = HubCard,
    onSurfaceVariant = HubTextSlate,
    surfaceContainerLowest = HubBackground,
    surfaceContainerLow = HubSidebar,
    surfaceContainer = HubCard,
    surfaceContainerHigh = HubCardElevated,
    surfaceContainerHighest = HubBorder,
    outline = HubBorder,
    outlineVariant = HubBorder.copy(alpha = 0.6f),
    error = HubDanger,
    onError = HubTextWhite,
    errorContainer = HubDangerContainer,
    onErrorContainer = HubDanger
)

private val HubShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun NotificationHubTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = HubDarkColorScheme,
        typography = Typography,
        shapes = HubShapes,
        content = content
    )
}
