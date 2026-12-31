package com.navigator.app.notifications

import com.navigator.app.ble.BccuProtocol.TurnIcon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoundaboutTest {

    private fun icon(text: String, leftHand: Boolean) = TurnIconHeuristic.parseManeuverFromText(text, leftHand)

    @Test fun exitNumberBecomesAnAngle() {
        assertEquals(TurnIcon.RAB_SECT_4_LH, icon("at the roundabout, take the 1st exit", true))
        assertEquals(TurnIcon.RAB_SECT_8_LH, icon("at the roundabout, take the 2nd exit", true))
        assertEquals(TurnIcon.RAB_SECT_12_LH, icon("at the roundabout, take the third exit", true))
        assertEquals(TurnIcon.RAB_SECT_16_LH, icon("at the roundabout, take the 4th exit", true))
        assertEquals(TurnIcon.RAB_SECT_8_RH, icon("at the roundabout, take exit 2", false))
    }

    @Test fun manyExitsStayInTheTable() =
        assertEquals(TurnIcon.RAB_SECT_16_LH, icon("at the roundabout, take the 7th exit", true))

    @Test fun sideWithoutAnExitNumber() {
        assertEquals(TurnIcon.RAB_SECT_4_LH, icon("at the roundabout, turn left", true))
        assertEquals(TurnIcon.RAB_SECT_12_LH, icon("at the roundabout, turn right", true))
        assertEquals(TurnIcon.RAB_SECT_4_RH, icon("at the roundabout, turn right", false))
        assertEquals(TurnIcon.RAB_SECT_12_RH, icon("at the roundabout, turn left", false))
    }

    @Test fun straightOverWhenNothingIsSaid() =
        assertEquals(TurnIcon.RAB_SECT_8_LH, icon("enter the roundabout", true))

    @Test fun mergeWithoutASideIsLeftToTheImage() {
        assertNull(icon("merge", true))
        assertEquals(TurnIcon.ENTER_HIGHWAY_LEFT_LANE, icon("merge left", true))
    }

    @Test fun trafficSideByCountry() {
        assertTrue(TrafficSide.isLeftHand("in"))
        assertTrue(TrafficSide.isLeftHand("GB"))
        assertFalse(TrafficSide.isLeftHand("de"))
        assertFalse(TrafficSide.isLeftHand(""))
    }
}
