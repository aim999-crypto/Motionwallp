package com.motionwall.app.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import kotlin.math.sin

/** Original, procedurally drawn scene (no third-party artwork) so the app can be tried without a photo. */
object SampleScene {
    fun create(w: Int = 1080, h: Int = 1920): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, 0f, h * 0.7f,
            intArrayOf(0xFF12062E.toInt(), 0xFF5B2BB5.toInt(), 0xFFFF7A9A.toInt()), null, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        p.shader = RadialGradient(w * 0.5f, h * 0.42f, w * 0.35f,
            intArrayOf(0xFFFFF1C9.toInt(), 0x55FFB86B, Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
        c.drawCircle(w * 0.5f, h * 0.42f, w * 0.35f, p)
        p.shader = null
        val layers = listOf(
            Triple(0.52f, 0xFF3A1A78.toInt(), 0.09f),
            Triple(0.62f, 0xFF28104F.toInt(), 0.12f),
            Triple(0.74f, 0xFF160A2E.toInt(), 0.15f),
            Triple(0.88f, 0xFF07040F.toInt(), 0.10f)
        )
        layers.forEachIndexed { i, (base, color, amp) ->
            val path = Path()
            path.moveTo(0f, h.toFloat())
            var x = 0f
            while (x <= w) {
                val y = h * base - h * amp * (0.5f + 0.5f * sin(x / w * (3f + i * 1.7f) * 3.14159f + i * 1.3f))
                path.lineTo(x, y)
                x += 12f
            }
            path.lineTo(w.toFloat(), h.toFloat())
            path.close()
            p.color = color
            c.drawPath(path, p)
        }
        p.color = 0xFF07040F.toInt()
        for (i in 0 until 7) {
            val cx = w * (0.08f + i * 0.14f)
            val top = h * (0.80f - 0.05f * ((i * 37) % 5) / 4f)
            val tree = Path()
            tree.moveTo(cx, top)
            tree.lineTo(cx - 55f, h * 0.93f)
            tree.lineTo(cx + 55f, h * 0.93f)
            tree.close()
            c.drawPath(tree, p)
        }
        return bmp
    }
}
