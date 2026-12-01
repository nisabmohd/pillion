package app.pillion.ride.ui.theme

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.pillion.ride.R

/*
 * One font: Space Grotesk (SIL OFL, res/raw/licence_ofl_space_grotesk.txt), one variable TTF
 * (ported from Burrow). Browsers draw strokes heavier than Android, so each weight is drawn a step
 * heavier than its name to match the PNGs (same as Burrow).
 */
@OptIn(ExperimentalTextApi::class)
private fun weight(name: FontWeight, drawn: Int) =
    Font(R.font.space_grotesk, name, variationSettings = FontVariation.Settings(FontVariation.weight(drawn)))

val SpaceGrotesk = FontFamily(
    weight(FontWeight.Normal, 440),
    weight(FontWeight.Medium, 540),
    weight(FontWeight.SemiBold, 640),
    weight(FontWeight.Bold, 720),
)

// The only text styles. Never set a size or weight in a screen.
object PillionType {
    // Line height in em, not sp, so wrapped lines never collide at large font sizes (Burrow, 2026-10-24).
    private fun s(size: Int, line: Int, w: FontWeight, track: Double = 0.0) = TextStyle(
        fontFamily = SpaceGrotesk, fontSize = size.sp, lineHeight = (line.toFloat() / size).em,
        fontWeight = w, letterSpacing = (track / size).em, textDirection = TextDirection.ContentOrLtr,
    )
    val display = s(36, 40, FontWeight.SemiBold, -1.0)      // onboarding page titles
    val headline = s(32, 38, FontWeight.SemiBold, -0.5)     // Home title, bike name
    val sheetTitle = s(24, 30, FontWeight.SemiBold, -0.3)
    val title = s(22, 28, FontWeight.SemiBold)              // top bar
    val stat = s(22, 28, FontWeight.SemiBold).copy(fontFeatureSettings = "tnum")
    val titleSmall = s(16, 22, FontWeight.Medium)           // row titles
    val titleSmallStrong = s(16, 22, FontWeight.SemiBold)   // card titles
    val body = s(16, 24, FontWeight.Normal)
    val search = s(18, 24, FontWeight.Normal)              // "Where to?"
    val bodySmall = s(14, 20, FontWeight.Normal)            // supporting lines (muted)
    val label = s(13, 16, FontWeight.Medium, 0.6)           // UPPERCASE section headers
    val button = s(16, 20, FontWeight.SemiBold)
    val buttonSmall = s(14, 18, FontWeight.SemiBold)
    val number = s(16, 22, FontWeight.SemiBold).copy(fontFeatureSettings = "tnum") // step numbers in tiles
}
