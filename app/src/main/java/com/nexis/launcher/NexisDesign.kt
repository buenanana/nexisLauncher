package com.nexis.launcher

import android.app.Activity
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
import android.view.View

/**
 * Shared visual foundations for Nexis.
 * Theme values are loaded from LauncherSettings and consumed by every screen.
 */
object NexisDesign {
    var backgroundColor: Int = Color.rgb(25, 28, 34)
        private set
    var surfaceColor: Int = Color.rgb(43, 47, 56)
        private set
    var elevatedSurfaceColor: Int = Color.rgb(53, 58, 68)
        private set
    var textColor: Int = Color.WHITE
        private set
    var mutedTextColor: Int = Color.LTGRAY
        private set
    var sectionTextColor: Int = Color.rgb(170, 180, 195)
        private set
    var dividerColor: Int = Color.rgb(65, 70, 80)
        private set
    var accentColor: Int = Color.rgb(180, 195, 215)
        private set
    var buttonColor: Int = Color.rgb(69, 79, 96)
        private set
    var selectedColor: Int = Color.rgb(69, 79, 96)
        private set
    var handleColor: Int = Color.rgb(75, 105, 145)
        private set
    var dangerColor: Int = Color.rgb(150, 55, 65)
        private set

    var dockStyle: Int = 0
        private set
    var dockOpacity: Int = 82
        private set
    var drawerOpacity: Int = 86
        private set
    var homeBackgroundStyle: Int = 0
        private set
    private var cornerScale: Float = 1f
    var interfaceRadiusScale: Int = 100
        private set

    private val accents = intArrayOf(
        Color.rgb(180, 195, 215),
        Color.rgb(90, 165, 255),
        Color.rgb(165, 125, 255),
        Color.rgb(255, 177, 75),
        Color.rgb(85, 205, 160),
        Color.rgb(245, 115, 145)
    )

    fun accentColorFor(index: Int): Int = accents[index.coerceIn(0, accents.lastIndex)]

    fun configureSystemBars(activity: Activity) {
        val window = activity.window
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        window.navigationBarDividerColor = Color.TRANSPARENT
        window.isStatusBarContrastEnforced = false
        window.isNavigationBarContrastEnforced = false

        var flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION

        val lightBackground = (Color.red(backgroundColor) * 299 +
            Color.green(backgroundColor) * 587 +
            Color.blue(backgroundColor) * 114) / 1000 >= 150
        if (lightBackground) {
            flags = flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or
                View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        }
        window.decorView.systemUiVisibility = flags
    }

    fun configureLauncherSystemBars(activity: Activity, settings: LauncherSettings) {
        configureSystemBars(activity)
        var flags = activity.window.decorView.systemUiVisibility

        flags = flags and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv()
        when (settings.getStatusBarIconAppearance()) {
            1 -> Unit // Light icons use the default status bar appearance.
            2 -> flags = flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
            else -> {
                val lightBackground = (Color.red(backgroundColor) * 299 +
                    Color.green(backgroundColor) * 587 +
                    Color.blue(backgroundColor) * 114) / 1000 >= 150
                if (lightBackground) flags = flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
            }
        }

        if (settings.isStatusBarHidden()) flags = flags or View.SYSTEM_UI_FLAG_FULLSCREEN
        else flags = flags and View.SYSTEM_UI_FLAG_FULLSCREEN.inv()

        if (settings.isNavigationBarHidden()) flags = flags or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
        else flags = flags and View.SYSTEM_UI_FLAG_HIDE_NAVIGATION.inv()

        val immersive = settings.isStatusBarHidden() || settings.isNavigationBarHidden()
        if (immersive && settings.isImmersiveStickyEnabled()) {
            flags = flags or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        } else {
            flags = flags and View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY.inv()
        }
        activity.window.decorView.systemUiVisibility = flags
    }

