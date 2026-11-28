package com.nexis.launcher

import android.app.Activity
import android.os.Bundle
import android.content.Intent
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*

class SettingsActivity : Activity() {

    private lateinit var settings: LauncherSettings
    private lateinit var content: LinearLayout
    private lateinit var categoryBar: LinearLayout
    private var selectedCategory = "Home"

    private val categories = listOf(
        "Home",
        "Dock",
        "App drawer",
        "Hidden apps",
        "Customization"
    )

    private fun dp(value: Int): Int = NexisDesign.dp(this, value)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = LauncherSettings(this)
        NexisDesign.configure(this)

        window.statusBarColor = NexisDesign.backgroundColor
        window.navigationBarColor = NexisDesign.backgroundColor

        buildSettings()
    }

    private fun buildSettings() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(NexisDesign.backgroundColor)
            setPadding(dp(20), dp(18), dp(20), dp(16))
        }

        root.addView(NexisDesign.text(
            this, "Nexis Settings", 27f, NexisDesign.textColor, true
        ))

        val subtitle = NexisDesign.text(
            this, "Your launcher, your way", 13f, NexisDesign.mutedTextColor
        ).apply {
            setPadding(0, dp(4), 0, dp(16))
        }
        root.addView(subtitle)

        val categoryScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
        }
        categoryBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        categoryScroll.addView(categoryBar)
        root.addView(categoryScroll)

        val divider = View(this).apply {
            setBackgroundColor(NexisDesign.dividerColor)
        }
        val dividerParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(1)
        ).apply { topMargin = dp(14); bottomMargin = dp(12) }
        root.addView(divider, dividerParams)

        val scroll = ScrollView(this).apply { isFillViewport = true }
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        setContentView(root)
        renderCategories()
        showCategory(selectedCategory)
    }

    private fun renderCategories() {
        categoryBar.removeAllViews()
        categories.forEach { category ->
            val selected = category == selectedCategory
            val chip = TextView(this).apply {
                text = category
                textSize = 13f
                gravity = Gravity.CENTER
                setTextColor(if (selected) NexisDesign.textColor else NexisDesign.mutedTextColor)
                setPadding(dp(14), dp(10), dp(14), dp(10))
                background = NexisDesign.rounded(
                    this@SettingsActivity,
                    if (selected) NexisDesign.selectedColor else NexisDesign.surfaceColor,
                    18
                )
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    selectedCategory = category
                    renderCategories()
                    showCategory(category)
                }
            }
            val params = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(40)
            ).apply { marginEnd = dp(8) }
            categoryBar.addView(chip, params)
        }
    }

    private fun showCategory(category: String) {
        content.removeAllViews()
        when (category) {
            "Home" -> {
                addPageHeading("Home screen", "Clock, layout, and grid behavior")
                addSwitch(content, "Show clock and date", settings.getClockVisible()) {
                    settings.setClockVisible(it)
                }
                addSection(content, "HOME SCREEN GRID")
                addSlider(content, "Grid columns", 2, 8, settings.getHomeGridColumns()) {
                    settings.setHomeGridColumns(it)
                }
                addSlider(content, "Grid rows", 2, 8, settings.getHomeGridRows()) {
                    settings.setHomeGridRows(it)
                }
            }
            "Dock" -> {
                addPageHeading("Dock", "Control the shortcuts at the bottom of your home screen")
                addSwitch(content, "Show app names", settings.getDockLabelsVisible()) {
                    settings.setDockLabelsVisible(it)
                }
                addSlider(content, "Dock icon scale", 60, 110, settings.getDockIconScale(), 5) {
                    settings.setDockIconScale(it)
                }
            }
            "App drawer" -> {
                addPageHeading("App drawer", "Adjust how applications are displayed")
                addSlider(content, "Icon size", 24, 96, settings.getIconSize(), 4) {
                    settings.setIconSize(it)
                }
            }
            "Hidden apps" -> {
                addPageHeading("Hidden applications", "Choose which apps appear in the Nexis app drawer")
                val description = NexisDesign.text(
                    this,
                    "Hiding an app here does not uninstall or disable it. It remains available through Android and other launchers.",
                    13f,
                    NexisDesign.mutedTextColor
                ).apply { setPadding(0, 0, 0, dp(12)) }
                content.addView(description)
                addHiddenApps(content)
            }
            "Customization" -> {
                addPageHeading("Customization", "Shape the Nexis experience")
                addSection(content, "THEME")
                addChoiceSetting(content, "Color theme",
                    listOf("Titanium Dark", "Midnight", "Light"),
                    settings.getThemeMode()) {
                    settings.setThemeMode(it)
                }
                addChoiceSetting(content, "Accent color",
                    listOf("Titanium", "Ice Blue", "Violet", "Amber", "Mint", "Rose"),
                    settings.getAccentPreset()) {
                    settings.setAccentPreset(it)
                }

                addSection(content, "HOME SCREEN")
                addChoiceSetting(content, "Home background",
                    listOf("Wallpaper", "Solid surface"),
                    settings.getHomeBackgroundStyle()) {
                    settings.setHomeBackgroundStyle(it)
                }

                addSection(content, "DOCK")
                addChoiceSetting(content, "Dock appearance",
                    listOf("Frosted glass", "Solid", "Minimal"),
                    settings.getDockStyle()) {
                    settings.setDockStyle(it)
                }
                addSlider(content, "Dock opacity", 40, 100, settings.getDockOpacity()) {
                    settings.setDockOpacity(it)
                    NexisDesign.configure(this)
                }

                addSection(content, "APP DRAWER")
                addSlider(content, "Drawer background opacity", 40, 100, settings.getDrawerOpacity()) {
                    settings.setDrawerOpacity(it)
                    NexisDesign.configure(this)
                }

                addComingSoonCard(
                    "Applied across Nexis",
                    "Theme colors, accents, and shared components are centralized so redesigned screens stay visually consistent."
                )
            }
        }
    }

    private fun addChoiceSetting(
        parent: LinearLayout,
        label: String,
        options: List<String>,
        selected: Int,
        onSelected: (Int) -> Unit
    ) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = NexisDesign.rounded(this@SettingsActivity, NexisDesign.surfaceColor, 14)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            isClickable = true
            isFocusable = true
        }
        val textColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        textColumn.addView(NexisDesign.text(this, label, 14f, NexisDesign.textColor, true))
        textColumn.addView(NexisDesign.text(
            this, options[selected.coerceIn(options.indices)], 12f, NexisDesign.mutedTextColor
        ).apply { setPadding(0, dp(3), 0, 0) })
        row.addView(textColumn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(NexisDesign.text(this, "›", 24f, NexisDesign.accentColor))
        row.setOnClickListener {
            val dialog = android.app.AlertDialog.Builder(this)
                .setTitle(label)
                .setSingleChoiceItems(options.toTypedArray(), selected) { shown, which ->
                    shown.dismiss()
                    onSelected(which)
                    NexisDesign.configure(this)
                    window.statusBarColor = NexisDesign.backgroundColor
                    window.navigationBarColor = NexisDesign.backgroundColor
                    buildSettings()
                }
                .setNegativeButton("Cancel", null)
                .create()
            dialog.setOnShowListener { NexisDesign.styleDialog(this, dialog) }
            dialog.show()
        }
        parent.addView(row, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(8) })
    }

    private fun addPageHeading(title: String, description: String) {
        content.addView(NexisDesign.text(
            this, title, 21f, NexisDesign.textColor, true
        ).apply { setPadding(0, dp(4), 0, dp(4)) })
        content.addView(NexisDesign.text(
            this, description, 13f, NexisDesign.mutedTextColor
        ).apply { setPadding(0, 0, 0, dp(16)) })
    }

    private fun addComingSoonCard(title: String, description: String) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = NexisDesign.rounded(this@SettingsActivity, NexisDesign.surfaceColor, 18)
            setPadding(dp(16), dp(15), dp(16), dp(15))
        }
        card.addView(NexisDesign.text(this, title, 15f, NexisDesign.textColor, true))
        card.addView(NexisDesign.text(this, description, 13f, NexisDesign.mutedTextColor)
            .apply { setPadding(0, dp(6), 0, 0) })
        val params = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(10) }
        content.addView(card, params)
    }

    private fun addSection(parent: LinearLayout, name: String) {
        val heading = NexisDesign.text(
            this, name, 12f, NexisDesign.sectionTextColor, true
        ).apply {
            letterSpacing = 0.12f
            setPadding(0, dp(18), 0, dp(8))
        }
        parent.addView(heading)
        val divider = View(this).apply { setBackgroundColor(NexisDesign.dividerColor) }
        parent.addView(divider, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(1)
        ))
    }

    private fun addSlider(
        parent: LinearLayout,
        label: String,
        minimum: Int,
        maximum: Int,
        initialValue: Int,
        step: Int = 1,
        onChanged: (Int) -> Unit
    ) {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(12), 0, dp(12))
        }
        val valueLabel = NexisDesign.text(this, "", 14f, NexisDesign.textColor)
        val safeStep = step.coerceAtLeast(1)
        val steps = (maximum - minimum) / safeStep
        val slider = SeekBar(this).apply {
            max = steps
            progress = ((initialValue - minimum) / safeStep).coerceIn(0, steps)
        }

        fun updateLabel(value: Int) { valueLabel.text = "$label: $value" }
        updateLabel(minimum + slider.progress * safeStep)

        NexisDesign.styleSeekBar(this, slider)
        slider.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val value = minimum + progress * safeStep
                updateLabel(value)
                if (fromUser) onChanged(value)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        container.addView(valueLabel)
        container.addView(slider)
        parent.addView(container)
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
            setTextColor(NexisDesign.textColor)
            isChecked = initialValue
            setOnCheckedChangeListener { _, checked -> onChanged(checked) }
        }
        toggle.setPadding(0, dp(10), 0, dp(10))
        parent.addView(toggle)
    }

    private fun addHiddenApps(parent: LinearLayout) {
        val installedApps = packageManager.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0
        ).filter { it.activityInfo.packageName != packageName }
            .distinctBy { it.activityInfo.packageName }
            .sortedBy { it.loadLabel(packageManager).toString().lowercase() }

        if (installedApps.isEmpty()) {
            parent.addView(NexisDesign.text(
                this, "No applications found.", 14f, NexisDesign.mutedTextColor
            ))
            return
        }

        installedApps.forEach { info ->
            val appPackage = info.activityInfo.packageName
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(5), 0, dp(5))
            }
            val icon = ImageView(this).apply {
                setImageDrawable(info.loadIcon(packageManager))
            }
            row.addView(icon, LinearLayout.LayoutParams(dp(36), dp(36)))

            val name = NexisDesign.text(
                this, info.loadLabel(packageManager).toString(), 14f, NexisDesign.textColor
            ).apply { setPadding(dp(12), 0, dp(8), 0) }
            row.addView(name, LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
            ))

            val hideToggle = CheckBox(this).apply {
                isChecked = settings.isAppHidden(appPackage)
                buttonTintList = android.content.res.ColorStateList.valueOf(NexisDesign.accentColor)
                setOnCheckedChangeListener { _, checked ->
                    if (checked) settings.hideApp(appPackage) else settings.unhideApp(appPackage)
                }
            }
            row.addView(hideToggle)
            parent.addView(row)
        }
    }
}
