package com.navigator.app.ble

import com.navigator.app.ble.BccuProtocol.NavRequestType
import com.navigator.app.ble.BccuProtocol.TurnIcon
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BccuProtocolTest {

    @Test fun roundaboutCodesAreContiguous() {
        for (n in 1..16) {
            assertEquals(25 + n, TurnIcon.valueOf("RAB_SECT_${n}_RH").binary)
            assertEquals(41 + n, TurnIcon.valueOf("RAB_SECT_${n}_LH").binary)
        }
    }

    @Test fun labelsNeverExceedTheirSlot() {
        val long = "a".repeat(60)
        assertEquals(1 + 8, BccuProtocol.buildTurnDistancePayload(long).size)
        assertEquals(1 + 32, BccuProtocol.buildTurnRoadPayload(long).size)
        assertEquals(1 + 8, BccuProtocol.buildEtaPayload(long).size)
    }

    @Test fun navigationState() {
        assertArrayEquals(byteArrayOf(3, -1), BccuProtocol.buildNavigationStatePayload(guidanceOn = true, gpsIconOn = true))
        assertArrayEquals(byteArrayOf(0, 40), BccuProtocol.buildNavigationStatePayload(guidanceOn = false, gpsIconOn = false, volume = 40))
    }

    @Test fun dashRequests() {
        assertEquals(BccuProtocol.NavRequest(NavRequestType.START_NAVIGATION, 3), BccuProtocol.parseNavRequest(byteArrayOf(1, 3)))
        assertEquals(BccuProtocol.NavRequest(NavRequestType.VOLUME_UNMUTE, null), BccuProtocol.parseNavRequest(byteArrayOf(-128)))
        assertNull(BccuProtocol.parseNavRequest(byteArrayOf()))
        assertNull(BccuProtocol.parseNavRequest(byteArrayOf(99)))
    }
}
