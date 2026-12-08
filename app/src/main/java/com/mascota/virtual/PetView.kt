package com.mascota.virtual

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

@SuppressLint("ViewConstructor")
class PetView(
    context: Context,
    private val wm: WindowManager,
    private val lp: WindowManager.LayoutParams,
    private val sizePx: Int
) : View(context) {

    private enum class State { IDLE, WALK, SLEEP, HAPPY, DRAG, DANCE }

    private var state = State.IDLE
    private var stateTime = 0f
    private var stateDuration = 2f
    private var time = 0f
    private var idleSinceTouch = 0f
    private var blinkTimer = 3f

    private var posX = lp.x.toFloat()
    private var posY = lp.y.toFloat()
    private var targetX = posX
    private var targetY = posY
    private var facing = 1f

    // Colores de la mascota (cámbialos a gusto)
    private val bodyColor = Color.parseColor("#7ED6A5")
    private val bodyDark = Color.parseColor("#4FAF7E")
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    // Animaciones reales (assets/pet/*.webp). Si no hay, se dibuja la mascota por código.
    private val sprites = PetSprites(context)
    private val config = CharacterConfig.load(context)
    private val renderer = CharacterRenderer(config).apply {
        if (config.species == CharacterConfig.FOTO) face = FacePhoto.load(context)
        if (config.species == CharacterConfig.FOTO_CUERPO) body = BodyPhoto.load(context)
    }
    private var chatterCool = 20f
    private val useSprites = config.species == CharacterConfig.OFICIAL && sprites.available
    private var sprite: Drawable? = null
    private var idleClipTime = 0f

    // ---------- Lógica ----------

    fun tick(dt: Float) {
        time += dt
        stateTime += dt
        idleClipTime += dt
        chatterCool -= dt
        idleSinceTouch += dt
        blinkTimer -= dt
        if (blinkTimer < -0.15f) blinkTimer = 2f + Random.nextFloat() * 3f

        val dm = resources.displayMetrics
        val maxX = (dm.widthPixels - sizePx).toFloat()
        val maxY = (dm.heightPixels - sizePx).toFloat()

        when (state) {
            State.IDLE -> if (stateTime > stateDuration) {
                when {
                    idleSinceTouch > (if (LifeLines.isNight()) 15f else 45f) -> {
                        setState(State.SLEEP)
                        if (LifeLines.isNight() && chatterCool <= 0f) {
                            say(LifeLines.night(), wake = false)
                            chatterCool = 600f
                        }
                    }
                    chatterCool <= 0f && Random.nextFloat() < 0.05f && !Driving.isDriving(context) -> {
                        say(LifeLines.chatter())
                        chatterCool = 120f
                        setState(State.IDLE, 2.5f)
                    }
                    Random.nextFloat() < 0.7f -> {
                        targetX = Random.nextFloat() * maxX
                        targetY = Random.nextFloat() * maxY
                        setState(State.WALK)
                    }
                    else -> setState(State.IDLE, 1.5f + Random.nextFloat() * 3f)
                }
            }
            State.WALK -> {
                val dx = targetX - posX
                val dy = targetY - posY
                val dist = hypot(dx, dy)
                val speed = sizePx * 1.1f * dt
                if (dist <= speed) {
                    posX = targetX; posY = targetY
                    setState(State.IDLE, 1.5f + Random.nextFloat() * 3.5f)
                } else {
                    posX += dx / dist * speed
                    posY += dy / dist * speed
                    if (abs(dx) > 2) facing = if (dx > 0) 1f else -1f
                }
            }
            State.HAPPY -> if (stateTime > 1.2f) setState(State.IDLE, 1.5f)
            State.DANCE -> if (stateTime > stateDuration) setState(State.IDLE, 2f)
            State.SLEEP, State.DRAG -> Unit
        }

        if (state != State.DRAG) {
            if (state != State.WALK) posX = posX.coerceIn(0f, maxX)
            posY = posY.coerceIn(0f, maxY)
            lp.x = posX.toInt()
            lp.y = posY.toInt()
            runCatching { wm.updateViewLayout(this, lp) }
        }
        if (bubble != null) {
            bubbleTime -= dt
            updateBubble()
        }
        askView?.let { v ->
            askTime -= dt
            if (askTime <= 0f) dismissAsk() else if (!askTyping) askLp?.let { placeAbove(v, it) }
        }
        if (sleepSoon && state == State.IDLE && bubble == null) {
            sleepSoon = false
            setState(State.SLEEP)
        }
        invalidate()
    }

    private fun setState(s: State, duration: Float = 2f) {
        val changed = s != state
        state = s
        stateTime = 0f
        stateDuration = duration
        // Cambia de animación al cambiar de estado (o cada ~6 s en reposo, para variar gestos)
        if (useSprites && (changed || sprite == null || idleClipTime > 6f)) {
            sprite = sprites.pick(s.name.lowercase())
            idleClipTime = 0f
        }
    }

    // ---------- Reacciones a apps (globo de diálogo) ----------

    private var bubble: TextView? = null
    private var bubbleLp: WindowManager.LayoutParams? = null
    private var bubbleTime = 0f

    private var sleepSoon = false

    /** Después del aviso de "a dormir", se duerme en unos segundos. */
    fun goToSleepSoon() {
        sleepSoon = true
    }

    // ---------- Preguntas con botones (ej: medicamentos) ----------

    private var askView: LinearLayout? = null
    private var askLp: WindowManager.LayoutParams? = null
    private var askTime = 0f

    fun ask(question: String, yes: String, no: String, onYes: () -> Unit, onNo: () -> Unit) =
        ask(question, listOf(yes, no)) { if (it == 0) onYes() else onNo() }

    /** Pregunta con botones; la primera opción va destacada. */
    fun ask(question: String, options: List<String>, onPick: (Int) -> Unit) {
        dismissAsk()
        enterFromEdge()
        val d = resources.displayMetrics.density
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((14 * d).toInt(), (12 * d).toInt(), (14 * d).toInt(), (12 * d).toInt())
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = 18 * d
                setStroke((1.5f * d).toInt(), Color.parseColor("#DDE3EA"))
            }
            elevation = 6 * d
        }
        box.addView(TextView(context).apply {
            text = question
            textSize = 15f
            setTextColor(Color.parseColor("#22313F"))
            maxWidth = (resources.displayMetrics.widthPixels * 0.7f).toInt()
        })
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, (10 * d).toInt(), 0, 0)
        }
        fun btn(label: String, filled: Boolean, action: () -> Unit) = TextView(context).apply {
            text = label
            textSize = 14f
            setTextColor(if (filled) Color.WHITE else Color.parseColor("#22313F"))
            setPadding((12 * d).toInt(), (8 * d).toInt(), (12 * d).toInt(), (8 * d).toInt())
            background = if (filled) GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Color.parseColor("#7C5CFF"), Color.parseColor("#FF5CA8"))
            ).apply { cornerRadius = 16 * d } else GradientDrawable().apply {
                setColor(Color.parseColor("#EEF1F5")); cornerRadius = 16 * d
            }
            setOnClickListener {
                dismissAsk()
                idleSinceTouch = 0f
                action()
            }
        }
        options.forEachIndexed { i, label ->
            if (i > 0) row.addView(View(context), LinearLayout.LayoutParams((6 * d).toInt(), 1))
            row.addView(btn(label, i == 0) { onPick(i) })
        }
        box.addView(row)

        val alp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START }
        runCatching { wm.addView(box, alp) }
        askView = box
        askLp = alp
        askTime = 90f
        placeAbove(box, alp)
    }

    /** Pregunta abierta: se escribe la respuesta. onAnswer("") = la saltó. */
    fun askText(question: String, hint: String, onAnswer: (String) -> Unit) {
        dismissAsk()
        enterFromEdge()
        val d = resources.displayMetrics.density
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((14 * d).toInt(), (12 * d).toInt(), (14 * d).toInt(), (12 * d).toInt())
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = 18 * d
                setStroke((1.5f * d).toInt(), Color.parseColor("#DDE3EA"))
            }
            elevation = 6 * d
        }
        box.addView(TextView(context).apply {
            text = question
            textSize = 15f
            setTextColor(Color.parseColor("#22313F"))
            maxWidth = (resources.displayMetrics.widthPixels * 0.7f).toInt()
        })
        val alp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
        }
        val field = android.widget.EditText(context).apply {
            this.hint = hint
            textSize = 15f
            setTextColor(Color.parseColor("#22313F"))
            setHintTextColor(Color.parseColor("#9AA0B8"))
            setSingleLine()
            minWidth = (resources.displayMetrics.widthPixels * 0.55f).toInt()
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F3F5F9")); cornerRadius = 12 * d
            }
            setPadding((12 * d).toInt(), (10 * d).toInt(), (12 * d).toInt(), (10 * d).toInt())
            // Al tocar el campo, la ventana acepta el teclado y sube a la parte de arriba
            setOnTouchListener { v, ev ->
                if (ev.actionMasked == MotionEvent.ACTION_UP && !askTyping) {
                    askTyping = true
                    alp.flags = alp.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
                    alp.x = ((resources.displayMetrics.widthPixels - box.width) / 2).coerceAtLeast(0)
                    alp.y = (resources.displayMetrics.heightPixels * 0.12f).toInt()
                    runCatching { wm.updateViewLayout(box, alp) }
                    v.requestFocus()
                    v.post {
                        (context.getSystemService(Context.INPUT_METHOD_SERVICE)
                            as android.view.inputmethod.InputMethodManager)
                            .showSoftInput(v, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
                    }
                }
                false
            }
        }
        box.addView(field, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = (10 * d).toInt() })
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, (10 * d).toInt(), 0, 0)
        }
        fun btn(label: String, filled: Boolean, action: () -> Unit) = TextView(context).apply {
            text = label
            textSize = 14f
            setTextColor(if (filled) Color.WHITE else Color.parseColor("#22313F"))
            setPadding((14 * d).toInt(), (8 * d).toInt(), (14 * d).toInt(), (8 * d).toInt())
            background = if (filled) GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Color.parseColor("#7C5CFF"), Color.parseColor("#FF5CA8"))
            ).apply { cornerRadius = 16 * d } else GradientDrawable().apply {
                setColor(Color.parseColor("#EEF1F5")); cornerRadius = 16 * d
            }
            setOnClickListener {
                (context.getSystemService(Context.INPUT_METHOD_SERVICE)
                    as android.view.inputmethod.InputMethodManager)
                    .hideSoftInputFromWindow(field.windowToken, 0)
                dismissAsk()
                idleSinceTouch = 0f
                action()
            }
        }
        row.addView(btn("Guardar", true) { onAnswer(field.text.toString().trim()) })
        row.addView(View(context), LinearLayout.LayoutParams((6 * d).toInt(), 1))
        row.addView(btn("Saltar", false) { onAnswer("") })
        box.addView(row)

        runCatching { wm.addView(box, alp) }
        askView = box
        askLp = alp
        askTime = 120f
        askTyping = false
        placeAbove(box, alp)
    }

    private var askTyping = false

    private fun dismissAsk() {
        askTyping = false
        askView?.let { runCatching { wm.removeView(it) } }
        askView = null
        askLp = null
    }

    private fun placeAbove(v: View, vlp: WindowManager.LayoutParams) {
        val dm = resources.displayMetrics
        val bw = v.width.takeIf { it > 0 } ?: (sizePx * 1.8f).toInt()
        val bh = v.height.takeIf { it > 0 } ?: (sizePx * 0.7f).toInt()
        vlp.x = (lp.x + sizePx / 2 - bw / 2).coerceIn(0, maxOf(0, dm.widthPixels - bw))
        vlp.y = if (lp.y - bh > 0) lp.y - bh else lp.y + sizePx
        runCatching { wm.updateViewLayout(v, vlp) }
    }

    /** Entra caminando desde un borde de la pantalla. */
    private fun enterFromEdge() {
        val dm = resources.displayMetrics
        val maxX = (dm.widthPixels - sizePx).toFloat()
        val fromLeft = Random.nextBoolean()
        posX = if (fromLeft) -sizePx.toFloat() else dm.widthPixels.toFloat()
        posY = dm.heightPixels * (0.35f + Random.nextFloat() * 0.3f)
        targetX = if (fromLeft) sizePx * 0.3f else maxX - sizePx * 0.3f
        targetY = posY
        facing = if (fromLeft) 1f else -1f
        idleSinceTouch = 0f
        setState(State.WALK)
    }

    /** Entra caminando desde un borde de la pantalla y dice algo. */
    /** ¡A bailar! type = índice de CharacterConfig.DANCES (-1 = al azar). */
    fun dance(type: Int = -1, seconds: Float = 7f) {
        renderer.danceType = if (type in CharacterConfig.DANCES.indices) type
            else CharacterConfig.DANCES.indices.random()
        idleSinceTouch = 0f
        setState(State.DANCE, seconds)
    }

    val isBusy: Boolean get() = state == State.DANCE || state == State.SLEEP || state == State.DRAG

    fun react(message: String, duration: Float = 3.5f) {
        enterFromEdge()
        showBubble(message, duration)
    }

    /** Dice algo en un globo sin moverse. */
    fun say(message: String, wake: Boolean = true, duration: Float = 3.5f) {
        if (wake && state == State.SLEEP) {
            idleSinceTouch = 0f
            setState(State.IDLE, 2f)
        }
        showBubble(message, duration)
    }

    private fun showBubble(text: String, duration: Float = 3.5f) {
        val d = resources.displayMetrics.density
        val tv = bubble ?: TextView(context).apply {
            textSize = 14f
            setTextColor(Color.parseColor("#22313F"))
            setPadding((12 * d).toInt(), (8 * d).toInt(), (12 * d).toInt(), (8 * d).toInt())
            maxWidth = (resources.displayMetrics.widthPixels * 0.55f).toInt()
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = 16 * d
                setStroke((1.5f * d).toInt(), Color.parseColor("#DDE3EA"))
            }
            elevation = 4 * d
        }.also { tv ->
            val blp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            ).apply { gravity = Gravity.TOP or Gravity.START }
            runCatching { wm.addView(tv, blp) }
            bubble = tv
            bubbleLp = blp
        }
        tv.text = text
        bubbleTime = duration
        updateBubble()
    }

    private fun updateBubble() {
        val tv = bubble ?: return
        val blp = bubbleLp ?: return
        if (bubbleTime <= 0f) {
            runCatching { wm.removeView(tv) }
            bubble = null; bubbleLp = null
            return
        }
        val dm = resources.displayMetrics
        val bw = tv.width.takeIf { it > 0 } ?: (sizePx * 1.5f).toInt()
        val bh = tv.height.takeIf { it > 0 } ?: (sizePx * 0.4f).toInt()
        blp.x = (lp.x + sizePx / 2 - bw / 2).coerceIn(0, maxOf(0, dm.widthPixels - bw))
        blp.y = if (lp.y - bh > 0) lp.y - bh else lp.y + sizePx
        runCatching { wm.updateViewLayout(tv, blp) }
    }

    fun release() {
        dismissAsk()
        bubble?.let { runCatching { wm.removeView(it) } }
        bubble = null
    }

    // ---------- Toques: arrastrar y tocar ----------

    private var downRawX = 0f
    private var downRawY = 0f
    private var downLpX = 0
    private var downLpY = 0
    private var dragged = false

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downRawX = e.rawX; downRawY = e.rawY
                downLpX = lp.x; downLpY = lp.y
                dragged = false
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = e.rawX - downRawX
                val dy = e.rawY - downRawY
                if (!dragged && hypot(dx, dy) > sizePx * 0.12f) {
                    dragged = true
                    setState(State.DRAG)
                }
                if (dragged) {
                    lp.x = (downLpX + dx).toInt()
                    lp.y = (downLpY + dy).toInt()
                    posX = lp.x.toFloat(); posY = lp.y.toFloat()
                    runCatching { wm.updateViewLayout(this, lp) }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                idleSinceTouch = 0f
                if (dragged) setState(State.IDLE, 1f)
                else {
                    performClick()
                    setState(State.HAPPY)
                    if (Random.nextFloat() < 0.15f) {
                        dance()
                        say("¡Mira mi baile! 🕺", wake = false)
                    }
                    else if (Family.isChild(context) && Random.nextFloat() < 0.3f) {
                        say("¿Jugamos? 🎮", wake = false)
                        postDelayed({ PetService.instance?.playGame() }, 1500)
                    }
                    else if (Random.nextFloat() < 0.12f && PetService.instance?.askNextQuestion() == true) Unit
                    else if (Random.nextFloat() < 0.35f) say(LifeLines.tap(), wake = false)
                }
            }
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    // ---------- Dibujo ----------

    override fun onDraw(c: Canvas) {
        if (useSprites) {
            if (sprite == null) sprite = sprites.pick(state.name.lowercase())
            sprite?.let { drawSprite(c, it); return }
        }
        drawVector(c)
    }

    private fun drawSprite(c: Canvas, d: Drawable) {
        val s = sizePx.toFloat()
        val iw = d.intrinsicWidth.takeIf { it > 0 } ?: sizePx
        val ih = d.intrinsicHeight.takeIf { it > 0 } ?: sizePx
        val scale = minOf(s / iw, s / ih)
        val w = iw * scale
        val h = ih * scale
        val bob = when (state) {
            State.HAPPY -> abs(sin(stateTime * 9f)) * s * 0.08f
            State.WALK -> abs(sin(time * 12f)) * s * 0.03f
            else -> 0f
        }
        val left = ((s - w) / 2f).toInt()
        val top = (s - h - bob).toInt()
        d.setBounds(left, top, left + w.toInt(), top + h.toInt())
        c.save()
        // Si camina hacia la izquierda, se voltea el personaje
        if (state == State.WALK && facing < 0) c.scale(-1f, 1f, s / 2f, s / 2f)
        d.draw(c)
        c.restore()
    }

    private fun drawVector(c: Canvas) {
        renderer.draw(
            c, sizePx.toFloat(), CharacterRenderer.Pose.valueOf(state.name),
            time, stateTime, facing, blinkTimer < 0f
        )
    }
}
