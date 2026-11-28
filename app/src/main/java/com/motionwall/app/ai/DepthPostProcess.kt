package com.motionwall.app.ai

import android.graphics.Bitmap
import kotlin.math.max

/** Pure helpers that turn raw model output into an 8-bit map where 255 = nearest. */
object DepthPostProcess {

    /** Robust min/max normalisation (2nd..98th percentile) to 0..255. */
    fun normalize(values: FloatArray): ByteArray {
        require(values.isNotEmpty()) { "Empty depth output" }
        val sorted = values.copyOf()
        sorted.sort()
        val lo = sorted[((values.size - 1) * 0.02f).toInt()]
        val hi = sorted[((values.size - 1) * 0.98f).toInt()]
        val range = max(hi - lo, 1e-6f)
        return ByteArray(values.size) { i ->
            (((values[i] - lo) / range).coerceIn(0f, 1f) * 255f + 0.5f).toInt().toByte()
        }
    }

    /** Separable box blur; softens depth noise so the mesh does not tear. */
    fun boxBlur(src: ByteArray, w: Int, h: Int, r: Int): ByteArray {
        if (r <= 0) return src
        val tmp = IntArray(w * h)
        val out = ByteArray(w * h)
        val n = 2 * r + 1
        for (y in 0 until h) for (x in 0 until w) {
            var sum = 0
            for (k in -r..r) sum += src[y * w + (x + k).coerceIn(0, w - 1)].toInt() and 0xFF
            tmp[y * w + x] = sum / n
        }
        for (y in 0 until h) for (x in 0 until w) {
            var sum = 0
            for (k in -r..r) sum += tmp[(y + k).coerceIn(0, h - 1) * w + x]
            out[y * w + x] = (sum / n).toByte()
        }
        return out
    }

    fun toBitmap(gray: ByteArray, w: Int, h: Int): Bitmap {
        val px = IntArray(w * h) { i ->
            val g = gray[i].toInt() and 0xFF
            (0xFF shl 24) or (g shl 16) or (g shl 8) or g
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    fun toDepthBitmap(raw: FloatArray, w: Int, h: Int, targetW: Int, targetH: Int): Bitmap {
        val gray = boxBlur(normalize(raw), w, h, 2)
        val small = toBitmap(gray, w, h)
        if (w == targetW && h == targetH) return small
        val scaled = Bitmap.createScaledBitmap(small, targetW, targetH, true)
        if (scaled !== small) small.recycle()
        return scaled
    }
}
