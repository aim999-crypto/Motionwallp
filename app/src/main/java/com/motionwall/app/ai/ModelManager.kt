package com.motionwall.app.ai

import android.content.Context
import com.motionwall.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Makes the ONNX model available at filesDir/models. Sources, in order:
 *  1. a copy bundled in the APK assets (put there by the CI workflow),
 *  2. an HTTPS download from BuildConfig.MODEL_URL - only if a pinned SHA-256 is configured.
 * A download without a pinned hash is refused on purpose.
 */
class ModelManager(context: Context) {
    private val ctx = context.applicationContext
    val modelFile = File(ctx.filesDir, "models/depth_anything_v2_small.onnx")

    fun isInstalled(): Boolean = modelFile.exists() && modelFile.length() > 1_000_000L

    fun hasBundledAsset(): Boolean = try {
        ctx.assets.open(ASSET).close(); true
    } catch (e: IOException) { false }

    suspend fun install(onProgress: (Float, String) -> Unit) = withContext(Dispatchers.IO) {
        if (isInstalled()) return@withContext
        modelFile.parentFile?.mkdirs()
        val tmp = File(modelFile.parentFile, "model.tmp")
        try {
            var actual = ""
            if (hasBundledAsset()) {
                val total = try { ctx.assets.openFd(ASSET).use { it.length } } catch (e: Exception) { -1L }
                actual = ctx.assets.open(ASSET).use { copyVerified(it, tmp, total) { p -> onProgress(p, "Unpacking AI model") } }
            } else {
                check(BuildConfig.MODEL_URL.startsWith("https://")) { "Model URL must use HTTPS" }
                check(BuildConfig.MODEL_SHA256.isNotBlank()) {
                    "This build has no bundled model and no pinned SHA-256, so the download was refused. " +
                        "Rebuild with the CI workflow (bundle_model = true) or set MODEL_SHA256."
                }
                val conn = URL(BuildConfig.MODEL_URL).openConnection() as HttpURLConnection
                conn.connectTimeout = 20_000
                conn.readTimeout = 60_000
                try {
                    if (conn.responseCode != 200) throw IOException("Model server returned HTTP ${conn.responseCode}")
                    actual = conn.inputStream.use {
                        copyVerified(it, tmp, conn.contentLengthLong) { p -> onProgress(p, "Downloading AI model") }
                    }
                } finally { conn.disconnect() }
            }
            val expected = BuildConfig.MODEL_SHA256
            if (expected.isNotBlank() && !expected.equals(actual, ignoreCase = true)) {
                throw SecurityException("AI model checksum mismatch - file rejected")
            }
            if (!tmp.renameTo(modelFile)) throw IOException("Could not store the AI model")
        } catch (t: Throwable) {
            tmp.delete()
            throw t
        }
    }

    private fun copyVerified(input: InputStream, out: File, total: Long, report: (Float) -> Unit): String {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(1 shl 16)
        var done = 0L
        out.outputStream().use { o ->
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
                o.write(buf, 0, n)
                done += n
                if (total > 0) report((done.toFloat() / total).coerceIn(0f, 1f))
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        const val ASSET = "model/depth_anything_v2_small.onnx"
    }
}
