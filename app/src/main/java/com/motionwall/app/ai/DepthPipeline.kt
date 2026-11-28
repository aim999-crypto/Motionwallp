package com.motionwall.app.ai

import android.content.Context
import android.graphics.Bitmap
import com.motionwall.app.data.MotionSettings
import com.motionwall.app.util.BitmapUtils
import com.motionwall.app.util.Net
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Chooses local or online inference and caches finished depth maps by photo hash. */
class DepthPipeline(private val ctx: Context, private val models: ModelManager) {
    private val cacheDir = File(ctx.filesDir, "depthcache").apply { mkdirs() }

    suspend fun run(photo: Bitmap, s: MotionSettings, onProgress: (Float, String) -> Unit): Bitmap {
        val online = s.useOnline && s.onlineConfigured
        val key = withContext(Dispatchers.Default) { BitmapUtils.sha256(BitmapUtils.jpegBytes(photo)) } +
            if (online) "_remote" else "_local"
        val cached = File(cacheDir, "$key.png")
        if (cached.exists()) {
            try {
                val b = BitmapUtils.decodeFile(cached)
                if (b.width == photo.width && b.height == photo.height) {
                    onProgress(1f, "Loaded cached depth map")
                    return b
                }
            } catch (e: Exception) { /* fall through and recompute */ }
            cached.delete()
        }
        val provider: DepthProvider = if (online) {
            if (!Net.isOnline(ctx)) throw java.io.IOException("No internet connection. Turn off online mode in Settings to use the on-device model.")
            HttpDepthProvider(s.onlineEndpoint, s.onlineToken)
        } else {
            LocalDepthProvider(models, s.nnapi)
        }
        val depth = provider.estimate(photo, onProgress)
        withContext(Dispatchers.IO) {
            BitmapUtils.savePng(depth, cached)
            trimCache()
        }
        return depth
    }

    private fun trimCache() {
        val files = cacheDir.listFiles()?.sortedByDescending { it.lastModified() } ?: return
        files.drop(40).forEach { it.delete() }
    }
}
