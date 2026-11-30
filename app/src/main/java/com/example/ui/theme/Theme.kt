package com.example.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val LightGitaColors = lightColorScheme(
    primary = DeepTempleSaffron,
    onPrimary = Color.White,
    primaryContainer = SaffronContainer,
    onPrimaryContainer = OnSaffronContainer,
    secondary = MutedPeacockTeal,
    onSecondary = Color.White,
    secondaryContainer = PeacockContainer,
    onSecondaryContainer = OnPeacockContainer,
    tertiary = BurnishedMarigold,
    onTertiary = Color.White,
    tertiaryContainer = MarigoldContainer,
    onTertiaryContainer = OnMarigoldContainer,
    background = ParchmentBackground,
    onBackground = InkEspresso,
    surface = WarmIvoryCard,
    onSurface = InkEspresso,
    surfaceVariant = SandalwoodSurface,
    onSurfaceVariant = InkMuted,
    surfaceContainerLowest = WarmIvoryCard,
    surfaceContainerLow = ParchmentBackground,
    surfaceContainer = SandalwoodSurface,
    surfaceContainerHigh = SandalwoodElevated,
    outline = ParchmentOutline,
    outlineVariant = ParchmentOutlineSubtle,
    error = ErrorCrimson,
    onError = Color.White
)

private val DarkGitaColors = darkColorScheme(
    primary = LuminousSaffron,
    onPrimary = Color(0xFF3E1400),
    primaryContainer = DarkSaffronContainer,
    onPrimaryContainer = Color(0xFFFFDBC5),
    secondary = SoftJade,
    onSecondary = Color(0xFF003733),
    secondaryContainer = DarkPeacockContainer,
    onSecondaryContainer = Color(0xFFB5EDE7),
    tertiary = WarmGoldAccent,
    onTertiary = Color(0xFF3A2700),
    tertiaryContainer = DarkGoldContainer,
    onTertiaryContainer = Color(0xFFFFE5B0),
    background = SandhyaBackground,
    onBackground = WarmParchmentText,
    surface = SandhyaSurface,
    onSurface = WarmParchmentText,
    surfaceVariant = SandhyaElevated,
    onSurfaceVariant = WarmStoneMuted,
    surfaceContainerLowest = SandhyaBackground,
    surfaceContainerLow = SandhyaSurface,
    surfaceContainer = SandhyaSurface,
    surfaceContainerHigh = SandhyaElevated,
    outline = SandhyaOutline,
    outlineVariant = Color(0xFF382C22),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005)
)

private val GitaShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun GitaBodhTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkGitaColors else LightGitaColors
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = GitaShapes,
        content = content
    )
}
