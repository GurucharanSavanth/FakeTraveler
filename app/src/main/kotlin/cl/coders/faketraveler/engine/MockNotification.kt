package cl.coders.faketraveler.engine

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import cl.coders.faketraveler.MainActivity
import cl.coders.faketraveler.R
import cl.coders.faketraveler.engine.geo.format

/** The persistent "mocking" notification: live coordinates and a STOP action. */
object MockNotification {
    const val ID = 1
    private const val CHANNEL = "mocking"

    fun createChannel(context: Context) {
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(
                CHANNEL,
                context.getString(R.string.notification_channel),
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
    }

    fun text(context: Context, state: EngineState): String {
        val running = state as? EngineState.Running
        val coordinates = running?.fix?.point?.format() ?: return context.getString(R.string.notification_starting)
        return if (running.paused) context.getString(R.string.notification_paused, coordinates) else coordinates
    }

    fun build(context: Context, text: String): Notification {
        val immutable = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), immutable)
        // Straight to our unexported service: no receiver exists for another app to poke.
        val stop = PendingIntent.getService(context, 0, MockEngineService.stopIntent(context), immutable)
        return NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_pin)
            .setContentTitle(context.getString(R.string.notification_title))
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(open)
            .addAction(0, context.getString(R.string.stop), stop)
            .build()
    }
}
