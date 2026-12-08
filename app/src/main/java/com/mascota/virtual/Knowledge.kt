package com.mascota.virtual

import android.content.Context
import java.util.Calendar

/**
 * Lo que la mascota va aprendiendo del dueño: preguntas con botones y hábitos observados.
 * Todo queda guardado solo en el celular.
 */
object Knowledge {

    data class Q(val key: String, val text: String, val options: List<String>)

    val QUESTIONS = listOf(
        Q("bebida", "¿Eres más de café o de té?", listOf("Café ☕", "Té 🍵", "Ninguno")),
        Q("mascota", "¿Tienes una mascota de verdad?", listOf("Perro 🐶", "Gato 🐱", "No")),
        Q("musica", "¿Qué música te gusta más?", listOf("Reggaetón 🎶", "Rock 🎸", "Otra 🎧")),
        Q("cronotipo", "¿Eres más de mañana o de noche?", listOf("Mañana ☀️", "Noche 🌙")),
        Q("deporte", "¿Te gusta hacer deporte?", listOf("Sí ⚽", "No")),
        Q("lugar", "¿Playa o montaña?", listOf("Playa 🏖️", "Montaña 🏔️")),
        Q("antojo", "¿Dulce o salado?", listOf("Dulce 🍫", "Salado 🍟"))
    )

    val MOOD = Q("animo", "¿Cómo te sientes hoy?", listOf("Bien 😄", "Más o menos 😐", "Mal 😔"))

    private const val PREFS = "conoce"

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun today(): String {
        val c = Calendar.getInstance()
        return "%d-%d".format(c.get(Calendar.YEAR), c.get(Calendar.DAY_OF_YEAR))
    }

    fun answer(c: Context, key: String): Int = prefs(c).getInt("q_$key", -1)

    fun save(c: Context, key: String, idx: Int) {
        prefs(c).edit().putInt("q_$key", idx).apply()
    }

    fun forget(c: Context) {
        prefs(c).edit().clear().apply()
    }

    /** Siguiente pregunta pendiente, si todavía puede preguntar hoy (máximo 2 al día). */
    fun nextQuestion(c: Context): Q? {
        val p = prefs(c)
        val count = if (p.getString("ask_day", "") == today()) p.getInt("ask_count", 0) else 0
        if (count >= 2) return null
        return QUESTIONS.firstOrNull { answer(c, it.key) < 0 }
    }

    fun markAsked(c: Context) {
        val p = prefs(c)
        val count = if (p.getString("ask_day", "") == today()) p.getInt("ask_count", 0) else 0
        p.edit().putString("ask_day", today()).putInt("ask_count", count + 1).apply()
    }

    fun moodAskedToday(c: Context) = prefs(c).getString("mood_day", "") == today()

    fun markMood(c: Context) {
        prefs(c).edit().putString("mood_day", today()).apply()
    }

    /** Lo que responde la mascota al contestarle. */
    fun reply(key: String, idx: Int, n: String): String = when (key) {
        "bebida" -> listOf("¡Café! Te lo recordaré en las mañanas ☕", "¡Un tecito siempre cae bien! 🍵", "¡Anotado${n}! 📝")[idx.coerceIn(0, 2)]
        "mascota" -> listOf("¡Me encantan los perritos! 🐶", "¡Los gatitos son lo máximo! 🐱", "Entonces yo soy tu mascota 😄")[idx.coerceIn(0, 2)]
        "musica" -> listOf("¡A perrear! 🎶", "¡Rock and roll! 🤘", "¡Buen gusto${n}! 🎧")[idx.coerceIn(0, 2)]
        "cronotipo" -> if (idx == 0) "¡Madrugador! ☀️" else "¡Un búho nocturno! 🦉"
        "deporte" -> if (idx == 0) "¡Así me gusta! 💪" else "Bueno, caminar también cuenta 🚶"
        "lugar" -> if (idx == 0) "¡Arena y sol! 🏖️" else "¡Aire puro! 🏔️"
        "antojo" -> if (idx == 0) "¡Yo también soy goloso! 🍫" else "¡Unas papitas! 🍟"
        "animo" -> listOf("¡Qué bueno${n}! 😄", "Ánimo${n}, el día recién empieza 💪", "Aquí estoy contigo${n} 💚 ¿Tomamos un respiro?")[idx.coerceIn(0, 2)]
        else -> "¡Gracias por contarme! 😊"
    }

    /** Frases que usan lo que ya sabe. */
    fun personalLines(c: Context, n: String): List<String> {
        val out = mutableListOf<String>()
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        when (answer(c, "bebida")) {
            0 -> if (h in 6..11) out += "¿Un cafecito${n}? ☕"
            1 -> if (h in 6..11 || h in 17..19) out += "¿Un tecito${n}? 🍵"
        }
        when (answer(c, "mascota")) {
            0 -> out += "¿Cómo está tu perrito? 🐶"
            1 -> out += "Saluda a tu gatito de mi parte 🐱"
        }
        when (answer(c, "musica")) {
            0 -> out += "¿Ponemos un reggaetón? 🎶"
            1 -> out += "¡Un rock para el ánimo! 🤘"
        }
        if (answer(c, "deporte") == 0 && h in 17..21) out += "¿Hiciste algo de deporte hoy${n}? ⚽"
        when (answer(c, "lugar")) {
            0 -> out += "Me imagino en la playa... 🏖️"
            1 -> out += "¿Y si vamos al cerro? 🏔️"
        }
        when (answer(c, "antojo")) {
            0 -> out += "Se me antoja algo dulce 🍫"
            1 -> out += "Unas papitas no estarían mal 🍟"
        }
        return out
    }

    /** Resumen legible de lo aprendido. */
    fun summary(c: Context): List<String> = QUESTIONS.mapNotNull { q ->
        val a = answer(c, q.key)
        if (a < 0) null else "${q.text.removePrefix("¿").removeSuffix("?")}: ${q.options.getOrNull(a) ?: ""}"
    }

    // ---------- Hábitos: a qué hora sueles empezar el día ----------

    /** Registra el primer desbloqueo del día. Devuelve un comentario si es distinto a lo habitual. */
    fun recordUnlock(c: Context, n: String): String? {
        val p = prefs(c)
        if (p.getString("unlock_day", "") == today()) return null
        val cal = Calendar.getInstance()
        val mins = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        if (mins < 4 * 60) return null // trasnoche, no cuenta como despertar
        val hist = (p.getString("unlocks", "") ?: "").split(",").mapNotNull { it.toIntOrNull() }
        val msg = if (hist.size >= 3) {
            val avg = hist.average()
            when {
                mins < avg - 60 -> "¡Hoy madrugaste${n}! 👀"
                mins > avg + 90 -> "Hoy te levantaste tarde${n} 😴"
                else -> null
            }
        } else null
        val updated = (hist + mins).takeLast(7)
        p.edit().putString("unlock_day", today()).putString("unlocks", updated.joinToString(",")).apply()
        return msg
    }

    fun usualWake(c: Context): String? {
        val hist = (prefs(c).getString("unlocks", "") ?: "").split(",").mapNotNull { it.toIntOrNull() }
        if (hist.size < 3) return null
        val avg = hist.average().toInt()
        return "%02d:%02d".format(avg / 60, avg % 60)
    }
}
