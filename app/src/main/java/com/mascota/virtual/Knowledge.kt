package com.mascota.virtual

import android.content.Context
import java.util.Calendar

/**
 * Lo que la mascota va aprendiendo del dueño: preguntas con botones y hábitos observados.
 * Todo queda guardado solo en el celular.
 */
object Knowledge {

    /**
     * Una pregunta. Si [options] está vacía, es una pregunta abierta (se escribe la respuesta).
     * [requires] = otra pregunta y las opciones que la habilitan (preguntas de seguimiento).
     */
    data class Q(
        val key: String,
        val label: String,
        val text: String,
        val options: List<String> = emptyList(),
        val hint: String = "",
        val requires: Pair<String, Set<Int>>? = null
    ) {
        val isText: Boolean get() = options.isEmpty()
    }

    val QUESTIONS = listOf(
        // Gustos
        Q("bebida", "Bebida", "¿Eres más de café o de té?", listOf("Café ☕", "Té 🍵", "Ninguno")),
        Q("comida_rapida", "Comida al paso", "¿Pizza, completo o hamburguesa?", listOf("Pizza 🍕", "Completo 🌭", "Hamburguesa 🍔")),
        Q("antojo", "Antojo", "¿Dulce o salado?", listOf("Dulce 🍫", "Salado 🍟")),
        Q("musica", "Música", "¿Qué música te gusta más?", listOf("Reggaetón 🎶", "Rock 🎸", "Otra 🎧")),
        Q("lugar", "Lugar", "¿Playa o montaña?", listOf("Playa 🏖️", "Montaña 🏔️")),
        Q("estacion", "Estación", "¿Verano o invierno?", listOf("Verano ☀️", "Invierno ❄️")),
        Q("color", "Color favorito", "¿Cuál es tu color favorito?", hint = "Ej: azul"),
        Q("pelicula", "Película o serie", "¿Cuál es tu película o serie favorita?", hint = "Ej: Toy Story"),
        // Tu vida
        Q("mascota", "Mascota", "¿Tienes una mascota de verdad?", listOf("Perro 🐶", "Gato 🐱", "No")),
        Q("mascota_nombre", "Nombre de tu mascota", "¿Cómo se llama tu mascota?", hint = "Ej: Rocky",
            requires = "mascota" to setOf(0, 1)),
        Q("hijos", "Hijos", "¿Tienes hijos?", listOf("Sí 👶", "No")),
        Q("amigo", "Mejor amigo/a", "¿Cómo se llama tu mejor amigo o amiga?", hint = "Ej: Diego"),
        Q("trabajo", "Trabajo", "¿En qué trabajas?", hint = "Ej: vendo autos"),
        Q("hobby", "Pasatiempo", "¿Qué te gusta hacer en tu tiempo libre?", hint = "Ej: jugar a la pelota"),
        Q("fin_semana", "Fin de semana", "¿Qué te gusta hacer el fin de semana?", listOf("Salir 🎉", "Descansar 🛋️", "Deporte 🏃")),
        Q("viaje", "Viaje soñado", "Si pudieras viajar adonde quisieras, ¿adónde irías?", hint = "Ej: Japón"),
        Q("meta", "Meta", "¿Cuál es tu gran meta para este año?", hint = "Ej: comprarme una casa"),
        // Cómo eres
        Q("cronotipo", "Horario", "¿Eres más de mañana o de noche?", listOf("Mañana ☀️", "Noche 🌙")),
        Q("despertar", "Levantarse", "¿Te cuesta levantarte en la mañana?", listOf("Sí, mucho 😩", "Un poco", "No ☀️")),
        Q("deporte", "Deporte", "¿Te gusta hacer deporte?", listOf("Sí ⚽", "No")),
        Q("agua", "Agua", "¿Tomas suficiente agua al día?", listOf("Sí 💧", "Más o menos", "No")),
        Q("estres", "Para el estrés", "Cuando estás estresado, ¿qué te ayuda más?", listOf("Música 🎧", "Caminar 🚶", "Comer algo 🍫")),
        Q("autos", "Autos", "¿Te gustan los autos?", listOf("¡Me encantan! 🚗", "Normal", "No mucho"))
    )

    val MOOD = Q("animo", "Ánimo", "¿Cómo te sientes hoy?", listOf("Bien 😄", "Más o menos 😐", "Mal 😔"))

    private const val PREFS = "conoce"
    private const val MAX_PER_DAY = 3

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun today(): String {
        val c = Calendar.getInstance()
        return "%d-%d".format(c.get(Calendar.YEAR), c.get(Calendar.DAY_OF_YEAR))
    }