    fun configure(context: Context) {
        val prefs = context.getSharedPreferences("nexis_launcher_settings", Context.MODE_PRIVATE)
        val theme = prefs.getInt("theme_mode", 0).coerceIn(0, 2)
        val accent = accents[prefs.getInt("accent_preset", 0).coerceIn(0, accents.lastIndex)]

        if (theme == 2) {
            backgroundColor = Color.rgb(241, 244, 248)
            surfaceColor = Color.rgb(255, 255, 255)
            elevatedSurfaceColor = Color.rgb(231, 235, 242)
            textColor = Color.rgb(29, 35, 45)
            mutedTextColor = Color.rgb(101, 112, 130)
            sectionTextColor = Color.rgb(103, 116, 137)
            dividerColor = Color.rgb(216, 222, 232)
            selectedColor = Color.argb(42, Color.red(accent), Color.green(accent), Color.blue(accent))
            buttonColor = Color.rgb(225, 231, 240)
            handleColor = Color.rgb(75, 105, 145)
            dangerColor = Color.rgb(180, 55, 70)
        } else {
            backgroundColor = if (theme == 1) Color.rgb(13, 18, 29) else Color.rgb(25, 28, 34)
            surfaceColor = if (theme == 1) Color.rgb(27, 35, 51) else Color.rgb(43, 47, 56)
            elevatedSurfaceColor = if (theme == 1) Color.rgb(38, 48, 68) else Color.rgb(53, 58, 68)
            textColor = Color.WHITE
            mutedTextColor = Color.LTGRAY
            sectionTextColor = Color.rgb(170, 180, 195)
            dividerColor = if (theme == 1) Color.rgb(54, 67, 90) else Color.rgb(65, 70, 80)
            selectedColor = Color.argb(65, Color.red(accent), Color.green(accent), Color.blue(accent))
            buttonColor = if (theme == 1) Color.rgb(38, 48, 68) else Color.rgb(53, 58, 68)
            handleColor = Color.rgb(75, 105, 145)
            dangerColor = Color.rgb(150, 55, 65)
        }

        accentColor = accent
        if (prefs.getBoolean("custom_theme_enabled", false)) {
            fun customColor(key: String, fallback: Int): Int {
                val stored = prefs.getString("custom_color_$key", null) ?: return fallback
                return try { Color.parseColor(stored) } catch (_: Exception) { fallback }
            }
            backgroundColor = customColor("background", backgroundColor)
            surfaceColor = customColor("surface", surfaceColor)
            elevatedSurfaceColor = customColor("elevated", elevatedSurfaceColor)
            accentColor = customColor("accent", accentColor)
            buttonColor = customColor("button", buttonColor)
            textColor = customColor("text", textColor)
            mutedTextColor = customColor("muted", mutedTextColor)
            dividerColor = customColor("divider", dividerColor)
            dangerColor = customColor("danger", dangerColor)
            sectionTextColor = customColor("section", mutedTextColor)
            handleColor = customColor("handle", handleColor)
            selectedColor = customColor("selected", Color.argb(
                if (theme == 2) 42 else 65,
                Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)
            ))
        }

        dockStyle = prefs.getInt("dock_style", 0).coerceIn(0, 2)
        dockOpacity = prefs.getInt("dock_opacity", 82).coerceIn(40, 100)
        drawerOpacity = prefs.getInt("drawer_opacity", 86).coerceIn(40, 100)
        homeBackgroundStyle = prefs.getInt("home_background_style", 0).coerceIn(0, 1)
        interfaceRadiusScale = prefs.getInt("interface_radius_scale", 100).coerceIn(70, 140)
        val presetScale = when (prefs.getInt("interface_corner_style", 1).coerceIn(0, 2)) {
            0 -> 0.76f
            2 -> 1.24f
            else -> 1f
        }
        cornerScale = presetScale * (interfaceRadiusScale / 100f)
    }

    const val radiusSmall = 12
    const val radiusMedium = 16
    const val radiusLarge = 22

    fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()

    fun rounded(context: Context, color: Int, radiusDp: Int): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(context, (radiusDp * cornerScale).toInt().coerceAtLeast(1)).toFloat()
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
            if (emphasized) buttonColor else surfaceColor,
            radiusMedium
        )
        view.isClickable = true
        view.isFocusable = true
        view.minHeight = dp(context, 44)
        view.gravity = android.view.Gravity.CENTER
        view.setPadding(dp(context, 14), dp(context, 10), dp(context, 14), dp(context, 10))
    }

    fun styleDialog(context: Context, dialog: AlertDialog) {
        dialog.window?.setWindowAnimations(0)
        dialog.window?.setBackgroundDrawable(rounded(context, surfaceColor, radiusLarge))
        dialog.window?.setDimAmount(0.48f)

        fun applyDialogTextColor(view: android.view.View) {
            if (view is TextView) view.setTextColor(textColor)
            if (view is android.view.ViewGroup) {
                for (index in 0 until view.childCount) applyDialogTextColor(view.getChildAt(index))
            }
        }
        dialog.window?.decorView?.let { decor ->
            applyDialogTextColor(decor)
            NexisMotion.reset(decor)
            val dialogDuration = NexisMotion.duration(220L, NexisMotion.Component.DIALOG)
            if (dialogDuration == 0L) {
                decor.alpha = 1f
                decor.scaleX = 1f
                decor.scaleY = 1f
            } else {
                decor.alpha = 0f
                decor.scaleX = 0.94f
                decor.scaleY = 0.94f
                NexisMotion.enter(decor, NexisMotion.Component.DIALOG)
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(dialogDuration)
                    .start()
            }
        }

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
            for (index in 0 until childCount) (getChildAt(index) as? TextView)?.setTextColor(textColor)
        }
    }

    fun styleInput(context: Context, input: EditText) {
        input.setTextColor(textColor)
        input.setHintTextColor(mutedTextColor)
        input.background = interactiveSurface(context, elevatedSurfaceColor, radiusSmall)
        input.setPadding(dp(context, 14), dp(context, 10), dp(context, 14), dp(context, 10))
    }

    fun styleSeekBar(context: Context, seekBar: SeekBar) {
        val tint = ColorStateList.valueOf(accentColor)
        seekBar.progressTintList = tint
        seekBar.thumbTintList = tint
        seekBar.progressBackgroundTintList = ColorStateList.valueOf(dividerColor)
    }
}
