package com.mascota.virtual

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import java.io.File
import java.io.FileOutputStream

/**
 * Modo "Mi cuerpo": recorta a la persona (o mascota) de una foto de cuerpo completo,
 * quitando el fondo dentro del celular (gratis, con Google Play Services),
 * y la guarda como imagen transparente para animarla.
 */
object BodyPhoto {

    private const val FILE = "cuerpo.png"

    private fun file(context: Context) = File(context.filesDir, FILE)

    fun load(context: Context): Bitmap? =
        file(context).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }

    /** done(ok, mensaje) se llama en el hilo principal. */
    fun process(context: Context, uri: Uri, done: (Boolean, String) -> Unit) {
        val bmp = try {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { dec, info, _ ->
                dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val big = maxOf(info.size.width, info.size.height)
                if (big > 1600) {
                    val f = 1600f / big
                    dec.setTargetSize((info.size.width * f).toInt(), (info.size.height * f).toInt())
                }
            }
        } catch (e: Exception) {
            done(false, "No pude abrir esa foto")
            return
        }

        val segmenter = SubjectSegmentation.getClient(
            SubjectSegmenterOptions.Builder().enableForegroundBitmap().build()
        )
        segmenter.process(InputImage.fromBitmap(bmp, 0))
            .addOnSuccessListener { result ->
                val fg = result.foregroundBitmap
                if (fg == null) {
                    done(false, "No encontré a nadie en la foto. Prueba con otra.")
                } else {
                    save(context, fg)
                    done(true, "¡Listo! Ya eres tu mascota 😄")
                }
            }
            .addOnFailureListener {
                done(false, "Se está descargando la herramienta. Espera un minuto e intenta de nuevo.")
            }
    }

    /** Recorta los bordes transparentes y achica a un tamaño cómodo. */
    private fun save(context: Context, fg: Bitmap) {
        val w = fg.width
        val h = fg.height
        val px = IntArray(w * h)
        fg.getPixels(px, 0, w, 0, 0, w, h)
        var minX = w; var minY = h; var maxX = -1; var maxY = -1
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                if ((px[row + x] ushr 24) > 16) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        if (maxX < minX || maxY < minY) return
        val crop = Bitmap.createBitmap(fg, minX, minY, maxX - minX + 1, maxY - minY + 1)
        val scale = minOf(1f, 640f / crop.height)
        val out = if (scale < 1f) {
            Bitmap.createScaledBitmap(crop, (crop.width * scale).toInt().coerceAtLeast(1), 640, true)
        } else crop
        FileOutputStream(file(context)).use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
