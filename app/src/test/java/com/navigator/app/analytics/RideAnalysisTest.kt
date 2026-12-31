package com.navigator.app.analytics

import com.navigator.app.analytics.RideEventDetector.TrafficKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RideAnalysisTest {

    private val start = 1_783_300_000_000L

    private fun ride(speeds: List<Float>, engine: Boolean? = null, drift: Double = 0.0): List<GpxParser.TrackPoint> {
        var lat = 12.97
        return speeds.mapIndexed { i, kmh ->
            lat += kmh / 3.6 / 111_195.0
            val wobble = if (i % 2 == 0) drift else -drift
            GpxParser.TrackPoint(lat, 77.59 + wobble, start + i * 1000L, 900.0, kmh, engine)
        }
    }

    @Test fun distanceOfASteadyRide() {
        val s = RideSeriesBuilder.build(ride(List(361) { 60f }))!!
        assertEquals(6.0, s.distanceKm, 0.05)
        assertEquals(60f, s.avgMovingKmh, 1f)
    }

    @Test fun aParkedBikeGoesNowhere() {
        val s = RideSeriesBuilder.build(ride(List(600) { 0f }, drift = 0.00003))!!
        assertEquals(0.0, s.distanceKm, 0.0)
        assertEquals(0L, s.movingMs)
    }

    @Test fun aStopSurvivesSimplification() {
        val pts = ride(List(60) { 50f } + List(40) { 0f } + List(60) { 50f }, engine = true)
        val s = RideSeriesBuilder.build(pts)!!
        val traffic = RideEventDetector.trafficRanges(s)
        assertEquals(TrafficKind.SIGNAL, traffic.single().kind)

        val kept = RideSeriesBuilder.simplifyIndices(s.points, 4.0, RideEventDetector.endpoints(traffic))
        assertTrue(kept.size < 20)
        val drawn = RideEventDetector.onSimplified(traffic, kept).single().range
        assertEquals(traffic.single().range.first, kept[drawn.first])
        assertEquals(traffic.single().range.last, kept[drawn.last])
    }

    @Test fun engineOffIsNotTraffic() {
        val s = RideSeriesBuilder.build(ride(List(30) { 50f } + List(60) { 0f }, engine = false))!!
        assertTrue(RideEventDetector.trafficRanges(s).isEmpty())
    }

    private fun sample(traffic: Boolean): TrafficPredictor.RideSample {
        val n = 30
        val ranges = if (traffic) listOf(RideEventDetector.TrafficRange(0 until n, TrafficKind.SIGNAL)) else emptyList()
        return TrafficPredictor.RideSample(
            LongArray(n) { start + it * 1000L }, DoubleArray(n) { 12.9701 }, DoubleArray(n) { 77.5901 }, ranges,
        )
    }

    @Test fun oneRideIsOnePassHoweverLongItWaited() {
        assertNull(TrafficPredictor.build(listOf(sample(true))).predict(12.9701, 77.5901, start))
    }

    @Test fun passesAreCountedPerRide() {
        val model = TrafficPredictor.build(listOf(sample(true), sample(false), sample(false), sample(false)))
        val p = model.predict(12.9701, 77.5901, start)
        assertNotNull(p)
        assertEquals(4, p!!.samples)
        assertEquals(0.25f, p.probability, 0f)
    }
}
