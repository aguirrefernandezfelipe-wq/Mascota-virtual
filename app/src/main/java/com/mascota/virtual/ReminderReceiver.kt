package com.mascota.virtual

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import androidx.core.app.NotificationCompat

/** Suena el recordatorio/alarma: notificación + la mascota lo dice en un globo. */
class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> {
                Reminders.rescheduleAll(context)
                return
            }
            ACTION_FIRE -> Unit
            else -> return
        }
        val id = intent.getIntExtra("id", -1)
        val r = Reminders.find(context, id) ?: return

        notify(context, r)
        PetService.instance?.remind(r)

        if (r.daily) Reminders.schedule(context, r) else Reminders.remove(context, r.id)
    }

    private fun notify(context: Context, r: Reminder) {
        val nm = context.getSystemService(NotificationManager::class.java)
        val channel = if (r.alarm) CH_ALARM else CH_REMINDER
        if (r.alarm) {
            nm.createNotificationChannel(
                NotificationChannel(CH_ALARM, "Alarmas", NotificationManager.IMPORTANCE_HIGH).apply {
                    setSound(
                        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
                    )
                    enableVibration(true)
                }
            )
        } else {
            nm.createNotificationChannel(
                NotificationChannel(CH_REMINDER, "Recordatorios", NotificationManager.IMPORTANCE_HIGH)
            )
        }
        val open = PendingIntent.getActivity(
            context, r.id, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(if (r.alarm) "⏰ Alarma ${r.timeText()}" else "🐾 Recordatorio")
            .setContentText(r.text)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(if (r.alarm) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        // La alarma sigue sonando hasta que la tocas o la deslizas
        if (r.alarm) n.flags = n.flags or android.app.Notification.FLAG_INSISTENT
        runCatching { nm.notify(1000 + r.id, n) }
    }

    companion object {
        const val ACTION_FIRE = "com.mascota.virtual.RECORDATORIO"
        private const val CH_ALARM = "alarmas"
        private const val CH_REMINDER = "recordatorios"
    }
}