    fun answer(c: Context, key: String): Int = prefs(c).getInt("q_$key", -1)
    fun text(c: Context, key: String): String = prefs(c).getString("t_$key", "") ?: ""
    private fun answered(c: Context, key: String) =
        prefs(c).contains("q_$key") || prefs(c).contains("t_$key")

    fun save(c: Context, key: String, idx: Int) {
        prefs(c).edit().putInt("q_$key", idx).apply()
    }

    /** Respuesta escrita ("" = la saltó; no se vuelve a preguntar). */
    fun saveText(c: Context, key: String, value: String) {
        prefs(c).edit().putString("t_$key", value.trim()).apply()
    }

    fun forget(c: Context) {
        prefs(c).edit().clear().apply()
    }

    fun pendingCount(c: Context) = QUESTIONS.count { q -> available(c, q) }

    private fun available(c: Context, q: Q): Boolean {
        if (answered(c, q.key)) return false
        val req = q.requires ?: return true
        return answer(c, req.first) in req.second
    }

    /** Siguiente pregunta pendiente (máx. 3 al día, salvo que [force]). Alterna de cerradas a abiertas. */
    fun nextQuestion(c: Context, force: Boolean = false): Q? {
        val p = prefs(c)
        val count = if (p.getString("ask_day", "") == today()) p.getInt("ask_count", 0) else 0
        if (!force && count >= MAX_PER_DAY) return null
        val pending = QUESTIONS.filter { available(c, it) }
        // Las de seguimiento primero (ej: el nombre de tu perro justo después)
        pending.firstOrNull { it.requires != null }?.let { return it }
        return pending.randomOrNull()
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

    /** Lo que responde la mascota al elegir una opción. */
    fun reply(key: String, idx: Int, n: String): String = when (key) {
        "bebida" -> listOf("¡Café! Te lo recordaré en las mañanas ☕", "¡Un tecito siempre cae bien! 🍵", "¡Anotado${n}! 📝")[idx.coerceIn(0, 2)]
        "comida_rapida" -> listOf("¡Pizza! 🍕 Mi favorita también", "¡Un completo italiano! 🌭", "¡Hamburguesa doble! 🍔")[idx.coerceIn(0, 2)]
        "mascota" -> listOf("¡Me encantan los perritos! 🐶", "¡Los gatitos son lo máximo! 🐱", "Entonces yo soy tu mascota 😄")[idx.coerceIn(0, 2)]
        "musica" -> listOf("¡A perrear! 🎶", "¡Rock and roll! 🤘", "¡Buen gusto${n}! 🎧")[idx.coerceIn(0, 2)]
        "cronotipo" -> if (idx == 0) "¡Madrugador! ☀️" else "¡Un búho nocturno! 🦉"
        "despertar" -> listOf("Te voy a despertar con cariño 😄☀️", "Poco a poco 😉", "¡Qué envidia! ☀️")[idx.coerceIn(0, 2)]
        "deporte" -> if (idx == 0) "¡Así me gusta! 💪" else "Bueno, caminar también cuenta 🚶"
        "agua" -> if (idx == 0) "¡Bien hidratado! 💧" else "Te voy a recordar tomar agua 💧"
        "estres" -> "Anotado. Cuando te vea mal te lo recordaré 💚"
        "lugar" -> if (idx == 0) "¡Arena y sol! 🏖️" else "¡Aire puro! 🏔️"
        "estacion" -> if (idx == 0) "¡Que viva el verano! ☀️" else "¡Frío y sopaipillas! ❄️"
        "antojo" -> if (idx == 0) "¡Yo también soy goloso! 🍫" else "¡Unas papitas! 🍟"
        "hijos" -> if (idx == 0) "¡Qué lindo! 👶 Mándales saludos" else "¡Anotado! 📝"
        "fin_semana" -> listOf("¡A carretear! 🎉", "¡Sillón y serie! 🛋️", "¡Activo todo el finde! 🏃")[idx.coerceIn(0, 2)]
        "autos" -> listOf("¡Somos dos! 🚗💨", "Anotado 🚗", "¡Ok, nada de autos entonces! 😄")[idx.coerceIn(0, 2)]
        "animo" -> listOf("¡Qué bueno${n}! 😄", "Ánimo${n}, el día recién empieza 💪", "Aquí estoy contigo${n} 💚 ¿Tomamos un respiro?")[idx.coerceIn(0, 2)]
        else -> "¡Gracias por contarme! 😊"
    }

    /** Lo que responde al escribirle algo. */
    fun replyText(key: String, value: String, n: String): String {
        if (value.isBlank()) return "¡Otro día me cuentas! 😉"
        return when (key) {
            "mascota_nombre" -> "¡$value! Qué lindo nombre 🐾"
            "amigo" -> "¡Saludos para $value! 👋"
            "trabajo" -> "¡Qué buena pega${n}! 💼"
            "hobby" -> "¡Me encanta! A ver cuándo lo hacemos juntos 😄"
            "viaje" -> "¡$value! Algún día iremos ✈️"
            "meta" -> "¡Tú puedes lograrlo${n}! 💪 Te lo voy a recordar"
            "color" -> "¡El $value es precioso! 🎨"
            "pelicula" -> "¡$value! Buena elección 🍿"
            else -> "¡Gracias por contarme${n}! 😊"
        }
    }

    /** Qué sugerir cuando está mal, según lo que le ayuda. */
    fun stressTip(c: Context): String? = when (answer(c, "estres")) {
        0 -> "¿Y si pones un poco de música? 🎧"
        1 -> "¿Salimos a caminar un rato? 🚶"
        2 -> "¿Algo rico para comer? 🍫"
        else -> null
    }

    /** Frases que usan lo que ya sabe. */
    fun personalLines(c: Context, n: String): List<String> {
        val out = mutableListOf<String>()
        val cal = Calendar.getInstance()
        val h = cal.get(Calendar.HOUR_OF_DAY)
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        when (answer(c, "bebida")) {
            0 -> if (h in 6..11) out += "¿Un cafecito${n}? ☕"
            1 -> if (h in 6..11 || h in 17..19) out += "¿Un tecito${n}? 🍵"
        }
        val petName = text(c, "mascota_nombre")
        when (answer(c, "mascota")) {
            0 -> out += if (petName.isNotBlank()) "¿Cómo está $petName? 🐶" else "¿Cómo está tu perrito? 🐶"
            1 -> out += if (petName.isNotBlank()) "Saluda a $petName de mi parte 🐱" else "Saluda a tu gatito de mi parte 🐱"
        }
        when (answer(c, "comida_rapida")) {
            0 -> out += "Se me antoja una pizza 🍕"
            1 -> out += "¿Unos completos hoy? 🌭"
            2 -> out += "Una hamburguesa no estaría mal 🍔"
        }
        when (answer(c, "musica")) {
            0 -> out += "¿Ponemos un reggaetón? 🎶"
            1 -> out += "¡Un rock para el ánimo! 🤘"
        }
        if (answer(c, "deporte") == 0 && h in 17..21) out += "¿Hiciste algo de deporte hoy${n}? ⚽"
        if (answer(c, "agua") in 1..2 && h in 10..20) out += "¿Tomaste agua${n}? 💧"
        when (answer(c, "lugar")) {
            0 -> out += "Me imagino en la playa... 🏖️"
            1 -> out += "¿Y si vamos al cerro? 🏔️"
        }
        when (answer(c, "antojo")) {
            0 -> out += "Se me antoja algo dulce 🍫"
            1 -> out += "Unas papitas no estarían mal 🍟"
        }
        if (answer(c, "hijos") == 0) out += "¿Cómo están los chicos? 👶"
        if (answer(c, "autos") == 0) out += "¡Qué ganas de dar una vuelta en auto! 🚗"
        if (dow == Calendar.FRIDAY || dow == Calendar.SATURDAY) when (answer(c, "fin_semana")) {
            0 -> out += "¡Llegó el finde! ¿Salimos? 🎉"
            1 -> out += "¡Finde de descanso! 🛋️"
            2 -> out += "¿Qué deporte toca este finde? 🏃"
        }
        text(c, "amigo").takeIf { it.isNotBlank() }?.let { out += "¿Hace cuánto no hablas con $it? 📱" }
        text(c, "pelicula").takeIf { it.isNotBlank() }?.let { out += "¿Vemos $it otra vez? 🍿" }
        text(c, "viaje").takeIf { it.isNotBlank() }?.let { out += "Algún día vamos a $it ✈️" }
        text(c, "meta").takeIf { it.isNotBlank() }?.let { out += "No olvides tu meta: $it 💪" }
        text(c, "hobby").takeIf { it.isNotBlank() }?.let { out += "¿Y si hoy sacas un rato para $it? 😊" }
        text(c, "color").takeIf { it.isNotBlank() }?.let { out += "Hoy vi algo $it y me acordé de ti 🎨" }
        if (text(c, "trabajo").isNotBlank() && h in 9..18 && dow in Calendar.MONDAY..Calendar.FRIDAY) {
            out += "¿Cómo va la pega${n}? 💼"
        }
        return out
    }

    /** Resumen legible de lo aprendido. */
    fun summary(c: Context): List<String> = QUESTIONS.mapNotNull { q ->
        if (q.isText) text(c, q.key).takeIf { it.isNotBlank() }?.let { "${q.label}: $it" }
        else answer(c, q.key).takeIf { it >= 0 }?.let { "${q.label}: ${q.options.getOrNull(it) ?: ""}" }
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
