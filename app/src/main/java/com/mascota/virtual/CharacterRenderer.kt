package com.mascota.virtual

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Dibuja y anima el personaje armado por el usuario (estilo chibi, cabezón). */
class CharacterRenderer(var config: CharacterConfig) {

    enum class Pose { IDLE, WALK, SLEEP, HAPPY, DRAG, DANCE }

    /** Baile actual (índice de CharacterConfig.DANCES). */
    var danceType = 0

    private var artStyle = CharacterConfig.STYLE_3D
    private var outlineOn = false
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.parseColor("#1E1B2E")
        strokeJoin = Paint.Join.ROUND
    }

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val r = RectF()
    private val path = Path()
    private val ink = Color.parseColor("#22313F")
    private val pink = Color.parseColor("#F48FB1")

    /** Cara recortada de una foto (modo "Mi foto"). */
    var face: Bitmap? = null
        set(value) {
            field = value
            faceShader = value?.let { BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
        }
    private var faceShader: BitmapShader? = null

    /** Foto de cuerpo completo ya recortada (modo "Mi cuerpo"). */
    var body: Bitmap? = null
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val sleepTint = android.graphics.PorterDuffColorFilter(
        Color.argb(80, 20, 30, 60), android.graphics.PorterDuff.Mode.SRC_ATOP
    )
    private val faceMatrix = Matrix()

    fun draw(
        c: Canvas, s: Float, pose: Pose, time: Float, poseTime: Float,
        facing: Float, blinking: Boolean
    ) {
        val cfg = config
        artStyle = cfg.artStyle
        outlineOn = false
        linePaint.strokeWidth = s * 0.016f
        if (cfg.species == CharacterConfig.FOTO_CUERPO) {
            drawBodyPhoto(c, s, pose, time, poseTime)
            return
        }
        val person = cfg.humanBody
        val body = cfg.bodyColorValue()
        val bodyDark = shade(body, 0.78f)
        val outfit = cfg.outfitColorValue()
        val cx = s / 2f
        val hr = s * 0.27f          // radio de la cabeza
        val hy = s * 0.37f          // centro de la cabeza
        val look = facing * hr * 0.08f
        val df = if (pose == Pose.DANCE) dance(danceType, poseTime, s) else null

        val bob = when (pose) {
            Pose.DANCE -> df!!.bob
            Pose.WALK -> abs(sin(time * 12f)) * s * 0.04f
            Pose.HAPPY -> abs(sin(poseTime * 9f)) * s * 0.12f
            Pose.SLEEP -> sin(time * 2f) * s * 0.01f
            Pose.DRAG -> sin(time * 20f) * s * 0.02f
            Pose.IDLE -> sin(time * 3f) * s * 0.012f
        }

        // Sombra suave (no se mueve con el salto)
        softShadow(c, s)
        outlineOn = artStyle == CharacterConfig.STYLE_CARTOON

        c.save()
        c.translate(df?.dx ?: 0f, -bob)
        if (df != null) {
            c.rotate(df.sway, cx, s * 0.9f)
            c.scale(df.sx * (2f - df.sq), df.sq, cx, s * 0.9f)
        }

        // Pelo largo (detrás de todo)
        if (person && cfg.hairStyle == 1) {
            fill(cfg.hairColorValue())
            r.set(cx - hr * 1.1f, hy - hr * 0.6f, cx + hr * 1.1f, hy + hr * 1.2f)
            rrect(c, hr * 0.45f, hr * 0.45f)
        }

        // Pies
        val step = if (pose == Pose.WALK) sin(time * 12f) * s * 0.03f else df?.step ?: 0f
        val feet = if (person) Color.parseColor("#37474F") else bodyDark
        r.set(s * 0.33f, s * 0.84f + step, s * 0.48f, s * 0.93f + step)
        shaded(feet, r.centerX(), r.centerY(), s * 0.08f)
        oval(c)
        r.set(s * 0.52f, s * 0.84f - step, s * 0.67f, s * 0.93f - step)
        shaded(feet, r.centerX(), r.centerY(), s * 0.08f)
        oval(c)

        // Brazos
        val armColor = if (person) outfit else body
        val (aL, aR) = when (pose) {
            Pose.HAPPY -> (150f + sin(poseTime * 14f) * 15f) to -(150f + sin(poseTime * 14f + 1f) * 15f)
            Pose.DRAG -> 120f to -120f
            Pose.DANCE -> df!!.aL to df.aR
            Pose.WALK -> (15f + sin(time * 12f) * 20f) to -(15f - sin(time * 12f) * 20f)
            Pose.SLEEP -> 5f to -5f
            Pose.IDLE -> (12f + sin(time * 3f) * 4f) to -(12f + sin(time * 3f) * 4f)
        }
        drawArm(c, s * 0.34f, s * 0.62f, aL, s, armColor, body)
        drawArm(c, s * 0.66f, s * 0.62f, aR, s, armColor, body)

        // Cuerpo
        shaded(if (person) outfit else body, s * 0.5f, s * 0.72f, s * 0.2f)
        r.set(s * 0.32f, s * 0.57f, s * 0.68f, s * 0.89f)
        rrect(c, s * 0.11f, s * 0.11f)
        if (!person) {
            fill(tint(body, 0.45f))
            r.set(s * 0.39f, s * 0.66f, s * 0.61f, s * 0.87f)
            oval(c)
            // Collar
            fill(outfit)
            r.set(s * 0.35f, s * 0.57f, s * 0.65f, s * 0.62f)
            rrect(c, s * 0.03f, s * 0.03f)
        }

        // Modo "Mi foto": la cabeza es la foto recortada
        if (cfg.species == CharacterConfig.FOTO) {
            drawPhotoHead(c, cx, hy, hr, pose, time, poseTime, facing, outfit, cfg.accessory)
            c.restore()
            drawExtras(c, s, pose, time, poseTime)
            return
        }

        // Cabeza que se ladea al bailar
        c.save()
        c.rotate(df?.head ?: 0f, cx, hy + hr * 0.9f)

        // Orejas de atrás
        when (cfg.species) {
            CharacterConfig.PERSONA -> {
                fill(body)
                circle(c, cx - hr * 0.98f, hy + hr * 0.1f, hr * 0.18f)
                circle(c, cx + hr * 0.98f, hy + hr * 0.1f, hr * 0.18f)
            }
            CharacterConfig.GATO -> for (m in floatArrayOf(-1f, 1f)) {
                fill(body)
                tri(c, cx + m * hr * 0.88f, hy - hr * 0.35f, cx + m * hr * 0.78f, hy - hr * 1.25f, cx + m * hr * 0.15f, hy - hr * 0.85f)
                fill(pink)
                tri(c, cx + m * hr * 0.74f, hy - hr * 0.52f, cx + m * hr * 0.70f, hy - hr * 1.05f, cx + m * hr * 0.34f, hy - hr * 0.80f)
            }
            CharacterConfig.CONEJO -> for (m in floatArrayOf(-1f, 1f)) {
                fill(body)
                r.set(minOf(cx + m * hr * 0.62f, cx + m * hr * 0.18f), hy - hr * 1.32f,
                    maxOf(cx + m * hr * 0.62f, cx + m * hr * 0.18f), hy - hr * 0.5f)
                oval(c)
                fill(pink)
                r.inset(hr * 0.1f, hr * 0.12f)
                oval(c)
            }
            CharacterConfig.OSO -> for (m in floatArrayOf(-1f, 1f)) {
                fill(body)
                circle(c, cx + m * hr * 0.72f, hy - hr * 0.72f, hr * 0.3f)
                fill(tint(body, 0.45f))
                circle(c, cx + m * hr * 0.72f, hy - hr * 0.72f, hr * 0.15f)
            }
        }

        // Cabeza (con volumen)
        shaded(body, cx, hy, hr)
        circle(c, cx, hy, hr)
        // Nariz (persona)
        if (person) {
            fill(shade(body, 0.86f))
            r.set(cx - hr * 0.07f + look, hy + hr * 0.24f, cx + hr * 0.07f + look, hy + hr * 0.33f)
            oval(c)
        }

        // Orejas de perro (caídas, adelante)
        if (cfg.species == CharacterConfig.PERRO) {
            fill(bodyDark)
            val swing = if (pose == Pose.WALK || pose == Pose.HAPPY) sin(time * 12f) * hr * 0.05f else 0f
            r.set(cx - hr * 1.12f, hy - hr * 0.6f + swing, cx - hr * 0.72f, hy + hr * 0.35f + swing)
            oval(c)
            r.set(cx + hr * 0.72f, hy - hr * 0.6f - swing, cx + hr * 1.12f, hy + hr * 0.35f - swing)
            oval(c)
        }

        // Hocico (animales)
        if (!person) {
            r.set(cx - hr * 0.38f + look, hy + hr * 0.12f, cx + hr * 0.38f + look, hy + hr * 0.62f)
            shaded(tint(body, 0.5f), r.centerX(), r.centerY(), hr * 0.4f)
            oval(c)
            fill(if (cfg.species == CharacterConfig.GATO || cfg.species == CharacterConfig.CONEJO) pink else ink)
            r.set(cx - hr * 0.1f + look, hy + hr * 0.17f, cx + hr * 0.1f + look, hy + hr * 0.31f)
            oval(c)
        }

        // Pelo (adelante)
        if (person && cfg.hairStyle != 4) drawHair(c, cx, hy, hr, cfg.hairStyle, cfg.hairColorValue())

        outlineOn = false
        // Ojos (cambian según el estilo)
        val ey = if (person) hy + hr * 0.02f else hy - hr * 0.1f
        val exL = cx - hr * 0.38f + look
        val exR = cx + hr * 0.38f + look
        val brow = if (person) cfg.hairColorValue() else shade(body, 0.55f)
        for (ex in floatArrayOf(exL, exR)) {
            drawEye(c, ex, ey, hr, pose, blinking, cfg.eyes, cfg.eyeColorValue(), look, body, brow, ex < cx)
        }

        // Mejillas
        val kawaii = artStyle == CharacterConfig.STYLE_KAWAII
        fill(Color.argb(if (kawaii) 140 else 90, 255, 120, 140))
        val cheek = if (kawaii) hr * 0.16f else hr * 0.12f
        circle(c, exL - hr * 0.1f, ey + hr * 0.36f, cheek)
        circle(c, exR + hr * 0.1f, ey + hr * 0.36f, cheek)

        // Boca
        val my = hy + hr * 0.5f
        when (pose) {
            Pose.HAPPY, Pose.DRAG, Pose.DANCE -> {
                fill(Color.parseColor("#4A1F2A"))
                r.set(cx - hr * 0.17f + look, my - hr * 0.06f, cx + hr * 0.17f + look, my + hr * 0.24f)
                c.drawArc(r, 0f, 180f, true, p)
                fill(Color.parseColor("#FF7A93")) // lengua
                r.set(cx - hr * 0.09f + look, my + hr * 0.06f, cx + hr * 0.09f + look, my + hr * 0.2f)
                oval(c)
            }
            Pose.SLEEP -> {
                fill(ink)
                circle(c, cx + look, my + hr * 0.04f, hr * 0.05f)
            }
            else -> if (artStyle == CharacterConfig.STYLE_KAWAII) {
                // Boquita "ω"
                stroke(ink, hr * 0.045f)
                r.set(cx - hr * 0.12f + look, my - hr * 0.08f, cx + look, my + hr * 0.04f)
                c.drawArc(r, 0f, 180f, false, p)
                r.set(cx + look, my - hr * 0.08f, cx + hr * 0.12f + look, my + hr * 0.04f)
                c.drawArc(r, 0f, 180f, false, p)
            } else {
                stroke(ink, hr * 0.05f)
                r.set(cx - hr * 0.13f + look, my - hr * 0.1f, cx + hr * 0.13f + look, my + hr * 0.06f)
                c.drawArc(r, 20f, 140f, false, p)
            }
        }

        // Accesorios
        drawAccessory(c, cfg.accessory, cx, hy, hr, ey, exL, exR, facing, outfit)

        c.restore() // cabeza
        c.restore()
        outlineOn = false

        drawExtras(c, s, pose, time, poseTime)
    }

    private fun drawExtras(c: Canvas, s: Float, pose: Pose, time: Float, poseTime: Float) {
        // Notas musicales al bailar
        if (pose == Pose.DANCE) {
            fill(Color.parseColor("#7C5CFF"))
            p.textSize = s * 0.12f
            val up = (poseTime * 30f) % (s * 0.25f)
            c.drawText("♪", s * 0.08f, s * 0.3f - up, p)
            fill(Color.parseColor("#FF5CA8"))
            p.textSize = s * 0.1f
            c.drawText("♫", s * 0.84f, s * 0.22f - ((poseTime * 24f + s * 0.1f) % (s * 0.25f)), p)
        }
        // Zzz al dormir
        if (pose == Pose.SLEEP) {
            fill(Color.parseColor("#5B6C8F"))
            val zy = s * 0.18f - (time * 6f % 6f)
            p.textSize = s * 0.13f
            c.drawText("z", s * 0.80f, zy + s * 0.06f, p)
            p.textSize = s * 0.09f
            c.drawText("z", s * 0.88f, zy - s * 0.02f, p)
        }
        // Corazón al estar feliz
        if (pose == Pose.HAPPY) {
            fill(Color.parseColor("#FF5C7A"))
            val hx = s * 0.86f
            val hh = s * 0.14f - poseTime * s * 0.08f
            val rr = s * 0.035f
            circle(c, hx - rr * 0.7f, hh, rr)
            circle(c, hx + rr * 0.7f, hh, rr)
            tri(c, hx - rr * 1.6f, hh + rr * 0.3f, hx, hh + rr * 2f, hx + rr * 1.6f, hh + rr * 0.3f)
        }
    }

    private fun drawBodyPhoto(c: Canvas, s: Float, pose: Pose, time: Float, poseTime: Float) {
        val df = if (pose == Pose.DANCE) dance(danceType, poseTime, s) else null
        val bob = when (pose) {
            Pose.DANCE -> df!!.bob
            Pose.WALK -> abs(sin(time * 12f)) * s * 0.035f
            Pose.HAPPY -> abs(sin(poseTime * 9f)) * s * 0.12f
            Pose.DRAG -> sin(time * 20f) * s * 0.02f
            else -> 0f
        }
        // Sombra
        fill(Color.argb(50, 0, 0, 0))
        r.set(s * 0.3f, s * 0.92f, s * 0.7f, s * 0.98f)
        oval(c)

        val bmp = body
        val bottom = s * 0.95f
        c.save()
        c.translate(0f, -bob)
        val tilt = when (pose) {
            Pose.WALK -> sin(time * 12f) * 4f
            Pose.HAPPY -> sin(poseTime * 14f) * 8f
            Pose.DRAG -> sin(time * 20f) * 10f
            Pose.SLEEP -> 8f
            Pose.IDLE -> sin(time * 2f) * 1.5f
            Pose.DANCE -> df!!.sway * 1.5f + df.head * 0.5f
        }
        c.rotate(tilt, s / 2f, bottom)
        // Estirar y aplastar, como un muñeco de goma
        val sy = when (pose) {
            Pose.HAPPY -> 1f + sin(poseTime * 18f) * 0.05f
            Pose.WALK -> 1f + abs(sin(time * 12f)) * 0.03f
            Pose.IDLE -> 1f + sin(time * 3f) * 0.012f
            else -> 1f
        }
        if (df != null) c.translate(df.dx, 0f)
        c.scale((2f - sy) * (df?.sx ?: 1f) * (2f - (df?.sq ?: 1f)), sy * (df?.sq ?: 1f), s / 2f, bottom)

        if (bmp != null) {
            val scale = minOf((s * 0.9f) / bmp.width, (s * 0.9f) / bmp.height)
            val w = bmp.width * scale
            val h = bmp.height * scale
            r.set(s / 2f - w / 2f, bottom - h, s / 2f + w / 2f, bottom)
            bitmapPaint.colorFilter = if (pose == Pose.SLEEP) sleepTint else null
            c.drawBitmap(bmp, null, r, bitmapPaint)
        } else {
            // Silueta de ejemplo mientras no hay foto
            fill(Color.parseColor("#3A3F5C"))
            circle(c, s / 2f, s * 0.3f, s * 0.12f)
            r.set(s * 0.36f, s * 0.44f, s * 0.64f, bottom)
            rrect(c, s * 0.1f, s * 0.1f)
        }
        c.restore()
        drawExtras(c, s, pose, time, poseTime)
    }

    private fun drawPhotoHead(
        c: Canvas, cx: Float, hy: Float, hr: Float, pose: Pose, time: Float,
        poseTime: Float, facing: Float, outfit: Int, accessory: Int
    ) {
        val r0 = hr * 1.12f   // la foto se ve un poco más grande
        // La cabeza se ladea suave (y más cuando está feliz o la arrastras)
        val tilt = when (pose) {
            Pose.HAPPY -> sin(poseTime * 14f) * 12f
            Pose.DRAG -> sin(time * 20f) * 8f
            Pose.SLEEP -> 14f
            Pose.DANCE -> sin(poseTime * 8f) * 14f
            else -> sin(time * 2.2f) * 5f
        }
        c.save()
        c.rotate(tilt, cx, hy + r0)
        val shader = faceShader
        val bmp = face
        if (shader != null && bmp != null) {
            val scale = (r0 * 2f) / bmp.width
            faceMatrix.setScale(scale, scale)
            faceMatrix.postTranslate(cx - r0, hy - r0)
            shader.setLocalMatrix(faceMatrix)
            fill(Color.WHITE)
            p.shader = shader
            circle(c, cx, hy, r0)
            p.shader = null
            if (pose == Pose.SLEEP) {
                fill(Color.argb(70, 20, 30, 60))
                circle(c, cx, hy, r0)
            }
        } else {
            fill(Color.parseColor("#DDE3EA"))
            circle(c, cx, hy, r0)
            fill(Color.parseColor("#8A97A8"))
            p.textSize = r0
            p.textAlign = Paint.Align.CENTER
            c.drawText("?", cx, hy + r0 * 0.35f, p)
            p.textAlign = Paint.Align.LEFT
        }
        stroke(Color.WHITE, hr * 0.07f)
        circle(c, cx, hy, r0)
        // Gorros y corona sí; los lentes no calzan con una foto
        if (accessory >= 3) drawAccessory(c, accessory, cx, hy - hr * 0.1f, r0, hy, cx, cx, facing, outfit)
        c.restore()
    }

    private fun drawArm(c: Canvas, px: Float, py: Float, angle: Float, s: Float, color: Int, hand: Int) {
        c.save()
        c.rotate(angle, px, py)
        shaded(color, px, py + s * 0.08f, s * 0.1f)
        r.set(px - s * 0.045f, py - s * 0.02f, px + s * 0.045f, py + s * 0.17f)
        rrect(c, s * 0.045f, s * 0.045f)
        shaded(hand, px, py + s * 0.17f, s * 0.05f)
        circle(c, px, py + s * 0.17f, s * 0.045f)
        c.restore()
    }

    private fun drawHair(c: Canvas, cx: Float, hy: Float, hr: Float, style: Int, color: Int) {
        fill(color)
        p.shader = LinearGradient(
            cx - hr, hy - hr * 1.3f, cx + hr * 0.5f, hy,
            tint(color, 0.3f), shade(color, 0.78f), Shader.TileMode.CLAMP
        )
        // Casquete superior + chasquilla
        r.set(cx - hr * 1.06f, hy - hr * 1.1f, cx + hr * 1.06f, hy + hr * 0.1f)
        c.drawArc(r, 180f, 180f, true, p)
        for (i in -1..1) circle(c, cx + i * hr * 0.48f, hy - hr * 0.5f, hr * 0.24f)
        // Patillas
        r.set(cx - hr * 1.04f, hy - hr * 0.55f, cx - hr * 0.8f, hy + if (style == 1) hr * 0.6f else 0f)
        c.drawRect(r, p)
        r.set(cx + hr * 0.8f, hy - hr * 0.55f, cx + hr * 1.04f, hy + if (style == 1) hr * 0.6f else 0f)
        c.drawRect(r, p)
        when (style) {
            2 -> for (i in -2..2) { // Puntas
                val x = cx + i * hr * 0.36f
                tri(c, x - hr * 0.2f, hy - hr * 0.8f, x + hr * 0.06f, hy - hr * 1.38f, x + hr * 0.2f, hy - hr * 0.8f)
            }
            3 -> circle(c, cx, hy - hr * 1.12f, hr * 0.3f) // Moño
        }
    }

    private fun drawAccessory(
        c: Canvas, type: Int, cx: Float, hy: Float, hr: Float,
        ey: Float, exL: Float, exR: Float, facing: Float, outfit: Int
    ) {
        when (type) {
            1 -> { // Lentes
                stroke(ink, hr * 0.05f)
                circle(c, exL, ey, hr * 0.33f)
                circle(c, exR, ey, hr * 0.33f)
                c.drawLine(exL + hr * 0.33f, ey, exR - hr * 0.33f, ey, p)
            }
            2 -> { // Lentes de sol
                fill(ink)
                for (ex in floatArrayOf(exL, exR)) {
                    r.set(ex - hr * 0.34f, ey - hr * 0.24f, ex + hr * 0.34f, ey + hr * 0.24f)
                    rrect(c, hr * 0.08f, hr * 0.08f)
                }
                stroke(ink, hr * 0.05f)
                c.drawLine(exL, ey, exR, ey, p)
            }
            3 -> { // Jockey
                fill(outfit)
                r.set(cx - hr * 1.02f, hy - hr * 1.12f, cx + hr * 1.02f, hy + hr * 0.02f)
                c.drawArc(r, 180f, 180f, true, p)
                fill(shade(outfit, 0.75f))
                val vx = cx + facing * hr * 0.45f
                r.set(vx - hr * 0.65f, hy - hr * 0.68f, vx + hr * 0.65f, hy - hr * 0.44f)
                oval(c)
                circle(c, cx, hy - hr * 1.1f, hr * 0.07f)
            }
            4 -> { // Gorro de lana
                fill(outfit)
                r.set(cx - hr * 1.02f, hy - hr * 1.15f, cx + hr * 1.02f, hy + hr * 0.02f)
                c.drawArc(r, 180f, 180f, true, p)
                fill(tint(outfit, 0.35f))
                r.set(cx - hr * 1.06f, hy - hr * 0.72f, cx + hr * 1.06f, hy - hr * 0.44f)
                rrect(c, hr * 0.1f, hr * 0.1f)
                fill(Color.parseColor("#FAFAFA"))
                circle(c, cx, hy - hr * 1.18f, hr * 0.2f)
            }
            5 -> { // Corona
                fill(Color.parseColor("#FFC107"))
                val base = hy - hr * 0.78f
                val top = hy - hr * 1.32f
                path.reset()
                path.moveTo(cx - hr * 0.5f, base)
                path.lineTo(cx - hr * 0.5f, top)
                path.lineTo(cx - hr * 0.25f, base - hr * 0.25f)
                path.lineTo(cx, top)
                path.lineTo(cx + hr * 0.25f, base - hr * 0.25f)
                path.lineTo(cx + hr * 0.5f, top)
                path.lineTo(cx + hr * 0.5f, base)
                path.close()
                pathDraw(c)
            }
        }
    }

    // ---------- utilidades ----------

    private fun fill(color: Int) {
        p.shader = null
        p.style = Paint.Style.FILL
        p.color = color
    }

    /** Relleno según el estilo: volumen 3D, sombra dura (anime), plano (caricatura) o pastel (kawaii). */
    private fun shaded(color: Int, cx: Float, cy: Float, radius: Float) {
        p.style = Paint.Style.FILL
        p.color = color
        p.shader = when (artStyle) {
            CharacterConfig.STYLE_ANIME -> LinearGradient(
                cx - radius, cy - radius, cx + radius, cy + radius,
                intArrayOf(tint(color, 0.12f), tint(color, 0.12f), shade(color, 0.76f), shade(color, 0.76f)),
                floatArrayOf(0f, 0.6f, 0.6f, 1f), Shader.TileMode.CLAMP
            )
            CharacterConfig.STYLE_CARTOON -> null
            CharacterConfig.STYLE_KAWAII -> {
                p.color = tint(color, 0.32f)
                null
            }
            else -> RadialGradient(
                cx - radius * 0.35f, cy - radius * 0.45f, radius * 1.6f,
                intArrayOf(tint(color, 0.32f), color, shade(color, 0.7f)),
                floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
            )
        }
    }

    // Dibujo con contorno opcional (estilo caricatura)
    private fun oval(c: Canvas) {
        c.drawOval(r, p)
        if (outlineOn && p.style == Paint.Style.FILL) c.drawOval(r, linePaint)
    }

    private fun circle(c: Canvas, x: Float, y: Float, rad: Float) {
        c.drawCircle(x, y, rad, p)
        if (outlineOn && p.style == Paint.Style.FILL) c.drawCircle(x, y, rad, linePaint)
    }

    private fun rrect(c: Canvas, rx: Float, ry: Float) {
        c.drawRoundRect(r, rx, ry, p)
        if (outlineOn && p.style == Paint.Style.FILL) c.drawRoundRect(r, rx, ry, linePaint)
    }

    private fun pathDraw(c: Canvas) {
        c.drawPath(path, p)
        if (outlineOn && p.style == Paint.Style.FILL) c.drawPath(path, linePaint)
    }

    // ---------- Bailes originales ----------

    private class DF(
        val bob: Float = 0f, val sway: Float = 0f, val aL: Float = 12f, val aR: Float = -12f,
        val step: Float = 0f, val sx: Float = 1f, val sq: Float = 1f, val head: Float = 0f, val dx: Float = 0f
    )

    private fun dance(type: Int, t: Float, s: Float): DF = when (type) {
        0 -> { // Robot: movimientos cortados
            val ph = (t * 2.5f).toInt() % 4
            DF(
                aL = if (ph == 0 || ph == 1) 90f else 10f, aR = if (ph == 1 || ph == 2) -90f else -10f,
                head = listOf(10f, 0f, -10f, 0f)[ph], bob = if (ph % 2 == 0) s * 0.01f else 0f
            )
        }
        1 -> DF( // Ola: brazos en onda y balanceo
            bob = abs(sin(t * 6f)) * s * 0.03f, sway = sin(t * 3f) * 8f,
            aL = 120f + sin(t * 6f) * 40f, aR = -(120f + sin(t * 6f + 1.5f) * 40f), head = sin(t * 3f) * 8f
        )
        2 -> { // Saltos con brazos arriba
            val j = abs(sin(t * 5f))
            DF(bob = j * s * 0.14f, aL = 150f * j + 20f, aR = -(150f * j + 20f), sq = 1.03f - (1f - j) * 0.08f)
        }
        3 -> DF( // Giro
            sx = cos(t * 5f).let { if (abs(it) < 0.15f) 0.15f * (if (it < 0) -1 else 1) else it },
            aL = 90f, aR = -90f, bob = abs(sin(t * 10f)) * s * 0.02f
        )
        4 -> { // Disco: apunta arriba y abajo
            val up = sin(t * 4f) > 0
            DF(
                sway = sin(t * 8f) * 6f, aL = if (up) 155f else 35f, aR = if (up) -35f else -155f,
                step = sin(t * 8f) * s * 0.03f, head = if (up) 8f else -8f
            )
        }
        else -> { // Pasito con aplausos
            val side = sin(t * 4f)
            val clap = abs(sin(t * 8f))
            DF(
                sway = side * 5f, aL = 50f + clap * 40f, aR = -(50f + clap * 40f),
                step = side * s * 0.04f, bob = clap * s * 0.015f, dx = side * s * 0.05f
            )
        }
    }

    private fun softShadow(c: Canvas, s: Float) {
        p.style = Paint.Style.FILL
        p.shader = RadialGradient(
            s / 2f, s * 0.945f, s * 0.24f,
            Color.argb(80, 0, 0, 0), Color.argb(0, 0, 0, 0), Shader.TileMode.CLAMP
        )
        r.set(s * 0.24f, s * 0.9f, s * 0.76f, s * 0.99f)
        oval(c)
        p.shader = null
    }

    /** Ojo grande: esclerótica, iris con degradado, pupila, 2 brillos, pestañas y ceja. */
    private fun drawEye(
        c: Canvas, ex: Float, ey: Float, hr: Float, pose: Pose, blinking: Boolean,
        style: Int, iris: Int, look: Float, skin: Int, brow: Int, left: Boolean
    ) {
        val anime = artStyle == CharacterConfig.STYLE_ANIME
        val kawaii = artStyle == CharacterConfig.STYLE_KAWAII
        val sw = hr * 0.25f * (if (style == 1) 1.15f else 1f)
        val sh = sw * (if (anime) 1.5f else 1.22f)
        when {
            pose == Pose.SLEEP || blinking -> {
                stroke(ink, hr * 0.05f)
                r.set(ex - sw, ey - sh * 0.3f, ex + sw, ey + sh * 0.5f)
                c.drawArc(r, 20f, 140f, false, p)
            }
            pose == Pose.HAPPY || style == 2 -> {
                stroke(ink, hr * 0.055f)
                r.set(ex - sw * 0.9f, ey - sh * 0.35f, ex + sw * 0.9f, ey + sh * 0.65f)
                c.drawArc(r, 200f, 140f, false, p)
            }
            kawaii -> {
                // Ojitos de punto brillantes
                fill(ink)
                r.set(ex - sw * 0.42f + look * 0.5f, ey - sh * 0.45f, ex + sw * 0.42f + look * 0.5f, ey + sh * 0.45f)
                oval(c)
                fill(Color.WHITE)
                circle(c, ex + sw * 0.12f + look * 0.5f, ey - sh * 0.18f, sw * 0.14f)
                return
            }
            else -> {
                r.set(ex - sw, ey - sh, ex + sw, ey + sh)
                fill(Color.WHITE)
                oval(c)
                c.save()
                path.reset()
                path.addOval(r, Path.Direction.CW)
                c.clipPath(path)
                val ix = ex + look * 0.9f
                val iy = ey + sh * 0.12f
                val ir = sw * 0.74f
                p.style = Paint.Style.FILL
                p.shader = if (anime) LinearGradient(
                    ix, iy - ir, ix, iy + ir,
                    shade(iris, 0.4f), tint(iris, 0.45f), Shader.TileMode.CLAMP
                ) else RadialGradient(
                    ix, iy + ir * 0.45f, ir * 1.05f,
                    intArrayOf(tint(iris, 0.45f), iris, shade(iris, 0.55f)),
                    floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
                )
                circle(c, ix, iy, ir)
                fill(Color.parseColor("#111118"))
                circle(c, ix, iy, ir * 0.48f)
                fill(Color.WHITE)
                circle(c, ix + ir * 0.36f, iy - ir * 0.4f, ir * 0.3f)
                circle(c, ix - ir * 0.32f, iy + ir * 0.36f, ir * 0.13f)
                if (style == 3) { // párpados a media asta = serio
                    fill(skin)
                    c.drawRect(ex - sw, ey - sh, ex + sw, ey - sh * 0.15f, p)
                }
                c.restore()
                // Línea de pestañas (más gruesa en anime)
                stroke(ink, if (anime) hr * 0.075f else hr * 0.04f)
                r.set(ex - sw, ey - sh, ex + sw, ey + sh)
                c.drawArc(r, if (style == 3) 185f else 200f, if (style == 3) 170f else 140f, false, p)
            }
        }
        // Ceja expresiva
        val lift = when (pose) {
            Pose.HAPPY -> hr * 0.07f
            Pose.DRAG -> hr * 0.1f
            Pose.SLEEP -> -hr * 0.02f
            else -> 0f
        }
        val by = ey - sh - hr * 0.1f - lift
        val inner = if (left) 1f else -1f
        stroke(brow, hr * 0.065f)
        path.reset()
        path.moveTo(ex - inner * sw * 0.85f, by + hr * 0.03f)
        path.quadTo(ex, by - hr * 0.05f, ex + inner * sw * 0.85f, by + (if (style == 3) hr * 0.06f else hr * 0.01f))
        pathDraw(c)
    }

    private fun stroke(color: Int, width: Float) {
        p.shader = null
        p.style = Paint.Style.STROKE
        p.strokeWidth = width
        p.strokeCap = Paint.Cap.ROUND
        p.strokeJoin = Paint.Join.ROUND
        p.color = color
    }

    private fun tri(c: Canvas, x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) {
        path.reset()
        path.moveTo(x1, y1); path.lineTo(x2, y2); path.lineTo(x3, y3); path.close()
        pathDraw(c)
    }

    private fun shade(color: Int, f: Float) = Color.rgb(
        (Color.red(color) * f).toInt(), (Color.green(color) * f).toInt(), (Color.blue(color) * f).toInt()
    )

    private fun tint(color: Int, f: Float) = Color.rgb(
        (Color.red(color) + (255 - Color.red(color)) * f).toInt(),
        (Color.green(color) + (255 - Color.green(color)) * f).toInt(),
        (Color.blue(color) + (255 - Color.blue(color)) * f).toInt()
    )
}
