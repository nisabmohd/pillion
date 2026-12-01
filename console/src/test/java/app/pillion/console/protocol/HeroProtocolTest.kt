package app.pillion.console.protocol

import app.pillion.console.protocol.HeroProtocol.CallState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

/** Expected bytes come from protocol/packets.md. */
class HeroProtocolTest {

    private fun hex(s: String) = s.split(" ").filter { it.isNotBlank() }.joinToString(" ")
    private fun text(b: ByteArray) = String(b, Charsets.ISO_8859_1)

    // ------------------------------------------------------------ nav, short

    @Test fun `right 350 m at 6-45 PM matches packets md`() {
        val f = HeroProtocol.nav(Maneuver.RIGHT, 350, eta = LocalTime.of(18, 45))
        assertEquals(hex("0A 31 4A 30 30 33 35 30 31 30 36 50 34 35 4D 30 30 30 0A"), HeroProtocol.hex(f))
        assertEquals(19, f.size)
    }

    @Test fun `under 200 m is lowercase`() {
        assertEquals("\n1j00150100A00M000\n", text(HeroProtocol.nav(Maneuver.RIGHT, 150)))
        assertEquals("\n1J00200100A00M000\n", text(HeroProtocol.nav(Maneuver.RIGHT, 200)))
    }

    @Test fun `distance formats`() {
        assertEquals("000001", HeroProtocol.distance(0))
        assertEquals("009991", HeroProtocol.distance(999))
        assertEquals("001.0k", HeroProtocol.distance(1000))
        assertEquals("001.5k", HeroProtocol.distance(1500))
        assertEquals("009.9k", HeroProtocol.distance(9940))
        assertEquals("00012k", HeroProtocol.distance(12_400))
    }

    @Test fun `eta noon and midnight`() {
        assertEquals("\n1G00500112P05M000\n", text(HeroProtocol.nav(Maneuver.STRAIGHT, 500, eta = LocalTime.of(12, 5))))
        assertEquals("\n1G00500112A05M000\n", text(HeroProtocol.nav(Maneuver.STRAIGHT, 500, eta = LocalTime.of(0, 5))))
    }

    @Test fun `roundabout exit 2, u-turn, gps lost`() {
        assertEquals("\n1U00400100A00M020\n", text(HeroProtocol.nav(Maneuver.ROUNDABOUT, 400, roundaboutExit = 2)))
        assertEquals("\n1P00400100A00M000\n", text(HeroProtocol.nav(Maneuver.UTURN, 400, roundaboutExit = 2)))
        assertEquals("\n1J00400100A00M001\n", text(HeroProtocol.nav(Maneuver.RIGHT, 400, gpsLost = true)))
    }

    @Test fun `special frames never go lowercase`() {
        assertEquals("\n1H00000106P45M000\n", text(HeroProtocol.nav(Maneuver.ARRIVED, 0, eta = LocalTime.of(18, 45))))
        assertEquals("\n1G00000100A00M000\n", text(HeroProtocol.nav(Maneuver.CANCELLED, 0, eta = LocalTime.of(18, 45))))
        assertEquals("\n1B00050100A00M000\n", text(HeroProtocol.nav(Maneuver.REROUTING, 50)))
    }

    // ------------------------------------------------------------ nav, long

    @Test fun `long form matches packets md layout`() {
        val f = HeroProtocol.nav(
            Maneuver.ROUNDABOUT, 1500, Flavor.MUSIC,
            eta = LocalTime.of(18, 45), roundaboutExit = 2, remainingM = 2700, road = "MG Road",
        )
        // packets.md shows 'u' (illustrative); 1.5 km is over 200 m so the real letter is 'U'.
        assertEquals("\n1U001.5k06p45m020002.7k~~~~~04MG Road~~~~~~~~~~~\n", text(f))
        assertEquals(50, f.size)
    }

    @Test fun `long road names get the 19th tilde, non ascii is stripped`() {
        val f = text(HeroProtocol.nav(Maneuver.LEFT, 500, Flavor.MUSIC, road = "Outer Ring Road Service Lane"))
        assertTrue(f.endsWith("04Outer Ring Road Se~\n"))
        val g = text(HeroProtocol.nav(Maneuver.LEFT, 500, Flavor.MUSIC, road = "Café मार्ग Road"))
        assertTrue(g, g.endsWith("04Cafe Road~~~~~~~~~\n"))
    }

    @Test fun `long form before first fix and on arrival`() {
        assertTrue(text(HeroProtocol.nav(Maneuver.LEFT, 500, Flavor.MUSIC)).contains("000" + "~".repeat(11) + "04"))
        assertEquals(
            "\n1H00000100a00m000000001~~~~~04~~~~~~~~~~~~~~~~~~\n",
            text(HeroProtocol.nav(Maneuver.ARRIVED, 0, Flavor.MUSIC, remainingM = 40, road = "MG Road")),
        )
    }

    // ------------------------------------------------------------ calls

