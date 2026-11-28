package com.motionwall.app.ui

import android.app.ActivityManager
import android.content.Context
import android.opengl.GLSurfaceView
import android.view.MotionEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.motionwall.app.data.MotionSettings
import com.motionwall.app.data.WallpaperStore
import com.motionwall.app.render.DepthRenderer
import com.motionwall.app.render.GlViewRenderer
import com.motionwall.app.render.MotionController
import com.motionwall.app.util.BitmapUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

fun supportsEs3(ctx: Context): Boolean =
    (ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager)
        .deviceConfigurationInfo.reqGlEsVersion >= 0x30000

@Composable
fun GlPreview(entryId: String, mode: Int, settings: MotionSettings, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val store = remember { WallpaperStore(ctx) }
    val renderer = remember { DepthRenderer(allowIdleSkip = false) }
    val motion = remember { MotionController(ctx) { x, y -> renderer.setMotion(x, y) } }
    val view = remember {
        GLSurfaceView(ctx).apply {
            setEGLContextClientVersion(3)
            setRenderer(GlViewRenderer(renderer))
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
            setOnTouchListener { v, e ->
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE ->
                        renderer.setTouch((e.x / v.width * 2f - 1f) * 0.6f, (e.y / v.height * 2f - 1f) * 0.6f)
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> renderer.setTouch(0f, 0f)
                }
                true
            }
        }
    }
    SideEffect { renderer.settings = settings; renderer.mode = mode }
    LaunchedEffect(entryId) {
        withContext(Dispatchers.IO) {
            try {
                val p = BitmapUtils.decodeFile(store.photoFile(entryId))
                val d = BitmapUtils.decodeFile(store.depthFile(entryId))
                renderer.setImages(p, d)
            } catch (e: Exception) {
                renderer.lastError = e.message
            }
        }
    }
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> { view.onResume(); motion.start(settings.batterySaver) }
                Lifecycle.Event.ON_PAUSE -> { motion.stop(); view.onPause() }
                else -> {}
            }
        }
        owner.lifecycle.addObserver(obs)
        onDispose {
            owner.lifecycle.removeObserver(obs)
            motion.stop()
            view.onPause()
            renderer.dispose()
        }
    }
    AndroidView(factory = { view }, modifier = modifier)
}
