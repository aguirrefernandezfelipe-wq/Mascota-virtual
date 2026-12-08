package com.mascota.virtual

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import kotlin.random.Random

/** Vista previa animada del personaje en el editor. Tócala para que salte. */
class CharacterPreview(context: Context) : View(context) {

    val renderer = CharacterRenderer(CharacterConfig())

    private val poses = listOf(
        CharacterRenderer.Pose.IDLE to 2.5f,
        CharacterRenderer.Pose.WALK to 2f,
        CharacterRenderer.Pose.HAPPY to 1.2f,
        CharacterRenderer.Pose.IDLE to 2f,
        CharacterRenderer.Pose.WALK to 2f
    )
    private var poseIdx = 0
    private var forcedDance = 0f

    /** Muestra un baile en la vista previa. */
    fun dance(type: Int) {
        renderer.danceType = type
        forcedDance = 5f
        poseTime = 0f
    }
    private var time = 0f
    private var poseTime = 0f
    private var facing = 1f
    private var blink = 3f

    private val ticker = Handler(Looper.getMainLooper())
    private val loop = object : Runnable {
        override fun run() {
            step(0.033f)
            invalidate()
            ticker.postDelayed(this, 33)
        }
    }

    private fun step(dt: Float) {
        time += dt
        poseTime += dt
        if (forcedDance > 0f) {
            forcedDance -= dt
            if (forcedDance <= 0f) poseTime = 0f
            return
        }
        blink -= dt
        if (blink < -0.15f) blink = 2f + Random.nextFloat() * 3f
        if (poseTime > poses[poseIdx].second) {
            poseIdx = (poseIdx + 1) % poses.size
            poseTime = 0f
            if (poses[poseIdx].first == CharacterRenderer.Pose.WALK) facing = -facing
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        ticker.post(loop)
    }

    override fun onDetachedFromWindow() {
        ticker.removeCallbacks(loop)
        super.onDetachedFromWindow()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            poseIdx = 2 // HAPPY
            poseTime = 0f
            performClick()
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun onDraw(canvas: Canvas) {
        val s = minOf(width, height).toFloat()
        canvas.save()
        canvas.translate((width - s) / 2f, (height - s) / 2f)
        val pose = if (forcedDance > 0f) CharacterRenderer.Pose.DANCE else poses[poseIdx].first
        renderer.draw(canvas, s, pose, time, poseTime, facing, blink < 0f)
        canvas.restore()
    }
}
