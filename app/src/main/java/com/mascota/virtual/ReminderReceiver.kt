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
                Routine.scheduleAll(context)
                Driving.start(context)
                ParentService.start(context)
                return
            }
            ACTION_ROUTINE -> {
                onRoutine(context, intent)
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

    private fun onRoutine(context: Context, intent: Intent) {
        val kind = intent.getIntExtra("kind", 0)
        val code = intent.getIntExtra("code", 0)
        val h = intent.getIntExtra("h", -1)
        val m = intent.getIntExtra("m", -1)
        // Las diarias se reprograman para mañana (el "más tarde" no se repite)
        if (h >= 0 && m >= 0) Routine.schedule(context, code, kind, h, m)

        val pet = PetService.instance
        if (pet != null) {
            pet.routine(kind)
        } else if (kind == Routine.EVENING) {
            // Sin mascota activa: aviso de clima por notificación
            val pending = goAsync()
            Thread {
                val owner = OwnerProfile.load(context)
                Weather.fetch(context)?.let { Weather.eveningLine(it, owner.comma()) }?.let {
                    notifyText(context, 2001, "🌦️ Clima de mañana", it)
                }
                pending.finish()
            }.start()
        } else if (kind == Routine.MED) {
            // Sin mascota activa, al menos llega la notificación
            val owner = OwnerProfile.load(context)
            notifyText(context, 2000, "💊 Medicamentos",
                "¿Tomaste tus medicamentos${owner.comma()}?" +
                    (if (owner.medsName.isNotBlank()) " (${owner.medsName})" else ""))
        }
    }

    private fun notifyText(context: Context, id: Int, title: String, body: String) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH_REMINDER, "Recordatorios", NotificationManager.IMPORTANCE_HIGH)
        )
        val open = PendingIntent.getActivity(
            context, id, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(context, CH_REMINDER)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(id, n) }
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
        const val ACTION_ROUTINE = "com.mascota.virtual.RUTINA"
        private const val CH_ALARM = "alarmas"
        private const val CH_REMINDER = "recordatorios"
    }
}
