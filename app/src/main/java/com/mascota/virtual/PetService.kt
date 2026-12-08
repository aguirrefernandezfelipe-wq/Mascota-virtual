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
                Intent.ACTION_USER_PRESENT -> {
                    val habit = Knowledge.recordUnlock(this@PetService, LifeLines.owner.comma())
                    if (Driving.isDriving(this@PetService)) return
                    if (habit != null) pet?.react(habit)
                    else if (cooldown("unlock", 10 * 60_000L)) pet?.react(LifeLines.greeting())
                }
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
            if (Family.isChild(this@PetService)) {
                familyTimer += dt
                if (familyTimer > 60f) {
                    familyTimer = 0f
                    checkParentMessages()
                }
            }
            musicTimer += dt
            if (musicTimer > 5f) {
                musicTimer = 0f
                runCatching { checkMusic() }
            }
            slowTimer += dt
            if (slowTimer > 600f) {
                slowTimer = 0f
                runCatching { slowTick() }
            }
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
        Driving.start(this)
    }

    /** Vuelve a leer el perfil del dueño (cuando lo editas). */
    fun reloadOwner() {
        LifeLines.owner = OwnerProfile.load(this)
    }

    private fun weatherSay(morning: Boolean, delayMs: Long) {
        Thread {
            val f = Weather.fetch(this) ?: return@Thread
            val n = LifeLines.owner.comma()
            val line = if (morning) Weather.morningLine(f, n) else Weather.eveningLine(f, n)
            if (line != null) handler.postDelayed({ pet?.react(line, duration = 9f) }, delayMs)
        }.start()
    }

    // ---------- Cada 10 minutos: pantalla, preguntas, aprendizaje ----------

    private var slowTimer = 540f   // primera revisión al minuto

    private fun slowTick() {
        val p = pet ?: return
        val n = LifeLines.owner.comma()

        // Lo aprendido -> frases
        val learned = Knowledge.personalLines(this, n).toMutableList()
        ScreenTime.today(this).firstOrNull()?.let { top ->
            if (top.ms > 30 * 60_000) learned += "Veo que te gusta mucho ${top.label} 😄"
        }
        LifeLines.learned = learned

        if (Driving.isDriving(this) || LifeLines.isNight()) return

        // Tiempo en pantalla: aviso desde las 3 h, una vez por hora
        val hours = (ScreenTime.totalToday(this) / 3_600_000L).toInt()
        val prefs = getSharedPreferences("pantalla", MODE_PRIVATE)
        val day = java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_YEAR)
        val lastAlert = if (prefs.getInt("day", -1) == day) prefs.getInt("hour", 0) else 0
        if (hours >= 3 && hours > lastAlert) {
            prefs.edit().putInt("day", day).putInt("hour", hours).apply()
            p.ask("Llevas $hours horas en pantalla hoy$n 😵 ¿Descansamos un rato?",
                listOf("Sí, descanso 🙌", "Después")) {
                p.say(if (it == 0) "¡Bien! Estira las piernas 🧘" else "Ok, pero no te olvides 😉")
            }
            return
        }

        // Ánimo del día (una vez, entre 10 y 20 h)
        val h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        if (h in 10..20 && !Knowledge.moodAskedToday(this) && Math.random() < 0.3) {
            Knowledge.markMood(this)
            val q = Knowledge.MOOD
            p.ask(q.text, q.options) { idx ->
                val tip = if (idx == 2) Knowledge.stressTip(this)?.let { " $it" } ?: "" else ""
                p.say(Knowledge.reply(q.key, idx, n) + tip, duration = 6f)
            }
            return
        }

        // Conocerte: una pregunta de vez en cuando (máx. 3 al día)
        if (Math.random() < 0.35) askNextQuestion()
    }

    // ---------- Bailes ----------

    private var musicTimer = 0f
    private var musicSeen = 0

    /** Si suena música en el celular, la mascota baila. */
    private fun checkMusic() {
        val am = getSystemService(AUDIO_SERVICE) as android.media.AudioManager
        musicSeen = if (am.isMusicActive) musicSeen + 1 else 0
        val p = pet ?: return
        if (musicSeen >= 2 && !p.isBusy && !Driving.isDriving(this) && cooldown("music", 90_000L)) {
            p.dance()
            p.say(listOf("🎶 ¡Esa canción me encanta!", "¡A bailar! 🕺", "¡Qué temazo! 🎵").random(), wake = false)
        }
    }

    fun danceNow(type: Int) {
        handler.post {
            pet?.dance(type)
            pet?.say("¡Mira mi baile! 🕺", wake = true)
        }
    }

    // ---------- Modo niño: juegos, alertas al padre y mensajes del padre ----------

    /** Juego de 3 rondas con estrellas. */
    fun playGame(round: Int = 1) {
        val p = pet ?: return
        val r = KidGames.random()
        p.ask("🎮 ${r.question}", r.options) { idx ->
            if (idx == r.correct) {
                val stars = KidGames.addStar(this)
                p.say("¡Correcto! ⭐ Llevas $stars estrellas", duration = 3f)
            } else {
                p.say("¡Casi! Era ${r.options[r.correct]} 😉", duration = 3f)
            }
            if (round < 3) handler.postDelayed({ playGame(round + 1) }, 3500)
            else handler.postDelayed({ p.say("¡Qué bien jugamos! 🏆", duration = 4f) }, 3500)
        }
    }

    private var familyTimer = 0f

    /** Revisa si el padre mandó un mensaje para que la mascota lo diga. */
    private fun checkParentMessages() {
        val code = Family.code(this)
        Thread {
            val since = Family.lastMsgId(this).ifEmpty { "2m" }
            val msgs = Family.poll(Family.messagesTopic(code), since)
            msgs.lastOrNull()?.let { Family.setLastMsgId(this, it.id) }
            msgs.forEach { m ->
                handler.post { pet?.react("💌 ${m.title.ifEmpty { "Mensaje" }}: ${m.message}", duration = 10f) }
            }
        }.start()
    }

    /** Hace la siguiente pregunta para conocerte. Devuelve true si preguntó algo. */
    fun askNextQuestion(force: Boolean = false): Boolean {
        val p = pet ?: return false
        val q = Knowledge.nextQuestion(this, force) ?: return false
        val n = LifeLines.owner.comma()
        Knowledge.markAsked(this)
        if (q.isText) {
            p.askText(q.text, q.hint) { value ->
                Knowledge.saveText(this, q.key, value)
                p.say(Knowledge.replyText(q.key, value, n), duration = 5f)
            }
        } else {
            p.ask(q.text, q.options) { idx ->
                Knowledge.save(this, q.key, idx)
                p.say(Knowledge.reply(q.key, idx, n), duration = 5f)
            }
        }
        return true
    }

    /** Eventos de la rutina diaria. */
    fun routine(kind: Int) {
        handler.post {
            val p = pet ?: return@post
            when (kind) {
                Routine.WAKE -> {
                    p.react(LifeLines.wake(), duration = 6f)
                    weatherSay(morning = true, delayMs = 7000)
                }
                Routine.EVENING -> {
                    weatherSay(morning = false, delayMs = 0)
                    if (Family.isChild(this)) {
                        val apps = ScreenTime.today(this)
                        val top = apps.take(3).joinToString(", ") { "${it.label} (${ScreenTime.fmt(it.ms)})" }
                        val kid = Family.childName(this).ifEmpty { "Tu hijo/a" }
                        Family.alertParent(this, "📊 Resumen de hoy de $kid",
                            "En pantalla: ${ScreenTime.fmt(apps.sumOf { it.ms })}. Más usadas: ${top.ifEmpty { "—" }}. ⭐ ${KidGames.stars(this)} estrellas en juegos.",
                            listOf("bar_chart"))
                    }
                }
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
        // Modo niño: app no apta -> la mascota invita a jugar y avisa al padre (sin bloquear)
        if (Family.isChild(this) && pkg in Family.blocked(this)) {
            if (cooldown("blocked_$pkg", 10 * 60_000L)) {
                val label = ScreenTime.label(this, pkg)
                val kid = Family.childName(this).ifEmpty { "Tu hijo/a" }
                val time = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date())
                Family.alertParent(this, "🚨 $kid abrió $label", "A las $time abrió $label, que marcaste como no apta.")
                pet?.ask("¡Uy! $label no es para tu edad 🙈 ¿Jugamos a algo mejor?",
                    listOf("¡Juguemos! 🎮", "Ahora no")) { if (it == 0) playGame() else pet?.say("Ok... aquí estaré 🐾") }
            }
            return
        }
        // Manejando + app que distrae -> recordatorio de seguridad
        if (Driving.isDriving(this)) {
            if (pkg in Driving.DISTRACTIONS && cooldown("drive", 5 * 60_000L)) {
                pet?.ask("🚗 Recuerda no usar el celular mientras manejas${LifeLines.owner.comma()}",
                    listOf("Ok 👍", "Voy de copiloto")) {
                    if (it == 1) {
                        Driving.setCopilot(this)
                        pet?.say("¡Entendido! Buen viaje 🙌")
                    }
                }
            }
            return
        }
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
        if (Family.isChild(this)) {
            val kid = Family.childName(this).ifEmpty { "Tu hijo/a" }
            Family.alertParent(this, "⚠️ Mascota desactivada", "La mascota de $kid se desactivó en su celular.")
        }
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
