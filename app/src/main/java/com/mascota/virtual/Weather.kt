package com.mascota.virtual

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.roundToInt

/**
 * Clima con Open-Meteo (gratis para uso no comercial, sin clave).
 * Datos: Open-Meteo.com, licencia CC BY 4.0.
 */
object Weather {

    data class Day(val code: Int, val max: Int, val min: Int, val rain: Int)
    data class Forecast(val temp: Int, val code: Int, val today: Day, val tomorrow: Day, val at: Long)

    private const val PREFS = "clima"

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun city(c: Context): String = prefs(c).getString("city", "") ?: ""
    fun hasCity(c: Context) = prefs(c).contains("lat")

    private fun get(url: String): String? = runCatching {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 8000
        conn.readTimeout = 8000
        conn.inputStream.bufferedReader().use { it.readText() }.also { conn.disconnect() }
    }.getOrNull()

    /** Busca la ciudad y guarda sus coordenadas. done(ok, mensaje) en el hilo principal. */
    fun setCity(c: Context, name: String, done: (Boolean, String) -> Unit) {
        val main = Handler(Looper.getMainLooper())
        Thread {
            val q = URLEncoder.encode(name.trim(), "UTF-8")
            val body = get("https://geocoding-api.open-meteo.com/v1/search?name=$q&count=1&language=es&format=json")
            val r = runCatching { JSONObject(body!!).getJSONArray("results").getJSONObject(0) }.getOrNull()
            if (r == null) {
                main.post { done(false, "No encontré \"$name\". Prueba con otra forma de escribirla.") }
                return@Thread
            }
            val label = listOfNotNull(r.optString("name"), r.optString("admin1").takeIf { it.isNotBlank() })
                .joinToString(", ")
            prefs(c).edit()
                .putString("city", label)
                .putFloat("lat", r.getDouble("latitude").toFloat())
                .putFloat("lon", r.getDouble("longitude").toFloat())
                .remove("cache")
                .apply()
            fetch(c)
            main.post { done(true, "Clima activado para $label 🌦️") }
        }.start()
    }

    /** Descarga el pronóstico (llamar fuera del hilo principal). */
    fun fetch(c: Context): Forecast? {
        val p = prefs(c)
        if (!p.contains("lat")) return null
        val lat = p.getFloat("lat", 0f)
        val lon = p.getFloat("lon", 0f)
        val body = get(
            "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                "&current=temperature_2m,weather_code" +
                "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max" +
                "&timezone=auto&forecast_days=2"
        ) ?: return cached(c)
        p.edit().putString("cache", body).putLong("cacheAt", System.currentTimeMillis()).apply()
        return parse(body, System.currentTimeMillis())
    }

    fun cached(c: Context): Forecast? {
        val p = prefs(c)
        val body = p.getString("cache", null) ?: return null
        return parse(body, p.getLong("cacheAt", 0))
    }

    private fun parse(body: String, at: Long): Forecast? = runCatching {
        val o = JSONObject(body)
        val cur = o.getJSONObject("current")
        val d = o.getJSONObject("daily")
        fun day(i: Int) = Day(
            d.getJSONArray("weather_code").getInt(i),
            d.getJSONArray("temperature_2m_max").getDouble(i).roundToInt(),
            d.getJSONArray("temperature_2m_min").getDouble(i).roundToInt(),
            d.getJSONArray("precipitation_probability_max").optInt(i, 0)
        )
        Forecast(cur.getDouble("temperature_2m").roundToInt(), cur.getInt("weather_code"), day(0), day(1), at)
    }.getOrNull()

    fun describe(code: Int): Pair<String, String> = when (code) {
        0 -> "Despejado" to "☀️"
        1, 2 -> "Parcial nublado" to "🌤️"
        3 -> "Nublado" to "☁️"
        45, 48 -> "Neblina" to "🌫️"
        in 51..57 -> "Llovizna" to "🌦️"
        in 61..67 -> "Lluvia" to "🌧️"
        in 71..77 -> "Nieve" to "❄️"
        in 80..82 -> "Chubascos" to "🌦️"
        in 95..99 -> "Tormenta" to "⛈️"
        else -> "Variable" to "🌡️"
    }

    private fun rainy(d: Day) = d.rain >= 50 || d.code in 61..67 || d.code in 80..82 || d.code in 95..99

    /** Al despertar: cómo estará hoy. */
    fun morningLine(f: Forecast, n: String): String {
        val (txt, emo) = describe(f.today.code)
        val tip = when {
            rainy(f.today) -> " ☔ Lleva paraguas y maneja con cuidado"
            f.today.max >= 30 -> " 🥵 Toma harta agua"
            f.today.min <= 5 -> " 🧥 Abrígate"
            else -> ""
        }
        return "Hoy$n: $emo $txt, ${f.today.max}° / ${f.today.min}°.$tip"
    }

    /** En la tarde: solo si mañana viene algo importante. */
    fun eveningLine(f: Forecast, n: String): String? = when {
        rainy(f.tomorrow) -> "Recuerda$n: mañana hay pronóstico de lluvia (${f.tomorrow.rain}%) ☔"
        f.tomorrow.max >= 30 -> "Mañana hará calor$n (${f.tomorrow.max}°) 🥵 ¡Prepárate!"
        f.tomorrow.min <= 3 -> "Mañana amanece helado$n (${f.tomorrow.min}°) 🥶 Abrígate"
        else -> null
    }
}
