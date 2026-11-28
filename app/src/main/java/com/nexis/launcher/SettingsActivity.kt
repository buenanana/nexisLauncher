package com.nexis.launcher

import android.app.Activity
import android.os.Bundle
import android.content.Intent
import android.content.pm.ResolveInfo
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*

class SettingsActivity : Activity() {

    private lateinit var settings: LauncherSettings

    private val backgroundColor = Color.rgb(25, 28, 34)
    private val panelColor = Color.rgb(43, 47, 56)
    private val textColor = Color.WHITE
    private val mutedColor = Color.LTGRAY

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        settings = LauncherSettings(this)

        window.statusBarColor = backgroundColor
        window.navigationBarColor = backgroundColor

        buildSettings()
    }

    private fun buildSettings() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(backgroundColor)
            setPadding(dp(20), dp(18), dp(20), dp(18))
        }

        val title = TextView(this).apply {
            text = "Nexis Settings"
            textSize = 27f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(textColor)
        }

        val subtitle = TextView(this).apply {
            text = "Customize your launcher"
            textSize = 13f
            setTextColor(mutedColor)
            setPadding(0, dp(4), 0, dp(20))
        }

        val scroll = ScrollView(this).apply {
            isFillViewport = true
        }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        // HOME SCREEN

        addSection(content, "HOME SCREEN")

        addSwitch(
            content,
            "Show clock and date",
            settings.getClockVisible()
        ) { checked ->
            settings.setClockVisible(checked)
        }

        addSection(content, "HOME SCREEN GRID")

        addSlider(
            content,
            "Grid columns",
            2,
            8,
            settings.getHomeGridColumns()
        ) { value ->
            settings.setHomeGridColumns(value)
        }

        addSlider(
            content,
            "Grid rows",
            2,
            8,
            settings.getHomeGridRows()
        ) { value ->
            settings.setHomeGridRows(value)
        }

        // DOCK

        addSection(content, "DOCK")

        addSwitch(
            content,
            "Show app names",
            settings.getDockLabelsVisible()
        ) { checked ->
            settings.setDockLabelsVisible(checked)
        }

        addSlider(
            content,
            "Dock icon scale",
            60,
            110,
            settings.getDockIconScale(),
            step = 5
        ) { value ->
            settings.setDockIconScale(value)
        }

        // APP DRAWER

        addSection(content, "APP DRAWER")

        addSlider(
            content,
            "Icon size",
            24,
            96,
            settings.getIconSize(),
            step = 4
        ) { value ->
            settings.setIconSize(value)
        }

        // HIDDEN APPS

        addSection(content, "HIDDEN APPLICATIONS")

        val hiddenDescription = TextView(this).apply {
            text = "Select applications to hide them from the Nexis app drawer. This does not uninstall or disable them."
            textSize = 13f
            setTextColor(mutedColor)
            setPadding(0, 0, 0, dp(12))
        }

        content.addView(hiddenDescription)

        addHiddenApps(content)

        // FOOTER

        val footer = TextView(this).apply {
            text = "Nexis Launcher"
            textSize = 12f
            gravity = Gravity.CENTER
            setTextColor(mutedColor)
            setPadding(0, dp(24), 0, dp(12))
        }

        content.addView(footer)

        scroll.addView(content)

        root.addView(title)
        root.addView(subtitle)

        root.addView(
            scroll,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        setContentView(root)
    }

    private fun addSection(
        parent: LinearLayout,
        name: String
    ) {
        val heading = TextView(this).apply {
            text = name
            textSize = 12f
            letterSpacing = 0.12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(170, 180, 195))
            setPadding(0, dp(22), 0, dp(10))
        }

        parent.addView(heading)

        val divider = View(this).apply {
            setBackgroundColor(Color.rgb(65, 70, 80))
        }

        parent.addView(
            divider,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(1)
            )
        )
    }

    
private fun addSlider(
    parent: LinearLayout,
    label: String,
    minimum: Int,
    maximum: Int,
    initialValue: Int,
    step: Int = 1,
    onChanged: (Int) -> Unit
): TextView {

    val container = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(0, dp(13), 0, dp(13))
    }

    val valueLabel = TextView(this).apply {
        textSize = 14f
        setTextColor(textColor)
    }

    val safeStep = step.coerceAtLeast(1)
    val steps = (maximum - minimum) / safeStep

    val slider = SeekBar(this).apply {
        max = steps
        progress = ((initialValue - minimum) / safeStep)
            .coerceIn(0, steps)
    }

    fun updateLabel(value: Int) {
        valueLabel.text = "$label: $value"
    }

    updateLabel(
        minimum + slider.progress * safeStep
    )

    slider.setOnSeekBarChangeListener(
        object : SeekBar.OnSeekBarChangeListener {

            override fun onProgressChanged(
                seekBar: SeekBar?,
                progress: Int,
                fromUser: Boolean
            ) {
                val value = minimum + progress * safeStep
                updateLabel(value)

                if (fromUser) {
                    onChanged(value)
                }
            }

            override fun onStartTrackingTouch(
                seekBar: SeekBar?
            ) {}

            override fun onStopTrackingTouch(
                seekBar: SeekBar?
            ) {}
        }
    )

    container.addView(valueLabel)
    container.addView(slider)
    parent.addView(container)

    return valueLabel
}


    private fun addSwitch(
        parent: LinearLayout,
        label: String,
        initialValue: Boolean,
        onChanged: (Boolean) -> Unit
    ) {
        val toggle = Switch(this).apply {
            text = label
            textSize = 14f
            setTextColor(textColor)
            isChecked = initialValue

            setOnCheckedChangeListener { _, checked ->
                onChanged(checked)
            }
        }

        toggle.setPadding(0, dp(12), 0, dp(12))
        parent.addView(toggle)
    }

    private fun addHiddenApps(parent: LinearLayout) {
        val installedApps = packageManager.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(
                Intent.CATEGORY_LAUNCHER
            ), 0
        ).filter {
            it.activityInfo.packageName != packageName
        }.distinctBy {
            it.activityInfo.packageName
        }.sortedBy {
            it.loadLabel(packageManager).toString().lowercase()
        }

        if (installedApps.isEmpty()) {
            val message = TextView(this).apply {
                text = "No applications found."
                setTextColor(mutedColor)
                textSize = 14f
            }

            parent.addView(message)
            return
        }

        installedApps.forEach { info ->
            val packageName = info.activityInfo.packageName

            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(5), 0, dp(5))
            }

            val icon = ImageView(this).apply {
                setImageDrawable(info.loadIcon(packageManager))
            }

            row.addView(
                icon,
                LinearLayout.LayoutParams(dp(36), dp(36))
            )

            val name = TextView(this).apply {
                text = info.loadLabel(packageManager).toString()
                textSize = 14f
                setTextColor(textColor)
                setPadding(dp(12), 0, dp(8), 0)
            }

            row.addView(
                name,
                LinearLayout.LayoutParams(
                    0,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    1f
                )
            )

            val hideToggle = CheckBox(this).apply {
                isChecked = settings.isAppHidden(packageName)
                buttonTintList = android.content.res.ColorStateList.valueOf(
                    Color.rgb(180, 190, 205)
                )

                setOnCheckedChangeListener { _, checked ->
                    if (checked) {
                        settings.hideApp(packageName)
                    } else {
                        settings.unhideApp(packageName)
                    }
                }
            }

            row.addView(hideToggle)
            parent.addView(row)
        }
    }
}
