package com.motionwall.app.render

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.asin

/**
 * Converts phone movement into -1..1 values.
 * - Tilt: rotation-vector sensor (fused gyroscope), accelerometer fallback.
 * - Shake: accelerometer, high-pass filtered, adds a quick push that fades out.
 * Works with no sensor at all (touch + cinematic sway only).
 */
class MotionController(context: Context, private val onTilt: (Float, Float) -> Unit) : SensorEventListener {
    private val sm = context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val rot: Sensor? = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val acc: Sensor? = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private var active = false
    private val matrix = FloatArray(9)
    private val orient = FloatArray(3)
    private val grav = FloatArray(3)
    private var gravInit = false
    private var refX = 0f
    private var refY = 0f
    private var hasRef = false
    private var tiltX = 0f
    private var tiltY = 0f
    private var shakeX = 0f
    private var shakeY = 0f

    val available: Boolean get() = rot != null || acc != null

    fun start(batterySaver: Boolean = false) {
        if (active) stop()
        if (rot == null && acc == null) return
        hasRef = false
        gravInit = false
        shakeX = 0f; shakeY = 0f; tiltX = 0f; tiltY = 0f
        val delay = if (batterySaver) SensorManager.SENSOR_DELAY_UI else SensorManager.SENSOR_DELAY_GAME
        var ok = false
        if (rot != null) ok = sm.registerListener(this, rot, delay) || ok
        if (acc != null) ok = sm.registerListener(this, acc, delay) || ok
        active = ok
    }

    fun stop() {
        if (active) { sm.unregisterListener(this); active = false }
    }

    override fun onSensorChanged(e: SensorEvent) {
        when (e.sensor.type) {
            Sensor.TYPE_ROTATION_VECTOR -> {
                val v = if (e.values.size > 4) e.values.copyOf(4) else e.values
                SensorManager.getRotationMatrixFromVector(matrix, v)
                SensorManager.getOrientation(matrix, orient)
                updateTilt(
                    Math.toDegrees(orient[2].toDouble()).toFloat(),
                    Math.toDegrees(orient[1].toDouble()).toFloat()
                )
            }
            Sensor.TYPE_ACCELEROMETER -> {
                if (!gravInit) {
                    grav[0] = e.values[0]; grav[1] = e.values[1]; grav[2] = e.values[2]
                    gravInit = true
                }
                for (i in 0..2) grav[i] = 0.9f * grav[i] + 0.1f * e.values[i]
                val lx = e.values[0] - grav[0]
                val ly = e.values[1] - grav[1]
                shakeX = (shakeX * 0.94f + (-lx) * 0.06f).coerceIn(-1.5f, 1.5f)
                shakeY = (shakeY * 0.94f + ly * 0.06f).coerceIn(-1.5f, 1.5f)
                if (rot == null) {
                    val g = SensorManager.GRAVITY_EARTH
                    updateTilt(
                        Math.toDegrees(asin((e.values[0] / g).coerceIn(-1f, 1f).toDouble())).toFloat(),
                        Math.toDegrees(asin((e.values[1] / g).coerceIn(-1f, 1f).toDouble())).toFloat()
                    )
                }
            }
        }
        onTilt((tiltX + shakeX).coerceIn(-1.5f, 1.5f), (tiltY + shakeY).coerceIn(-1.5f, 1.5f))
    }

    private fun updateTilt(xDeg: Float, yDeg: Float) {
        if (!hasRef) { refX = xDeg; refY = yDeg; hasRef = true }
        val dx = wrap(xDeg - refX)
        val dy = wrap(yDeg - refY)
        refX += dx * 0.003f
        refY += dy * 0.003f
        tiltX = (dx / RANGE_DEG).coerceIn(-1f, 1f)
        tiltY = (dy / RANGE_DEG).coerceIn(-1f, 1f)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun wrap(d: Float): Float = when {
        d > 180f -> d - 360f
        d < -180f -> d + 360f
        else -> d
    }

    companion object {
        private const val RANGE_DEG = 10f
        fun isAvailable(context: Context): Boolean {
            val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
            return sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) != null ||
                sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null
        }
    }
}