    @Test fun `simple call frame matches packets md`() {
        assertEquals(hex("0A 32 52 41 48 55 4C 0A"), HeroProtocol.hex(HeroProtocol.incomingCall("RAHUL", null)))
        assertEquals("\n2Mom\n", text(HeroProtocol.incomingCall("Mom ❤️", null)))
        assertEquals("\n2919876543210\n", text(HeroProtocol.incomingCall(null, "+91 98765-43210")))
        assertEquals("\n2Abcdefghijklmnopq\n", text(HeroProtocol.incomingCall("Abcdefghijklmnopqrstu", null)))
    }

    @Test fun `rich ringing frame matches packets md`() {
        val f = HeroProtocol.incomingCall("Rahul", null, Flavor.MUSIC)
        val expected = "0A 37 52 61 68 75 6C " + "7E ".repeat(13) + "31 " + "7E ".repeat(18) +
            "30 " + "7E ".repeat(6) + "64 0A"
        assertEquals(hex(expected), HeroProtocol.hex(f))
        assertEquals(48, f.size)
    }

    @Test fun `rich active and idle`() {
        val active = text(HeroProtocol.callScreen("Rahul", CallState.ACTIVE, seconds = 323, volumePercent = 55))
        assertEquals("\n7Rahul~~~~~~~~~~~~~2Rahul~~~~~~~~~~~~~0000523i\n", active)
        val idle = text(HeroProtocol.callScreen("Rahul", CallState.IDLE))
        assertEquals("\n7" + "~".repeat(18) + "0" + "~".repeat(18) + "0~~~~~~d\n", idle)
    }

    @Test fun `missed calls and sms`() {
        assertEquals(hex("0A 35 30 32 0A"), HeroProtocol.hex(HeroProtocol.missedCalls(2)))
        assertEquals("\n599\n", text(HeroProtocol.missedCalls(140)))
        assertEquals(hex("0A 36 30 33 0A"), HeroProtocol.hex(HeroProtocol.smsCount(3)))
        assertEquals("\n6012\n", text(HeroProtocol.smsCount(12)))
    }

    // ------------------------------------------------------------ battery

    @Test fun `battery per flavour`() {
        assertEquals("\n324Nisab~~~~~~~~~~~~~\n", text(HeroProtocol.battery(45, Flavor.MUSIC, 4, "Nisab")))
        assertEquals("\n324Nisab\n", text(HeroProtocol.battery(45, Flavor.COMMON_FEATURES, 4, "Nisab")))
        assertEquals("\n30\n", text(HeroProtocol.battery(15, Flavor.NAVIGATION)))
        assertEquals("\n33\n", text(HeroProtocol.battery(80, Flavor.NAVIGATION)))
        assertEquals(listOf(0, 0, 1, 2, 3, 4), listOf(5, 20, 21, 40, 79, 80).map(HeroProtocol::batteryLevel))
    }

    // ------------------------------------------------------------ music

    @Test fun `music frame is 48 bytes and never carries a stray LF`() {
        val f = HeroProtocol.music("Song", "Artist", playing = true, progress = 10, volumePercent = 100)
        assertEquals(48, f.size)
        assertEquals(0x0B, f[45].toInt())
        assertEquals('n'.code, f[46].toInt())
        assertEquals(1, f.count { it == 0x0A.toByte() } - 1) // only start + end
        assertEquals('d'.code, HeroProtocol.music(null, null, false, null, 0)[45].toInt())
    }

    // ------------------------------------------------------------ console events

    @Test fun `console events read byte 2`() {
        fun ev(b: Int) = HeroProtocol.parseConsoleEvent(byteArrayOf(0, 0, b.toByte()))
        assertEquals(ConsoleEvent.AnswerCall, ev(0x0A))
        assertEquals(ConsoleEvent.EndCall, ev(0x0F))
        assertEquals(ConsoleEvent.Ready, ev(0x35))
        assertEquals(ConsoleEvent.PlayPause, ev(0x23))
        assertEquals(ConsoleEvent.NextTrack, ev(0x28))
        assertEquals(ConsoleEvent.PrevTrack, ev(0x2D))
        assertEquals(ConsoleEvent.MediaVolumeUp, ev(0x41))
        assertEquals(ConsoleEvent.MediaVolumeDown, ev(0x46))
        assertEquals(ConsoleEvent.CallVolumeUp, ev(0x37))
        assertEquals(ConsoleEvent.CallVolumeDown, ev(0x3C))
        assertEquals(ConsoleEvent.MuteToggle, ev(0x32))
        assertTrue(ev(0x99) is ConsoleEvent.Unknown)
        assertTrue(HeroProtocol.parseConsoleEvent(byteArrayOf(0x0A)) is ConsoleEvent.Unknown)
    }

    @Test fun `every frame fits one write`() {
        val frames = listOf(
            HeroProtocol.nav(Maneuver.LEFT, 99_999_999, Flavor.MUSIC, remainingM = 99_999_999, road = "x".repeat(80)),
            HeroProtocol.callScreen("y".repeat(80), CallState.ACTIVE, 99_999, 100),
            HeroProtocol.battery(100, Flavor.MUSIC, 9, "z".repeat(80)),
            HeroProtocol.music("a".repeat(80), "b".repeat(80), true, 100, 100),
        )
        frames.forEach { assertTrue(it.size <= HeroProtocol.MAX_FRAME) }
    }
}
