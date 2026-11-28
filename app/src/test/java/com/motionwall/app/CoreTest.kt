package com.motionwall.app

import com.motionwall.app.ai.DepthPostProcess
import com.motionwall.app.util.computeCrop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreTest {
    @Test
    fun normalizeIsMonotonicAndSpansRange() {
        val v = FloatArray(1000) { it / 999f * 10f }
        val b = DepthPostProcess.normalize(v)
        assertEquals(0, b[0].toInt() and 0xFF)
        assertEquals(255, b[999].toInt() and 0xFF)
        for (i in 1 until b.size) assertTrue((b[i].toInt() and 0xFF) >= (b[i - 1].toInt() and 0xFF))
    }

    @Test
    fun cropFullViewportCoversWholeImage() {
        val r = computeCrop(1000, 2000, 500, 1000, 1f, 0f, 0f)
        assertEquals(0, r.x); assertEquals(0, r.y)
        assertEquals(1000, r.w); assertEquals(2000, r.h)
    }

    @Test
    fun cropZoomedStaysInsideImage() {
        val r = computeCrop(1000, 2000, 500, 1000, 2f, 100f, -100f)
        assertTrue(r.x >= 0 && r.y >= 0 && r.x + r.w <= 1000 && r.y + r.h <= 2000)
        assertEquals(500, r.w)
    }
}
