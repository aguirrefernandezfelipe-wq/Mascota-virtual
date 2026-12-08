package com.mascota.virtual

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import java.util.Calendar

/**
 * Rutina diaria según el perfil del dueño: despertar, dormir, comidas y medicamentos.
 */
object Routine {

    const val WAKE = 1
    const val SLEEP = 2
    const val LUNCH = 3
    const val DINNER = 4
    const val MED = 5
    const val EVENING = 6

    private const val CODE_WAKE = 9001
    private const val CODE_SLEEP = 9002
    private const val CODE_LUNCH = 9003
    private const val CODE_DINNER = 9004
    private const val CODE_EVENING = 9005
    private const val CODE_MED = 9100   // 9100..9119
    private const val CODE_SNOOZE = 9199

    fun scheduleAll(context: Context) {
        cancelAll(context)
        val p = OwnerProfile.load(context)
        schedule(context, CODE_WAKE, WAKE, p.wakeH, p.wakeM)
        schedule(context, CODE_SLEEP, SLEEP, p.sleepH, p.sleepM)
        if (p.mealReminders) {
            schedule(context, CODE_LUNCH, LUNCH, 13, 30)
            schedule(context, CODE_DINNER, DINNER, 20, 30)
        }
        schedule(context, CODE_EVENING, EVENING, 20, 0)
        p.medTimes().take(20).forEachIndexed { i, (h, m) -> schedule(context, CODE_MED + i, MED, h, m) }
    }

    /** "Más tarde" en los medicamentos: vuelve a preguntar en X minutos. */
    fun snoozeMeds(context: Context, minutes: Int) {
        val at = System.currentTimeMillis() + minutes * 60_000L
        set(context, at, pending(context, CODE_SNOOZE, MED, -1, -1))
    }

    fun schedule(context: Context, code: Int, kind: Int, h: Int, m: Int) {
        val c = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, m)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        if (c.timeInMillis <= System.currentTimeMillis() + 1000) c.add(Calendar.DAY_OF_YEAR, 1)
        set(context, c.timeInMillis, pending(context, code, kind, h, m))
    }

    private fun set(context: Context, at: Long, pi: PendingIntent) {
        val am = context.getSystemService(AlarmManager::class.java)
        if (Reminders.canExact(context)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }

    private fun pending(context: Context, code: Int, kind: Int, h: Int, m: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context, code,
            Intent(context, ReminderReceiver::class.java)
                .setAction(ReminderReceiver.ACTION_ROUTINE)
                .putExtra("kind", kind).putExtra("code", code).putExtra("h", h).putExtra("m", m),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    private fun cancelAll(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java)
        val codes = listOf(CODE_WAKE, CODE_SLEEP, CODE_LUNCH, CODE_DINNER, CODE_EVENING) + (CODE_MED until CODE_MED + 20)
        codes.forEach { am.cancel(pending(context, it, 0, 0, 0)) }
    }
}
