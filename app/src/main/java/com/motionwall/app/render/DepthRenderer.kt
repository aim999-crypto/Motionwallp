package com.motionwall.app.render

import android.graphics.Bitmap
import android.opengl.GLES20
import android.opengl.GLES30
import android.opengl.GLUtils
import android.os.SystemClock
import com.motionwall.app.data.MotionSettings
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin

interface FrameRenderer {
    fun onSurfaceCreated()
    fun onSurfaceChanged(width: Int, height: Int)
    /** Returns true when a frame was drawn and the buffers should be swapped. */
    fun onDrawFrame(): Boolean
    fun release()
}

/**
 * 2.5D renderer: a 96x96 mesh whose vertices are displaced in the vertex shader by the depth map,
 * so near pixels move more than far pixels when the phone tilts. This is parallax of a single
 * photo, not true volumetric 3D; areas hidden behind foreground objects are never reconstructed.
 */
class DepthRenderer(private val allowIdleSkip: Boolean) : FrameRenderer {
    @Volatile var settings: MotionSettings = MotionSettings()
    /** 0 = live parallax, 1 = original (flat), 2 = depth map */
    @Volatile var mode: Int = 0
    @Volatile var lastError: String? = null
    @Volatile private var motionX = 0f
    @Volatile private var motionY = 0f
    @Volatile private var touchX = 0f
    @Volatile private var touchY = 0f

    fun setMotion(x: Float, y: Float) { motionX = x; motionY = y }
    fun setTouch(x: Float, y: Float) { touchX = x; touchY = y }

    private val imgLock = Any()
    private var photoBmp: Bitmap? = null
    private var depthBmp: Bitmap? = null
    private var needUpload = false

    private var program = 0
    private val vao = IntArray(1)
    private val bufs = IntArray(2)
    private val tex = IntArray(2)
    private var indexCount = 0
    private var hasImages = false
    private var imgAspect = 1f
    private var viewW = 1
    private var viewH = 1
    private var uOffset = 0; private var uShift = 0; private var uZoom = 0; private var uCover = 0
    private var uVignette = 0; private var uGlow = 0; private var uMode = 0; private var uTime = 0
    private var uPhoto = 0; private var uDepth = 0

    private var smoothX = 0f
    private var smoothY = 0f
    private var lastMs = SystemClock.uptimeMillis()
    private val startMs = lastMs
    private var forceDraw = true
    private var lastOx = 9f
    private var lastOy = 9f
    private var lastSettings: MotionSettings? = null
    private var lastMode = -1

    /** Takes ownership of both bitmaps (recycled on replacement or dispose). */
    fun setImages(photo: Bitmap, depth: Bitmap) {
        synchronized(imgLock) {
            photoBmp?.recycle(); depthBmp?.recycle()
            photoBmp = photo; depthBmp = depth
            needUpload = true
        }
    }

    fun dispose() {
        synchronized(imgLock) {
            photoBmp?.recycle(); depthBmp?.recycle()
            photoBmp = null; depthBmp = null
            needUpload = false
        }
    }

    override fun onSurfaceCreated() {
        try {
            program = buildProgram(VERTEX, FRAGMENT)
            uOffset = GLES20.glGetUniformLocation(program, "uOffset")
            uShift = GLES20.glGetUniformLocation(program, "uShift")
            uZoom = GLES20.glGetUniformLocation(program, "uZoom")
            uCover = GLES20.glGetUniformLocation(program, "uCover")
            uVignette = GLES20.glGetUniformLocation(program, "uVignette")
            uGlow = GLES20.glGetUniformLocation(program, "uGlow")
            uMode = GLES20.glGetUniformLocation(program, "uMode")
            uTime = GLES20.glGetUniformLocation(program, "uTime")
            uPhoto = GLES20.glGetUniformLocation(program, "uPhoto")
            uDepth = GLES20.glGetUniformLocation(program, "uDepth")
            buildMesh()
            GLES20.glGenTextures(2, tex, 0)
            hasImages = false
            synchronized(imgLock) { needUpload = photoBmp != null && depthBmp != null }
            forceDraw = true
        } catch (t: Throwable) {
            program = 0
            lastError = t.message ?: t.javaClass.simpleName
        }
    }

