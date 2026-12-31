package com.mensa.riderintercom

import com.mensa.riderintercom.discovery.HostBeacon
import com.mensa.riderintercom.discovery.clipUtf8
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BeaconNameTest {

    private fun clip(name: String) = clipUtf8(name, HostBeacon.MAX_NAME_BYTES)

    @Test fun shortNameIsUnchanged() = assertEquals("Ravi", clip("Ravi").toString(Charsets.UTF_8))

    @Test fun longNameIsCut() = assertEquals("Christopher ", clip("Christopher Robin").toString(Charsets.UTF_8))

    @Test fun neverCutInsideACharacter() {
        val name = "\u0CB0\u0CB5\u0CBF\u0C95\u0CC1\u0CAE"
        val clipped = clip(name).toString(Charsets.UTF_8)
        assertTrue(name.startsWith(clipped))
        assertEquals(4, clipped.length)
        assertEquals("abcdefghijk", clip("abcdefghijk\u0CB0").toString(Charsets.UTF_8))
    }

    @Test fun scanResponseFits() = assertTrue(2 + 16 + 1 + HostBeacon.MAX_NAME_BYTES <= 31)
}
