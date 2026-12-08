package com.mascota.virtual

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.google.android.gms.location.ActivityRecognition
import com.google.android.gms.location.ActivityTransition
import com.google.android.gms.location.ActivityTransitionRequest
import com.google.android.gms.location.ActivityTransitionResult
import com.google.android.gms.location.DetectedActivity

/**
 * Detecta si vas en un vehículo (Google Activity Recognition, gratis, en el celular).
 * No sabe si eres conductor o pasajero: por eso existe "Voy de copiloto".
 */
object Driving {

    private const val PREFS = "manejo"

    /** Apps que distraen. Waze, Maps, DiDi, inDrive, Uber, etc. NO están: ahí no molesta. */
    val DISTRACTIONS = setOf(
        "com.whatsapp", "com.whatsapp.w4b", "com.instagram.android", "com.facebook.katana",
        "com.facebook.lite", "com.facebook.orca", "com.zhiliaoapp.musically", "com.ss.android.ugc.trill",
        "com.google.android.youtube", "org.telegram.messenger", "com.twitter.android",
        "com.snapchat.android", "com.netflix.mediaclient", "com.android.chrome",
        "com.sec.android.app.sbrowser", "com.google.android.gm"
    )

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun enabled(c: Context) = prefs(c).getBoolean("enabled", false)

    fun setEnabled(c: Context, on: Boolean) {
        prefs(c).edit().putBoolean("enabled", on).apply()
        if (on) start(c) else stop(c)
    }

    fun hasPermission(c: Context) = Build.VERSION.SDK_INT < 29 ||
        c.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED

    fun inVehicle(c: Context): Boolean {
        val p = prefs(c)
        return p.getBoolean("inVehicle", false) &&
            System.currentTimeMillis() - p.getLong("since", 0) < 4 * 3600_000L
    }

    /** ¿Debe avisar ahora? */
    fun isDriving(c: Context) = enabled(c) && inVehicle(c) &&
        System.currentTimeMillis() > prefs(c).getLong("copilotUntil", 0)

    fun setCopilot(c: Context) {
        prefs(c).edit().putLong("copilotUntil", System.currentTimeMillis() + 3 * 3600_000L).apply()
    }

    internal fun setInVehicle(c: Context, inside: Boolean) {
        prefs(c).edit().apply {
            putBoolean("inVehicle", inside)
            if (inside) putLong("since", System.currentTimeMillis()) else putLong("copilotUntil", 0)
        }.apply()
    }

    private fun pending(c: Context): PendingIntent = PendingIntent.getBroadcast(
        c, 7001, Intent(c, DrivingReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
    )

    @SuppressLint("MissingPermission")
    fun start(c: Context) {
        if (!enabled(c) || !hasPermission(c)) return
        val transitions = listOf(
            ActivityTransition.Builder()
                .setActivityType(DetectedActivity.IN_VEHICLE)
                .setActivityTransition(ActivityTransition.ACTIVITY_TRANSITION_ENTER).build(),
            ActivityTransition.Builder()
                .setActivityType(DetectedActivity.IN_VEHICLE)
                .setActivityTransition(ActivityTransition.ACTIVITY_TRANSITION_EXIT).build()
        )
        runCatching {
            ActivityRecognition.getClient(c)
                .requestActivityTransitionUpdates(ActivityTransitionRequest(transitions), pending(c))
        }
    }

    @SuppressLint("MissingPermission")
    fun stop(c: Context) {
        runCatching { ActivityRecognition.getClient(c).removeActivityTransitionUpdates(pending(c)) }
        setInVehicle(c, false)
    }
}

class DrivingReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!ActivityTransitionResult.hasResult(intent)) return
        val result = ActivityTransitionResult.extractResult(intent) ?: return
        result.transitionEvents.lastOrNull { it.activityType == DetectedActivity.IN_VEHICLE }?.let {
            Driving.setInVehicle(context, it.transitionType == ActivityTransition.ACTIVITY_TRANSITION_ENTER)
        }
    }
}
