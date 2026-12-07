package app.pillion.ride.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BikeNameTest {
    @Test fun consoleCodesAreNotNames() {
        assertTrue(Bike.isConsoleCode("MDL0100000028139"))
        assertTrue(Bike.isConsoleCode("0100000028139"))
    }

    @Test fun realNamesStay() {
        assertFalse(Bike.isConsoleCode("Xpulse 210"))
        assertFalse(Bike.isConsoleCode("My Hero"))
        assertFalse(Bike.isConsoleCode("Bike 12345"))
    }
}
