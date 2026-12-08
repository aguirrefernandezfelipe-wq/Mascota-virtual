package com.mascota.virtual

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat

class PetService : Service() {

    private lateinit var wm: WindowManager
    private var pet: PetView? = null
    private val handler = Handler(Looper.getMainLooper())
    private var lastFrame = 0L
    private var watcher: AppWatcher? = null
    private var pollTimer = 0f
    private val lastReaction = HashMap<String, Long>()

    private val loop = object : Runnable {
        override fun run() {
            val now = SystemClock.uptimeMillis()
            val dt = ((now - lastFrame).coerceIn(1, 100)) / 1000f
            lastFrame = now
            pet?.tick(dt)
            pollTimer += dt
            if (pollTimer > 1.5f) {
                pollTimer = 0f
                runCatching { watcher?.poll() }
            }
            handler.postDelayed(this, 33) // ~30 fps
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        ServiceCompat.startForeground(
            this, 1, buildNotification(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        )
        if (pet == null) addPet()
        return START_STICKY
    }

    private fun addPet() {
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val dm = resources.displayMetrics
        // Lado = 22% del ancho -> ocupa ~3% del área de la pantalla (muy por debajo del 10%)
        val size = (minOf(dm.widthPixels, dm.heightPixels) * 0.22f).toInt()

        val lp = WindowManager.LayoutParams(
            size, size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dm.widthPixels / 2 - size / 2
            y = dm.heightPixels / 2
        }
        val view = PetView(this, wm, lp, size)
        wm.addView(view, lp)
        pet = view
        if (AppWatcher.hasPermission(this)) {
            watcher = AppWatcher(this) { pkg -> onAppOpened(pkg) }
        }
        lastFrame = SystemClock.uptimeMillis()
        handler.post(loop)
    }

    private fun onAppOpened(pkg: String) {
        val now = SystemClock.uptimeMillis()
        // Máximo una reacción por app cada 60 s, para que no sea molesto
        if (now - (lastReaction[pkg] ?: 0L) < 60_000) return
        val msg = Reactions.forApp(pkg) ?: return
        lastReaction[pkg] = now
        pet?.react(msg)
    }

    private fun buildNotification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Mascota", NotificationManager.IMPORTANCE_MIN)
        )
        val stopIntent = PendingIntent.getService(
            this, 0, Intent(this, PetService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        val openIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.star_on)
            .setContentTitle("${CharacterConfig.load(this).name} está paseando")
            .setContentText("Toca para abrir la app")
            .setContentIntent(openIntent)
            .addAction(0, "Guardar mascota", stopIntent)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        handler.removeCallbacks(loop)
        pet?.let { it.release(); runCatching { wm.removeView(it) } }
        pet = null
        super.onDestroy()
    }

    companion object {
        const val CHANNEL = "pet"
        const val ACTION_STOP = "com.mascota.virtual.STOP"
    }
}
