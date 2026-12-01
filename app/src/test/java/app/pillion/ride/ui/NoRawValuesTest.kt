package app.pillion.ride.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Screens use tokens only (project rule: one component system). Ported from Asusual's NoRawSizesTest.
 * Scans ui/ except ui/theme/ and ui/components/ for raw colours, sizes, weights, shapes and tweens,
 * and for Material components used directly in a screen.
 */
class NoRawValuesTest {
    private val ui = listOf("src/main/java/app/pillion/ride/ui", "app/src/main/java/app/pillion/ride/ui").map(::File).first { it.exists() }

    private val banned = listOf(
        Regex("""\bColor\(""") to "Color(…)",
        Regex("""(?<![\w.])[0-9]+(\.[0-9]+)?\.(dp|sp)\b""") to "raw dp/sp",
        Regex("""\bFontWeight\b""") to "FontWeight",
        Regex("""\bRoundedCornerShape\(""") to "RoundedCornerShape(…)",
        Regex("""\btween\(""") to "tween(…)",
        Regex("""import androidx\.compose\.material3\.""") to "Material component in a screen",
        Regex("""import androidx\.compose\.material3\.Text\b|(?<![.\w])Text\(""") to "raw Text(…)",
    )

    @Test fun screensUseOnlyTokensAndComponents() {
        val skip = setOf(File(ui, "theme"), File(ui, "components"))
        val found = ui.walkTopDown()
            .onEnter { dir -> dir !in skip }
            .filter { it.extension == "kt" }
            .flatMap { file ->
                file.readLines().mapIndexedNotNull { i, line ->
                    val code = line.substringBefore("//")
                    if (code.trimStart().startsWith("*")) return@mapIndexedNotNull null
                    banned.firstOrNull { (re, _) -> re.containsMatchIn(code) }?.let { (_, what) ->
                        "${file.name}:${i + 1}: $what: ${line.trim()}"
                    }
                }
            }.toList()
        assertTrue("Raw values outside ui/theme and ui/components:\n" + found.joinToString("\n"), found.isEmpty())
    }

    @Test fun guardSeesTheScreens() {
        assertTrue(File(ui, "screens").listFiles().orEmpty().any { it.extension == "kt" })
    }
}
