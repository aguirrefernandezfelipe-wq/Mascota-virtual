package com.mascota.virtual

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Rect
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import java.io.File
import java.io.FileOutputStream

/**
 * Modo "Mi foto": busca la cara en la foto (dentro del celular, sin internet),
 * la recorta en cuadrado y la guarda para usarla como cabeza de la mascota.
 * Si no encuentra cara (por ejemplo, foto de un perro), usa el centro de la foto.
 */
object FacePhoto {

    private const val FILE = "cara.png"

    private fun file(context: Context) = File(context.filesDir, FILE)

    fun load(context: Context): Bitmap? =
        file(context).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }

    /** done(ok, caraEncontrada) se llama en el hilo principal. */
    fun process(context: Context, uri: Uri, done: (Boolean, Boolean) -> Unit) {
        val bmp = try {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { dec, info, _ ->
                dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val big = maxOf(info.size.width, info.size.height)
                if (big > 1280) {
                    val f = 1280f / big
                    dec.setTargetSize((info.size.width * f).toInt(), (info.size.height * f).toInt())
                }
            }
        } catch (e: Exception) {
            done(false, false)
            return
        }

        val detector = FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
                .build()
        )
        detector.process(InputImage.fromBitmap(bmp, 0))
            .addOnSuccessListener { faces ->
                val face = faces.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() }
                save(context, bmp, face?.boundingBox)
                done(true, face != null)
            }
            .addOnFailureListener {
                save(context, bmp, null)
                done(true, false)
            }
    }

    private fun save(context: Context, bmp: Bitmap, box: Rect?) {
        val side: Int
        val cx: Int
        val cy: Int
        if (box != null) {
            side = (maxOf(box.width(), box.height()) * 1.6f).toInt()
            cx = box.centerX()
            cy = box.centerY() - (box.height() * 0.08f).toInt()
        } else {
            side = minOf(bmp.width, bmp.height)
            cx = bmp.width / 2
            cy = bmp.height / 2
        }
        val sd = minOf(side, bmp.width, bmp.height)
        val left = (cx - sd / 2).coerceIn(0, bmp.width - sd)
        val top = (cy - sd / 2).coerceIn(0, bmp.height - sd)
        val crop = Bitmap.createBitmap(bmp, left, top, sd, sd)
        val out = Bitmap.createScaledBitmap(crop, 512, 512, true)
        FileOutputStream(file(context)).use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
