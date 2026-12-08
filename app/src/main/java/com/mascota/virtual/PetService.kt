package com.mascota.virtual

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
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
import androidx.core.content.ContextCompat
import kotlin.math.sqrt

class PetService : Service() {

    private lateinit var wm: WindowManager
    private var pet: PetView? = null
    private val handler = Handler(Looper.getMainLooper())
    private var lastFrame = 0L
    private var watcher: AppWatcher? = null
    private var pollTimer = 0f
    private val lastReaction = HashMap<String, Long>()

    /** Vida propia: desbloqueo, carga y batería baja. */
    private val lifeEvents = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_USER_PRESENT ->
                    if (cooldown("unlock", 10 * 60_000L)) pet?.react(LifeLines.greeting())
                Intent.ACTION_POWER_CONNECTED ->
                    if (cooldown("power", 60_000L)) pet?.say(LifeLines.charging())
                Intent.ACTION_BATTERY_LOW ->
                    if (cooldown("lowbat", 10 * 60_000L)) pet?.react(LifeLines.lowBattery())
            }
        }
    }

    private fun cooldown(key: String, ms: Long): Boolean {
        val now = SystemClock.uptimeMillis()
        if (now - (lastReaction[key] ?: -ms) < ms) return false
        lastReaction[key] = now
        return true
    }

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

    override fun onCreate() {
        super.onCreate()
        instance = this
        LifeLines.owner = OwnerProfile.load(this)
    }

    /** Vuelve a leer el perfil del dueño (cuando lo editas). */
    fun reloadOwner() {
        LifeLines.owner = OwnerProfile.load(this)
    }

    /** Eventos de la rutina diaria. */
    fun routine(kind: Int) {
        handler.post {
            val p = pet ?: return@post
            when (kind) {
                Routine.WAKE -> p.react(LifeLines.wake(), duration = 6f)
                Routine.SLEEP -> { p.react(LifeLines.bedtime(), duration = 6f); p.goToSleepSoon() }
                Routine.LUNCH -> p.react(LifeLines.lunch(), duration = 6f)
                Routine.DINNER -> p.react(LifeLines.dinner(), duration = 6f)
                Routine.MED -> p.ask(LifeLines.meds(), "Sí ✅", "Más tarde",
                    onYes = { p.say(LifeLines.medsDone()) },
                    onNo = {
                        p.say("Te pregunto en 15 minutos ⏰")
                        Routine.snoozeMeds(this, 15)
                    })
            }
        }
    }

    /** Llamado cuando suena un recordatorio: la mascota entra y lo dice. */
    fun remind(r: Reminder) {
        handler.post {
            pet?.react((if (r.alarm) "⏰ " else "🔔 ") + r.text, duration = 9f)
        }
    }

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
        val pct = CharacterConfig.load(this).size
            .coerceIn(CharacterConfig.SIZE_MIN, CharacterConfig.SIZE_MAX) / 100f
        // Tope: nunca más del 10% del área de la pantalla
        val maxSide = sqrt(0.10f * dm.widthPixels * dm.heightPixels)
        val size = minOf(minOf(dm.widthPixels, dm.heightPixels) * pct, maxSide).toInt()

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

        ContextCompat.registerReceiver(
            this, lifeEvents,
            IntentFilter().apply {
                addAction(Intent.ACTION_USER_PRESENT)
                addAction(Intent.ACTION_POWER_CONNECTED)
                addAction(Intent.ACTION_BATTERY_LOW)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        // Saludo al aparecer
        handler.postDelayed({ pet?.say(LifeLines.greeting()) }, 800)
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
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("${CharacterConfig.load(this).name} está paseando")
            .setContentText("Toca para abrir la app")
            .setContentIntent(openIntent)
            .addAction(0, "Guardar mascota", stopIntent)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        handler.removeCallbacks(loop)
        handler.removeCallbacksAndMessages(null)
        runCatching { unregisterReceiver(lifeEvents) }
        pet?.let { it.release(); runCatching { wm.removeView(it) } }
        pet = null
        super.onDestroy()
    }

    companion object {
        @Volatile
        var instance: PetService? = null
        const val CHANNEL = "pet"
        const val ACTION_STOP = "com.mascota.virtual.STOP"
    }
}
