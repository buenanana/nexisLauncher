package com.nexis.launcher

import android.graphics.Outline
import android.graphics.Path
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.ImageView

/**
 * Launcher-side icon masks. These clip the rendered icon only; they do not
 * modify the source icon or the Android package's adaptive icon assets.
 */
object IconShapeMask {
    val labels = listOf("System", "Circle", "Rounded", "Squircle", "Square", "Teardrop")

    fun apply(image: ImageView, shape: Int) {
        if (shape == 0) {
            image.clipToOutline = false
            image.outlineProvider = ViewOutlineProvider.BACKGROUND
            return
        }
        image.outlineProvider = ShapeOutlineProvider(shape.coerceIn(1, labels.lastIndex))
        image.clipToOutline = true
        image.invalidate()
    }

    private class ShapeOutlineProvider(private val shape: Int) : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) {
            val width = view.width.coerceAtLeast(1)
            val height = view.height.coerceAtLeast(1)
            val w = width.toFloat()
            val h = height.toFloat()
            val radius = minOf(w, h)

            when (shape) {
                1 -> outline.setOval(0, 0, width, height)
                2 -> outline.setRoundRect(0, 0, width, height, radius * 0.19f)
                3 -> outline.setRoundRect(0, 0, width, height, radius * 0.31f)
                4 -> outline.setRect(0, 0, width, height)
                5 -> {
                    val path = Path().apply {
                        moveTo(w * 0.5f, 0f)
                        cubicTo(w * 0.91f, 0f, w, h * 0.28f, w, h * 0.55f)
                        cubicTo(w, h * 0.84f, w * 0.76f, h, w * 0.5f, h)
                        cubicTo(w * 0.24f, h, 0f, h * 0.84f, 0f, h * 0.55f)
                        cubicTo(0f, h * 0.28f, w * 0.09f, 0f, w * 0.5f, 0f)
                        close()
                    }
                    outline.setConvexPath(path)
                }
                else -> outline.setOval(0, 0, width, height)
            }
        }
    }
}
