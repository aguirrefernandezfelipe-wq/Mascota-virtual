package com.mascota.virtual

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import java.util.Calendar

/** Tiempo en pantalla calculado en el celular (usa el permiso "Acceso al uso"). */
object ScreenTime {

    data class AppUse(val pkg: String, val label: String, val ms: Long)

    private fun startOfDay(): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun ignored(c: Context): Set<String> {
        val home = c.packageManager.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0
        ).map { it.activityInfo.packageName }
        return (home + c.packageName + "com.android.systemui").toSet()
    }

    @Suppress("DEPRECATION")
    fun today(c: Context): List<AppUse> {
        if (!AppWatcher.hasPermission(c)) return emptyList()
        val usm = c.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val now = System.currentTimeMillis()
        val start = startOfDay()
        val events = usm.queryEvents(start, now)
        val e = UsageEvents.Event()
        val open = HashMap<String, Long>()
        val total = HashMap<String, Long>()
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            when (e.eventType) {
                UsageEvents.Event.MOVE_TO_FOREGROUND -> open[e.packageName] = e.timeStamp
                UsageEvents.Event.MOVE_TO_BACKGROUND -> open.remove(e.packageName)?.let {
                    total[e.packageName] = (total[e.packageName] ?: 0L) + (e.timeStamp - it)
                }
            }
        }
        // La app que está abierta ahora
        open.maxByOrNull { it.value }?.let { (pkg, t) -> total[pkg] = (total[pkg] ?: 0L) + (now - t) }
        val skip = ignored(c)
        return total.filter { it.key !in skip && it.value > 30_000 }
            .map { AppUse(it.key, label(c, it.key), it.value) }
            .sortedByDescending { it.ms }
    }

    fun totalToday(c: Context): Long = today(c).sumOf { it.ms }

    fun weekAverage(c: Context): Long {
        if (!AppWatcher.hasPermission(c)) return 0
        val usm = c.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val now = System.currentTimeMillis()
        val skip = ignored(c)
        val stats = usm.queryAndAggregateUsageStats(now - 7L * 24 * 3600_000, now)
        return stats.filter { it.key !in skip }.values.sumOf { it.totalTimeInForeground } / 7
    }

    @Suppress("DEPRECATION")
    fun label(c: Context, pkg: String): String = try {
        val pm = c.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    } catch (e: Exception) {
        pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }
    }

    fun fmt(ms: Long): String {
        val m = ms / 60_000
        return if (m < 60) "$m min" else "${m / 60} h ${m % 60} min"
    }
}
