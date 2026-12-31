package com.navigator.app.notifications

import android.content.Context
import android.telephony.TelephonyManager
import java.util.Locale

object TrafficSide {

    private val LEFT_HAND = setOf(
        "AG", "AI", "AU", "BB", "BD", "BM", "BN", "BS", "BT", "BW", "CC", "CK", "CX", "CY", "DM", "FJ", "FK",
        "GB", "GD", "GG", "GS", "GY", "HK", "ID", "IE", "IM", "IN", "JE", "JM", "JP", "KE", "KI", "KN", "KY",
        "LC", "LK", "LS", "MO", "MS", "MT", "MU", "MV", "MW", "MY", "MZ", "NA", "NF", "NP", "NR", "NU", "NZ",
        "PG", "PK", "PN", "SB", "SC", "SG", "SH", "SR", "SZ", "TC", "TH", "TK", "TL", "TO", "TT", "TV", "TZ",
        "UG", "VC", "VG", "VI", "WS", "ZA", "ZM", "ZW",
    )

    fun isLeftHand(countryCode: String): Boolean = countryCode.uppercase(Locale.ROOT) in LEFT_HAND

    fun isLeftHand(context: Context): Boolean {
        val telephony = context.getSystemService(TelephonyManager::class.java)
        val country = listOf(
            runCatching { telephony?.networkCountryIso }.getOrNull(),
            runCatching { telephony?.simCountryIso }.getOrNull(),
            Locale.getDefault().country,
        ).firstOrNull { !it.isNullOrBlank() }
        return country != null && isLeftHand(country)
    }
}
