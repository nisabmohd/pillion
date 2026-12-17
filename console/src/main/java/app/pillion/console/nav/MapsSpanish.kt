package app.pillion.console.nav

import app.pillion.console.protocol.Maneuver
import java.text.Normalizer
import java.util.Locale

/**
 * The Spanish words of Google Maps' navigation notification, for [MapsParser]. The layout is the same
 * as in English ("150 m · Gira a la derecha en Cra. 7" + "Llegada: 6:26 p. m."), only the words change.
 *
 * Covers Spain and Latin America ("rotonda" / "glorieta", "gira" / "dobla", "recto" / "derecho").
 * Careful: "derecha" is right, "derecho" is straight on.
 *
 * "Llegada: …", "Llegaste" and "Redirigiendo…" are Google Maps' own (26.41). The turns come from Google's
 * server and are written from the wording we know, not captured: add every real sample to MapsParserSpanishTest.
 */
internal object MapsSpanish {

    /** True when [text] is a Spanish notification. English words win, so "Turn right onto Salida Sur" stays English. */
    fun matches(text: String): Boolean {
        if (!SPANISH.containsMatchIn(fold(text))) return false
        // Without its accent "continúe" reads as the English "continue", so take it out first.
        val rest = Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFC).replace(CONTINUE_FORMAL, "")
        return !ENGLISH.containsMatchIn(fold(rest))
    }

    /** First match wins. [text] is one step, without the "luego …" preview. */
    fun maneuver(text: String): Pair<Maneuver, Int> {
        // "Usa los carriles de la derecha para girar a la izquierda": only the turn counts.
        val t = fold(text).replace(LANES, "")
        val side = SIDE.find(t)?.value
        fun pick(left: Maneuver, right: Maneuver) = (if (side == "izquierda") left else right) to 0
        return when {
            ROUNDABOUT.containsMatchIn(t) -> Maneuver.ROUNDABOUT to exitNumber(t)
            UTURN.containsMatchIn(t) -> Maneuver.UTURN to 0
            side != null && SHARP.containsMatchIn(t) -> pick(Maneuver.SHARP_LEFT, Maneuver.SHARP_RIGHT)
            side != null && SLIGHT.containsMatchIn(t) -> pick(Maneuver.SLIGHT_LEFT, Maneuver.SLIGHT_RIGHT)
            side != null && KEEP.containsMatchIn(t) -> pick(Maneuver.KEEP_LEFT, Maneuver.KEEP_RIGHT)
            // No side given: exits are on the right where Spanish is spoken.
            RAMP.containsMatchIn(t) -> pick(Maneuver.RAMP_LEFT, Maneuver.RAMP_RIGHT)
            MERGE.containsMatchIn(t) -> Maneuver.MERGE to 0
            FERRY.containsMatchIn(t) -> Maneuver.FERRY to 0
            side != null -> pick(Maneuver.LEFT, Maneuver.RIGHT)
            else -> Maneuver.STRAIGHT to 0
        }
    }

    /** "2.ª salida", "2da salida", "segunda salida" → 2. */
    private fun exitNumber(t: String): Int {
        EXIT_NUMBER.find(t)?.let { return it.groupValues[1].toInt() }
        ORDINALS.forEachIndexed { i, word -> if (t.contains("$word salida")) return i + 1 }
        return 0
    }

    fun road(step: String): String? = Normalizer.normalize(step, Normalizer.Form.NFC).let { ROAD_AFTER.find(it) ?: ROAD_MERGE.find(it) }
        ?.groupValues?.get(1)?.trim()?.trimEnd('.', ',')?.ifEmpty { null }

    fun hasTurnWords(text: String): Boolean = TURN_WORDS.containsMatchIn(fold(text))

    fun isRerouting(text: String): Boolean = REROUTING.containsMatchIn(fold(text))
    fun isArrived(text: String): Boolean = ARRIVED.containsMatchIn(fold(text))
    fun isContinue(text: String): Boolean = CONTINUE.containsMatchIn(fold(text))

    val THEN = Regex("\\b(luego|despu[eé]s|a continuaci[oó]n)\\b", RegexOption.IGNORE_CASE)

    /** Lower case, no accents: "Continúa" → "continua". */
    private fun fold(s: String): String =
        Normalizer.normalize(s.lowercase(Locale.ROOT), Normalizer.Form.NFD).replace(MARKS, "")

    private val MARKS = Regex("\\p{Mn}+")

    private val SPANISH = Regex(
        "\\b(izquierda|derecha|derecho|recto|gir[aeo]|girar|dobl[ae]|doblar|volte[ae]|voltear|continu[ae]|sigue|siga|" +
            "dirigete|dirijase|mantente|mantengase|incorporate|incorporese|rotonda|glorieta|salida|rampa|hacia|" +
            "llegada|llega|llegas|llegaste|llegado|llegando|destino|ruta|redirigiendo|recalculando|calculando|transbordador|" +
            "toma|haz|usa|sentido|retorno|carril|carriles)\\b",
    )
    private val ENGLISH = Regex(
        "\\b(turn|keep|head|continue|merge|take|make|slight|sharp|rerouting|recalculating|arrive|arriving|arrived|eta|" +
            "roundabout|onto|toward|towards|destination)\\b",
    )

    private const val CONTINUE_FORMAL = "continúe"

    private val LANES = Regex("^.*\\bcarril(?:es)?\\b.*?\\bpara\\b")
    private val SIDE = Regex("\\b(izquierda|derecha)\\b")
    private val ROUNDABOUT = Regex("(^|\\b(la|una) )(rotonda|glorieta|redoma)\\b")
    private val UTURN = Regex("\\b(en u|cambi\\w+ de sentido|media vuelta|(toma|haz|usa) el retorno)\\b")
    private val SHARP = Regex("\\b(brusc\\w+|pronunciad\\w+|cerrad\\w+|completamente|totalmente)\\b")
    private val SLIGHT = Regex("\\b(leve|levemente|liger\\w+|suave|suavemente)\\b")
    private val KEEP = Regex("\\b(mant\\w+|conserv\\w+|permanec\\w+|bifurcacion|desvio)\\b")
    private val RAMP = Regex("(^|\\b(la|una) (\\S+ )?)(salida|rampa)\\b|^(sal|salga)\\b")
    private val MERGE = Regex("\\bincorpor\\w+\\b")
    private val FERRY = Regex("\\b(ferry|transbordador)\\b")
    private val EXIT_NUMBER = Regex("\\b(\\d)\\s*(?:\\.?\\s*[ªº°a]|ra|era|da|ta|va)?\\s+salida\\b")
    private val ORDINALS = listOf("primera", "segunda", "tercera", "cuarta", "quinta", "sexta", "septima", "octava", "novena")

    private val TURN_WORDS = Regex(
        "\\b(izquierda|derecha|derecho|recto|gir\\w+|dobl[ae]|volte[ae]|continu[ae]|sigue|siga|dirigete|dirijase|" +
            "mant\\w+|incorpor\\w+|rotonda|glorieta|salida|rampa|bifurcacion|ferry|transbordador|sentido|retorno|" +
            "destino|llegaste|llegado|recalculando)\\b",
    )
    private val REROUTING = Regex("\\b((re|volviendo a )calcul\\w+|calculando( una| la)?( nueva)? ruta|buscando( una| otra)?( nueva)? ruta|redirigiendo)\\b")
    private val ARRIVED = Regex("\\b(llegaste|(has|hayas) llegado|llegando a|llegas a tu destino|(tu|el) destino (esta|estara|se encuentra|queda))\\b")
    private val CONTINUE = Regex("\\b(continu[ae]|sigue|siga|dirigete|dirijase|avanza|avance|recto|derecho)\\b")

    /** The road comes after the turn itself, so "En la rotonda, …" and "A 350 m, …" don't match first. */
    private val ROAD_AFTER = Regex(
        "\\b(?:izquierda|derecha|derecho|recto|salida(?: \\d+\\w?)?|rampa|en u|sentido|contin[uú][ae]|sigue|siga|norte|sur|este|oeste|" +
            "noreste|noroeste|sudeste|sureste|sudoeste|suroeste)\\s+" +
            "(?:con direcci[oó]n a|en direcci[oó]n a|para (?:continuar|seguir|mantenerte|permanecer) (?:en|por)|hacia|por|en)\\s+(.+)$",
        RegexOption.IGNORE_CASE,
    )
    private val ROAD_MERGE = Regex("\\bincorp[oó]r\\w+ (?:a|en)\\s+(.+)$", RegexOption.IGNORE_CASE)
}
