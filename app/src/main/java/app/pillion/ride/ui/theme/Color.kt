package app.pillion.ride.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color

// Black and white only. See docs/DESIGN.md. No other colour may appear in the app.
object PillionColors {
    val Bg = Color(0xFF000000)
    val Surface1 = Color(0xFF121214)   // rows, cards, sheets
    val Surface2 = Color(0xFF1E1E21)   // tiles, tonal buttons, chips, search, rows in sheets
    val Surface3 = Color(0xFF2C2C30)   // tiles in sheets, switch-off track, outlines, handle
    val OnSurface = Color(0xFFFFFFFF)  // text, icons, primary fills
    val OnPrimary = Color(0xFF000000)  // on white
    val Muted = Color(0xFF8E8E93)      // supporting text, section labels, chevrons
    val Scrim = Color(0x9E000000)      // 62% black behind sheets
}

val PillionScheme = darkColorScheme(
    primary = PillionColors.OnSurface,
    onPrimary = PillionColors.OnPrimary,
    primaryContainer = PillionColors.OnSurface,
    onPrimaryContainer = PillionColors.OnPrimary,
    secondaryContainer = PillionColors.Surface2,
    onSecondaryContainer = PillionColors.OnSurface,
    background = PillionColors.Bg,
    onBackground = PillionColors.OnSurface,
    surface = PillionColors.Bg,
    onSurface = PillionColors.OnSurface,
    surfaceVariant = PillionColors.Surface2,
    onSurfaceVariant = PillionColors.Muted,
    surfaceContainerLowest = PillionColors.Bg,
    surfaceContainerLow = PillionColors.Surface1,
    surfaceContainer = PillionColors.Surface1,
    surfaceContainerHigh = PillionColors.Surface2,
    surfaceContainerHighest = PillionColors.Surface3,
    outline = PillionColors.Surface3,
    outlineVariant = PillionColors.Surface3,
    scrim = PillionColors.Scrim,
    // Errors are shown in white with an icon, never red.
    error = PillionColors.OnSurface,
    onError = PillionColors.OnPrimary,
    errorContainer = PillionColors.Surface2,
    onErrorContainer = PillionColors.OnSurface,
)
