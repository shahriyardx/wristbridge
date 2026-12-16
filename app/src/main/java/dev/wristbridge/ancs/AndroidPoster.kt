package dev.wristbridge.ancs

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import dev.wristbridge.R
import java.time.ZoneId

/** Posts mirrored iPhone notifications into the watch's own notification stream. */
class AndroidPoster(private val context: Context, private val vibrate: () -> Boolean) : Poster {
    private val manager = NotificationManagerCompat.from(context)

    init {
        CATEGORY_NAMES.forEach { (category, name) ->
            manager.createNotificationChannel(
                NotificationChannel(channelId(category), name, NotificationManager.IMPORTANCE_HIGH),
            )
        }
    }

    override fun post(n: MirroredNotification) {
        if (!manager.areNotificationsEnabled()) return
        val builder = NotificationCompat.Builder(context, channelId(n.category))
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(n.title.ifEmpty { n.appName })
            .setContentText(n.body)
            .setSubText(n.appName)
            .setStyle(NotificationCompat.BigTextStyle().bigText(n.body))
            .setGroup(n.appId)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setSilent(n.silent || !vibrate())
            .setCategory(if (n.category == AncsCategory.MISSED_CALL) NotificationCompat.CATEGORY_MISSED_CALL else NotificationCompat.CATEGORY_MESSAGE)
        n.time?.let { builder.setWhen(it.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()) }
        n.positiveLabel?.let { builder.addAction(0, it, actionIntent(n.key, positive = true)) }
        n.negativeLabel?.let { builder.addAction(0, it, actionIntent(n.key, positive = false)) }
        try {
            manager.notify(n.key, NOTIFICATION_ID, builder.build())
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS revoked; nothing to show.
        }
    }

    override fun cancel(key: String) = manager.cancel(key, NOTIFICATION_ID)

    private fun actionIntent(key: String, positive: Boolean): PendingIntent {
        val intent = Intent(context, AncsActionReceiver::class.java)
            .putExtra(AncsActionReceiver.EXTRA_KEY, key)
            .putExtra(AncsActionReceiver.EXTRA_POSITIVE, positive)
        val requestCode = (key + positive).hashCode()
        return PendingIntent.getBroadcast(context, requestCode, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun channelId(category: Int) = "ancs_$category"

    private companion object {
        const val NOTIFICATION_ID = 1
        val CATEGORY_NAMES = mapOf(
            AncsCategory.OTHER to "Other",
            AncsCategory.MISSED_CALL to "Missed calls",
            AncsCategory.VOICEMAIL to "Voicemail",
            AncsCategory.SOCIAL to "Messages and social",
            AncsCategory.SCHEDULE to "Calendar",
            AncsCategory.EMAIL to "Email",
            AncsCategory.NEWS to "News",
            AncsCategory.HEALTH_AND_FITNESS to "Health and fitness",
            AncsCategory.BUSINESS_AND_FINANCE to "Business and finance",
            AncsCategory.LOCATION to "Location",
            AncsCategory.ENTERTAINMENT to "Entertainment",
        )
    }
}
