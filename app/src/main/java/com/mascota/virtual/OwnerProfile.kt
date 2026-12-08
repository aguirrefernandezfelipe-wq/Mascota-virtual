package com.mascota.virtual

import android.content.Context
import java.util.Calendar

/**
 * Lo que la mascota sabe de su dueño. Se guarda SOLO en el celular.
 */
data class OwnerProfile(
    val name: String = "",
    val nicknames: String = "",      // separados por coma
    val food: String = "",
    val birthday: String = "",       // "dd-MM"
    val wakeH: Int = 7,
    val wakeM: Int = 0,
    val sleepH: Int = 23,
    val sleepM: Int = 0,
    val mealReminders: Boolean = true,
    val medsName: String = "",
    val medsTimes: String = ""       // "08:00,20:00"
) {
    /** Un nombre o apodo al azar para llamarte ("" si no hay). */
    fun callName(): String {
        val all = nicknames.split(",").map { it.trim() }.filter { it.isNotEmpty() } +
            listOfNotNull(name.trim().takeIf { it.isNotEmpty() })
        return all.randomOrNull() ?: ""
    }

    /** ", Feli" o "" — para pegar en las frases. */
    fun comma(): String = callName().let { if (it.isEmpty()) "" else ", $it" }

    fun medTimes(): List<Pair<Int, Int>> = medsTimes.split(",").mapNotNull { t ->
        val parts = t.trim().split(":")
        val h = parts.getOrNull(0)?.toIntOrNull()
        val m = parts.getOrNull(1)?.toIntOrNull()
        if (h != null && m != null && h in 0..23 && m in 0..59) h to m else null
    }.distinct().sortedBy { it.first * 60 + it.second }

    fun isBirthday(): Boolean {
        val c = Calendar.getInstance()
        return birthday == "%02d-%02d".format(c.get(Calendar.DAY_OF_MONTH), c.get(Calendar.MONTH) + 1)
    }

    /** ¿Estamos entre la hora de dormir y la de despertar? */
    fun isSleepTime(): Boolean {
        val c = Calendar.getInstance()
        val now = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
        val sleep = sleepH * 60 + sleepM
        val wake = wakeH * 60 + wakeM
        return if (sleep > wake) now >= sleep || now < wake else now in sleep until wake
    }

    fun save(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("name", name).putString("nicknames", nicknames).putString("food", food)
            .putString("birthday", birthday)
            .putInt("wakeH", wakeH).putInt("wakeM", wakeM).putInt("sleepH", sleepH).putInt("sleepM", sleepM)
            .putBoolean("mealReminders", mealReminders)
            .putString("medsName", medsName).putString("medsTimes", medsTimes)
            .apply()
    }

    companion object {
        private const val PREFS = "dueno"

        fun load(context: Context): OwnerProfile {
            val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val d = OwnerProfile()
            return OwnerProfile(
                name = p.getString("name", d.name) ?: "",
                nicknames = p.getString("nicknames", d.nicknames) ?: "",
                food = p.getString("food", d.food) ?: "",
                birthday = p.getString("birthday", d.birthday) ?: "",
                wakeH = p.getInt("wakeH", d.wakeH), wakeM = p.getInt("wakeM", d.wakeM),
                sleepH = p.getInt("sleepH", d.sleepH), sleepM = p.getInt("sleepM", d.sleepM),
                mealReminders = p.getBoolean("mealReminders", d.mealReminders),
                medsName = p.getString("medsName", d.medsName) ?: "",
                medsTimes = p.getString("medsTimes", d.medsTimes) ?: ""
            )
        }
    }
}
