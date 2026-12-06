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
        SETTINGS("settings"),
        SEARCH("search"),
        PAGE("page"),
        OVERLAY("overlay"),
        ICON("icon"),
        DIALOG("dialog")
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
        val prefs = preferences
        val componentSpeed = when {
            prefs == null -> speed
            prefs.contains("motion_speed") -> speed
            prefs.contains("motion_${component.key}_speed") ->
                prefs.getInt("motion_${component.key}_speed", 100).coerceIn(50, 150) / 100f
            else -> 1f
        }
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
    private val glideEasing: TimeInterpolator by lazy {
        PathInterpolator(0.22f, 1f, 0.36f, 1f)
    }
    private val popEasing: TimeInterpolator by lazy {
        OvershootInterpolator(0.35f)
    }
    private val fadeEasing: TimeInterpolator by lazy {
        DecelerateInterpolator(2.2f)
    }
    private val snapEasing: TimeInterpolator by lazy {
        PathInterpolator(0.3f, 0f, 0.1f, 1f)
    }

    fun configure(context: Context) {
        val prefs = context.getSharedPreferences("nexis_launcher_settings", Context.MODE_PRIVATE)
        preferences = prefs
        enabled = prefs.getBoolean("motion_enabled", true)
        speed = prefs.getInt("motion_speed", 100).coerceIn(50, 150) / 100f
        preset = prefs.getInt("motion_preset", 0).coerceIn(0, 7)
    }

    private fun interpolator(entering: Boolean, component: Component? = null): TimeInterpolator {
        val prefs = preferences
        val selectedPreset = if (component == null || prefs?.contains("motion_preset") == true) {
            preset
        } else if (prefs?.contains("motion_${component.key}_preset") == true) {
            prefs.getInt("motion_${component.key}_preset", 0).coerceIn(0, 7)
        } else {
            0
        }
        return when (selectedPreset) {
            1 -> springEasing
            2 -> subtleEasing
            3 -> expressiveEasing
            4 -> glideEasing
            5 -> popEasing
            6 -> fadeEasing
            7 -> snapEasing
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
