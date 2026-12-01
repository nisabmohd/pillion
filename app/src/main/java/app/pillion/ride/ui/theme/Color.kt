package app.pillion.ride.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color

// Black and white, plus three status colours for state only. See docs/DESIGN.md.
object PillionColors {
    val Bg = Color(0xFF000000)
    val Surface1 = Color(0xFF0F0E0D)   // rows, cards, sheets (stone)
    val Surface2 = Color(0xFF1C1917)   // tiles, tonal buttons, chips, search, rows in sheets (stone)
    val Surface3 = Color(0xFF292524)   // tiles in sheets, switch-off track, outlines, handle (stone)
    val OnSurface = Color(0xFFFFFFFF)  // text, icons, primary fills
    val OnPrimary = Color(0xFF000000)  // on white
    val Muted = Color(0xFF78716C)      // supporting text, section labels, chevrons (stone)
    val Scrim = Color(0x9E000000)      // 62% black behind sheets
    val Ok = Color(0xFF30D158)         // connected, live, granted
    val Warn = Color(0xFFFFB340)       // offline, Bluetooth off, access off
    val Error = Color(0xFFFF453A)      // bike lost mid-ride, delete actions
}

/** Tints for status / danger fills and outlines (docs/DESIGN.md: tile 16%, outline 35%). */
object Tints {
    const val Fill = 0.16f
    const val Outline = 0.35f
    const val Disabled = 0.32f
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
    // Red only for delete actions and the bike-lost state.
    error = PillionColors.Error,
    onError = PillionColors.OnSurface,
    errorContainer = PillionColors.Error.copy(alpha = Tints.Fill),
    onErrorContainer = PillionColors.Error,
)
