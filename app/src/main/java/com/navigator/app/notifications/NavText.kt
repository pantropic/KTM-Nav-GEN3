package com.navigator.app.notifications

import java.util.Locale

object NavText {

    data class Trip(val eta: String?, val remaining: String?)

    private const val NUMBER = """\d+(?:[.,]\d+)*"""
    private const val UNIT = """kilomet(?:er|re)s?|km|miles?|mi|yards?|yd|feet|foot|ft|met(?:er|re)s?|m"""
    private val DISTANCE = Regex("""(?<![\d.,:])($NUMBER)\s*($UNIT)\b""", RegexOption.IGNORE_CASE)
    private val ONLY_DISTANCE = Regex("""$NUMBER\s*(?:$UNIT)""", RegexOption.IGNORE_CASE)
    private val CLOCK = Regex("""(?<![\d:])(\d{1,2}):(\d{2})(?![\d:])(?:\s*([ap])\.?\s?m\b)?""", RegexOption.IGNORE_CASE)
    private val TRIP_SEPARATOR = Regex("""[·•|\-–—]""")
    private val ODD_SPACES = Regex("[\\u00A0\\u2007\\u2009\\u202F]")

    fun normalize(text: String?): String = text?.replace(ODD_SPACES, " ")?.trim().orEmpty()

    fun isDistance(text: String?): Boolean = ONLY_DISTANCE.matches(normalize(text))

    fun meters(text: String?): Double? {
        val match = DISTANCE.find(normalize(text)) ?: return null
        val value = number(match.groupValues[1]) ?: return null
        val unit = match.groupValues[2].lowercase(Locale.ROOT)
        return value * when {
            unit.startsWith("k") -> 1000.0
            unit.startsWith("mi") -> 1609.344
            unit.startsWith("y") -> 0.9144
            unit.startsWith("f") -> 0.3048
            else -> 1.0
        }
    }

    fun trip(vararg lines: String?): Trip {
        var eta: String? = null
        var remaining: String? = null
        for (line in lines) {
            for (segment in normalize(line).split(TRIP_SEPARATOR).map { it.trim() }) {
                if (eta == null) eta = clock(segment)
                if (remaining == null && isDistance(segment)) remaining = segment
            }
        }
        return Trip(eta, remaining)
    }

    private fun clock(text: String): String? {
        val match = CLOCK.find(text) ?: return null
        var hour = match.groupValues[1].toInt()
        val minute = match.groupValues[2].toInt()
        when (match.groupValues[3].lowercase(Locale.ROOT)) {
            "p" -> if (hour < 12) hour += 12
            "a" -> if (hour == 12) hour = 0
        }
        if (hour > 23 || minute > 59) return null
        return "%02d:%02d".format(Locale.US, hour, minute)
    }

    private fun number(text: String): Double? {
        val last = text.lastIndexOfAny(charArrayOf('.', ','))
        if (last < 0) return text.toDoubleOrNull()
        val whole = text.substring(0, last).filter { it.isDigit() }
        val tail = text.substring(last + 1)
        val oneKind = text.filterNot { it.isDigit() }.toSet().size == 1
        val grouped = tail.length == 3 && oneKind && !whole.startsWith("0")
        return (if (grouped) whole + tail else "$whole.$tail").toDoubleOrNull()
    }
}
