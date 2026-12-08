package com.mascota.virtual

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process

/**
 * Detecta qué app está en primer plano (WhatsApp, Chrome, etc.).
 * Solo ve el nombre del paquete de la app; no puede leer mensajes ni contenido.
 * Nada sale del celular.
 */
class AppWatcher(context: Context, private val onAppOpened: (String) -> Unit) {

    private val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
    private val ownPackage = context.packageName
    private var current: String? = null

    @Suppress("DEPRECATION")
    fun poll() {
        val now = System.currentTimeMillis()
        val events = usm.queryEvents(now - 10_000, now)
        val e = UsageEvents.Event()
        var last: String? = null
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            if (e.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND) last = e.packageName
        }
        if (last != null && last != current) {
            current = last
            if (last != ownPackage) onAppOpened(last)
        }
    }

    companion object {
        @Suppress("DEPRECATION")
        fun hasPermission(context: Context): Boolean {
            val ops = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
            val mode = ops.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName
            )
            return mode == AppOpsManager.MODE_ALLOWED
        }
    }
}
