package com.navigator.app.notifications

import org.junit.Assert.assertEquals
import org.junit.Test

class NavFieldsTest {

    private fun split(title: String?, text: String?, critical: String? = null) = NavFields.split(title, text, critical)

    @Test fun noBreakSpaceInTheDistance() =
        assertEquals(NavFields.Split("400 m", "MG Rd"), split("400\u00A0m", "MG Rd"))

    @Test fun distanceInTheTextLine() =
        assertEquals(NavFields.Split("400 m", "Turn left"), split("Turn left", "400 m"))

    @Test fun instructionWithoutADistanceIsTheRoad() =
        assertEquals(NavFields.Split(null, "Head north on MG Rd"), split("Head north on MG Rd", null))

    @Test fun travelTimeIsNotADistance() =
        assertEquals(NavFields.Split(null, "Turn left"), split("Turn left", null, "12 min"))

    @Test fun distanceTitleTakesTheRoadFromTheText() =
        assertEquals(NavFields.Split("400 m", "MG Rd"), split("400 m \u00B7 ", "MG Rd"))

    @Test fun nothingAtAll() = assertEquals(NavFields.Split(null, null), split(null, null))
}
