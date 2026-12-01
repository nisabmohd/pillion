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
 * Two fonts, fixed roles, both SIL OFL (res/raw/licence_ofl_*.txt):
 * - Racing Sans One: headings 22 sp and up only, one weight, never bold.
 * - Lexend: everything else, sizes and weights as in Burrow (maintainer's choice, 2026-12-02).
 *   Variable TTF drawn a step heavier than nominal (440 / 540), like Burrow, so it matches the PNGs.
 */
val RacingSansOne = FontFamily(Font(R.font.racing_sans_one, FontWeight.Normal))

@OptIn(ExperimentalTextApi::class)
val Lexend = FontFamily(
    Font(R.font.lexend, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(440))),
    Font(R.font.lexend, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(540))),
)

// The only text styles. Never set a size, weight, style or font in a screen.
object PillionType {
    // Line height in em, not sp, so wrapped lines never collide at large font sizes (Burrow, 2026-10-24).
    private fun r(size: Int, line: Int) = TextStyle(
        fontFamily = RacingSansOne, fontSize = size.sp, lineHeight = (line.toFloat() / size).em,
        fontWeight = FontWeight.Normal, letterSpacing = (0.3 / size).em, textDirection = TextDirection.ContentOrLtr,
    )

    private fun l(size: Int, line: Int, medium: Boolean = false) = TextStyle(
        fontFamily = Lexend, fontSize = size.sp, lineHeight = (line.toFloat() / size).em,
        fontWeight = if (medium) FontWeight.Medium else FontWeight.Normal, textDirection = TextDirection.ContentOrLtr,
    )

    // Racing Sans One
    val display = r(36, 40)        // onboarding page titles
    val headline = r(32, 38)       // Home "Pillion"
    val sheetTitle = r(24, 30)
    val title = r(22, 28)          // top bar, bike name, app name next to the logo

    // Lexend, Burrow's scale
    val stat = l(22, 28, medium = true)        // Burrow title
    val titleSmall = l(16, 22, medium = true)  // row titles, card titles (Burrow titleSmall)
    val body = l(16, 24)                       // intro lines (Burrow bodyLarge)
    val search = l(16, 24)                     // "Where to?"
    val bodySmall = l(14, 20)                  // supporting lines, muted (Burrow body)
    val label = l(14, 20, medium = true)       // section headers (Burrow button)
    val button = l(14, 20, medium = true)      // buttons, chips (Burrow button)
    val buttonSmall = l(14, 20, medium = true)
    val status = l(14, 20, medium = true)      // "Connected" in the bike card's status line
    val number = l(16, 22, medium = true)      // step numbers and "Aa" in tiles
}
