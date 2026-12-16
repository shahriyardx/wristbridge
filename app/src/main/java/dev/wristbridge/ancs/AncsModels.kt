package dev.wristbridge.ancs

data class NotificationEvent(val eventId: Int, val flags: Int, val category: Int, val uid: Long) {
    companion object {
        const val ADDED = 0
        const val MODIFIED = 1
        const val REMOVED = 2

        const val FLAG_SILENT = 0x01
        const val FLAG_IMPORTANT = 0x02
        const val FLAG_PRE_EXISTING = 0x04
        const val FLAG_POSITIVE_ACTION = 0x08
        const val FLAG_NEGATIVE_ACTION = 0x10
    }
}

object AncsCategory {
    const val OTHER = 0
    const val INCOMING_CALL = 1
    const val MISSED_CALL = 2
    const val VOICEMAIL = 3
    const val SOCIAL = 4
    const val SCHEDULE = 5
    const val EMAIL = 6
    const val NEWS = 7
    const val HEALTH_AND_FITNESS = 8
    const val BUSINESS_AND_FINANCE = 9
    const val LOCATION = 10
    const val ENTERTAINMENT = 11
}

object AncsAttr {
    const val APP_IDENTIFIER = 0
    const val TITLE = 1
    const val SUBTITLE = 2
    const val MESSAGE = 3
    const val DATE = 5
    const val POSITIVE_ACTION_LABEL = 6
    const val NEGATIVE_ACTION_LABEL = 7

    const val APP_DISPLAY_NAME = 0
}

sealed interface AncsResponse {
    data class NotificationAttrs(val uid: Long, val attrs: Map<Int, String>) : AncsResponse
    data class AppAttrs(val appId: String, val attrs: Map<Int, String>) : AncsResponse
}
