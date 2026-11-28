package com.motionwall.app.ai

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.graphics.Bitmap
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min

/**
 * Runs Depth Anything V2 Small (ONNX) on-device with ONNX Runtime Mobile.
 * Input : float32 NCHW [1,3,518,518], ImageNet-normalised RGB.
 * Output: float32 relative inverse depth (larger = nearer), [1,H,W] or [H,W].
 * The input name is read from the model; the output shape is validated at runtime.
 */
class DepthEstimator(modelFile: File, preferNnapi: Boolean) : AutoCloseable {
    var usedNnapi: Boolean = false
        private set
    private val env: OrtEnvironment = OrtEnvironment.getEnvironment()
    private val session: OrtSession = createSession(modelFile, preferNnapi)
    private val inputName: String = session.inputNames.first()

    private fun createSession(file: File, nnapi: Boolean): OrtSession {
        if (nnapi) {
            try {
                val o = OrtSession.SessionOptions()
                o.addNnapi()
                val s = env.createSession(file.absolutePath, o)
                usedNnapi = true
                return s
            } catch (t: Throwable) {
                // NNAPI unsupported for this model/device: fall back to CPU below.
            }
        }
        val o = OrtSession.SessionOptions()
        o.setIntraOpNumThreads(min(4, Runtime.getRuntime().availableProcessors()))
        o.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
        return env.createSession(file.absolutePath, o)
    }

    fun estimate(bitmap: Bitmap, onProgress: (Float) -> Unit): Bitmap {
        val s = SIZE
        onProgress(0.02f)
        val scaled = Bitmap.createScaledBitmap(bitmap, s, s, true)
        val px = IntArray(s * s)
        scaled.getPixels(px, 0, s, 0, 0, s, s)
        if (scaled !== bitmap) scaled.recycle()

        val plane = s * s
        val buf = ByteBuffer.allocateDirect(3 * plane * 4).order(ByteOrder.nativeOrder())
        val fb = buf.asFloatBuffer()
        for (i in 0 until plane) {
            val p = px[i]
            fb.put(i, (((p shr 16) and 255) / 255f - MEAN[0]) / STD[0])
            fb.put(plane + i, (((p shr 8) and 255) / 255f - MEAN[1]) / STD[1])
            fb.put(2 * plane + i, ((p and 255) / 255f - MEAN[2]) / STD[2])
        }
        onProgress(0.12f)

        var raw = FloatArray(0)
        var outW = 0
        var outH = 0
        OnnxTensor.createTensor(env, fb, longArrayOf(1, 3, s.toLong(), s.toLong())).use { input ->
            session.run(mapOf(inputName to input)).use { result ->
                val out = result.get(0) as OnnxTensor
                val shape = out.info.shape
                if (shape.size < 2) throw IllegalStateException("Unexpected model output shape ${shape.contentToString()}")
                outH = shape[shape.size - 2].toInt()
                outW = shape[shape.size - 1].toInt()
                val f = out.floatBuffer
                raw = FloatArray(f.remaining())
                f.get(raw)
            }
        }
        if (raw.size != outW * outH) {
            throw IllegalStateException("Unexpected model output: ${raw.size} values for ${outW}x$outH")
        }
        onProgress(0.9f)
        val result = DepthPostProcess.toDepthBitmap(raw, outW, outH, bitmap.width, bitmap.height)
        onProgress(1f)
        return result
    }

    override fun close() {
        try { session.close() } catch (_: Throwable) {}
    }

    companion object {
        const val SIZE = 518
        private val MEAN = floatArrayOf(0.485f, 0.456f, 0.406f)
        private val STD = floatArrayOf(0.229f, 0.224f, 0.225f)
    }
}
