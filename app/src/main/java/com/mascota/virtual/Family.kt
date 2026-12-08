package com.mascota.virtual

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom

/**
 * Modo familia: el celular del niño avisa al del padre/madre (sin bloquear nada).
 * Los mensajes viajan por ntfy.sh en un canal privado identificado por un código secreto.
 */
object Family {

    const val SOLO = 0
    const val NINO = 1
    const val PADRE = 2

    private const val PREFS = "familia"
    private const val SERVER = "https://ntfy.sh"
    private const val ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"

    /** Apps que vienen marcadas por defecto como "no aptas" (el padre puede cambiarlas). */
    val DEFAULT_BLOCKED = setOf(
        "com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.instagram.android",
        "com.facebook.katana", "com.facebook.lite", "com.snapchat.android", "org.telegram.messenger",
        "com.twitter.android", "com.discord", "com.omegle.android", "com.tinder"
    )

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun mode(c: Context) = prefs(c).getInt("mode", SOLO)
    fun setMode(c: Context, m: Int) = prefs(c).edit().putInt("mode", m).apply()
    fun isChild(c: Context) = mode(c) == NINO && code(c).isNotEmpty()
    fun isParent(c: Context) = mode(c) == PADRE && code(c).isNotEmpty()

    fun code(c: Context) = prefs(c).getString("code", "") ?: ""
    fun setCode(c: Context, code: String) = prefs(c).edit().putString("code", normalize(code)).apply()
    fun childName(c: Context) = prefs(c).getString("child", "") ?: ""
    fun setChildName(c: Context, n: String) = prefs(c).edit().putString("child", n.trim()).apply()
    fun pin(c: Context) = prefs(c).getString("pin", "") ?: ""
    fun setPin(c: Context, p: String) = prefs(c).edit().putString("pin", p).apply()

    fun blocked(c: Context): Set<String> =
        prefs(c).getStringSet("blocked", null) ?: DEFAULT_BLOCKED

    fun setBlocked(c: Context, set: Set<String>) = prefs(c).edit().putStringSet("blocked", set).apply()

    fun unlink(c: Context) = prefs(c).edit().remove("code").remove("lastAlertId").remove("lastMsgId").apply()

    fun newCode(): String {
        val r = SecureRandom()
        return (1..12).map { ALPHABET[r.nextInt(ALPHABET.length)] }.joinToString("")
    }

    fun normalize(code: String) = code.uppercase().filter { it in ALPHABET }

    fun pretty(code: String) = code.chunked(4).joinToString("-")

    /** Canal hijo -> padre (alertas) y padre -> hijo (mensajes). */
    fun alertsTopic(code: String) = "mascota-$code"
    fun messagesTopic(code: String) = "mascota-$code-P"

    // ---------- Red (llamar fuera del hilo principal) ----------

    fun publish(topic: String, title: String, message: String, tags: List<String> = emptyList()): Boolean =
        runCatching {
            val body = JSONObject().apply {
                put("topic", topic)
                put("title", title)
                put("message", message)
                if (tags.isNotEmpty()) put("tags", JSONArray(tags))
                put("priority", 4)
            }.toString().toByteArray(Charsets.UTF_8)
            val conn = URL(SERVER).openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.connectTimeout = 10_000
            conn.readTimeout = 10_000
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            conn.outputStream.use { it.write(body) }
            val ok = conn.responseCode in 200..299
            conn.disconnect()
            ok
        }.getOrDefault(false)

    data class Msg(val id: String, val time: Long, val title: String, val message: String)

    /** Mensajes nuevos desde [since] (id de mensaje, o p.ej. "1h"). */
    fun poll(topic: String, since: String): List<Msg> = runCatching {
        val conn = URL("$SERVER/$topic/json?poll=1&since=$since").openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 15_000
        val out = conn.inputStream.bufferedReader().readLines().mapNotNull { parse(it) }
        conn.disconnect()
        out
    }.getOrDefault(emptyList())

    fun parse(line: String): Msg? = runCatching {
        val o = JSONObject(line)
        if (o.optString("event") != "message") return null
        Msg(o.getString("id"), o.optLong("time"), o.optString("title"), o.optString("message"))
    }.getOrNull()

    // ---------- Lado del niño ----------

    /** Avisa al padre (en segundo plano). */
    fun alertParent(c: Context, title: String, message: String, tags: List<String> = listOf("warning")) {
        val code = code(c)
        if (mode(c) != NINO || code.isEmpty()) return
        Thread { publish(alertsTopic(code), title, message, tags) }.start()
    }

    fun lastMsgId(c: Context) = prefs(c).getString("lastMsgId", "") ?: ""
    fun setLastMsgId(c: Context, id: String) = prefs(c).edit().putString("lastMsgId", id).apply()

    // ---------- Lado del padre: historial ----------

    fun lastAlertId(c: Context) = prefs(c).getString("lastAlertId", "") ?: ""
    fun setLastAlertId(c: Context, id: String) = prefs(c).edit().putString("lastAlertId", id).apply()

    fun history(c: Context): List<Msg> {
        val arr = runCatching { JSONArray(prefs(c).getString("history", "[]")) }.getOrElse { JSONArray() }
        return (0 until arr.length()).mapNotNull { i ->
            runCatching {
                val o = arr.getJSONObject(i)
                Msg(o.getString("id"), o.getLong("time"), o.getString("title"), o.getString("message"))
            }.getOrNull()
        }
    }

    fun addHistory(c: Context, m: Msg) {
        val list = (listOf(m) + history(c)).distinctBy { it.id }.take(60)
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().put("id", it.id).put("time", it.time).put("title", it.title).put("message", it.message))
        }
        prefs(c).edit().putString("history", arr.toString()).apply()
    }

    fun clearHistory(c: Context) = prefs(c).edit().remove("history").apply()
}
