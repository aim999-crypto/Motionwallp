package com.motionwall.app.wallpaper

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.Matrix
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.service.wallpaper.WallpaperService
import android.view.MotionEvent
import android.view.SurfaceHolder
import com.motionwall.app.data.MotionSettings
import com.motionwall.app.data.SettingsRepository
import com.motionwall.app.data.WallpaperStore
import com.motionwall.app.render.DepthRenderer
import com.motionwall.app.render.EglRenderThread
import com.motionwall.app.render.MotionController
import com.motionwall.app.util.BitmapUtils
import kotlin.math.max

class MotionWallService : WallpaperService() {
    override fun onCreateEngine(): Engine = MotionEngine()

    inner class MotionEngine : Engine(), SharedPreferences.OnSharedPreferenceChangeListener {
        private val ctx: Context = applicationContext
        private val repo = SettingsRepository(ctx)
        private val store = WallpaperStore(ctx)
        private val handler = Handler(Looper.getMainLooper())
        private var renderer: DepthRenderer? = null
        private var thread: EglRenderThread? = null
        private var visibleNow = false
        private var width = 1
        private var height = 1
        private var loadedId = ""
        private val motion = MotionController(ctx) { x, y -> renderer?.setMotion(x, y) }
        private val applyRunnable = Runnable { applySettings() }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            setTouchEventsEnabled(true)
            repo.register(this)
        }

        override fun onSurfaceCreated(holder: SurfaceHolder) {
            super.onSurfaceCreated(holder)
            val s = repo.load()
            val r = DepthRenderer(allowIdleSkip = true)
            r.settings = s
            renderer = r
            loadImages(force = true)
            val t = EglRenderThread(holder, r) { msg -> handler.post { onGlFailure(msg) } }
            t.fps = fpsFor(s)
            t.setPaused(!visibleNow)
            thread = t
            t.start()
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, w: Int, h: Int) {
            super.onSurfaceChanged(holder, format, w, h)
            width = max(1, w); height = max(1, h)
            thread?.markSizeDirty()
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            stopThread()
            renderer?.dispose()
            renderer = null
            loadedId = ""
            super.onSurfaceDestroyed(holder)
        }

        override fun onVisibilityChanged(visible: Boolean) {
            visibleNow = visible
            thread?.setPaused(!visible)
            if (visible) motion.start(repo.load().batterySaver || powerSave()) else motion.stop()
        }

        override fun onTouchEvent(event: MotionEvent) {
            val r = renderer ?: return
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE ->
                    r.setTouch((event.x / width * 2f - 1f) * 0.6f, (event.y / height * 2f - 1f) * 0.6f)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> r.setTouch(0f, 0f)
            }
        }

        override fun onDestroy() {
            handler.removeCallbacksAndMessages(null)
            repo.unregister(this)
            motion.stop()
            stopThread()
            renderer?.dispose()
            renderer = null
            super.onDestroy()
        }

        override fun onSharedPreferenceChanged(p: SharedPreferences?, key: String?) {
            handler.removeCallbacks(applyRunnable)
            handler.postDelayed(applyRunnable, 150)
        }

        private fun applySettings() {
            val s = repo.load()
            renderer?.settings = s
            thread?.fps = fpsFor(s)
            if (visibleNow) motion.start(s.batterySaver || powerSave())
            loadImages(force = false)
        }

        private fun powerSave(): Boolean =
            (ctx.getSystemService(Context.POWER_SERVICE) as PowerManager).isPowerSaveMode

        private fun fpsFor(s: MotionSettings): Int = if (s.batterySaver || powerSave()) 30 else s.fps

        private fun loadImages(force: Boolean) {
            val id = repo.activeId
            if (id.isEmpty() || (!force && id == loadedId)) return
            loadedId = id
            val r = renderer ?: return
            Thread {
                try {
                    val p = BitmapUtils.decodeFile(store.photoFile(id))
                    val d = BitmapUtils.decodeFile(store.depthFile(id))
                    r.setImages(p, d)
                } catch (e: Exception) {
                    r.lastError = e.message
                }
            }.start()
        }

        private fun stopThread() {
            val t = thread ?: return
            thread = null
            t.requestExit()
            try { t.join(1500) } catch (_: InterruptedException) {}
        }

        /** OpenGL ES 3.0 unavailable or failed: show the photo statically so the wallpaper still works. */
        private fun onGlFailure(msg: String) {
            stopThread()
            drawStatic()
        }

        private fun drawStatic() {
            val id = repo.activeId
            if (id.isEmpty()) return
            val bmp = try { BitmapUtils.decodeFile(store.photoFile(id)) } catch (e: Exception) { return }
            val canvas = try { surfaceHolder.lockCanvas() } catch (e: Exception) { null }
            if (canvas != null) {
                try {
                    val s = max(canvas.width / bmp.width.toFloat(), canvas.height / bmp.height.toFloat())
                    val m = Matrix()
                    m.postScale(s, s)
                    m.postTranslate((canvas.width - bmp.width * s) / 2f, (canvas.height - bmp.height * s) / 2f)
                    canvas.drawColor(Color.BLACK)
                    canvas.drawBitmap(bmp, m, null)
                } finally {
                    surfaceHolder.unlockCanvasAndPost(canvas)
                }
            }
            bmp.recycle()
        }
    }
}
