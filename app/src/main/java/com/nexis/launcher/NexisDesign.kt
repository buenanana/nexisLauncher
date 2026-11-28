package com.nexis.launcher

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.widget.TextView

/**
 * Shared visual foundations for Nexis.
 *
 * Keep default design tokens here. Later customization stages can resolve these
 * values from LauncherSettings without every screen needing its own color logic.
 */
object NexisDesign {
    val backgroundColor: Int = Color.rgb(25, 28, 34)
    val surfaceColor: Int = Color.rgb(43, 47, 56)
    val elevatedSurfaceColor: Int = Color.rgb(53, 58, 68)
    val textColor: Int = Color.WHITE
    val mutedTextColor: Int = Color.LTGRAY
    val sectionTextColor: Int = Color.rgb(170, 180, 195)
    val dividerColor: Int = Color.rgb(65, 70, 80)
    val accentColor: Int = Color.rgb(180, 195, 215)
    val selectedColor: Int = Color.rgb(69, 79, 96)

    const val radiusSmall = 12
    const val radiusMedium = 16
    const val radiusLarge = 22

    fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()

    fun rounded(context: Context, color: Int, radiusDp: Int): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(context, radiusDp).toFloat()
        }

    fun text(
        context: Context,
        value: String,
        sizeSp: Float,
        color: Int = textColor,
        bold: Boolean = false
    ): TextView = TextView(context).apply {
        text = value
        textSize = sizeSp
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    fun styleAction(context: Context, view: TextView, emphasized: Boolean = false) {
        view.setTextColor(textColor)
        view.background = rounded(
            context,
            if (emphasized) selectedColor else surfaceColor,
            radiusMedium
        )
        view.isClickable = true
        view.isFocusable = true
        view.minHeight = dp(context, 44)
        view.gravity = android.view.Gravity.CENTER
        view.setPadding(dp(context, 14), dp(context, 10), dp(context, 14), dp(context, 10))
    }
}
