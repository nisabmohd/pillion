package app.pillion.ride.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaceLinkTest {
    @Test fun shareTextWithAddress() {
        val p = PlaceLink.parse("Bandra Fort\nByramji Jeejeebhoy Rd, Bandstand, Mumbai 400050\nhttps://maps.app.goo.gl/abc123")
        assertEquals("Bandra Fort", p.name)
        assertEquals("Byramji Jeejeebhoy Rd, Bandstand, Mumbai 400050", p.destination)
        assertEquals("https://maps.app.goo.gl/abc123", p.link)
    }

    @Test fun shareTextNameOnly() {
        val p = PlaceLink.parse("Lonavala https://maps.app.goo.gl/x9")
        assertEquals("Lonavala", p.name)
        assertEquals("Lonavala", p.destination)
    }

    @Test fun bareShortLink() {
        val p = PlaceLink.parse("https://maps.app.goo.gl/x9")
        assertNull(p.destination)
        assertTrue(p.linkOnly)
    }

    @Test fun longLinkWithCoordinates() {
        val p = PlaceLink.parse("https://www.google.com/maps/place/Gateway+of+India/@18.9219841,72.8346543,17z/data=x")
        assertEquals("18.9219841,72.8346543", p.destination)
        assertEquals("Gateway of India", p.name)
    }

    @Test fun queryLink() {
        val p = PlaceLink.parse("https://www.google.com/maps/search/?api=1&query=Andheri%20East%2C%20Mumbai")
        assertEquals("Andheri East, Mumbai", p.destination)
    }

    @Test fun typedAddress() {
        val p = PlaceLink.parse("Andheri East, Mumbai")
        assertEquals("Andheri East, Mumbai", p.destination)
        assertNull(p.link)
    }
}
