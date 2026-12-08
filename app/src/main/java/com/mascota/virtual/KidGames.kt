package com.mascota.virtual

import android.content.Context
import kotlin.random.Random

/** Mini juegos para niños: la mascota pregunta y premia con estrellas. */
object KidGames {

    data class Round(val question: String, val options: List<String>, val correct: Int)

    private val animals = listOf(
        "🐶" to "Perro", "🐱" to "Gato", "🐮" to "Vaca", "🐷" to "Chancho", "🐸" to "Rana",
        "🦁" to "León", "🐵" to "Mono", "🐔" to "Gallina", "🐴" to "Caballo", "🐘" to "Elefante",
        "🐧" to "Pingüino", "🐢" to "Tortuga"
    )
    private val sounds = listOf(
        "muuu" to "Vaca", "guau" to "Perro", "miau" to "Gato", "oinc" to "Chancho",
        "croac" to "Rana", "kikirikí" to "Gallo", "beee" to "Oveja", "cuac" to "Pato"
    )
    private val facts = listOf(
        Round("¿De qué color es el cielo en un día soleado? ☀️", listOf("Azul", "Verde", "Rojo"), 0),
        Round("¿Cuántas patas tiene una araña? 🕷️", listOf("6", "8", "4"), 1),
        Round("¿Qué fruta es amarilla y alargada? 🍌", listOf("Plátano", "Frutilla", "Uva"), 0),
        Round("¿Cuántos días tiene una semana? 📅", listOf("5", "7", "10"), 1),
        Round("¿Qué planeta es nuestra casa? 🌍", listOf("Marte", "Tierra", "Luna"), 1),
        Round("¿Con qué nos lavamos los dientes? 🦷", listOf("Peineta", "Cepillo", "Cuchara"), 1)
    )

    private fun <T> withAnswer(correct: T, wrong: List<T>): Pair<List<T>, Int> {
        val opts = (listOf(correct) + wrong.shuffled().take(2)).shuffled()
        return opts to opts.indexOf(correct)
    }

    fun random(): Round = when (Random.nextInt(4)) {
        0 -> { // Sumas y restas
            val a = Random.nextInt(1, 10)
            val b = Random.nextInt(1, 10)
            val plus = Random.nextBoolean() || a < b
            val ans = if (plus) a + b else a - b
            val wrong = listOf(ans + 1, ans - 1, ans + 2, ans + 3).filter { it >= 0 && it != ans }
            val (o, i) = withAnswer(ans, wrong)
            Round("¿Cuánto es $a ${if (plus) "+" else "-"} $b? 🧮", o.map { it.toString() }, i)
        }
        1 -> {
            val (emo, name) = animals.random()
            val (o, i) = withAnswer(name, animals.map { it.second }.filter { it != name })
            Round("¿Qué animal es este? $emo", o, i)
        }
        2 -> {
            val (snd, name) = sounds.random()
            val (o, i) = withAnswer(name, sounds.map { it.second }.filter { it != name })
            Round("¿Qué animal hace \"$snd\"? 🔊", o, i)
        }
        else -> facts.random().let { r ->
            val order = r.options.indices.shuffled()
            Round(r.question, order.map { r.options[it] }, order.indexOf(r.correct))
        }
    }

    private fun prefs(c: Context) = c.getSharedPreferences("juegos", Context.MODE_PRIVATE)
    fun stars(c: Context) = prefs(c).getInt("stars", 0)
    fun addStar(c: Context): Int = (stars(c) + 1).also { prefs(c).edit().putInt("stars", it).apply() }
}
