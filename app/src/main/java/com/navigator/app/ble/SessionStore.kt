package com.navigator.app.ble

import android.content.Context
import android.util.Base64

class SessionStore(context: Context) {

    class Session(val m1: ByteArray, val iv: ByteArray, val secret: ByteArray) {
        fun sameAs(other: Session) =
            m1.contentEquals(other.m1) && iv.contentEquals(other.iv) && secret.contentEquals(other.secret)
    }

    private val prefs = context.getSharedPreferences("navigator_session", Context.MODE_PRIVATE)

    fun load(address: String): Session? {
        val parts = prefs.getString(address.uppercase(), null)?.split(",") ?: return null
        if (parts.size != 3) return null
        val bytes = parts.map { runCatching { Base64.decode(it, Base64.NO_WRAP) }.getOrNull() ?: return null }
        if (bytes[1].size != 16 || bytes[2].size != 16) return null
        return Session(bytes[0], bytes[1], bytes[2])
    }

    fun save(address: String, session: Session) {
        if (load(address)?.sameAs(session) == true) return
        val encoded = listOf(session.m1, session.iv, session.secret)
            .joinToString(",") { Base64.encodeToString(it, Base64.NO_WRAP) }
        prefs.edit().putString(address.uppercase(), encoded).apply()
    }

    fun clear(address: String) {
        prefs.edit().remove(address.uppercase()).apply()
    }
}
