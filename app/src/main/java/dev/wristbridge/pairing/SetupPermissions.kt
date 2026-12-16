package dev.wristbridge.pairing

import android.Manifest

/**
 * Permissions for health sync and the file manager, asked from the Home "Finish setup" card.
 * Android asks for background health reading separately, after the foreground ones.
 */
object SetupPermissions {
    val FOREGROUND = arrayOf(
        Manifest.permission.ACTIVITY_RECOGNITION,
        "android.permission.health.READ_HEART_RATE",
        Manifest.permission.READ_MEDIA_IMAGES,
        Manifest.permission.READ_MEDIA_VIDEO,
        Manifest.permission.READ_MEDIA_AUDIO,
    )
    const val BACKGROUND_HEALTH = "android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND"

    /** The next batch to request, or null when everything is granted. */
    fun nextStep(granted: (String) -> Boolean): Array<String>? = when {
        FOREGROUND.any { !granted(it) } -> FOREGROUND.filterNot(granted).toTypedArray()
        !granted(BACKGROUND_HEALTH) -> arrayOf(BACKGROUND_HEALTH)
        else -> null
    }
}
