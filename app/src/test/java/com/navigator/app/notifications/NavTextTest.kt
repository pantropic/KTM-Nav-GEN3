package com.navigator.app.notifications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NavTextTest {

    private fun meters(text: String) = NavText.meters(text)!!

    @Test fun metricDistances() {
        assertEquals(400.0, meters("400 m"), 0.01)
        assertEquals(1200.0, meters("1.2 km"), 0.01)
        assertEquals(1200.0, meters("1,2 km"), 0.01)
        assertEquals(400.0, meters("400\u00A0m"), 0.01)
        assertEquals(500.0, meters("0.500 km"), 0.01)
    }

    @Test fun imperialDistances() {
        assertEquals(304.8, meters("1,000 ft"), 0.01)
        assertEquals(804.67, meters("0.5 mi"), 0.01)
        assertEquals(91.44, meters("100 yd"), 0.01)
    }

    @Test fun minutesAreNotMetres() {
        assertNull(NavText.meters("22 min"))
        assertEquals(9700.0, meters("22 min \u00B7 9.7 km"), 0.01)
    }

    @Test fun roadNumbersAreNotDistances() {
        assertNull(NavText.meters("Turn left onto 1st Main Rd"))
        assertNull(NavText.meters("Continue on NH-44"))
    }

    @Test fun isDistanceWantsNothingElse() {
        assertTrue(NavText.isDistance("400 m"))
        assertTrue(NavText.isDistance("1.2\u202Fkm"))
        assertFalse(NavText.isDistance("400 m left"))
        assertFalse(NavText.isDistance("12 min"))
        assertFalse(NavText.isDistance(null))
    }

    @Test fun tripLineWithTwelveHourClock() {
        assertEquals(NavText.Trip("02:12", "9.7 km"), NavText.trip("22 min \u00B7 9.7 km \u00B7 2:12 am ETA"))
        assertEquals(NavText.Trip("14:12", "9.7 km"), NavText.trip("22 min \u00B7 9.7 km \u00B7 2:12\u202Fpm ETA"))
    }

    @Test fun noonAndMidnight() {
        assertEquals("12:05", NavText.trip("Arrive 12:05 pm").eta)
        assertEquals("00:05", NavText.trip("Arrive 12:05 a.m.").eta)
    }

    @Test fun twentyFourHourClock() = assertEquals("16:51", NavText.trip("9 min - 2.4 km - Arrive 16:51").eta)

    @Test fun tripTakesWhatEachLineHas() {
        assertEquals(NavText.Trip("08:15", "12 km"), NavText.trip(null, "Arrive 8:15", "12 km"))
        assertEquals(NavText.Trip(null, null), NavText.trip("Rerouting", null))
    }
}
