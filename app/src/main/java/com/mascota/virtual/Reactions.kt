package com.mascota.virtual

import kotlin.random.Random

/** Lo que dice la mascota según la app que abres. Edita las frases a gusto. */
object Reactions {

    private val groups: List<Pair<Set<String>, List<String>>> = listOf(
        setOf("com.whatsapp", "com.whatsapp.w4b") to listOf(
            "¿A quién le escribes? 👀", "¡Salúdalos de mi parte! 👋", "No me dejes en visto 😅"
        ),
        setOf(
            "com.android.chrome", "org.mozilla.firefox", "com.sec.android.app.sbrowser",
            "com.opera.browser", "com.brave.browser", "com.microsoft.emmx",
            "com.google.android.googlequicksearchbox"
        ) to listOf("¿Qué buscamos hoy? 🔎", "¡Te acompaño a navegar! 🧭", "Busca algo bueno 😄"),
        setOf("com.instagram.android") to listOf("¡Un ratito no más! 📱", "¿Subimos historia? 📸"),
        setOf("com.facebook.katana", "com.facebook.lite") to listOf(
            "¿Buscando autos en Marketplace? 🚗", "¡A vender se ha dicho! 💪"
        ),
        setOf("com.google.android.youtube") to listOf("¿Vemos algo juntos? 🍿"),
        setOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill") to listOf("¡Uno más y a dormir! 😴"),
        setOf("com.google.android.apps.maps", "com.waze") to listOf("¡Buen viaje! 🚗", "Maneja con cuidado 🙏"),
        setOf("com.google.android.gm") to listOf("¿Correos nuevos? 📧"),
        setOf("com.android.camera", "com.sec.android.app.camera", "com.google.android.GoogleCamera")
            to listOf("¡Sácame una foto a mí! 📷")
    )

    private val generic = listOf("¡Hola! 👋", "Aquí estoy 😄", "¿Qué hacemos? 🤔")

    /** Devuelve una frase, o null si esta vez no reacciona. */
    fun forApp(pkg: String): String? {
        val match = groups.firstOrNull { pkg in it.first }
        return when {
            match != null -> match.second.random()
            Random.nextFloat() < 0.15f -> generic.random()   // otras apps: a veces
            else -> null
        }
    }
}

/** Frases de "vida propia", personalizadas con lo que sabe del dueño. */
object LifeLines {

    /** Perfil del dueño (lo carga la mascota al iniciar). */
    @Volatile
    var owner = OwnerProfile()

    /** Frases que salen de lo que la mascota aprendió (las actualiza el servicio). */
    @Volatile
    var learned: List<String> = emptyList()

    private fun hour() = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
    private fun n() = owner.comma()
    private fun food() = owner.food.trim()

    fun isNight(): Boolean = owner.isSleepTime()

    fun birthday() = listOf("¡Feliz cumpleaños${n()}! 🎂🎉", "¡Hoy es tu día${n()}! 🥳🎁").random()

    fun greeting(): String {
        if (owner.isBirthday() && Math.random() < 0.5) return birthday()
        return when (hour()) {
            in 5..11 -> listOf("¡Buenos días${n()}! ☀️", "¡Arriba${n()}, que hay que trabajar! 💪", "¿Ya tomaste desayuno${n()}? ☕").random()
            in 12..19 -> listOf("¡Buenas tardes${n()}! 😄", "¡Volviste${n()}! 🙌", "¿Cómo va el día${n()}? 🤔").random()
            in 20..22 -> listOf("¡Buenas noches${n()}! 🌙", "¿Cansado${n()}? Yo también 🥱").random()
            else -> listOf("¿Qué haces despierto${n()}? 🌙", "Ya es tarde${n()}... 😴").random()
        }
    }

    fun wake(): String = if (owner.isBirthday()) birthday()
        else listOf("¡Buenos días${n()}! ☀️ ¿Dormiste bien?", "¡A despertar${n()}! Hoy será un gran día 💪").random()

    fun bedtime() = listOf("${owner.callName().ifEmpty { "Oye" }}, ya es hora de dormir 😴🌙",
        "A la cama${n()}, mañana seguimos 🛏️").random()

    fun lunch(): String = if (food().isNotEmpty())
        listOf("¿Ya almorzaste${n()}? Se me antoja ${food()} 😋", "¡Hora de almorzar${n()}! ¿Hay ${food()}? 🍽️").random()
        else "¿Ya almorzaste${n()}? 🍽️"

    fun dinner(): String = if (food().isNotEmpty())
        "¿Qué hay de comer${n()}? ¿${food().replaceFirstChar { it.uppercase() }}? 😋"
        else "¿Qué vamos a cenar${n()}? 🍲"

    fun meds(): String = "💊 ¿Tomaste tus medicamentos${n()}?" +
        (if (owner.medsName.isNotBlank()) " (${owner.medsName.trim()})" else "")

    fun medsDone() = listOf("¡Bien hecho${n()}! 💪", "¡Así me gusta${n()}! 💚").random()

    fun charging() = listOf("¡Qué rico, comida! 🔌", "Ñam ñam, energía ⚡", "Gracias por cargarme${n()} 😋").random()

    fun lowBattery() = listOf("Tengo hambre${n()}... carga el celular 🪫", "Me estoy quedando sin energía 😵").random()

    fun chatter(): String {
        val base = mutableListOf(
            "¿Jugamos${n()}? 🎈", "Estoy aburrido 🥱", "Tócame 👉👈", "Me gusta pasear por aquí 🚶",
            "¿Me extrañaste${n()}? 😊", "Psst${n()}... aquí estoy 👀"
        )
        if (food().isNotEmpty()) base += "Tengo antojo de ${food()} 🤤"
        // Lo aprendido sale más seguido
        if (learned.isNotEmpty() && Math.random() < 0.5) return learned.random()
        return base.random()
    }

    fun tap() = listOf("¡Jiji! 😆", "¡Cosquillas! 🤭", "¡Otra vez! 🙌", "Te quiero${n()} 💚").random()

    fun night() = listOf("Es tarde, a dormir 😴", "Buenas noches${n()}... zzz 🌙").random()
}
