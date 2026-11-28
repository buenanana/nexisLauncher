package com.nexis.launcher

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Outline
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.ImageView

/**
 * Applies launcher-owned masks to icons. Adaptive icon layers are drawn
 * directly so the device's system mask cannot override Nexis' selected shape.
 */
object IconShapeMask {
    val labels = listOf("System", "Circle", "Rounded", "Squircle", "Square", "Teardrop")

    fun mask(source: Drawable, shape: Int): Drawable {
        if (shape == 0) return source
        val normalized = shape.coerceIn(1, labels.lastIndex)
        val adaptive = source as? AdaptiveIconDrawable
        val background = adaptive?.background
        val foreground = adaptive?.foreground
        return MaskedDrawable(source, background, foreground, normalized)
    }

    fun apply(image: ImageView, shape: Int) {
        image.clipToOutline = false
        image.outlineProvider = ViewOutlineProvider.BACKGROUND
    }

    fun previewDrawable(shape: Int): Drawable {
        val color = when (shape) {
            1 -> 0xFF4E8BD8.toInt()
            2 -> 0xFF26A69A.toInt()
            3 -> 0xFF8E6CCF.toInt()
            4 -> 0xFFD18B42.toInt()
            5 -> 0xFFCE668B.toInt()
            else -> 0xFF718096.toInt()
        }
        return mask(ColorDrawable(color), shape)
    }

    private fun makePath(bounds: Rect, shape: Int): Path {
        val left = bounds.left.toFloat()
        val top = bounds.top.toFloat()
        val width = bounds.width().toFloat().coerceAtLeast(1f)
        val height = bounds.height().toFloat().coerceAtLeast(1f)
        val right = left + width
        val bottom = top + height
        val radius = minOf(width, height)
        return Path().apply {
            when (shape) {
                1 -> addOval(left, top, right, bottom, Path.Direction.CW)
                2 -> addRoundRect(left, top, right, bottom, radius * 0.19f, radius * 0.19f, Path.Direction.CW)
                3 -> addRoundRect(left, top, right, bottom, radius * 0.31f, radius * 0.31f, Path.Direction.CW)
                4 -> addRect(left, top, right, bottom, Path.Direction.CW)
                5 -> {
                    moveTo(left + width * 0.5f, top)
                    cubicTo(left + width * 0.91f, top, right, top + height * 0.28f, right, top + height * 0.55f)
                    cubicTo(right, top + height * 0.84f, left + width * 0.76f, bottom, left + width * 0.5f, bottom)
                    cubicTo(left + width * 0.24f, bottom, left, top + height * 0.84f, left, top + height * 0.55f)
                    cubicTo(left, top + height * 0.28f, left + width * 0.09f, top, left + width * 0.5f, top)
                    close()
                }
            }
        }
    }

    private class MaskedDrawable(
        private val original: Drawable,
        private val background: Drawable?,
        private val foreground: Drawable?,
        private val shape: Int
    ) : Drawable() {
        private val boundsRect = Rect()

        override fun draw(canvas: Canvas) {
            copyBounds(boundsRect)
            if (boundsRect.isEmpty) return
            val save = canvas.save()
            canvas.clipPath(makePath(boundsRect, shape))
            if (background != null && foreground != null) {
                background.bounds = boundsRect
                foreground.bounds = boundsRect
                background.draw(canvas)

                // Adaptive icon artwork is designed with a generous safe-zone
                // margin. Enlarge only its foreground so it visually matches
                // the apparent size of legacy launcher icons.
                val foregroundScale = 1.18f
                val insetX = (boundsRect.width() * (foregroundScale - 1f) / 2f).toInt()
                val insetY = (boundsRect.height() * (foregroundScale - 1f) / 2f).toInt()
                foreground.bounds = Rect(
                    boundsRect.left - insetX,
                    boundsRect.top - insetY,
                    boundsRect.right + insetX,
                    boundsRect.bottom + insetY
                )
                foreground.draw(canvas)
            } else {
                original.bounds = boundsRect
                original.draw(canvas)
            }
            canvas.restoreToCount(save)
        }

        override fun onBoundsChange(bounds: Rect) {
            original.bounds = bounds
            background?.bounds = bounds
            foreground?.bounds = bounds
        }

        override fun setAlpha(alpha: Int) {
            original.alpha = alpha
            background?.alpha = alpha
            foreground?.alpha = alpha
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {
            original.colorFilter = colorFilter
            background?.colorFilter = colorFilter
            foreground?.colorFilter = colorFilter
        }

        @Deprecated("Deprecated in Android")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

        override fun getIntrinsicWidth(): Int = original.intrinsicWidth
        override fun getIntrinsicHeight(): Int = original.intrinsicHeight
    }
}
