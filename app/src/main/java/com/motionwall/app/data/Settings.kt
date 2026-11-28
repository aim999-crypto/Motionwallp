package com.motionwall.app.data

import android.content.Context
import android.content.SharedPreferences

data class MotionSettings(
    val intensity: Float = 0.6f,
    val depth: Float = 0.5f,
    val sensitivity: Float = 0.5f,
    val touch: Boolean = true,
    val invertX: Boolean = false,
    val invertY: Boolean = false,
    val vignette: Float = 0.35f,
    val glow: Float = 0.15f,
    val fps: Int = 60,
    val batterySaver: Boolean = false,
    val cinematic: Boolean = true,
    val nnapi: Boolean = false,
    val useOnline: Boolean = false,
    val onlineEndpoint: String = "",
    val onlineToken: String = ""
) {
    val onlineConfigured: Boolean get() = onlineEndpoint.startsWith("https://")
}

class SettingsRepository(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("motionwall_prefs", Context.MODE_PRIVATE)

    var activeId: String
        get() = prefs.getString("active_id", "") ?: ""
        set(value) { prefs.edit().putString("active_id", value).apply() }

    fun load(): MotionSettings {
        val d = MotionSettings()
        return MotionSettings(
            intensity = prefs.getFloat("intensity", d.intensity),
            depth = prefs.getFloat("depth", d.depth),
            sensitivity = prefs.getFloat("sensitivity", d.sensitivity),
            touch = prefs.getBoolean("touch", d.touch),
            invertX = prefs.getBoolean("invertX", d.invertX),
            invertY = prefs.getBoolean("invertY", d.invertY),
            vignette = prefs.getFloat("vignette", d.vignette),
            glow = prefs.getFloat("glow", d.glow),
            fps = prefs.getInt("fps", d.fps),
            batterySaver = prefs.getBoolean("batterySaver", d.batterySaver),
            cinematic = prefs.getBoolean("cinematic", d.cinematic),
            nnapi = prefs.getBoolean("nnapi", d.nnapi),
            useOnline = prefs.getBoolean("useOnline", d.useOnline),
            onlineEndpoint = prefs.getString("onlineEndpoint", "") ?: "",
            onlineToken = prefs.getString("onlineToken", "") ?: ""
        )
    }

    fun save(s: MotionSettings) {
        prefs.edit()
            .putFloat("intensity", s.intensity)
            .putFloat("depth", s.depth)
            .putFloat("sensitivity", s.sensitivity)
            .putBoolean("touch", s.touch)
            .putBoolean("invertX", s.invertX)
            .putBoolean("invertY", s.invertY)
            .putFloat("vignette", s.vignette)
            .putFloat("glow", s.glow)
            .putInt("fps", s.fps)
            .putBoolean("batterySaver", s.batterySaver)
            .putBoolean("cinematic", s.cinematic)
            .putBoolean("nnapi", s.nnapi)
            .putBoolean("useOnline", s.useOnline)
            .putString("onlineEndpoint", s.onlineEndpoint)
            .putString("onlineToken", s.onlineToken)
            .apply()
    }

    fun register(l: SharedPreferences.OnSharedPreferenceChangeListener) =
        prefs.registerOnSharedPreferenceChangeListener(l)

    fun unregister(l: SharedPreferences.OnSharedPreferenceChangeListener) =
        prefs.unregisterOnSharedPreferenceChangeListener(l)
}
