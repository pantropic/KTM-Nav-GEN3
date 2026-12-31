package com.navigator.app.notifications

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationRulesTest {

    private fun guidance(ongoing: Boolean, category: String?, title: String = "", text: String = "") =
        NotificationRules.isLiveGuidance(ongoing, category, title, text)

    private fun incoming(type: Int?, timer: Boolean = false, fullScreen: Boolean = false, text: String = "") =
        NotificationRules.isIncomingCall(type, timer, fullScreen, text)

    @Test fun guidance() {
        assertTrue(guidance(ongoing = true, category = "navigation"))
        assertTrue(guidance(ongoing = false, category = "navigation"))
        assertTrue(guidance(ongoing = true, category = null, title = "Head north"))
        assertTrue(guidance(ongoing = true, category = "service", title = "400 m"))
    }

    @Test fun otherMapsNotificationsAreNotGuidance() {
        assertFalse(guidance(ongoing = true, category = "progress", title = "Downloading maps", text = "40 m"))
        assertFalse(guidance(ongoing = true, category = "location_sharing"))
        assertFalse(guidance(ongoing = true, category = "service", title = "Maps is running"))
        assertFalse(guidance(ongoing = false, category = null, title = "Rate this place"))
    }

    @Test fun callTypeDecides() {
        assertTrue(incoming(1))
        assertTrue(incoming(3))
        assertFalse(incoming(2, fullScreen = true, text = "Incoming call"))
    }

    @Test fun withoutACallType() {
        assertTrue(incoming(null, fullScreen = true))
        assertTrue(incoming(null, text = "Incoming voice call"))
        assertFalse(incoming(null, timer = true, text = "Incoming voice call"))
        assertFalse(incoming(null, text = "Ongoing call"))
    }
}
