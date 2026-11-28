package com.motionwall.app.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class CropRect(val x: Int, val y: Int, val w: Int, val h: Int)

/** Pure geometry: which part of the source bitmap is visible in the crop viewport. */
fun computeCrop(bw: Int, bh: Int, vw: Int, vh: Int, zoom: Float, ox: Float, oy: Float): CropRect {
    val s = max(vw / bw.toFloat(), vh / bh.toFloat()) * zoom
    val cw = min(vw / s, bw.toFloat())
    val ch = min(vh / s, bh.toFloat())
    val left = (bw / 2f + (-vw / 2f - ox) / s).coerceIn(0f, bw - cw)
    val top = (bh / 2f + (-vh / 2f - oy) / s).coerceIn(0f, bh - ch)
    val x = left.roundToInt().coerceIn(0, bw - 1)
    val y = top.roundToInt().coerceIn(0, bh - 1)
    return CropRect(x, y, min(cw.roundToInt().coerceAtLeast(1), bw - x), min(ch.roundToInt().coerceAtLeast(1), bh - y))
}

object BitmapUtils {
    fun decodeUri(ctx: Context, uri: Uri, maxSide: Int): Bitmap {
        val cr = ctx.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            ?: throw IOException("Cannot open the selected image")
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException("Unsupported image format")
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / sample > maxSide * 2) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            ?: throw IOException("Could not decode the image")
        val rotation = try {
            cr.openInputStream(uri)?.use { exifRotation(ExifInterface(it)) } ?: 0
        } catch (e: Exception) { 0 }
        return limit(rotate(raw, rotation), maxSide)
    }

    private fun exifRotation(exif: ExifInterface): Int =
        when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }

    private fun rotate(bmp: Bitmap, degrees: Int): Bitmap {
        if (degrees == 0) return bmp
        val m = Matrix().apply { postRotate(degrees.toFloat()) }
        return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
    }

    /** Scales down so the longest side is <= maxSide. Never recycles the input. */
    fun limit(bmp: Bitmap, maxSide: Int): Bitmap {
        val longest = max(bmp.width, bmp.height)
        if (longest <= maxSide) return bmp
        val s = maxSide / longest.toFloat()
        return Bitmap.createScaledBitmap(bmp, (bmp.width * s).roundToInt().coerceAtLeast(1),
            (bmp.height * s).roundToInt().coerceAtLeast(1), true)
    }

    fun decodeFile(file: File): Bitmap {
        val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
        return BitmapFactory.decodeFile(file.absolutePath, opts) ?: throw IOException("Cannot read ${file.name}")
    }

    fun decodeThumb(file: File, maxSide: Int): Bitmap? {
        val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, b)
        if (b.outWidth <= 0) return null
        var s = 1
        while (max(b.outWidth, b.outHeight) / (s * 2) >= maxSide) s *= 2
        return BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = s })
    }

    fun savePng(bmp: Bitmap, file: File) {
        file.parentFile?.mkdirs()
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    fun saveJpeg(bmp: Bitmap, file: File, quality: Int) {
        file.parentFile?.mkdirs()
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, quality, it) }
    }

    fun jpegBytes(bmp: Bitmap, quality: Int = 90): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, quality, out)
        return out.toByteArray()
    }

    fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
