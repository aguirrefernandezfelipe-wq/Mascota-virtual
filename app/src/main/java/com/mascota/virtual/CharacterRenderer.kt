package com.mascota.virtual

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Shader
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.abs
import kotlin.math.sin

/** Dibuja y anima el personaje armado por el usuario (estilo chibi, cabezón). */
class CharacterRenderer(var config: CharacterConfig) {

    enum class Pose { IDLE, WALK, SLEEP, HAPPY, DRAG }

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

        val bob = when (pose) {
            Pose.WALK -> abs(sin(time * 12f)) * s * 0.04f
            Pose.HAPPY -> abs(sin(poseTime * 9f)) * s * 0.12f
            Pose.SLEEP -> sin(time * 2f) * s * 0.01f
            Pose.DRAG -> sin(time * 20f) * s * 0.02f
            Pose.IDLE -> sin(time * 3f) * s * 0.012f
        }

        // Sombra (no se mueve con el salto)
        fill(Color.argb(50, 0, 0, 0))
        r.set(s * 0.27f, s * 0.91f, s * 0.73f, s * 0.98f)
        c.drawOval(r, p)

        c.save()
        c.translate(0f, -bob)

        // Pelo largo (detrás de todo)
        if (person && cfg.hairStyle == 1) {
            fill(cfg.hairColorValue())
            r.set(cx - hr * 1.1f, hy - hr * 0.6f, cx + hr * 1.1f, hy + hr * 1.2f)
            c.drawRoundRect(r, hr * 0.45f, hr * 0.45f, p)
        }

        // Pies
        val step = if (pose == Pose.WALK) sin(time * 12f) * s * 0.03f else 0f
        fill(if (person) Color.parseColor("#37474F") else bodyDark)
        r.set(s * 0.33f, s * 0.84f + step, s * 0.48f, s * 0.93f + step)
        c.drawOval(r, p)
        r.set(s * 0.52f, s * 0.84f - step, s * 0.67f, s * 0.93f - step)
        c.drawOval(r, p)

        // Brazos
        val armColor = if (person) outfit else body
        val (aL, aR) = when (pose) {
            Pose.HAPPY -> (150f + sin(poseTime * 14f) * 15f) to -(150f + sin(poseTime * 14f + 1f) * 15f)
            Pose.DRAG -> 120f to -120f
            Pose.WALK -> (15f + sin(time * 12f) * 20f) to -(15f - sin(time * 12f) * 20f)
            Pose.SLEEP -> 5f to -5f
            Pose.IDLE -> (12f + sin(time * 3f) * 4f) to -(12f + sin(time * 3f) * 4f)
        }
        drawArm(c, s * 0.34f, s * 0.62f, aL, s, armColor, body)
        drawArm(c, s * 0.66f, s * 0.62f, aR, s, armColor, body)

        // Cuerpo
        fill(if (person) outfit else body)
        r.set(s * 0.32f, s * 0.57f, s * 0.68f, s * 0.89f)
        c.drawRoundRect(r, s * 0.11f, s * 0.11f, p)
        if (!person) {
            fill(tint(body, 0.45f))
            r.set(s * 0.39f, s * 0.66f, s * 0.61f, s * 0.87f)
            c.drawOval(r, p)
            // Collar
            fill(outfit)
            r.set(s * 0.35f, s * 0.57f, s * 0.65f, s * 0.62f)
            c.drawRoundRect(r, s * 0.03f, s * 0.03f, p)
        }

        // Modo "Mi foto": la cabeza es la foto recortada
        if (cfg.species == CharacterConfig.FOTO) {
            drawPhotoHead(c, cx, hy, hr, pose, time, poseTime, facing, outfit, cfg.accessory)
            c.restore()
            drawExtras(c, s, pose, time, poseTime)
            return
        }

        // Orejas de atrás
        when (cfg.species) {
            CharacterConfig.PERSONA -> {
                fill(body)
                c.drawCircle(cx - hr * 0.98f, hy + hr * 0.1f, hr * 0.18f, p)
                c.drawCircle(cx + hr * 0.98f, hy + hr * 0.1f, hr * 0.18f, p)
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
                c.drawOval(r, p)
                fill(pink)
                r.inset(hr * 0.1f, hr * 0.12f)
                c.drawOval(r, p)
            }
            CharacterConfig.OSO -> for (m in floatArrayOf(-1f, 1f)) {
                fill(body)
                c.drawCircle(cx + m * hr * 0.72f, hy - hr * 0.72f, hr * 0.3f, p)
                fill(tint(body, 0.45f))
                c.drawCircle(cx + m * hr * 0.72f, hy - hr * 0.72f, hr * 0.15f, p)
            }
        }

        // Cabeza
        fill(body)
        c.drawCircle(cx, hy, hr, p)

        // Orejas de perro (caídas, adelante)
        if (cfg.species == CharacterConfig.PERRO) {
            fill(bodyDark)
            val swing = if (pose == Pose.WALK || pose == Pose.HAPPY) sin(time * 12f) * hr * 0.05f else 0f
            r.set(cx - hr * 1.12f, hy - hr * 0.6f + swing, cx - hr * 0.72f, hy + hr * 0.35f + swing)
            c.drawOval(r, p)
            r.set(cx + hr * 0.72f, hy - hr * 0.6f - swing, cx + hr * 1.12f, hy + hr * 0.35f - swing)
            c.drawOval(r, p)
        }

