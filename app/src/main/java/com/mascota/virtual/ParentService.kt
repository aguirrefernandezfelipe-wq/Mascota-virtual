package com.mascota.virtual

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import java.net.HttpURLConnection
import java.net.URL

/** En el celular del padre/madre: escucha las alertas del niño y las muestra como notificación. */
class ParentService : Service() {

    @Volatile
    private var running = false
    private var worker: Thread? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Family.isParent(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        ServiceCompat.startForeground(
            this, 3, ongoing(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        )
        if (!running) {
            running = true
            worker = Thread { listen() }.also { it.start() }
        }
        return START_STICKY
    }

    private fun listen() {
        while (running) {
            val code = Family.code(this)
            if (code.isEmpty()) break
            val since = Family.lastAlertId(this).ifEmpty { "12h" }
            try {
                val conn = URL("https://ntfy.sh/${Family.alertsTopic(code)}/json?since=$since")
                    .openConnection() as HttpURLConnection
                conn.connectTimeout = 15_000
                conn.readTimeout = 120_000 // ntfy manda "keepalive" cada ~45 s
                conn.inputStream.bufferedReader().use { reader ->
                    while (running) {
                        val line = reader.readLine() ?: break
                        val m = Family.parse(line) ?: continue
                        if (m.id == Family.lastAlertId(this)) continue
                        Family.setLastAlertId(this, m.id)
                        Family.addHistory(this, m)
                        show(m)
                    }
                }
                conn.disconnect()
            } catch (e: Exception) {
                // Sin internet u otra falla: reintentar en un rato
            }
            if (running) Thread.sleep(10_000)
        }
    }

    private fun show(m: Family.Msg) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH_ALERTS, "Alertas de tu hijo/a", NotificationManager.IMPORTANCE_HIGH)
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).putExtra("tab", 4),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = NotificationCompat.Builder(this, CH_ALERTS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(m.title.ifEmpty { "Mascota Virtual" })
            .setContentText(m.message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(m.message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(m.id.hashCode(), n) }
    }

    private fun ongoing(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH_ONGOING, "Modo padre", NotificationManager.IMPORTANCE_MIN)
        )
        val open = PendingIntent.getActivity(
            this, 1, Intent(this, MainActivity::class.java).putExtra("tab", 4), PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CH_ONGOING)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Cuidando a ${Family.childName(this).ifEmpty { "tu hijo/a" }} 🐾")
            .setContentText("Recibirás una alerta si abre algo no apto")
            .setContentIntent(open)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        running = false
        worker?.interrupt()
        super.onDestroy()
    }

    companion object {
        private const val CH_ALERTS = "familia_alertas"
        private const val CH_ONGOING = "familia_servicio"

        fun start(c: Context) {
            if (Family.isParent(c)) c.startForegroundService(Intent(c, ParentService::class.java))
        }

        fun stop(c: Context) {
            c.stopService(Intent(c, ParentService::class.java))
        }
    }
}
