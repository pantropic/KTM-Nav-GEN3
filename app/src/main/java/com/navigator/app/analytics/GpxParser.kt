package com.navigator.app.analytics

import java.io.File
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset

/**
 * GPX track parser for ride analytics. Handles our own RouteRecorder output
 * (lat/lon + <ele> + <time> + od:speed/od:engine extensions) and, best-effort,
 * imported GPX from other apps (any attribute or tag order, any ISO 8601 time,
 * missing ele or extensions). Regex-based - our files are machine-written and
 * imported files only need the common shape.
 */
object GpxParser {

    data class TrackPoint(
        val lat: Double,
        val lon: Double,
        val timeMs: Long,
        val eleM: Double?,
        val speedKmh: Float?,
        val engineOn: Boolean?,
    )

    private val PT = Regex("""<trkpt\s([^>]*[^>/])>(.*?)</trkpt>""", RegexOption.DOT_MATCHES_ALL)
    private val LAT = Regex("""\blat\s*=\s*["']([^"']+)["']""")
    private val LON = Regex("""\blon\s*=\s*["']([^"']+)["']""")
    private val TIME = Regex("""<time>([^<]+)</time>""")
    private val ELE = Regex("""<ele>([^<]+)</ele>""")
    private val SPEED = Regex("""<od:speed>([\d.]+)</od:speed>""")
    private val ENGINE = Regex("""<od:engine>(on|off)</od:engine>""")

    /** ISO 8601 with "Z", an offset, or neither (then it is UTC, as GPX requires); any fraction of a second. */
    internal fun parseTime(text: String): Long? {
        val t = text.trim()
        return runCatching { OffsetDateTime.parse(t).toInstant().toEpochMilli() }
            .recoverCatching { LocalDateTime.parse(t).toInstant(ZoneOffset.UTC).toEpochMilli() }
            .getOrNull()
    }

    fun parse(file: File): List<TrackPoint> {
        val text = runCatching { file.readText() }.getOrNull() ?: return emptyList()
        return parse(text)
    }

    fun parse(text: String): List<TrackPoint> {
        val out = ArrayList<TrackPoint>(4096)
        for (m in PT.findAll(text)) {
            val attributes = m.groupValues[1]
            val lat = LAT.find(attributes)?.groupValues?.get(1)?.toDoubleOrNull() ?: continue
            val lon = LON.find(attributes)?.groupValues?.get(1)?.toDoubleOrNull() ?: continue
            val body = m.groupValues[2]
            val timeMs = TIME.find(body)?.groupValues?.get(1)?.let(::parseTime) ?: continue
            out.add(
                TrackPoint(
                    lat = lat,
                    lon = lon,
                    timeMs = timeMs,
                    eleM = ELE.find(body)?.groupValues?.get(1)?.trim()?.toDoubleOrNull(),
                    speedKmh = SPEED.find(body)?.groupValues?.get(1)?.toFloatOrNull(),
                    engineOn = ENGINE.find(body)?.groupValues?.get(1)?.let { it == "on" },
                )
            )
        }
        return out
    }
}
