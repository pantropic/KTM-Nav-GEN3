package com.navigator.app.dash

import java.text.Normalizer

object DashText {

    private val SUBSTITUTES = mapOf(
        'ß' to "ss", 'æ' to "ae", 'Æ' to "AE", 'œ' to "oe", 'Œ' to "OE",
        'ø' to "o", 'Ø' to "O", 'đ' to "d", 'Đ' to "D", 'ł' to "l", 'Ł' to "L", 'ı' to "i",
        '\u2018' to "'", '\u2019' to "'", '\u201C' to "\"", '\u201D' to "\"",
        '\u2010' to "-", '\u2011' to "-", '\u2013' to "-", '\u2014' to "-", '\u2212' to "-",
        '\u00B7' to "-", '\u2022' to "-", '₹' to "Rs", '€' to "EUR", '£' to "GBP",
    )
    private val SPACES = Regex("\\s+")

    fun clean(raw: String): String {
        val out = StringBuilder(raw.length)
        for (c in Normalizer.normalize(raw, Normalizer.Form.NFKD)) {
            when {
                c.code in 32..126 -> out.append(c)
                SUBSTITUTES.containsKey(c) -> out.append(SUBSTITUTES[c])
                Character.getType(c) == Character.NON_SPACING_MARK.toInt() -> {}
                else -> out.append(' ')
            }
        }
        return out.replace(SPACES, " ").trim()
    }

    fun shorten(text: String, max: Int): String {
        if (text.length <= max) return text
        val head = text.take(max - 3)
        val space = head.lastIndexOf(' ')
        return (if (space > max / 2) head.take(space) else head).trimEnd() + "..."
    }
}
