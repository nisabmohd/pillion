package app.pillion.console.nav

import app.pillion.console.protocol.Maneuver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalTime

/**
 * Google Maps in Spanish. The layout ("150 m · instruction" + arrival in sub text) was seen in English
 * on real phones; the Spanish wording is not captured yet. Add every real notification here.
 */
class MapsParserSpanishTest {

    private fun parse(vararg f: String?) = MapsParser.parse(f.toList())
    private fun m(t: String) = MapsParser.maneuver(t).first

    @Test fun `current layout, 12-hour arrival`() {
        val s = parse("150 m · Gira a la izquierda en Cra. 7", null, "Llegada: 6:26 p. m.")!!
        assertEquals(Maneuver.LEFT, s.maneuver)
        assertEquals(150, s.distanceM)
        assertEquals("Cra. 7", s.road)
        assertEquals(LocalTime.of(18, 26), s.eta)
    }

    @Test fun `no-break spaces as Android writes them`() {
        val s = parse("1,5 km · Gira a la derecha hacia Cl. 26", null, "Llegada a las 12:05 a. m.")!!
        assertEquals(Maneuver.RIGHT, s.maneuver)
        assertEquals(1500, s.distanceM)
        assertEquals("Cl. 26", s.road)
        assertEquals(LocalTime.of(0, 5), s.eta)
    }

    @Test fun `older layout in separate fields`() {
        val s = parse("350 m", "Gira a la derecha en Av. Boyacá", "38 km · 1 h 20 min · 14:32")!!
        assertEquals(Maneuver.RIGHT, s.maneuver)
        assertEquals(350, s.distanceM)
        assertEquals("Av. Boyacá", s.road)
        assertEquals(38_000, s.remainingM)
        assertEquals(80, s.remainingMin)
        assertEquals(LocalTime.of(14, 32), s.eta)
    }

    @Test fun `hours and minutes as words`() {
        assertEquals(125, MapsParser.minutes("2 horas 5 minutos"))
        assertEquals(60, MapsParser.minutes("1 hora"))
    }

    @Test fun `turn without distance`() {
        val s = parse("Gira a la derecha", null, "Llegada: 6:44 p. m.")!!
        assertEquals(Maneuver.RIGHT, s.maneuver)
        assertEquals(0, s.distanceM)
    }

    @Test fun `derecho is straight, derecha is right`() {
        assertEquals(Maneuver.STRAIGHT, m("Continúa derecho por Autopista Norte"))
        assertEquals(Maneuver.STRAIGHT, m("Sigue derecho"))
        assertEquals(Maneuver.RIGHT, m("Gira a la derecha"))
    }

    @Test fun `maneuver table`() {
        assertEquals(Maneuver.LEFT, m("Dobla a la izquierda en Cl. 80"))
        assertEquals(Maneuver.SLIGHT_RIGHT, m("Gira levemente a la derecha"))
        assertEquals(Maneuver.SLIGHT_LEFT, m("Gira ligeramente a la izquierda"))
        assertEquals(Maneuver.SHARP_LEFT, m("Gira bruscamente a la izquierda"))
        assertEquals(Maneuver.SHARP_RIGHT, m("Giro cerrado a la derecha"))
        assertEquals(Maneuver.KEEP_LEFT, m("Mantente a la izquierda en la bifurcación"))
        assertEquals(Maneuver.KEEP_RIGHT, m("Mantente a la derecha para continuar por Ruta 45"))
        assertEquals(Maneuver.UTURN, m("Haz un giro en U en Cl. 100"))
        assertEquals(Maneuver.UTURN, m("Cambia de sentido"))
        assertEquals(Maneuver.UTURN, m("Toma el retorno"))
        assertEquals(Maneuver.RAMP_RIGHT, m("Toma la salida hacia Medellín"))
        assertEquals(Maneuver.RAMP_LEFT, m("Toma la rampa de la izquierda"))
        assertEquals(Maneuver.MERGE, m("Incorpórate a Autopista Sur"))
        assertEquals(Maneuver.FERRY, m("Toma el ferry"))
        assertEquals(Maneuver.STRAIGHT, m("Dirígete al norte por Cra. 15"))
    }

    @Test fun `lanes do not decide the side`() {
        assertEquals(Maneuver.LEFT, m("Usa los 2 carriles de la derecha para girar a la izquierda en Cl. 13"))
    }

    @Test fun `roundabout exits`() {
        val s = parse("120 m · En la glorieta, toma la 2.ª salida hacia Av. 68")!!
        assertEquals(Maneuver.ROUNDABOUT, s.maneuver)
        assertEquals(2, s.roundaboutExit)
        assertEquals("Av. 68", s.road)
        assertEquals(3, parse("80 m · En la rotonda, toma la tercera salida")!!.roundaboutExit)
        assertEquals(1, parse("80 m · En la rotonda, toma la 1ra salida")!!.roundaboutExit)
        assertEquals(0, parse("80 m · Entra en la rotonda")!!.roundaboutExit)
    }

