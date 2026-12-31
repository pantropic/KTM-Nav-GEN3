package com.navigator.app.notifications

object NotificationRules {

    const val CATEGORY_CALL = "call"
    private const val CATEGORY_NAVIGATION = "navigation"
    private const val CATEGORY_SERVICE = "service"
    private val NEVER_GUIDANCE = setOf("progress", "transport", "location_sharing")

    private const val CALL_TYPE_INCOMING = 1
    private const val CALL_TYPE_ONGOING = 2
    private const val CALL_TYPE_SCREENING = 3
    private val INCOMING_WORDS = Regex("""\b(incoming|ringing)\b""", RegexOption.IGNORE_CASE)

    fun isLiveGuidance(ongoing: Boolean, category: String?, title: String, text: String): Boolean = when (category) {
        CATEGORY_NAVIGATION -> true
        in NEVER_GUIDANCE -> false
        CATEGORY_SERVICE -> ongoing && (NavText.meters(title) != null || NavText.meters(text) != null)
        else -> ongoing
    }

    fun isIncomingCall(callType: Int?, hasTimer: Boolean, isFullScreen: Boolean, text: String): Boolean = when {
        callType == CALL_TYPE_INCOMING || callType == CALL_TYPE_SCREENING -> true
        callType == CALL_TYPE_ONGOING || hasTimer -> false
        else -> isFullScreen || INCOMING_WORDS.containsMatchIn(text)
    }
}
