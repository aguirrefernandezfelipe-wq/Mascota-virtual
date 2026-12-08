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

/** Frases de "vida propia": hora del día, batería, aburrimiento, cariño. */
object LifeLines {

    private fun hour() = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)

    fun isNight(): Boolean = hour() >= 23 || hour() < 6

    fun greeting(): String = when (hour()) {
        in 6..11 -> listOf("¡Buenos días! ☀️", "¡Arriba, que hay que trabajar! 💪", "¿Ya tomaste desayuno? ☕").random()
        in 12..19 -> listOf("¡Buenas tardes! 😄", "¡Volviste! 🙌", "¿Cómo va el día? 🤔").random()
        in 20..22 -> listOf("¡Buenas noches! 🌙", "¿Cansado? Yo también 🥱").random()
        else -> listOf("¿Qué haces despierto? 🌙", "Ya es tarde... 😴").random()
    }

    fun charging() = listOf("¡Qué rico, comida! 🔌", "Ñam ñam, energía ⚡", "Gracias por cargarme 😋").random()

    fun lowBattery() = listOf("Tengo hambre... carga el celular 🪫", "Me estoy quedando sin energía 😵").random()

    fun chatter() = listOf(
        "¿Jugamos? 🎈", "Estoy aburrido 🥱", "Tócame 👉👈", "Me gusta pasear por aquí 🚶",
        "¿Me extrañaste? 😊", "Psst... aquí estoy 👀"
    ).random()

    fun tap() = listOf("¡Jiji! 😆", "¡Cosquillas! 🤭", "¡Otra vez! 🙌", "Te quiero 💚").random()

    fun night() = listOf("Es tarde, a dormir 😴", "Buenas noches... zzz 🌙").random()
}
