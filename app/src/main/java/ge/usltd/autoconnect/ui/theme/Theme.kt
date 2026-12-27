package ge.usltd.autoconnect.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = AutoConnectColors.Blue,
    onPrimary = AutoConnectColors.Background,
    primaryContainer = AutoConnectColors.Button,
    onPrimaryContainer = AutoConnectColors.Blue,
    secondary = AutoConnectColors.Green,
    onSecondary = AutoConnectColors.Background,
    tertiary = AutoConnectColors.Amber,
    onTertiary = AutoConnectColors.Background,
    background = AutoConnectColors.Background,
    onBackground = AutoConnectColors.Ink,
    surface = AutoConnectColors.Surface,
    onSurface = AutoConnectColors.Ink,
    surfaceVariant = AutoConnectColors.SurfaceElevated,
    onSurfaceVariant = AutoConnectColors.Muted,
    outline = AutoConnectColors.Line,
    outlineVariant = AutoConnectColors.Line,
    error = AutoConnectColors.Red,
    onError = AutoConnectColors.Background
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(7.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(12.dp)
)

@Composable
fun WifiAutoConnectorTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColorScheme,
        typography = AppTypography,
        shapes = AppShapes
    ) {
        // A background modifier alone does not establish a Material foreground.
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
            content()
        }
    }
}