    override fun onSurfaceChanged(width: Int, height: Int) {
        viewW = max(1, width); viewH = max(1, height)
        GLES20.glViewport(0, 0, viewW, viewH)
        forceDraw = true
    }

    private fun upload(unit: Int, idx: Int, bmp: Bitmap) {
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + unit)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex[idx])
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0)
    }

    override fun onDrawFrame(): Boolean {
        if (program == 0) return false
        synchronized(imgLock) {
            val p = photoBmp; val d = depthBmp
            if (needUpload && p != null && d != null && !p.isRecycled && !d.isRecycled) {
                upload(0, 0, p)
                upload(1, 1, d)
                imgAspect = p.width / p.height.toFloat()
                hasImages = true
                needUpload = false
                forceDraw = true
            }
        }
        val s = settings
        val m = mode
        if (s !== lastSettings || m != lastMode) { forceDraw = true; lastSettings = s; lastMode = m }

        val now = SystemClock.uptimeMillis()
        val t = (now - startMs) / 1000f
        val dt = (now - lastMs).coerceIn(1L, 100L) / 1000f
        lastMs = now

        val sway = s.cinematic && !s.batterySaver
        val gain = 0.5f + 1.5f * s.sensitivity
        val sx = if (s.invertX) -1f else 1f
        val sy = if (s.invertY) -1f else 1f
        val touchOn = s.touch
        val tx = ((motionX * gain + if (touchOn) touchX else 0f) * sx).coerceIn(-1f, 1f)
        val ty = ((motionY * gain + if (touchOn) touchY else 0f) * sy).coerceIn(-1f, 1f)
        val k = 1f - exp(-dt * 8f)
        smoothX += (tx - smoothX) * k
        smoothY += (ty - smoothY) * k
        val swayX = if (sway) 0.12f * sin(t * 0.35f) else 0f
        val swayY = if (sway) 0.08f * sin(t * 0.27f + 1.1f) else 0f
        val ox = (smoothX + swayX).coerceIn(-1f, 1f)
        val oy = (smoothY + swayY).coerceIn(-1f, 1f)

        val animated = sway || (s.glow > 0.01f && !s.batterySaver)
        if (allowIdleSkip && hasImages && !animated && !forceDraw &&
            abs(ox - lastOx) < 2e-4f && abs(oy - lastOy) < 2e-4f) return false
        forceDraw = false; lastOx = ox; lastOy = oy

        GLES20.glViewport(0, 0, viewW, viewH)
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        if (!hasImages) return true

        val amp = 0.25f + 0.75f * s.intensity
        val ds = 0.015f + 0.105f * s.depth
        val shift = if (m == 1) 0f else amp * ds
        val zoom = 1f + 0.5f * shift + 0.01f
        val va = viewW / viewH.toFloat()
        val cx = if (imgAspect > va) va / imgAspect else 1f
        val cy = if (imgAspect > va) 1f else imgAspect / va

        GLES20.glUseProgram(program)
        GLES20.glUniform2f(uOffset, ox, oy)
        GLES20.glUniform1f(uShift, shift)
        GLES20.glUniform1f(uZoom, zoom)
        GLES20.glUniform2f(uCover, cx, cy)
        GLES20.glUniform1f(uVignette, s.vignette)
        GLES20.glUniform1f(uGlow, if (s.batterySaver) 0f else s.glow)
        GLES20.glUniform1f(uMode, m.toFloat())
        GLES20.glUniform1f(uTime, t)
        GLES20.glUniform1i(uPhoto, 0)
        GLES20.glUniform1i(uDepth, 1)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex[0])
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex[1])
        GLES30.glBindVertexArray(vao[0])
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, indexCount, GLES20.GL_UNSIGNED_SHORT, 0)
        return true
    }

    override fun release() {
        try {
            if (program != 0) GLES20.glDeleteProgram(program)
            GLES20.glDeleteTextures(2, tex, 0)
            GLES20.glDeleteBuffers(2, bufs, 0)
            GLES30.glDeleteVertexArrays(1, vao, 0)
        } catch (_: Throwable) { }
        program = 0
        hasImages = false
    }

    private fun buildMesh() {
        val n = GRID
        val verts = FloatArray((n + 1) * (n + 1) * 2)
        var k = 0
        for (y in 0..n) for (x in 0..n) {
            verts[k++] = x / n.toFloat()
            verts[k++] = y / n.toFloat()
        }
        val idx = ShortArray(n * n * 6)
        var m = 0
        for (y in 0 until n) for (x in 0 until n) {
            val a = y * (n + 1) + x
            val b = a + 1
            val c = a + (n + 1)
            val d = c + 1
            idx[m++] = a.toShort(); idx[m++] = c.toShort(); idx[m++] = b.toShort()
            idx[m++] = b.toShort(); idx[m++] = c.toShort(); idx[m++] = d.toShort()
        }
        indexCount = idx.size
        val vb = ByteBuffer.allocateDirect(verts.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        vb.put(verts); vb.position(0)
        val ib = ByteBuffer.allocateDirect(idx.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer()
        ib.put(idx); ib.position(0)
        GLES30.glGenVertexArrays(1, vao, 0)
        GLES30.glBindVertexArray(vao[0])
        GLES20.glGenBuffers(2, bufs, 0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, bufs[0])
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, verts.size * 4, vb, GLES20.GL_STATIC_DRAW)
        GLES20.glEnableVertexAttribArray(0)
        GLES20.glVertexAttribPointer(0, 2, GLES20.GL_FLOAT, false, 8, 0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, bufs[1])
        GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, idx.size * 2, ib, GLES20.GL_STATIC_DRAW)
    }

    private fun compile(type: Int, src: String): Int {
        val sh = GLES20.glCreateShader(type)
        GLES20.glShaderSource(sh, src)
        GLES20.glCompileShader(sh)
        val ok = IntArray(1)
        GLES20.glGetShaderiv(sh, GLES20.GL_COMPILE_STATUS, ok, 0)
        if (ok[0] == 0) {
            val log = GLES20.glGetShaderInfoLog(sh)
            GLES20.glDeleteShader(sh)
            throw IllegalStateException("Shader compile failed: $log")
        }
        return sh
    }

    private fun buildProgram(vs: String, fs: String): Int {
        val v = compile(GLES20.GL_VERTEX_SHADER, vs)
        val f = compile(GLES20.GL_FRAGMENT_SHADER, fs)
        val p = GLES20.glCreateProgram()
        GLES20.glAttachShader(p, v)
        GLES20.glAttachShader(p, f)
        GLES20.glLinkProgram(p)
        val ok = IntArray(1)
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0)
        GLES20.glDeleteShader(v)
        GLES20.glDeleteShader(f)
        if (ok[0] == 0) {
            val log = GLES20.glGetProgramInfoLog(p)
            GLES20.glDeleteProgram(p)
            throw IllegalStateException("Program link failed: $log")
        }
        return p
    }

    companion object {
        private const val GRID = 96

        private val VERTEX = """#version 300 es
layout(location = 0) in vec2 aUv;
uniform sampler2D uDepth;
uniform vec2 uOffset;
uniform float uShift;
uniform float uZoom;
uniform vec2 uCover;
out vec2 vUv;
out vec2 vNdc;
void main() {
  vec2 uv = (aUv - 0.5) * uCover + 0.5;
  float d = textureLod(uDepth, uv, 0.0).r;
  float z = d - 0.5;
  vec2 ndc = vec2(aUv.x * 2.0 - 1.0, 1.0 - aUv.y * 2.0);
  vec2 pos = ndc * uZoom + uOffset * uShift * z;
  gl_Position = vec4(pos, 0.0, 1.0);
  vUv = uv;
  vNdc = ndc;
}
"""

        private val FRAGMENT = """#version 300 es
precision mediump float;
in vec2 vUv;
in vec2 vNdc;
uniform sampler2D uPhoto;
uniform sampler2D uDepth;
uniform float uVignette;
uniform float uGlow;
uniform float uMode;
uniform float uTime;
out vec4 fragColor;
void main() {
  vec3 c = texture(uPhoto, vUv).rgb;
  if (uMode > 1.5) { c = vec3(texture(uDepth, vUv).r); }
  float lum = dot(c, vec3(0.299, 0.587, 0.114));
  float pulse = 0.75 + 0.25 * sin(uTime * 0.7);
  c += c * uGlow * smoothstep(0.55, 1.0, lum) * pulse;
  float v = 1.0 - uVignette * smoothstep(0.45, 1.45, length(vNdc));
  c *= v;
  fragColor = vec4(c, 1.0);
}
"""
    }
}
