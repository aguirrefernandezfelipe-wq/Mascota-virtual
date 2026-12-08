package com.mascota.virtual

import android.content.Context
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable

/**
 * Carga animaciones .webp (con fondo transparente) desde assets/pet/.
 * Nombres por estado (se pueden tener varias: idle1.webp, idle2.webp...):
 *   idle*  -> quieto / gestos (saludar, hablar, pulgar arriba)
 *   walk*  -> caminando
 *   happy* -> al tocarlo
 *   sleep* -> durmiendo
 *   drag*  -> mientras lo arrastras
 * Si no hay archivos, la app usa la mascota dibujada por código.
 */
class PetSprites(private val context: Context) {

    private val files: Map<String, List<String>> =
        (context.assets.list("pet") ?: emptyArray())
            .filter { it.endsWith(".webp") }
            .groupBy { name -> PREFIXES.firstOrNull { name.startsWith(it) } ?: "other" }

    val available: Boolean get() = files["idle"]?.isNotEmpty() == true

    fun pick(state: String): Drawable? {
        val list = files[state]?.takeIf { it.isNotEmpty() }
            ?: files[FALLBACK[state] ?: "idle"]?.takeIf { it.isNotEmpty() }
            ?: files["idle"]
            ?: return null
        val name = list.random()
        return runCatching {
            val d = ImageDecoder.decodeDrawable(
                ImageDecoder.createSource(context.assets, "pet/$name")
            )
            if (d is AnimatedImageDrawable) {
                d.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                d.start()
            }
            d
        }.getOrNull()
    }

    companion object {
        private val PREFIXES = listOf("idle", "walk", "happy", "sleep", "drag", "dance")
        private val FALLBACK = mapOf("dance" to "happy", "drag" to "happy", "happy" to "idle", "walk" to "idle", "sleep" to "idle")
    }
}