    @Test fun `street names do not change the turn`() {
        assertEquals(Maneuver.RIGHT, m("Gira a la derecha en Glorieta Cl. 100"))
        assertEquals(Maneuver.STRAIGHT, m("Continúa por Éxito Calle 80"))
        assertEquals(Maneuver.LEFT, m("Gira a la izquierda en Av. Exito"))
    }

    @Test fun `roads`() {
        assertEquals("Autopista Sur", parse("300 m · Incorpórate a Autopista Sur")!!.road)
        assertEquals("Cra. 15", parse("Dirígete al norte por Cra. 15", null, "Llegada: 2:10 p. m.")!!.road)
        assertEquals("Medellín", parse("2 km · Toma la salida 12B hacia Medellín")!!.road)
    }

    @Test fun `formal continue is Spanish, not the English word`() {
        val s = parse("400 m · Continúe por Av. Boyacá", null, "Llegada: 6:26 p. m.")!!
        assertEquals(Maneuver.STRAIGHT, s.maneuver)
        assertEquals("Av. Boyacá", s.road)
        // Accent written as a separate mark.
        assertEquals("Av. 68", parse("400 m · Continu\u0301e por Av. 68")!!.road)
        // The word in the preview must not hide the turn.
        val turn = parse("200 m · Gire a la derecha en Cl. 80, luego continúe por Cra. 30")!!
        assertEquals(Maneuver.RIGHT, turn.maneuver)
        assertEquals("Cl. 80", turn.road)
        assertEquals(Maneuver.LEFT, m("Continúe a la izquierda"))
    }

    @Test fun `English continue stays English`() {
        val s = parse("400 m · Continue onto Salida Sur", null, "Arrive 6:26 pm")!!
        assertEquals(Maneuver.STRAIGHT, s.maneuver)
        assertEquals("Salida Sur", s.road)
    }

    @Test fun `then preview is ignored`() {
        val s = parse("500 m · Gira a la izquierda en Cl. 72, luego gira a la derecha")!!
        assertEquals(Maneuver.LEFT, s.maneuver)
        assertEquals("Cl. 72", s.road)
    }

    @Test fun `rerouting and arrival`() {
        assertEquals(Maneuver.REROUTING, parse("Recalculando…")!!.maneuver)
        assertEquals(Maneuver.REROUTING, parse("Volviendo a calcular la ruta", null, "Llegada")!!.maneuver)
        assertEquals(Maneuver.ARRIVED, parse("Llegaste a tu destino")!!.maneuver)
        assertEquals(Maneuver.ARRIVED, parse("Has llegado", "Casa")!!.maneuver)
        val near = parse("200 m · Tu destino está a la derecha")!!
        assertEquals(Maneuver.RIGHT, near.maneuver)
        assertEquals(200, near.distanceM)
    }

    @Test fun `texts taken from Google Maps 26_41`() {
        assertEquals(Maneuver.REROUTING, parse("Redirigiendo…")!!.maneuver)
        assertEquals(Maneuver.REROUTING, parse("Redirigiendo...", null, "Llegada: 6:26 p. m.")!!.maneuver)
        assertEquals(Maneuver.ARRIVED, parse("Llegaste")!!.maneuver)
        assertEquals(Maneuver.ARRIVED, parse("No hay más giros. Es posible que hayas llegado a tu destino.")!!.maneuver)
        assertEquals(Maneuver.STRAIGHT, parse("Continúa por Cra. 30", null, "Llegada: 6:26 p. m.")!!.maneuver)
        assertNull(parse("Buscando GPS…"))
        assertNull(parse("Buscando la mejor ruta..."))
        assertNull(parse("Reanudando Navegación GPS…"))
    }

    @Test fun `arrival time is not an arrival`() {
        assertNotEquals(Maneuver.ARRIVED, parse("300 m · Gira a la izquierda", null, "Llegada: 14:32")!!.maneuver)
    }

    @Test fun `English stays English on Spanish street names`() {
        val s = parse("150 m · Turn right onto Salida Sur", null, "Arrive 6:26 pm")!!
        assertEquals(Maneuver.RIGHT, s.maneuver)
        assertEquals("Salida Sur", s.road)
        assertEquals(LocalTime.of(18, 26), s.eta)
    }

    @Test fun `not a turn`() {
        assertNull(parse("Google Maps", "Google Maps se está ejecutando"))
    }
}
