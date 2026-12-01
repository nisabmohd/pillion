package app.pillion.console.nav

import app.pillion.console.protocol.Maneuver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalTime

/**
 * Formats Google Maps has used (English). These are written from docs/NAV_PARSING.md, not captured
 * yet: add every real notification here as you log them (TODO.md › Before coding).
 */
class MapsParserTest {

    private fun parse(vararg f: String?) = MapsParser.parse(f.toList())

    @Test fun `distance in title, instruction in text, summary in sub text`() {
        val s = parse("350 m", "Turn right onto Linking Rd", "38 km · 54 min · 14:32 ETA")!!
        assertEquals(Maneuver.RIGHT, s.maneuver)
        assertEquals(350, s.distanceM)
        assertEquals("Linking Rd", s.road)
        assertEquals(LocalTime.of(14, 32), s.eta)
        assertEquals(38_000, s.remainingM)
        assertEquals(54, s.remainingMin)
    }

    @Test fun `distance and instruction together, 12-hour ETA`() {
        val s = parse("In 1.5 km, turn left onto MG Road", null, "1 hr 20 min · 62 km · 2:32 PM")!!
        assertEquals(Maneuver.LEFT, s.maneuver)
        assertEquals(1500, s.distanceM)
        assertEquals("MG Road", s.road)
        assertEquals(LocalTime.of(14, 32), s.eta)
        assertEquals(62_000, s.remainingM)
        assertEquals(80, s.remainingMin)
    }

    @Test fun `road as its own field`() {
        val s = parse("200 m", "Western Express Hwy", "Slight left")!!
        assertEquals(Maneuver.SLIGHT_LEFT, s.maneuver)
        assertEquals("Western Express Hwy", s.road)
    }

    @Test fun `then preview is ignored`() {
        val s = parse("500 m", "Turn left onto SV Road, then turn right")!!
        assertEquals(Maneuver.LEFT, s.maneuver)
        assertEquals("SV Road", s.road)
    }

    @Test fun `roundabout exits`() {
        val a = parse("120 m", "At the roundabout, take the 2nd exit onto Hill Rd")!!
        assertEquals(Maneuver.ROUNDABOUT, a.maneuver)
        assertEquals(2, a.roundaboutExit)
        assertEquals("Hill Rd", a.road)
        assertEquals(3, parse("80 m", "At the roundabout, take the third exit")!!.roundaboutExit)
    }

    @Test fun `maneuver table`() {
        fun m(t: String) = MapsParser.maneuver(t).first
        assertEquals(Maneuver.UTURN, m("Make a U-turn"))
        assertEquals(Maneuver.SHARP_RIGHT, m("Sharp right onto X"))
        assertEquals(Maneuver.SLIGHT_RIGHT, m("Slight right"))
        assertEquals(Maneuver.KEEP_LEFT, m("Keep left to stay on NH48"))
        assertEquals(Maneuver.KEEP_RIGHT, m("At the fork, keep right"))
        assertEquals(Maneuver.RAMP_RIGHT, m("Take the ramp on the right"))
        assertEquals(Maneuver.RAMP_LEFT, m("Take the exit toward Pune"))
        assertEquals(Maneuver.MERGE, m("Merge onto NH48"))
        assertEquals(Maneuver.FERRY, m("Take the ferry"))
        assertEquals(Maneuver.STRAIGHT, m("Continue straight"))
        assertEquals(Maneuver.STRAIGHT, m("Head north on Hill Rd"))
    }

    @Test fun `rerouting and arrival`() {
        assertEquals(Maneuver.REROUTING, parse("Rerouting…")!!.maneuver)
        assertEquals(Maneuver.ARRIVED, parse("You have arrived", "Bandra Fort")!!.maneuver)
        val near = parse("200 m", "Destination will be on the right")!!
        assertEquals(Maneuver.RIGHT, near.maneuver)
        assertEquals(200, near.distanceM)
    }

    @Test fun `summary with arrive word is not arrival`() {
        val s = parse("300 m", "Turn left", "Arrive 14:32 · 5 km")!!
        assertEquals(Maneuver.LEFT, s.maneuver)
        assertEquals(LocalTime.of(14, 32), s.eta)
    }

    @Test fun `imperial units become metres`() {
        assertEquals(listOf(152, 1931), MapsParser.distances("500 ft then 1.2 mi"))
    }

    @Test fun `not a turn`() {
        assertNull(parse("Google Maps", "Navigation is running"))
        assertNull(parse())
    }
}
