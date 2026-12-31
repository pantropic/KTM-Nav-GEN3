package com.navigator.app.analytics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GpxParserTest {

    @Test fun ownFormat() {
        val p = GpxParser.parse(
            """<trkpt lat="12.97" lon="77.59"><ele>910.5</ele><time>2026-07-06T10:00:00Z</time>
               <extensions><od:speed>42.5</od:speed><od:engine>on</od:engine></extensions></trkpt>""",
        ).single()
        assertEquals(12.97, p.lat, 0.0)
        assertEquals(77.59, p.lon, 0.0)
        assertEquals(910.5, p.eleM!!, 0.0)
        assertEquals(42.5f, p.speedKmh!!, 0f)
        assertEquals(true, p.engineOn)
    }

    @Test fun attributesInAnyOrder() {
        val p = GpxParser.parse("""<trkpt lon='77.59' lat='12.97'><time>2026-07-06T10:00:00Z</time></trkpt>""").single()
        assertEquals(12.97, p.lat, 0.0)
        assertEquals(77.59, p.lon, 0.0)
        assertNull(p.speedKmh)
    }

    @Test fun pointsWithoutATimeAreSkipped() =
        assertTrue(GpxParser.parse("""<trkpt lat="1" lon="2"><ele>3</ele></trkpt>""").isEmpty())

    @Test fun timesInAnyIsoForm() {
        val utc = GpxParser.parseTime("2026-07-06T10:00:00Z")!!
        assertEquals(utc + 250, GpxParser.parseTime("2026-07-06T10:00:00.250Z"))
        assertEquals(utc, GpxParser.parseTime("2026-07-06T15:30:00+05:30"))
        assertEquals(utc, GpxParser.parseTime(" 2026-07-06T10:00:00 "))
        assertNull(GpxParser.parseTime("yesterday"))
    }
}