        // Hocico (animales)
        if (!person) {
            fill(tint(body, 0.5f))
            r.set(cx - hr * 0.38f + look, hy + hr * 0.12f, cx + hr * 0.38f + look, hy + hr * 0.62f)
            c.drawOval(r, p)
            fill(if (cfg.species == CharacterConfig.GATO || cfg.species == CharacterConfig.CONEJO) pink else ink)
            r.set(cx - hr * 0.1f + look, hy + hr * 0.17f, cx + hr * 0.1f + look, hy + hr * 0.31f)
            c.drawOval(r, p)
        }

        // Pelo (adelante)
        if (person && cfg.hairStyle != 4) drawHair(c, cx, hy, hr, cfg.hairStyle, cfg.hairColorValue())

        // Ojos
        val ey = if (person) hy + hr * 0.05f else hy - hr * 0.08f
        val exL = cx - hr * 0.4f + look
        val exR = cx + hr * 0.4f + look
        val closed = pose == Pose.SLEEP || blinking
        val happyEyes = pose == Pose.HAPPY || cfg.eyes == 2
        for (ex in floatArrayOf(exL, exR)) {
            when {
                closed -> { stroke(ink, hr * 0.06f); c.drawLine(ex - hr * 0.12f, ey, ex + hr * 0.12f, ey, p) }
                happyEyes -> {
                    stroke(ink, hr * 0.06f)
                    path.reset()
                    path.moveTo(ex - hr * 0.13f, ey + hr * 0.05f)
                    path.lineTo(ex, ey - hr * 0.08f)
                    path.lineTo(ex + hr * 0.13f, ey + hr * 0.05f)
                    c.drawPath(path, p)
                }
                cfg.eyes == 3 -> {
                    fill(ink)
                    r.set(ex - hr * 0.12f, ey - hr * 0.06f, ex + hr * 0.12f, ey + hr * 0.08f)
                    c.drawOval(r, p)
                }
                else -> {
                    val er = if (cfg.eyes == 1) hr * 0.17f else hr * 0.12f
                    fill(ink)
                    c.drawCircle(ex, ey, er, p)
                    fill(Color.WHITE)
                    c.drawCircle(ex + er * 0.3f, ey - er * 0.35f, er * 0.35f, p)
                }
            }
        }

        // Mejillas
        fill(Color.argb(100, 255, 120, 140))
        c.drawCircle(exL - hr * 0.12f, ey + hr * 0.3f, hr * 0.12f, p)
        c.drawCircle(exR + hr * 0.12f, ey + hr * 0.3f, hr * 0.12f, p)

        // Boca
        val my = hy + hr * 0.45f
        when (pose) {
            Pose.HAPPY, Pose.DRAG -> {
                fill(ink)
                r.set(cx - hr * 0.16f + look, my - hr * 0.06f, cx + hr * 0.16f + look, my + hr * 0.2f)
                c.drawArc(r, 0f, 180f, true, p)
            }
            Pose.SLEEP -> {
                fill(ink)
                c.drawCircle(cx + look, my + hr * 0.04f, hr * 0.05f, p)
            }
            else -> {
                stroke(ink, hr * 0.05f)
                r.set(cx - hr * 0.13f + look, my - hr * 0.1f, cx + hr * 0.13f + look, my + hr * 0.06f)
                c.drawArc(r, 20f, 140f, false, p)
            }
        }

        // Accesorios
        drawAccessory(c, cfg.accessory, cx, hy, hr, ey, exL, exR, facing, outfit)

        c.restore()

