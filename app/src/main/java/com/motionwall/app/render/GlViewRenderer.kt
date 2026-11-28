package com.motionwall.app.render

import android.opengl.GLSurfaceView
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

class GlViewRenderer(private val r: DepthRenderer) : GLSurfaceView.Renderer {
    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) { r.onSurfaceCreated() }
    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) { r.onSurfaceChanged(width, height) }
    override fun onDrawFrame(gl: GL10?) { r.onDrawFrame() }
}
