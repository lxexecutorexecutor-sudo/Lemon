package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val LumenLightColorScheme = lightColorScheme(
    primary = LumenInkPrimary,
    onPrimary = LumenWhite,
    primaryContainer = LumenBubbleUser,
    onPrimaryContainer = LumenInkPrimary,
    secondary = LumenInkSecondary,
    onSecondary = LumenWhite,
    secondaryContainer = LumenSurfaceSubtle,
    onSecondaryContainer = LumenInkPrimary,
    tertiary = LumenEmerald,
    onTertiary = LumenWhite,
    tertiaryContainer = LumenEmeraldSoft,
    onTertiaryContainer = LumenEmeraldDark,
    background = LumenWhite,
    onBackground = LumenInkPrimary,
    surface = LumenWhite,
    onSurface = LumenInkPrimary,
    surfaceVariant = LumenSurfaceSubtle,
    onSurfaceVariant = LumenInkSecondary,
    surfaceContainerLowest = LumenWhite,
    surfaceContainerLow = LumenSurfaceSubtle,
    surfaceContainer = LumenBubbleUser,
    surfaceContainerHigh = LumenSurfaceElevated,
    outline = LumenBorderStrong,
    outlineVariant = LumenBorderHairline,
    error = LumenError,
    onError = LumenWhite,
    errorContainer = LumenErrorSoft,
    onErrorContainer = LumenError
)

val LumenShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun LumenTheme(
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = true
                controller.isAppearanceLightNavigationBars = true
            }
        }
    }

    MaterialTheme(
        colorScheme = LumenLightColorScheme,
        typography = AppTypography,
        shapes = LumenShapes,
        content = content
    )
}