        drawExtras(c, s, pose, time, poseTime)
    }

    private fun drawExtras(c: Canvas, s: Float, pose: Pose, time: Float, poseTime: Float) {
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
            c.drawCircle(hx - rr * 0.7f, hh, rr, p)
            c.drawCircle(hx + rr * 0.7f, hh, rr, p)
            tri(c, hx - rr * 1.6f, hh + rr * 0.3f, hx, hh + rr * 2f, hx + rr * 1.6f, hh + rr * 0.3f)
        }
    }

    private fun drawBodyPhoto(c: Canvas, s: Float, pose: Pose, time: Float, poseTime: Float) {
        val bob = when (pose) {
            Pose.WALK -> abs(sin(time * 12f)) * s * 0.035f
            Pose.HAPPY -> abs(sin(poseTime * 9f)) * s * 0.12f
            Pose.DRAG -> sin(time * 20f) * s * 0.02f
            else -> 0f
        }
        // Sombra
        fill(Color.argb(50, 0, 0, 0))
        r.set(s * 0.3f, s * 0.92f, s * 0.7f, s * 0.98f)
        c.drawOval(r, p)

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
        }
        c.rotate(tilt, s / 2f, bottom)
        // Estirar y aplastar, como un muñeco de goma
        val sy = when (pose) {
            Pose.HAPPY -> 1f + sin(poseTime * 18f) * 0.05f
            Pose.WALK -> 1f + abs(sin(time * 12f)) * 0.03f
            Pose.IDLE -> 1f + sin(time * 3f) * 0.012f
            else -> 1f
        }
        c.scale(2f - sy, sy, s / 2f, bottom)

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
            c.drawCircle(s / 2f, s * 0.3f, s * 0.12f, p)
            r.set(s * 0.36f, s * 0.44f, s * 0.64f, bottom)
            c.drawRoundRect(r, s * 0.1f, s * 0.1f, p)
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
            c.drawCircle(cx, hy, r0, p)
            p.shader = null
            if (pose == Pose.SLEEP) {
                fill(Color.argb(70, 20, 30, 60))
                c.drawCircle(cx, hy, r0, p)
            }
        } else {
            fill(Color.parseColor("#DDE3EA"))
            c.drawCircle(cx, hy, r0, p)
            fill(Color.parseColor("#8A97A8"))
            p.textSize = r0
            p.textAlign = Paint.Align.CENTER
            c.drawText("?", cx, hy + r0 * 0.35f, p)
            p.textAlign = Paint.Align.LEFT
        }
        stroke(Color.WHITE, hr * 0.07f)
        c.drawCircle(cx, hy, r0, p)
        // Gorros y corona sí; los lentes no calzan con una foto
        if (accessory >= 3) drawAccessory(c, accessory, cx, hy - hr * 0.1f, r0, hy, cx, cx, facing, outfit)
        c.restore()
    }

    private fun drawArm(c: Canvas, px: Float, py: Float, angle: Float, s: Float, color: Int, hand: Int) {
        c.save()
        c.rotate(angle, px, py)
        fill(color)
        r.set(px - s * 0.045f, py - s * 0.02f, px + s * 0.045f, py + s * 0.17f)
        c.drawRoundRect(r, s * 0.045f, s * 0.045f, p)
        fill(hand)
        c.drawCircle(px, py + s * 0.17f, s * 0.045f, p)
        c.restore()
    }

    private fun drawHair(c: Canvas, cx: Float, hy: Float, hr: Float, style: Int, color: Int) {
        fill(color)
        // Casquete superior + chasquilla
        r.set(cx - hr * 1.06f, hy - hr * 1.1f, cx + hr * 1.06f, hy + hr * 0.1f)
        c.drawArc(r, 180f, 180f, true, p)
        for (i in -1..1) c.drawCircle(cx + i * hr * 0.48f, hy - hr * 0.5f, hr * 0.24f, p)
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
            3 -> c.drawCircle(cx, hy - hr * 1.12f, hr * 0.3f, p) // Moño
        }
    }

    private fun drawAccessory(
        c: Canvas, type: Int, cx: Float, hy: Float, hr: Float,
        ey: Float, exL: Float, exR: Float, facing: Float, outfit: Int
    ) {
        when (type) {
            1 -> { // Lentes
                stroke(ink, hr * 0.05f)
                c.drawCircle(exL, ey, hr * 0.22f, p)
                c.drawCircle(exR, ey, hr * 0.22f, p)
                c.drawLine(exL + hr * 0.22f, ey, exR - hr * 0.22f, ey, p)
            }
            2 -> { // Lentes de sol
                fill(ink)
                for (ex in floatArrayOf(exL, exR)) {
                    r.set(ex - hr * 0.25f, ey - hr * 0.16f, ex + hr * 0.25f, ey + hr * 0.16f)
                    c.drawRoundRect(r, hr * 0.08f, hr * 0.08f, p)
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
                c.drawOval(r, p)
                c.drawCircle(cx, hy - hr * 1.1f, hr * 0.07f, p)
            }
            4 -> { // Gorro de lana
                fill(outfit)
                r.set(cx - hr * 1.02f, hy - hr * 1.15f, cx + hr * 1.02f, hy + hr * 0.02f)
                c.drawArc(r, 180f, 180f, true, p)
                fill(tint(outfit, 0.35f))
                r.set(cx - hr * 1.06f, hy - hr * 0.72f, cx + hr * 1.06f, hy - hr * 0.44f)
                c.drawRoundRect(r, hr * 0.1f, hr * 0.1f, p)
                fill(Color.parseColor("#FAFAFA"))
                c.drawCircle(cx, hy - hr * 1.18f, hr * 0.2f, p)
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
                c.drawPath(path, p)
            }
        }
    }

    // ---------- utilidades ----------

    private fun fill(color: Int) {
        p.style = Paint.Style.FILL
        p.color = color
    }

    private fun stroke(color: Int, width: Float) {
        p.style = Paint.Style.STROKE
        p.strokeWidth = width
        p.strokeCap = Paint.Cap.ROUND
        p.strokeJoin = Paint.Join.ROUND
        p.color = color
    }

    private fun tri(c: Canvas, x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) {
        path.reset()
        path.moveTo(x1, y1); path.lineTo(x2, y2); path.lineTo(x3, y3); path.close()
        c.drawPath(path, p)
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
