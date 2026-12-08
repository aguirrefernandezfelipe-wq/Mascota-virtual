package com.mascota.virtual

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

/** Un recordatorio o alarma. */
data class Reminder(
    val id: Int,
    val text: String,
    val hour: Int,
    val minute: Int,
    val daily: Boolean,
    val alarm: Boolean
) {
    fun timeText(): String = "%02d:%02d".format(hour, minute)
}

/** Guarda los recordatorios en el celular y los programa con AlarmManager. */
object Reminders {

    private const val PREFS = "recordatorios"
    private const val KEY = "lista"

    fun all(context: Context): List<Reminder> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "[]") ?: "[]"
        val arr = runCatching { JSONArray(raw) }.getOrElse { JSONArray() }
        return (0 until arr.length()).mapNotNull { i ->
            runCatching {
                val o = arr.getJSONObject(i)
                Reminder(
                    o.getInt("id"), o.getString("text"), o.getInt("hour"), o.getInt("minute"),
                    o.getBoolean("daily"), o.getBoolean("alarm")
                )
            }.getOrNull()
        }.sortedBy { it.hour * 60 + it.minute }
    }

    private fun saveAll(context: Context, list: List<Reminder>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().apply {
                put("id", it.id); put("text", it.text); put("hour", it.hour)
                put("minute", it.minute); put("daily", it.daily); put("alarm", it.alarm)
            })
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, arr.toString()).apply()
    }

    fun add(context: Context, text: String, hour: Int, minute: Int, daily: Boolean, alarm: Boolean): Reminder {
        val list = all(context)
        val id = (list.maxOfOrNull { it.id } ?: 0) + 1
        val r = Reminder(id, text, hour, minute, daily, alarm)
        saveAll(context, list + r)
        schedule(context, r)
        return r
    }

    fun remove(context: Context, id: Int) {
        cancel(context, id)
        saveAll(context, all(context).filter { it.id != id })
    }

    fun find(context: Context, id: Int) = all(context).firstOrNull { it.id == id }

    fun canExact(context: Context): Boolean {
        val am = context.getSystemService(AlarmManager::class.java)
        return Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
    }

    private fun nextTime(r: Reminder): Long {
        val c = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, r.hour)
            set(Calendar.MINUTE, r.minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (c.timeInMillis <= System.currentTimeMillis() + 1000) c.add(Calendar.DAY_OF_YEAR, 1)
        return c.timeInMillis
    }

    private fun pending(context: Context, id: Int): PendingIntent = PendingIntent.getBroadcast(
        context, id,
        Intent(context, ReminderReceiver::class.java).setAction(ReminderReceiver.ACTION_FIRE).putExtra("id", id),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    fun schedule(context: Context, r: Reminder) {
        val am = context.getSystemService(AlarmManager::class.java)
        val at = nextTime(r)
        val pi = pending(context, r.id)
        if (canExact(context)) {
            if (r.alarm) {
                val show = PendingIntent.getActivity(
                    context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
                )
                am.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), pi)
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            }
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    private fun cancel(context: Context, id: Int) {
        context.getSystemService(AlarmManager::class.java).cancel(pending(context, id))
    }

    fun rescheduleAll(context: Context) = all(context).forEach { schedule(context, it) }
}
