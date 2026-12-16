package dev.wristbridge.pairing

import android.Manifest
import android.os.Build

/**
 * Health permissions for the Home "Finish setup" card. Wear OS 6 (API 36) split BODY_SENSORS into
 * android.permission.health.*; Wear OS 4 and 5 still use BODY_SENSORS. Background reading is asked separately.
 */
object SetupPermissions {
    private const val WEAR_OS_6 = 36

    fun foreground(sdk: Int = Build.VERSION.SDK_INT): Array<String> = arrayOf(
        Manifest.permission.ACTIVITY_RECOGNITION,
        if (sdk >= WEAR_OS_6) "android.permission.health.READ_HEART_RATE" else Manifest.permission.BODY_SENSORS,
    )

    fun background(sdk: Int = Build.VERSION.SDK_INT): String =
        if (sdk >= WEAR_OS_6) "android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND" else Manifest.permission.BODY_SENSORS_BACKGROUND

    /** Photo, video and audio access for the file manager. */
    val MEDIA = arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_AUDIO)

    /** The next batch to request, or null when health setup is complete. */
    fun nextStep(sdk: Int = Build.VERSION.SDK_INT, granted: (String) -> Boolean): Array<String>? = when {
        foreground(sdk).any { !granted(it) } -> foreground(sdk).filterNot(granted).toTypedArray()
        !granted(background(sdk)) -> arrayOf(background(sdk))
        else -> null
    }
}
