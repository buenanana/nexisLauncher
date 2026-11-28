package com.nexis.launcher

import android.view.View
import android.view.ViewPropertyAnimator
import android.view.animation.PathInterpolator
import android.view.animation.TimeInterpolator

/**
 * Shared motion language for Nexis.
 *
 * Keep timing and easing here so launcher screens feel like one product and
 * future animation settings can be introduced without rewriting each screen.
 */
object NexisMotion {
    const val durationQuick = 120L
    const val durationShort = 180L
    const val durationMedium = 240L
    const val durationLong = 320L

    private val standardEasing: TimeInterpolator by lazy {
        PathInterpolator(0.2f, 0f, 0f, 1f)
    }

    private val enterEasing: TimeInterpolator by lazy {
        PathInterpolator(0.16f, 1f, 0.3f, 1f)
    }

    fun animate(view: View): ViewPropertyAnimator {
        view.animate().cancel()
        return view.animate().setInterpolator(standardEasing)
    }

    fun enter(view: View): ViewPropertyAnimator {
        view.animate().cancel()
        return view.animate().setInterpolator(enterEasing)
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
