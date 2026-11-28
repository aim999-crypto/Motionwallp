package com.motionwall.app.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.motionwall.app.util.BitmapUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Returns a grayscale map the same size as the photo; 255 = nearest. */
interface DepthProvider {
    suspend fun estimate(photo: Bitmap, onProgress: (Float, String) -> Unit): Bitmap
}

class LocalDepthProvider(private val models: ModelManager, private val preferNnapi: Boolean) : DepthProvider {
    override suspend fun estimate(photo: Bitmap, onProgress: (Float, String) -> Unit): Bitmap =
        withContext(Dispatchers.Default) {
            if (!models.isInstalled()) {
                models.install { p, label -> onProgress(p * 0.4f, label) }
            }
            onProgress(0.4f, "Loading AI model")
            DepthEstimator(models.modelFile, preferNnapi).use { est ->
                est.estimate(photo) { p -> onProgress(0.4f + 0.6f * p, "Estimating depth") }
            }
        }
}

/**
 * Optional remote provider. Protocol: POST image/jpeg to the HTTPS endpoint, response body is an
 * image (PNG/JPEG) whose brightness is relative nearness. Disabled unless the user configures an
 * endpoint in Settings. No endpoint or secret is built into the app.
 */
class HttpDepthProvider(private val endpoint: String, private val token: String) : DepthProvider {
    override suspend fun estimate(photo: Bitmap, onProgress: (Float, String) -> Unit): Bitmap =
        withContext(Dispatchers.IO) {
            require(endpoint.startsWith("https://")) { "Online endpoint must use HTTPS" }
            val jpeg = BitmapUtils.jpegBytes(photo, 90)
            var lastError: Exception? = null
            for (attempt in 1..3) {
                try {
                    onProgress(0.1f * attempt, "Online depth inference (try $attempt/3)")
                    val conn = URL(endpoint).openConnection() as HttpURLConnection
                    try {
                        conn.requestMethod = "POST"
                        conn.doOutput = true
                        conn.connectTimeout = 15_000
                        conn.readTimeout = 60_000
                        conn.setRequestProperty("Content-Type", "image/jpeg")
                        if (token.isNotBlank()) conn.setRequestProperty("Authorization", "Bearer $token")
                        conn.outputStream.use { it.write(jpeg) }
                        if (conn.responseCode !in 200..299) throw IOException("Server returned HTTP ${conn.responseCode}")
                        val bmp = conn.inputStream.use { BitmapFactory.decodeStream(it) }
                            ?: throw IOException("Server did not return a valid image")
                        onProgress(1f, "Online depth received")
                        return@withContext Bitmap.createScaledBitmap(bmp, photo.width, photo.height, true)
                    } finally { conn.disconnect() }
                } catch (e: IOException) {
                    lastError = e
                    delay(1000L * attempt)
                }
            }
            throw IOException("Online depth failed after 3 attempts: ${lastError?.message}")
        }
}
