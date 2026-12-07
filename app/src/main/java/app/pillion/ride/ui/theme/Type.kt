package app.pillion.ride.ui.theme

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.pillion.ride.R

/*
 * Three fonts, fixed roles (docs/DESIGN.md › Type (final)), all SIL OFL (res/raw/licence_ofl_*.txt):
 * - Racing Sans One: headings 22 sp and up only, one weight, normal case.
 * - Inter (variable): everything else. 400 body and sub-text; 600 row titles, buttons, chips, labels.
 * - Rajdhani Bold: every number with a unit (350 m, 8.3 km, 18 min, 45 %), ~1.12x the text around it.
 */
val RacingSansOne = FontFamily(Font(R.font.racing_sans_one, FontWeight.Normal))

@OptIn(ExperimentalTextApi::class)
val Inter = FontFamily(
    Font(R.font.inter, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(R.font.inter, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
)

val Rajdhani = FontFamily(Font(R.font.rajdhani_bold, FontWeight.Bold))

// The only text styles. Never set a size, weight, style or font in a screen.
object PillionType {
    // Line height in em, not sp, so wrapped lines never collide at large font sizes (Burrow, 2026-10-24).
    private fun r(size: Int, line: Int) = TextStyle(
        fontFamily = RacingSansOne, fontSize = size.sp, lineHeight = (line.toFloat() / size).em,
        fontWeight = FontWeight.Normal, letterSpacing = (0.3 / size).em, textDirection = TextDirection.ContentOrLtr,
    )

    private fun i(size: Int, line: Int, strong: Boolean = false) = TextStyle(
        fontFamily = Inter, fontSize = size.sp, lineHeight = (line.toFloat() / size).em,
        fontWeight = if (strong) FontWeight.SemiBold else FontWeight.Normal, textDirection = TextDirection.ContentOrLtr,
    )

    private fun n(size: Int, line: Int) = TextStyle(
        fontFamily = Rajdhani, fontSize = size.sp, lineHeight = (line.toFloat() / size).em,
        fontWeight = FontWeight.Bold, textDirection = TextDirection.ContentOrLtr,
    )

    // Racing Sans One
    val display = r(36, 40)        // onboarding page titles
    val headline = r(32, 38)       // Home "Pillion"
    val sheetTitle = r(24, 30)
    val title = r(22, 28)          // top bar, bike name, app name next to the logo

    // Inter
    val titleSmall = i(16, 22, strong = true)   // row titles, subheadings
    val body = i(16, 24)
    val search = i(16, 24)                      // "Where to?"
    val bodySmall = i(14, 20)                   // sub-text (muted)
    val label = i(14, 20, strong = true)        // section labels
    val button = i(14, 20, strong = true)       // buttons, chips
    val buttonSmall = i(14, 20, strong = true)
    val status = i(14, 20, strong = true)       // "Connected" in the bike card's status line

    // Rajdhani: numbers with units
    val number = n(18, 22)
    val numberSmall = n(16, 20)
    val numberLarge = n(40, 44)    // ConsoleMirror distance
    val numberMedium = n(30, 34)   // ConsoleMirror "READY"
    val stat = n(22, 28)
}

private val UNIT_NUMBER = Regex("""(?<![\w.])\d+(?:[.,:]\d+)?\s?(?:km|mi|ft|min|h|m|%|KB|MB|AM|PM)(?![\w])""")
private const val UNIT_SCALE = 1.12f

/** Text in [base] with every number-with-unit ("350 m", "8.3 km", "1:07 AM") in Rajdhani Bold, ~1.12x. */
fun withUnits(text: String, base: TextStyle): AnnotatedString = buildAnnotatedString {
    var at = 0
    for (m in UNIT_NUMBER.findAll(text)) {
        append(text.substring(at, m.range.first))
        pushStyle(SpanStyle(fontFamily = Rajdhani, fontWeight = FontWeight.Bold, fontSize = base.fontSize * UNIT_SCALE))
        append(m.value)
        pop()
        at = m.range.last + 1
    }
    append(text.substring(at))
}
