package com.nexis.launcher

import android.content.Context
import android.view.View
import android.view.ViewPropertyAnimator
import android.view.animation.PathInterpolator
import android.view.animation.OvershootInterpolator
import android.view.animation.DecelerateInterpolator
import android.animation.TimeInterpolator

/**
 * Shared motion language for Nexis.
 * Animation Studio settings are applied globally through this engine.
 */
object NexisMotion {
    enum class Component(val key: String) {
        HOME("home"),
        DRAWER("drawer"),
        DOCK("dock"),
        FOLDER("folder"),
        SETTINGS("settings")
    }

    private var enabled = true
    private var speed = 1f
    private var preset = 0
    private var preferences: android.content.SharedPreferences? = null

    val durationQuick: Long get() = duration(120L)
    val durationShort: Long get() = duration(180L)
    val durationMedium: Long get() = duration(240L)
    val durationLong: Long get() = duration(320L)

    private fun duration(base: Long): Long =
        if (!enabled) 0L else (base * speed).toLong().coerceAtLeast(1L)

    fun duration(base: Long, component: Component): Long {
        if (!enabled || preferences?.getBoolean("motion_${component.key}_enabled", true) == false) return 0L
        val componentSpeed = preferences?.getInt("motion_${component.key}_speed", (speed * 100).toInt())
            ?.coerceIn(50, 150)?.div(100f) ?: speed
        return (base * componentSpeed).toLong().coerceAtLeast(1L)
    }

    private val standardEasing: TimeInterpolator by lazy {
        PathInterpolator(0.2f, 0f, 0f, 1f)
    }
    private val enterEasing: TimeInterpolator by lazy {
        PathInterpolator(0.16f, 1f, 0.3f, 1f)
    }
    private val subtleEasing: TimeInterpolator by lazy {
        DecelerateInterpolator(1.5f)
    }
    private val springEasing: TimeInterpolator by lazy {
        OvershootInterpolator(0.65f)
    }
    private val expressiveEasing: TimeInterpolator by lazy {
        OvershootInterpolator(1.15f)
    }

    fun configure(context: Context) {
        val prefs = context.getSharedPreferences("nexis_launcher_settings", Context.MODE_PRIVATE)
        preferences = prefs
        enabled = prefs.getBoolean("motion_enabled", true)
        speed = prefs.getInt("motion_speed", 100).coerceIn(50, 150) / 100f
        preset = prefs.getInt("motion_preset", 0).coerceIn(0, 3)
    }

    private fun interpolator(entering: Boolean, component: Component? = null): TimeInterpolator {
        val selectedPreset = if (component == null) preset else
            preferences?.getInt("motion_${component.key}_preset", preset)?.coerceIn(0, 3) ?: preset
        return when (selectedPreset) {
            1 -> springEasing
            2 -> subtleEasing
            3 -> expressiveEasing
            else -> if (entering) enterEasing else standardEasing
        }
    }

    fun animate(view: View): ViewPropertyAnimator {
        view.animate().cancel()
        return view.animate().setInterpolator(interpolator(false))
    }

    fun enter(view: View): ViewPropertyAnimator {
        view.animate().cancel()
        return view.animate().setInterpolator(interpolator(true))
    }

    fun animate(view: View, component: Component): ViewPropertyAnimator {
        view.animate().cancel()
        return view.animate().setInterpolator(interpolator(false, component))
    }

    fun enter(view: View, component: Component): ViewPropertyAnimator {
        view.animate().cancel()
        return view.animate().setInterpolator(interpolator(true, component))
    }

    fun reset(view: View) {
        view.animate().cancel()
        view.alpha = 1f
        view.translationX = 0f
        view.translationY = 0f
        view.scaleX = 1f
        view.scaleY = 1f
    }
}
