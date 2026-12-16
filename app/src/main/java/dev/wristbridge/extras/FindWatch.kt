package dev.wristbridge.extras

import android.Manifest
import android.app.NotificationChannel
import android.content.pm.PackageManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.VibrationEffect
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import dev.wristbridge.R
import dev.wristbridge.link.Frame
import dev.wristbridge.link.FrameType
import dev.wristbridge.link.WatchGattServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject

/** Rings and vibrates until dismissed on the watch or stopped from the iPhone. */
object FindWatch {
    private const val CHANNEL = "find_watch"
    private const val NOTIFICATION_ID = 2000
    private var ringtone: Ringtone? = null

    fun start(context: Context) {
        stopSound(context)
        val alarm = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        ringtone = RingtoneManager.getRingtone(context, alarm)?.apply {
            audioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
            isLooping = true
            play()
        }
        context.getSystemService(VibratorManager::class.java).defaultVibrator
            .vibrate(VibrationEffect.createWaveform(longArrayOf(0, 600, 400), 0))

        val manager = NotificationManagerCompat.from(context)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Find my watch", NotificationManager.IMPORTANCE_HIGH))
        val stop = PendingIntent.getBroadcast(context, 0, Intent(context, StopReceiver::class.java), PendingIntent.FLAG_IMMUTABLE)
        // Without notification permission it still rings; there's just no "Found it" button.
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        runCatching {
            manager.notify(
                NOTIFICATION_ID,
                NotificationCompat.Builder(context, CHANNEL)
                    .setSmallIcon(R.drawable.ic_find)
                    .setContentTitle("Here I am!")
                    .setContentText("Your iPhone is looking for this watch")
                    .setCategory(NotificationCompat.CATEGORY_ALARM)
                    .setPriority(NotificationCompat.PRIORITY_MAX)
                    .setOngoing(true)
                    .setSilent(true)
                    .addAction(0, "Found it", stop)
                    .setDeleteIntent(stop)
                    .build(),
            )
        }
    }

    fun stop(context: Context) {
        stopSound(context)
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }

    private fun stopSound(context: Context) {
        ringtone?.stop()
        ringtone = null
        context.getSystemService(VibratorManager::class.java).defaultVibrator.cancel()
    }

    /** "Found it" on the watch: stop ringing and tell the iPhone, so its button resets. */
    class StopReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            stop(context)
            val pending = goAsync()
            CoroutineScope(Dispatchers.Default).launch {
                try {
                    WatchGattServer.active?.send(Frame.json(FrameType.FIND_WATCH, JSONObject().put("on", false)))
                } finally {
                    pending.finish()
                }
            }
        }
    }
}
