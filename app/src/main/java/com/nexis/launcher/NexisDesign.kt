package com.nexis.launcher

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.widget.SeekBar
import android.widget.TextView
import android.widget.EditText
import android.app.AlertDialog

/**
 * Shared visual foundations for Nexis.
 *
 * New UI should use these tokens and helpers instead of defining one-off
 * colors, shapes, and interaction states.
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
    val handleColor: Int = Color.rgb(75, 105, 145)
    val dangerColor: Int = Color.rgb(150, 55, 65)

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

    fun interactiveSurface(
        context: Context,
        color: Int = surfaceColor,
        radiusDp: Int = radiusMedium,
        rippleColor: Int = Color.argb(48, 255, 255, 255)
    ): RippleDrawable {
        val shape = rounded(context, color, radiusDp)
        val mask = rounded(context, Color.WHITE, radiusDp)
        return RippleDrawable(ColorStateList.valueOf(rippleColor), shape, mask)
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
        view.background = interactiveSurface(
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

    fun styleDialog(context: Context, dialog: AlertDialog) {
        dialog.window?.setBackgroundDrawable(
            rounded(context, surfaceColor, radiusLarge)
        )
        dialog.window?.setDimAmount(0.48f)

        fun applyDialogTextColor(view: android.view.View) {
            if (view is TextView) view.setTextColor(textColor)
            if (view is android.view.ViewGroup) {
                for (index in 0 until view.childCount) {
                    applyDialogTextColor(view.getChildAt(index))
                }
            }
        }
        dialog.window?.decorView?.let { applyDialogTextColor(it) }

        dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.apply {
            setTextColor(accentColor)
            isAllCaps = false
        }
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE)?.apply {
            setTextColor(mutedTextColor)
            isAllCaps = false
        }
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL)?.apply {
            setTextColor(accentColor)
            isAllCaps = false
        }

        dialog.listView?.apply {
            divider = android.graphics.drawable.ColorDrawable(dividerColor)
            dividerHeight = dp(context, 1)
            setBackgroundColor(Color.TRANSPARENT)
            for (index in 0 until childCount) {
                (getChildAt(index) as? TextView)?.setTextColor(textColor)
            }
        }
    }

    fun styleInput(context: Context, input: EditText) {
        input.setTextColor(textColor)
        input.setHintTextColor(mutedTextColor)
        input.background = interactiveSurface(
            context,
            elevatedSurfaceColor,
            radiusSmall
        )
        input.setPadding(dp(context, 14), dp(context, 10), dp(context, 14), dp(context, 10))
    }

    fun styleSeekBar(context: Context, seekBar: SeekBar) {
        val tint = ColorStateList.valueOf(accentColor)
        seekBar.progressTintList = tint
        seekBar.thumbTintList = tint
        seekBar.progressBackgroundTintList = ColorStateList.valueOf(dividerColor)
    }
}
