package dev.wristbridge.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme

// Owner-approved mockup palette: lavender, peach and mint on black.
val Lavender = Color(0xFFD0BCFF)
val OnLavender = Color(0xFF21005D)
val Peach = Color(0xFFFFB59B)
val OnPeach = Color(0xFF3D1D00)
val Mint = Color(0xFF9CF2C8)
val OnMint = Color(0xFF00382A)
val Plum = Color(0xFF4A4458)
val OnPlum = Color(0xFFE8DEF8)
val Missed = Color(0xFFFFB4AB)
// Blurple (#5865F2) lifted for contrast on the black watch screen.
val Blurple = Color(0xFF8C97FF)
val OnBlurple = Color(0xFF0B1257)

private val WristBridgeColors = ColorScheme(
    primary = Lavender,
    onPrimary = OnLavender,
    primaryContainer = Plum,
    onPrimaryContainer = OnPlum,
    secondary = Peach,
    onSecondary = OnPeach,
    secondaryContainer = Color(0xFF5C3A2B),
    onSecondaryContainer = Color(0xFFFFDBCF),
    tertiary = Mint,
    onTertiary = OnMint,
    tertiaryContainer = Color(0xFF1D3B2A),
    onTertiaryContainer = Mint,
    surfaceContainerLow = Color(0xFF1D1B20),
    surfaceContainer = Color(0xFF2B2930),
    surfaceContainerHigh = Color(0xFF36343B),
    onSurface = Color(0xFFE6E0E9),
    onSurfaceVariant = Color(0xFFCAC4D0),
    outline = Color(0xFF938F99),
    outlineVariant = Color(0xFF49454F),
    background = Color.Black,
    onBackground = Color(0xFFE6E0E9),
    error = Missed,
)

/** The accent chosen in the iPhone app's Settings recolors the primary role (buttons, highlights). */
@Composable
fun WristBridgeTheme(content: @Composable () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val accent by androidx.compose.runtime.remember { dev.wristbridge.settings.SettingsStore(context).accent }
        .collectAsState(initial = "blurple")
    val colors = when (accent) {
        "peach" -> WristBridgeColors.copy(primary = Peach, onPrimary = OnPeach)
        "mint" -> WristBridgeColors.copy(primary = Mint, onPrimary = OnMint)
        "lavender" -> WristBridgeColors
        else -> WristBridgeColors.copy(primary = Blurple, onPrimary = OnBlurple)
    }
    MaterialTheme(colorScheme = colors, content = content)
}
