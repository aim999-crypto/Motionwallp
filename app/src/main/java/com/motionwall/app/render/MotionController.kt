package com.motionwall.app.render

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.asin

/**
 * Converts device tilt into -1..1 values. Uses the rotation-vector sensor (fused gyro + accel +
 * magnetometer) and falls back to the accelerometer. With no motion sensor nothing is registered
 * and the app still works through touch and the cinematic sway. The reference pose slowly
 * re-centres so the effect works whatever angle the phone is held at.
 */
class MotionController(context: Context, private val onTilt: (Float, Float) -> Unit) : SensorEventListener {
    private val sm = context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val rot: Sensor? = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val acc: Sensor? = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private var active = false
    private val matrix = FloatArray(9)
    private val orient = FloatArray(3)
    private var refX = 0f
    private var refY = 0f
    private var hasRef = false

    val available: Boolean get() = rot != null || acc != null

    fun start(batterySaver: Boolean = false) {
        if (active) stop()
        val sensor = rot ?: acc ?: return
        hasRef = false
        val delay = if (batterySaver) SensorManager.SENSOR_DELAY_UI else SensorManager.SENSOR_DELAY_GAME
        active = sm.registerListener(this, sensor, delay)
    }

    fun stop() {
        if (active) { sm.unregisterListener(this); active = false }
    }

    override fun onSensorChanged(e: SensorEvent) {
        val xDeg: Float
        val yDeg: Float
        if (e.sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
            val v = if (e.values.size > 4) e.values.copyOf(4) else e.values
            SensorManager.getRotationMatrixFromVector(matrix, v)
            SensorManager.getOrientation(matrix, orient)
            xDeg = Math.toDegrees(orient[2].toDouble()).toFloat()
            yDeg = Math.toDegrees(orient[1].toDouble()).toFloat()
        } else {
            val g = SensorManager.GRAVITY_EARTH
            xDeg = Math.toDegrees(asin((e.values[0] / g).coerceIn(-1f, 1f).toDouble())).toFloat()
            yDeg = Math.toDegrees(asin((e.values[1] / g).coerceIn(-1f, 1f).toDouble())).toFloat()
        }
        if (!hasRef) { refX = xDeg; refY = yDeg; hasRef = true }
        val dx = wrap(xDeg - refX)
        val dy = wrap(yDeg - refY)
        refX += dx * 0.004f
        refY += dy * 0.004f
        onTilt((dx / RANGE_DEG).coerceIn(-1f, 1f), (dy / RANGE_DEG).coerceIn(-1f, 1f))
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun wrap(d: Float): Float = when {
        d > 180f -> d - 360f
        d < -180f -> d + 360f
        else -> d
    }

    companion object {
        private const val RANGE_DEG = 22f
        fun isAvailable(context: Context): Boolean {
            val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
            return sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) != null ||
                sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null
        }
    }
}
