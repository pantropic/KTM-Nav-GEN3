package com.navigator.app.dash

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DashTextTest {

    @Test fun plainTextIsUnchanged() = assertEquals("MG Rd & 5th", DashText.clean("MG Rd & 5th"))

    @Test fun accentsAreDropped() = assertEquals("Muller Strasse", DashText.clean("M\u00FCller Stra\u00DFe"))

    @Test fun noBreakSpacesBecomeSpaces() = assertEquals("400 m", DashText.clean("400\u00A0m"))

    @Test fun typographicSignsAreReplaced() =
        assertEquals("Don't - Rs500", DashText.clean("Don\u2019t \u2013 \u20B9500"))

    @Test fun emojiAndOtherScriptsLeaveNoGaps() {
        assertEquals("Call me", DashText.clean("\uD83D\uDE00 Call  \uD83D\uDCDE me"))
        assertEquals("", DashText.clean("\u0C95\u0CA8\u0CCD\u0CA8\u0CA1"))
    }

    @Test fun shortenCutsAtAWord() {
        assertEquals("Outer Ring...", DashText.shorten("Outer Ring Road Junction", 16))
        assertEquals("Short", DashText.shorten("Short", 16))
    }

    @Test fun shortenNeverExceedsTheSlot() {
        for (max in 4..32) {
            assertTrue(DashText.shorten("Thiruvananthapuram Bypass Service Road", max).length <= max)
        }
    }
}
