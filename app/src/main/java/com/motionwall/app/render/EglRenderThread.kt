package com.motionwall.app.render

import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.os.SystemClock
import android.view.SurfaceHolder
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/** Dedicated render thread for the wallpaper surface. Pausing blocks the thread (no CPU/GPU use). */
class EglRenderThread(
    private val holder: SurfaceHolder,
    private val renderer: FrameRenderer,
    private val onFailure: (String) -> Unit
) : Thread("MotionWall-GL") {
    private val lock = ReentrantLock()
    private val cond = lock.newCondition()
    @Volatile private var running = true
    @Volatile private var paused = true
    @Volatile private var sizeDirty = true
    @Volatile var fps: Int = 60

    fun setPaused(p: Boolean) = lock.withLock { paused = p; cond.signalAll() }
    fun markSizeDirty() { sizeDirty = true }
    fun requestExit() = lock.withLock { running = false; cond.signalAll() }

    override fun run() {
        var failure: String? = null
        var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
        var context: EGLContext = EGL14.EGL_NO_CONTEXT
        var surface: EGLSurface = EGL14.EGL_NO_SURFACE
        try {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            val ver = IntArray(2)
            check(EGL14.eglInitialize(display, ver, 0, ver, 1)) { "EGL initialisation failed" }
            val attrs = intArrayOf(
                EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGLExt.EGL_OPENGL_ES3_BIT_KHR, EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val num = IntArray(1)
            check(EGL14.eglChooseConfig(display, attrs, 0, configs, 0, 1, num, 0) && num[0] > 0) {
                "OpenGL ES 3.0 is not supported on this device"
            }
            val config = configs[0]!!
            context = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT,
                intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE), 0)
            check(context != EGL14.EGL_NO_CONTEXT) { "Could not create an OpenGL ES 3.0 context" }
            surface = EGL14.eglCreateWindowSurface(display, config, holder.surface, intArrayOf(EGL14.EGL_NONE), 0)
            check(surface != EGL14.EGL_NO_SURFACE) { "Could not create the window surface" }
            check(EGL14.eglMakeCurrent(display, surface, surface, context)) { "eglMakeCurrent failed" }
            renderer.onSurfaceCreated()
            val dim = IntArray(1)
            while (true) {
                lock.withLock { while (running && paused) cond.await() }
                if (!running) break
                if (sizeDirty) {
                    sizeDirty = false
                    EGL14.eglQuerySurface(display, surface, EGL14.EGL_WIDTH, dim, 0)
                    val w = dim[0]
                    EGL14.eglQuerySurface(display, surface, EGL14.EGL_HEIGHT, dim, 0)
                    renderer.onSurfaceChanged(w, dim[0])
                }
                val start = SystemClock.uptimeMillis()
                val drew = renderer.onDrawFrame()
                if (drew) EGL14.eglSwapBuffers(display, surface)
                val frameMs = 1000L / fps.coerceIn(10, 120)
                val wait = if (drew) frameMs - (SystemClock.uptimeMillis() - start) else 40L
                if (wait > 0) sleep(wait)
            }
        } catch (e: InterruptedException) {
            // exiting
        } catch (t: Throwable) {
            failure = t.message ?: t.javaClass.simpleName
        } finally {
            try { renderer.release() } catch (_: Throwable) {}
            if (display != EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
                if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
                EGL14.eglTerminate(display)
            }
        }
        failure?.let(onFailure)
    }
}
