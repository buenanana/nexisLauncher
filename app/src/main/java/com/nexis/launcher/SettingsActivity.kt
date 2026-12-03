package com.nexis.launcher

import android.app.Activity
import android.os.Bundle
import android.content.Intent
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.SweepGradient
import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.Path
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*

class SettingsActivity : Activity() {

    private lateinit var settings: LauncherSettings
    private lateinit var content: LinearLayout
    private lateinit var categoryBar: LinearLayout
    private var selectedCategory = "Customize"
    private var activePage = "Customize"
    private var categoryMotionDirection = 1f

    private val customizationPages = setOf(
        "Home", "Dock", "App drawer", "Folders", "Theme", "Animation", "System", "Gestures", "App menu"
    )

    private val categories = listOf(
        "Customize",
        "Hidden apps",
        "Icons",
        "About"
    )

    private data class ThemePreset(
        val id: String, val name: String, val description: String,
        val mode: Int, val accent: Int, val colors: Map<String, String>,
        val dockStyle: Int, val dockOpacity: Int, val drawerOpacity: Int,
        val cornerStyle: Int, val radiusScale: Int
    )

    private val themePresets = listOf(
        ThemePreset("titanium", "Titanium", "The signature nexis look", 0, 0,
            mapOf("background" to "#FF191C22", "surface" to "#FF2B2F38", "elevated" to "#FF353A44", "accent" to "#FFB4C3D7", "button" to "#FF353A44", "text" to "#FFFFFFFF", "muted" to "#FFC8CDD5", "divider" to "#FF414650", "danger" to "#FF963741", "section" to "#FFAAB4C3", "selected" to "#42B4C3D7", "handle" to "#FF4B6991"),
            0, 82, 86, 1, 100),
        ThemePreset("midnight", "Midnight", "Deep navy with electric blue", 1, 1,
            mapOf("background" to "#FF0D121D", "surface" to "#FF1B2333", "elevated" to "#FF263044", "accent" to "#FF5AA5FF", "button" to "#FF263044", "text" to "#FFFFFFFF", "muted" to "#FFAEBBD0", "divider" to "#FF36435A", "danger" to "#FFB43C55", "section" to "#FF9EB5D7", "selected" to "#415AA5FF", "handle" to "#FF4B91D1"),
            0, 78, 84, 2, 110),
        ThemePreset("frost", "Frost", "A crisp, bright interface", 2, 1,
            mapOf("background" to "#FFF1F4F8", "surface" to "#FFFFFFFF", "elevated" to "#FFE7EBF2", "accent" to "#FF4D91E8", "button" to "#FFE1E7F0", "text" to "#FF1D232D", "muted" to "#FF657082", "divider" to "#FFD8DEE8", "danger" to "#FFB43746", "section" to "#FF677489", "selected" to "#2A4D91E8", "handle" to "#FF4B6991"),
            1, 94, 92, 2, 110),
        ThemePreset("aurora", "Aurora", "Cool greens with a soft glow", 1, 4,
            mapOf("background" to "#FF111B1A", "surface" to "#FF1E2B29", "elevated" to "#FF293B37", "accent" to "#FF55D6AD", "button" to "#FF293B37", "text" to "#FFF2FFFA", "muted" to "#FFAAC8BD", "divider" to "#FF354B44", "danger" to "#FFE16A76", "section" to "#FF9BC6B5", "selected" to "#4155D6AD", "handle" to "#FF4C9D86"),
            2, 70, 82, 1, 100),
        ThemePreset("ember", "Ember", "Warm copper and amber tones", 0, 3,
            mapOf("background" to "#FF201914", "surface" to "#FF34271F", "elevated" to "#FF463429", "accent" to "#FFFFB14B", "button" to "#FF463429", "text" to "#FFFFF8F0", "muted" to "#FFD5C1AD", "divider" to "#FF594536", "danger" to "#FFE06A57", "section" to "#FFD9A875", "selected" to "#41FFB14B", "handle" to "#FFB87943"),
            1, 90, 88, 0, 90)
    )

    private fun dp(value: Int): Int = NexisDesign.dp(this, value)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = LauncherSettings(this)
        NexisMotion.configure(this)
        NexisDesign.configure(this)

        NexisDesign.configureSystemBars(this)

        buildSettings()
    }

    private fun buildSettings() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(NexisDesign.backgroundColor)
            setPadding(dp(20), dp(18), dp(20), dp(16))
        }
        root.setOnApplyWindowInsetsListener { _, insets ->
            root.setPadding(
                dp(20),
                dp(18) + insets.systemWindowInsetTop,
                dp(20),
                dp(16) + insets.systemWindowInsetBottom
            )
            insets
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
        showCategory(activePage)
    }

    private fun renderCategories() {
        categoryBar.removeAllViews()
        categories.forEach { category ->
            val selected = category == selectedCategory
            val chip = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(8), dp(12), dp(8))
                val tint = if (selected) NexisDesign.textColor else NexisDesign.mutedTextColor
                val icon = ImageView(this@SettingsActivity).apply {
                    setImageResource(when (category) {
                        "Customize" -> R.drawable.ic_home
                        "Hidden apps" -> R.drawable.ic_visibility_off
                        "Icons" -> R.drawable.ic_apps
                        else -> R.drawable.ic_info
                    })
                    imageTintList = android.content.res.ColorStateList.valueOf(tint)
                }
                addView(icon, LinearLayout.LayoutParams(dp(18), dp(18)).apply { marginEnd = dp(6) })
                addView(NexisDesign.text(this@SettingsActivity, category, 13f, tint, true))
                background = NexisDesign.rounded(
                    this@SettingsActivity,
                    if (selected) NexisDesign.selectedColor else NexisDesign.surfaceColor,
                    18
                )
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    categoryMotionDirection = if (categories.indexOf(category) >= categories.indexOf(selectedCategory)) 1f else -1f
                    selectedCategory = category
                    activePage = category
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
        content.animate().cancel()
        content.alpha = 0f
        content.translationX = categoryMotionDirection * dp(18).toFloat()
        content.translationY = dp(3).toFloat()
        content.removeAllViews()
        if (category in customizationPages) {
            addActionRow(content, "‹  Customize", "Return to Customize") {
                activePage = "Customize"
                showCategory("Customize")
            }
        }
        when (category) {
            "Customize" -> {
                addPageHeading("Customize", "All your nexis customization tools, together in one place")
                addSection(content, "PERSONALIZATION")
                addActionRow(content, "Home Screen", "Customize your home screen layout and page behavior", showChevron = true) {
                    activePage = "Home"
                    showCategory("Home")
                }
                addActionRow(content, "Dock", "Arrange and customize your favorite app shortcuts", showChevron = true) {
                    activePage = "Dock"
                    showCategory("Dock")
                }
                addActionRow(content, "App Drawer", "Organize your apps, pages, labels, and search", showChevron = true) {
                    activePage = "App drawer"
                    showCategory("App drawer")
                }
                addActionRow(content, "Folders", "Customize folder previews, backgrounds, and shape", showChevron = true) {
                    activePage = "Folders"
                    showCategory("Folders")
                }
                addActionRow(content, "Widgets", "Customize widget surfaces, shape, and depth", showChevron = true) {
                    activePage = "Widgets"
                    showCategory("Widgets")
                }
                addActionRow(content, "Search", "Customize the app drawer search field and controls", showChevron = true) {
                    activePage = "Search"
                    showCategory("Search")
                }
                addActionRow(content, "App menu", "Choose which actions appear when you long-press an app", showChevron = true) {
                    activePage = "App menu"
                    showCategory("App menu")
                }
                addSection(content, "SYSTEM")
                addActionRow(content, "Gestures", "Choose what happens when you swipe or double-tap the home screen", showChevron = true) {
                    activePage = "Gestures"
                    showCategory("Gestures")
                }
                addActionRow(content, "Status Bar & System", "Customize status bar icons and immersive display behavior", showChevron = true) {
                    activePage = "System"
                    showCategory("System")
                }
                addSection(content, "APPEARANCE & MOTION")
                addActionRow(content, "Theme", "Customize colors, surfaces, shapes, and saved themes", showChevron = true) {
                    activePage = "Theme"
                    showCategory("Theme")
                }
                addActionRow(content, "Animation", "Control transitions, motion styles, and component animations", showChevron = true) {
                    activePage = "Animation"
                    showCategory("Animation")
                }
            }
            "About" -> {
                val packageInfo = packageManager.getPackageInfo(packageName, 0)
                val versionName = packageInfo.versionName ?: "Unknown"
                val versionCode = packageInfo.longVersionCode
                val majorVersion = versionName.substringBefore(".").filter { it.isDigit() }.ifEmpty { "?" }

                val hero = android.widget.FrameLayout(this).apply {
                    background = NexisDesign.rounded(this@SettingsActivity, Color.BLACK, 22)
                    clipToOutline = true
                }
                val wallpaperImage = ImageView(this).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    contentDescription = "Current device wallpaper"
                    try {
                        setImageDrawable(android.app.WallpaperManager.getInstance(this@SettingsActivity).drawable)
                    } catch (_: Exception) {
                        background = android.graphics.drawable.GradientDrawable(
                            android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                            intArrayOf(Color.rgb(45, 67, 94), Color.rgb(95, 77, 125), Color.rgb(35, 48, 66))
                        )
                    }
                }
                hero.addView(wallpaperImage, android.widget.FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
                ))

                val scrim = View(this).apply {
                    background = android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                        intArrayOf(0x00000000, 0xB8000000.toInt())
                    )
                }
                hero.addView(scrim, android.widget.FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
                ))

                val versionNumber = NexisDesign.text(
                    this, majorVersion, 82f, Color.WHITE, true
                ).apply {
                    alpha = 0.92f
                    gravity = Gravity.CENTER
                    includeFontPadding = false
                }
                hero.addView(versionNumber, android.widget.FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER_VERTICAL or Gravity.END
                ).apply { marginEnd = dp(20) })

                val heroLabels = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.BOTTOM
                    setPadding(dp(18), dp(16), dp(18), dp(17))
                }
                heroLabels.addView(NexisDesign.text(
                    this, "nexis Launcher", 21f, Color.WHITE, true
                ))
                heroLabels.addView(NexisDesign.text(
                    this, "Version $versionName", 13f, Color.WHITE
                ).apply {
                    alpha = 0.9f
                    setPadding(0, dp(3), 0, 0)
                })
                hero.addView(heroLabels, android.widget.FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
                ))

                content.addView(hero, LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(184)
                ).apply { bottomMargin = dp(12) })

                addSection(content, "GETTING STARTED")
                addActionRow(content, "Show tutorial", "Replay the nexis first-start walkthrough") {
                    startActivity(Intent(this, TutorialActivity::class.java))
                }

                addSection(content, "VERSION")
                addInfoRow(content, "Version", versionName)
                addInfoRow(content, "Build", versionCode.toString())

                addSection(content, "UPDATES")
                addActionRow(content, "Check for updates", "See whether a newer version of nexis is available") {
                    Toast.makeText(this, "Checking for updates...", Toast.LENGTH_SHORT).show()
                    UpdateChecker.check(this) { result ->
                        when (result) {
                            is UpdateChecker.Result.UpdateAvailable -> {
                                UpdateChecker.showUpdateDialog(this, result.release)
                            }
                            is UpdateChecker.Result.UpToDate -> {
                                android.app.AlertDialog.Builder(this)
                                    .setTitle("Up to date")
                                    .setMessage("nexis Launcher " + result.installedVersion + " is the latest available version.")
                                    .setPositiveButton("OK", null)
                                    .show()
                            }
                            is UpdateChecker.Result.Failed -> {
                                android.app.AlertDialog.Builder(this)
                                    .setTitle("Update check failed")
                                    .setMessage("Check your internet connection and try again.")
                                    .setPositiveButton("OK", null)
                                    .show()
                            }
                        }
                    }
                }

                addSection(content, "CONNECT")
                addActionRow(content, "Discord community", "Join the nexis community and share feedback") {
                    startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://discord.gg/d9UfgwzHvs")))
                }
                addActionRow(content, "GitHub repository", "View nexis Launcher source, releases, and issue tracker") {
                    startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://github.com/buenanana/nexisLauncher")))
                }

                addSection(content, "PRESENTATION")
                addSwitch(content, "Demo Mode", settings.isDemoModeEnabled()) { enabled ->
                    settings.setDemoModeEnabled(enabled)
                    Toast.makeText(
                        this,
                        if (enabled) "Demo Mode enabled" else "Demo Mode disabled",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                content.addView(NexisDesign.text(
                    this,
                    "Show only system apps in the app drawer. Your installed apps, home screen, folders, and other settings remain unchanged.",
                    12f, NexisDesign.mutedTextColor
                ).apply { setPadding(0, dp(4), 0, dp(8)) })
                addSection(content, "APPLICATION")
                addInfoRow(content, "Application ID", packageName)
                addInfoRow(content, "Android version", android.os.Build.VERSION.RELEASE)
                addInfoRow(content, "Android SDK", android.os.Build.VERSION.SDK_INT.toString())
            }

            "Home" -> {
                addPageHeading("Home Screen", "Customize your home screen layout and page behavior")
                addSection(content, "CLOCK & DATE")
                addSwitch(content, "Show clock and date", settings.getClockVisible()) {
                    settings.setClockVisible(it)
                }
                addSlider(content, "Clock text size", 32, 72, settings.getHomeClockSize(), 1) {
                    settings.setHomeClockSize(it)
                }
                addSwitch(content, "Show date", settings.getHomeDateVisible()) {
                    settings.setHomeDateVisible(it)
                }
                addSection(content, "HOME SCREEN GRID")
                addSlider(content, "Grid columns", 2, 8, settings.getHomeGridColumns()) {
                    settings.setHomeGridColumns(it)
                }
                addSlider(content, "Grid rows", 2, 8, settings.getHomeGridRows()) {
                    settings.setHomeGridRows(it)
                }
                addSection(content, "APP ICONS")
                addSlider(content, "Icon size", 28, 84, settings.getHomeIconSize(), 2) {
                    settings.setHomeIconSize(it)
                }
                addSwitch(content, "Show app labels", settings.getHomeLabelsVisible()) {
                    settings.setHomeLabelsVisible(it)
                }
                addSlider(content, "Label text size", 8, 16, settings.getHomeLabelSize(), 1) {
                    settings.setHomeLabelSize(it)
                }
                addSection(content, "SPACING")
                addSlider(content, "Icon and label spacing", 0, 12, settings.getHomeLabelSpacing(), 1) {
                    settings.setHomeLabelSpacing(it)
                }
                addSlider(content, "Grid item spacing", 0, 12, settings.getHomeItemSpacing(), 1) {
                    settings.setHomeItemSpacing(it)
                }
                addSection(content, "PAGE GESTURES")
                addSlider(content, "Page swipe sensitivity", 1, 100, settings.getHomePageSensitivity(), 1) {
                    settings.setHomePageSensitivity(it)
                }
                content.addView(NexisDesign.text(
                    this,
                    "Higher sensitivity lets you switch home pages with a shorter swipe.",
                    12f, NexisDesign.mutedTextColor
                ).apply { setPadding(0, dp(4), 0, dp(8)) })
            }
            "App menu" -> {
                addPageHeading("App menu", "Choose which actions appear when you long-press an app")
                addSection(content, "SHARED ACTIONS")
                listOf("uninstall" to "Uninstall", "app_info" to "App info", "edit" to "Edit").forEach { (key, label) ->
                    addSwitch(content, label, settings.isContextActionVisible(key)) {
                        settings.setContextActionVisible(key, it)
                    }
                }
                addSection(content, "HOME SCREEN")
                addSwitch(content, "Remove", settings.isContextActionVisible("remove")) {
                    settings.setContextActionVisible("remove", it)
                }
                addSection(content, "APP DRAWER")
                addSwitch(content, "Add to home", settings.isContextActionVisible("add_home")) {
                    settings.setContextActionVisible("add_home", it)
                }
            }
            "Gestures" -> {
                addPageHeading("Gestures", "Choose quick actions for the home screen")
                val actions = listOf("None", "Open app drawer", "Open immersive search", "Open settings")
                addSection(content, "SWIPE GESTURES")
                addChoiceSetting(content, "Swipe up", actions, settings.getSwipeUpAction()) {
                    settings.setSwipeUpAction(it)
                }
                addChoiceSetting(content, "Swipe down", actions, settings.getSwipeDownAction()) {
                    settings.setSwipeDownAction(it)
                }
                addSection(content, "TAP GESTURES")
                addChoiceSetting(content, "Double-tap", actions, settings.getDoubleTapAction()) {
                    settings.setDoubleTapAction(it)
                }
                content.addView(NexisDesign.text(
                    this,
                    "Gestures are detected on the home screen. Swipe up defaults to the app drawer, swipe down defaults to immersive search, and double-tap is off by default.",
                    12f, NexisDesign.mutedTextColor
                ).apply { setPadding(0, dp(6), 0, dp(10)) })
            }
            "Dock" -> {
                addPageHeading("Dock", "Arrange and customize your favorite app shortcuts")
                addSection(content, "APP LAYOUT")
                addSwitch(content, "Show app names", settings.getDockLabelsVisible()) {
                    settings.setDockLabelsVisible(it)
                }
                addSlider(content, "Icon size", 28, 84, settings.getDockIconSize()) {
                    settings.setDockIconSize(it)
                }
                addSlider(content, "Label text size", 8, 14, settings.getDockLabelSize()) {
                    settings.setDockLabelSize(it)
                }
                addSlider(content, "Icon and label spacing", 0, 10, settings.getDockLabelSpacing()) {
                    settings.setDockLabelSpacing(it)
                }
                addSection(content, "DOCK GRID")
                addSlider(content, "App count", 2, 12, settings.getDockIconCount()) {
                    settings.setDockIconCount(it)
                }
                addSlider(content, "Columns", 2, 6, settings.getDockColumns()) {
                    settings.setDockColumns(it)
                }
                addSlider(content, "Item spacing", 0, 12, settings.getDockItemSpacing()) {
                    settings.setDockItemSpacing(it)
                }
                addSection(content, "DOCK SHAPE")
                addSlider(content, "Corner radius", 12, 32, settings.getDockCornerRadius()) {
                    settings.setDockCornerRadius(it)
                }
                content.addView(NexisDesign.text(this,
                    "The dock arranges selected apps into a grid. Rows adjust automatically to fit the app count.",
                    12f, NexisDesign.mutedTextColor
                ).apply { setPadding(0, dp(4), 0, dp(8)) })
            }
            "App drawer" -> {
                addPageHeading("App Drawer", "Shape the layout, organization, and feel of your application library")

                addSection(content, "LAYOUT")
                addChoiceSetting(content, "Drawer style",
                    listOf("Vertical scrolling", "Horizontal pages"),
                    settings.getDrawerLayout()) {
                    settings.setDrawerLayout(it)
                }
                if (settings.getDrawerLayout() == 1) {
                    addSection(content, "PAGE GESTURES")
                    addSlider(content, "Page swipe sensitivity", 1, 100, settings.getDrawerPageSensitivity(), 1) {
                        settings.setDrawerPageSensitivity(it)
                    }
                    content.addView(NexisDesign.text(
                        this,
                        "Higher sensitivity lets you switch drawer pages with a shorter swipe.",
                        12f, NexisDesign.mutedTextColor
                    ).apply { setPadding(0, dp(4), 0, dp(8)) })
                }
                content.addView(NexisDesign.text(
                    this,
                    "Horizontal pages gives the drawer a One UI-inspired layout. Swipe sideways to move between app pages.",
                    12f, NexisDesign.mutedTextColor
                ).apply { setPadding(0, dp(4), 0, dp(8)) })

                addSection(content, "GRID & ICONS")
                addSlider(content, "Grid columns", 3, 8, settings.getDrawerColumns(), 1) {
                    settings.setDrawerColumns(it)
                }
                addSlider(content, "App icon size", 24, 96, settings.getDrawerIconSize(), 4) {
                    settings.setDrawerIconSize(it)
                }
                addSlider(content, "Vertical item spacing", 0, 24, settings.getDrawerItemSpacing(), 2) {
                    settings.setDrawerItemSpacing(it)
                }

                addSection(content, "APP LABELS")
                addSwitch(content, "Show app names", settings.getDrawerLabelsVisible()) {
                    settings.setDrawerLabelsVisible(it)
                }
                addSlider(content, "Label text size", 8, 16, settings.getDrawerLabelSize(), 1) {
                    settings.setDrawerLabelSize(it)
                }

                addSection(content, "ORGANIZATION")
                addChoiceSetting(content, "Sort applications",
                    listOf("A–Z", "Z–A", "Package name"),
                    settings.getDrawerSortOrder()) {
                    settings.setDrawerSortOrder(it)
                }

                addSection(content, "SEARCH")
                addSwitch(content, "Show search bar", settings.getDrawerSearchVisible()) {
                    settings.setDrawerSearchVisible(it)
                }
                content.addView(NexisDesign.text(
                    this,
                    "Search filters the installed app list as you type. Sorting and layout preferences are saved automatically.",
                    12f, NexisDesign.mutedTextColor
                ).apply { setPadding(0, dp(4), 0, dp(8)) })

                addSection(content, "GESTURES")
                addSlider(content, "Open gesture sensitivity", 1, 100, settings.getDrawerOpenSensitivity(), 1) {
                    settings.setDrawerOpenSensitivity(it)
                }
                addSlider(content, "Close gesture sensitivity", 1, 100, settings.getDrawerCloseSensitivity(), 1) {
                    settings.setDrawerCloseSensitivity(it)
                }
                content.addView(NexisDesign.text(
                    this,
                    "Higher sensitivity requires a shorter swipe. The drawer follows your finger when opening or closing.",
                    12f, NexisDesign.mutedTextColor
                ).apply { setPadding(0, dp(4), 0, dp(8)) })
            }
            "Widgets" -> {
                addPageHeading("Widgets", "Style the widget containers on your home screen")
                addSection(content, "WIDGET SURFACE")
                addChoiceSetting(content, "Background style",
                    listOf("Soft translucent", "Theme surface", "Accent"),
                    settings.getWidgetBackgroundStyle()) { settings.setWidgetBackgroundStyle(it) }
                addSlider(content, "Background opacity", 0, 100, settings.getWidgetBackgroundOpacity(), 5) {
                    settings.setWidgetBackgroundOpacity(it)
                }
                addSlider(content, "Corner radius", 8, 28, settings.getWidgetCornerRadius(), 1) {
                    settings.setWidgetCornerRadius(it)
                }
                addSwitch(content, "Widget shadow", settings.isWidgetShadowEnabled()) {
                    settings.setWidgetShadowEnabled(it)
                }
                content.addView(NexisDesign.text(this,
                    "These settings style the Nexis container behind each widget. A widget can draw its own background, which may cover the container.",
                    12f, NexisDesign.mutedTextColor
                ).apply { setPadding(0, dp(8), 0, dp(8)) })
            }
            "Search" -> {
                addPageHeading("Search", "Customize the app drawer search field")
                addSection(content, "SEARCH FIELD")
                addChoiceSetting(content, "Background style",
                    listOf("Translucent", "Theme surface", "Accent"),
                    settings.getSearchStyle()) { settings.setSearchStyle(it) }
                addSlider(content, "Field height", 40, 60, settings.getSearchHeight(), 2) {
                    settings.setSearchHeight(it)
                }
                addSlider(content, "Corner radius", 8, 28, settings.getSearchCornerRadius(), 1) {
                    settings.setSearchCornerRadius(it)
                }
                addSwitch(content, "Show settings shortcut", settings.isSearchSettingsButtonVisible()) {
                    settings.setSearchSettingsButtonVisible(it)
                }
                content.addView(NexisDesign.text(this,
                    "Search still filters installed apps as you type. The visibility switch also controls the gear shortcut beside the field.",
                    12f, NexisDesign.mutedTextColor
                ).apply { setPadding(0, dp(8), 0, dp(8)) })
            }
            "System" -> {
                addPageHeading("Status Bar & System", "Customize the system bars while keeping Nexis edge-to-edge behavior unchanged")
                addSection(content, "STATUS BAR")
                addChoiceSetting(content, "Status bar icon appearance",
                    listOf("Automatic", "Light icons", "Dark icons"),
                    settings.getStatusBarIconAppearance()) {
                    settings.setStatusBarIconAppearance(it)
                    showCategory("System")
                }
                addSwitch(content, "Hide status bar", settings.isStatusBarHidden()) {
                    settings.setStatusBarHidden(it)
                }
                addSection(content, "IMMERSIVE MODE")
                addSwitch(content, "Hide navigation bar", settings.isNavigationBarHidden()) {
                    settings.setNavigationBarHidden(it)
                }
                addSwitch(content, "Sticky immersive mode", settings.isImmersiveStickyEnabled()) {
                    settings.setImmersiveStickyEnabled(it)
                }
                content.addView(NexisDesign.text(
                    this,
                    "Immersive mode hides the selected system bars. Swipe from the screen edge to reveal them temporarily. Sticky mode lets Android hide them again after the temporary reveal. Android and Samsung may still show system controls when required. These settings affect the Nexis home screen, not other apps or this settings page.",
                    12f, NexisDesign.mutedTextColor
                ).apply { setPadding(0, dp(8), 0, dp(8)) })
            }
            "Folders" -> {
                addPageHeading("Folders", "Set the default appearance for folders across your home screen")
                addSection(content, "FOLDER PREVIEW")
                addChoiceSetting(content, "Preview layout",
                    listOf("2 × 2 grid", "3 × 3 grid", "Single icon"),
                    settings.getDefaultFolderPreviewStyle()) {
                    settings.setDefaultFolderPreviewStyle(it)
                }
                addSection(content, "FOLDER BACKGROUND")
                addChoiceSetting(content, "Background style",
                    listOf("Theme surface", "Slate", "Accent"),
                    settings.getDefaultFolderAppearance()) {
                    settings.setDefaultFolderAppearance(it)
                }
                addSlider(content, "Corner radius", 10, 28, settings.getDefaultFolderCornerRadius()) {
                    settings.setDefaultFolderCornerRadius(it)
                }
                addSlider(content, "Background opacity", 50, 100, settings.getDefaultFolderOpacity()) {
                    settings.setDefaultFolderOpacity(it)
                }
                content.addView(NexisDesign.text(
                    this,
                    "These defaults apply to existing folders and newly created folders. You can still customize an individual folder from its home screen edit controls.",
                    12f, NexisDesign.mutedTextColor
                ).apply { setPadding(0, dp(8), 0, dp(8)) })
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
            "Icons" -> {
                addPageHeading("Icons", "Choose how app icons look throughout nexis")
                addSwitch(content, "Monochrome icons", settings.isMonochromeIconsEnabled()) {
                    settings.setMonochromeIconsEnabled(it)
                }
                content.addView(NexisDesign.text(
                    this,
                    "Render app icons in grayscale across the home screen, dock, and app drawer. This affects Nexis only.",
                    12f, NexisDesign.mutedTextColor
                ).apply { setPadding(0, dp(4), 0, dp(10)) })
                addSection(content, "ICON PACKS")
                val selectedPackage = settings.getSelectedIconPack()
                val selectedName = if (selectedPackage.isBlank()) {
                    "Default Android icons"
                } else {
                    IconPackManager(this).discover()
                        .firstOrNull { it.packageName == selectedPackage }?.label
                        ?: selectedPackage
                }
                addSection(content, "ACTIVE ICON PACK")
                addActionRow(content, "Selected icon pack", selectedName) {
                    showIconPackPicker()
                }
                addActionRow(content, "Choose icon pack", "Browse compatible packs already installed") {
                    showIconPackPicker()
                }
                content.addView(NexisDesign.text(
                    this,
                    "Nexis supports common ADW and Nova-style icon packs. Apps without a matching icon keep their original artwork.",
                    12f, NexisDesign.mutedTextColor
                ).apply { setPadding(0, dp(8), 0, dp(8)) })
            }
            "Animation" -> {
                addPageHeading("Animation", "Shape how nexis moves, responds, and feels")
                addSection(content, "MOTION STYLE")
                addChoiceSetting(content, "Animation preset",
                    listOf("Smooth", "Spring", "Subtle", "Expressive", "Glide", "Pop", "Fade", "Snap"),
                    settings.getMotionPreset()) {
                    settings.setMotionPreset(it)
                    NexisMotion.configure(this)
                }
                val componentSpeedControls = mutableListOf<Pair<NexisMotion.Component, SeekBar>>()
                val componentAnimationSwitches = mutableListOf<Pair<NexisMotion.Component, Switch>>()

                addSlider(content, "Animation speed", 50, 150, settings.getMotionSpeed(), 5) { value ->
                    settings.setMotionSpeed(value)
                    componentSpeedControls.forEach { (component, slider) ->
                        settings.setMotionSpeed(component, value)
                        slider.progress = ((value - 50) / 5).coerceIn(0, slider.max)
                    }
                    NexisMotion.configure(this)
                }
                addSwitch(content, "Enable animations", settings.getMotionEnabled()) { enabled ->
                    settings.setMotionEnabled(enabled)
                    componentAnimationSwitches.forEach { (component, toggle) ->
                        settings.setMotionComponentEnabled(component, enabled)
                        toggle.isEnabled = enabled
                        toggle.isChecked = enabled
                    }
                    NexisMotion.configure(this)
                }

                val advancedContainer = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    visibility = View.GONE
                }
                val advancedToggle = TextView(this).apply {
                    text = "Advanced settings  ▾"
                    textSize = 14f
                    typeface = android.graphics.Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER_VERTICAL
                    setTextColor(NexisDesign.textColor)
                    setPadding(dp(16), dp(15), dp(16), dp(15))
                    background = NexisDesign.rounded(this@SettingsActivity, NexisDesign.surfaceColor, 16)
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        val expanded = advancedContainer.visibility != View.VISIBLE
                        advancedContainer.visibility = if (expanded) View.VISIBLE else View.GONE
                        text = if (expanded) "Advanced settings  ▴" else "Advanced settings  ▾"
                    }
                }
                content.addView(advancedToggle, LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(12); bottomMargin = dp(8) })
                content.addView(advancedContainer, LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ))
                addSection(advancedContainer, "COMPONENT MOTION")
                advancedContainer.addView(NexisDesign.text(
                    this,
                    "Fine-tune each part of nexis independently. Components inherit the global preset and speed until you change them here. Glide and Snap add directional motion, while Pop and Fade create lighter entrances.",
                    12f, NexisDesign.mutedTextColor
                ).apply { setPadding(0, dp(8), 0, dp(10)) })
                listOf(
                    NexisMotion.Component.HOME to "Home screen",
                    NexisMotion.Component.DRAWER to "App drawer",
                    NexisMotion.Component.DOCK to "Dock",
                    NexisMotion.Component.FOLDER to "Folders",
                    NexisMotion.Component.SETTINGS to "Settings",
                    NexisMotion.Component.PAGE to "Page transitions",
                    NexisMotion.Component.OVERLAY to "Edit panels and overlays",
                    NexisMotion.Component.ICON to "App icons",
                    NexisMotion.Component.DIALOG to "Dialogs"
                ).forEach { (component, label) ->
                    addSection(advancedContainer, label.uppercase())
                    addChoiceSetting(advancedContainer, "$label preset",
                        listOf("Smooth", "Spring", "Subtle", "Expressive", "Glide", "Pop", "Fade", "Snap"),
                        settings.getMotionPreset(component)) {
                        settings.setMotionPreset(component, it)
                        NexisMotion.configure(this)
                    }
                    val componentSpeedSlider = addSlider(
                        advancedContainer, "$label speed", 50, 150, settings.getMotionSpeed(component), 5
                    ) {
                        settings.setMotionSpeed(component, it)
                        NexisMotion.configure(this)
                    }
                    componentSpeedControls.add(component to componentSpeedSlider)

                    val componentAnimationSwitch = addSwitch(
                        advancedContainer,
                        "Enable $label animations",
                        settings.getMotionEnabled() && settings.getMotionComponentEnabled(component)
                    ) {
                        settings.setMotionComponentEnabled(component, it)
                        NexisMotion.configure(this)
                    }
                    componentAnimationSwitch.isEnabled = settings.getMotionEnabled()
                    componentAnimationSwitches.add(component to componentAnimationSwitch)
                }

                addSection(advancedContainer, "LIVE PREVIEW")
                val previewCard = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    background = NexisDesign.rounded(this@SettingsActivity, NexisDesign.surfaceColor, 18)
                    setPadding(dp(16), dp(16), dp(16), dp(16))
                }
                val previewTile = LinearLayout(this).apply {
                    gravity = Gravity.CENTER
                    background = NexisDesign.rounded(this@SettingsActivity, NexisDesign.elevatedSurfaceColor, 16)
                    alpha = 0f
                    scaleX = 0.82f
                    scaleY = 0.82f
                    translationY = dp(14).toFloat()
                    addView(NexisDesign.text(this@SettingsActivity, "nexis", 22f, NexisDesign.textColor, true))
                }
                previewCard.addView(previewTile, LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(104)
                ))
                previewCard.addView(NexisDesign.text(
                    this, "Tap the button to preview your current motion settings",
                    12f, NexisDesign.mutedTextColor
                ).apply { setPadding(0, dp(10), 0, dp(12)) })
                val previewButton = TextView(this).apply {
                    text = "Preview motion"
                    textSize = 14f
                    typeface = android.graphics.Typeface.DEFAULT_BOLD
                    NexisDesign.styleAction(this@SettingsActivity, this, true)
                    setOnClickListener {
                        NexisMotion.reset(previewTile)

                        if (!settings.getMotionEnabled()) {
                            return@setOnClickListener
                        }

                        val startScale: Float
                        val startAlpha: Float
                        val startY: Float
                        when (settings.getMotionPreset()) {
                            1 -> { startScale = 0.62f; startAlpha = 0f; startY = dp(28).toFloat() }
                            2 -> { startScale = 0.96f; startAlpha = 0.25f; startY = dp(4).toFloat() }
                            3 -> { startScale = 0.58f; startAlpha = 0f; startY = dp(38).toFloat() }
                            4 -> { startScale = 0.94f; startAlpha = 0f; startY = dp(32).toFloat() }
                            5 -> { startScale = 0.72f; startAlpha = 0f; startY = dp(8).toFloat() }
                            6 -> { startScale = 1f; startAlpha = 0f; startY = 0f }
                            7 -> { startScale = 0.88f; startAlpha = 0f; startY = dp(22).toFloat() }
                            else -> { startScale = 0.84f; startAlpha = 0f; startY = dp(16).toFloat() }
                        }

                        previewTile.alpha = startAlpha
                        previewTile.scaleX = startScale
                        previewTile.scaleY = startScale
                        previewTile.translationY = startY

                        NexisMotion.enter(previewTile, NexisMotion.Component.SETTINGS)
                            .alpha(1f)
                            .scaleX(1f)
                            .scaleY(1f)
                            .translationY(0f)
                            .setDuration(NexisMotion.durationLong)
                            .start()
                    }
                }
                previewCard.addView(previewButton)
                advancedContainer.addView(previewCard, LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(10) })

                addSection(advancedContainer, "ABOUT")
                advancedContainer.addView(NexisDesign.text(
                    this,
                    "Global motion sets the baseline. Component controls override it for individual areas, and your choices are saved automatically.",
                    13f, NexisDesign.mutedTextColor
                ).apply { setPadding(0, dp(8), 0, dp(8)) })
                addActionRow(advancedContainer, "Reset animation settings", "Restore the default smooth motion profile") {
                    settings.resetMotionSettings()
                    NexisMotion.configure(this)
                    showCategory("Animation")
                }
            }
            "Theme" -> {
                addPageHeading("Theme", "Shape the Nexis experience")
                addSection(content, "YOUR THEMES")
                content.addView(NexisDesign.text(
                    this, "Save your current look, create variations, and switch between your own designs.",
                    12f, NexisDesign.mutedTextColor
                ).apply { setPadding(0, dp(4), 0, dp(8)) })
                addActionRow(content, "Save current theme", "Add this setup to your theme library") {
                    promptSaveTheme()
                }
                addActionRow(content, "Manage saved themes", "Apply, rename, duplicate, or delete saved themes") {
                    showSavedThemes()
                }
                addSection(content, "NEXIS PRESETS")
                content.addView(NexisDesign.text(
                    this, "Choose a complete visual style. You can still fine-tune every color and appearance setting below.",
                    12f, NexisDesign.mutedTextColor
                ).apply { setPadding(0, dp(4), 0, dp(10)) })
                addThemePresets(content)
                addSection(content, "THEME")
                addChoiceSetting(content, "Color theme",
                    listOf("Titanium Dark", "Midnight", "Light"),
                    settings.getThemeMode()) {
                    settings.setThemeMode(it)
                    settings.setCustomThemeEnabled(false)
                    settings.setThemePresetId("custom")
                    NexisDesign.configure(this)
                    NexisDesign.configureSystemBars(this)
                    settings.requestThemeRefresh()
                }
                addChoiceSetting(content, "Accent color",
                    listOf("Titanium", "Ice Blue", "Violet", "Amber", "Mint", "Rose"),
                    settings.getAccentPreset()) {
                    settings.setAccentPreset(it)
                    settings.setCustomThemeEnabled(false)
                    settings.setThemePresetId("custom")
                    NexisDesign.configure(this)
                    NexisDesign.configureSystemBars(this)
                    settings.requestThemeRefresh()
                }

                addSection(content, "ICON SHAPES")
                addChoiceSetting(content, "App icon shape",
                    IconShapeMask.labels,
                    settings.getIconShape()) {
                    settings.setIconShape(it)
                }
                addIconShapePreview(content)

                addSection(content, "INTERFACE")
                addChoiceSetting(content, "Corner style",
                    listOf("Compact", "Balanced", "Soft"),
                    settings.getInterfaceCornerStyle()) {
                    settings.setInterfaceCornerStyle(it)
                    settings.setThemePresetId("custom")
                    NexisDesign.configure(this)
                    settings.requestThemeRefresh()
                }

                addSlider(content, "Overall corner radius", 70, 140, settings.getInterfaceRadiusScale(), 5) {
                    settings.setInterfaceRadiusScale(it)
                    settings.setThemePresetId("custom")
                    NexisDesign.configure(this)
                    settings.requestThemeRefresh()
                }
                content.addView(NexisDesign.text(
                    this,
                    "Adjusts the roundness of shared Nexis surfaces while preserving your selected corner style. The new scale is applied as screens refresh.",
                    12f, NexisDesign.mutedTextColor
                ).apply { setPadding(0, dp(0), 0, dp(10)) })

                addSection(content, "CUSTOM THEME")
                content.addView(NexisDesign.text(
                    this,
                    "Start with any preset, then fine-tune the colors used throughout Nexis. Changes are saved automatically.",
                    13f,
                    NexisDesign.mutedTextColor
                ).apply { setPadding(0, dp(8), 0, dp(10)) })
                addCustomColorRow(content, "Accent color", "accent", NexisDesign.accentColor)
                addCustomColorRow(content, "Background", "background", NexisDesign.backgroundColor)
                addCustomColorRow(content, "Surface", "surface", NexisDesign.surfaceColor)
                addCustomColorRow(content, "Elevated surface", "elevated", NexisDesign.elevatedSurfaceColor)
                addCustomColorRow(content, "Button color", "button", NexisDesign.buttonColor)
                addCustomColorRow(content, "Primary text", "text", NexisDesign.textColor)
                addCustomColorRow(content, "Secondary text", "muted", NexisDesign.mutedTextColor)
                addCustomColorRow(content, "Dividers", "divider", NexisDesign.dividerColor)
                addCustomColorRow(content, "Danger / remove", "danger", NexisDesign.dangerColor)
                addCustomColorRow(content, "Section labels", "section", NexisDesign.sectionTextColor)
                addCustomColorRow(content, "Selected controls", "selected", NexisDesign.selectedColor)
                addCustomColorRow(content, "Resize handles", "handle", NexisDesign.handleColor)
                addSection(content, "LIVE THEME PREVIEW")
                addThemePreview(content)

                addActionRow(content, "Reset color palette", "Restore the selected preset colors") {
                    settings.setCustomThemeEnabled(false)
                    settings.clearCustomThemeColors()
                    settings.setThemePresetId("custom")
                    applyThemeRefresh()
                }
                addActionRow(content, "Reset interface appearance", "Restore default corner style and radius") {
                    settings.setInterfaceCornerStyle(1)
                    settings.setInterfaceRadiusScale(100)
                    applyThemeRefresh()
                }

                addSection(content, "HOME SCREEN")
                addChoiceSetting(content, "Home background",
                    listOf("Wallpaper", "Solid surface"),
                    settings.getHomeBackgroundStyle()) {
                    settings.setHomeBackgroundStyle(it)
                    settings.requestThemeRefresh()
                }

                addSection(content, "DOCK")
                addChoiceSetting(content, "Dock appearance",
                    listOf("Frosted glass", "Solid", "Minimal"),
                    settings.getDockStyle()) {
                    settings.setDockStyle(it)
                    NexisDesign.configure(this)
                    settings.requestThemeRefresh()
                }
                addSlider(content, "Dock opacity", 40, 100, settings.getDockOpacity()) {
                    settings.setDockOpacity(it)
                    NexisDesign.configure(this)
                    settings.requestThemeRefresh()
                }
                addActionRow(content, "Reset dock appearance", "Restore frosted glass and default opacity") {
                    settings.setDockStyle(0)
                    settings.setDockOpacity(82)
                    applyThemeRefresh()
                }

                addSection(content, "APP DRAWER")
                addSlider(content, "Drawer background opacity", 40, 100, settings.getDrawerOpacity()) {
                    settings.setDrawerOpacity(it)
                    NexisDesign.configure(this)
                    settings.requestThemeRefresh()
                }
                addActionRow(content, "Reset drawer appearance", "Restore default background opacity") {
                    settings.setDrawerOpacity(86)
                    applyThemeRefresh()
                }
                addActionRow(content, "Reset entire theme", "Restore the default Titanium setup") {
                    android.app.AlertDialog.Builder(this)
                        .setTitle("Reset entire theme?")
                        .setMessage("This restores the default Titanium colors, interface, home background, dock, and drawer appearance.")
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Reset") { _, _ -> resetEntireTheme() }
                        .showNexis()
                }

                addComingSoonCard(
                    "Applied across Nexis",
                    "Theme colors, accents, and shared components are centralized so redesigned screens stay visually consistent."
                )
            }
        }

        NexisMotion.enter(content, NexisMotion.Component.SETTINGS)
            .alpha(1f)
            .translationX(0f)
            .translationY(0f)
            .setDuration(NexisMotion.duration(180L, NexisMotion.Component.SETTINGS))
            .start()
    }


    private fun android.app.AlertDialog.Builder.showNexis(): android.app.AlertDialog {
        val dialog = create()
        dialog.setOnShowListener {
            NexisDesign.styleDialog(this@SettingsActivity, dialog)
        }
        dialog.show()
        return dialog
    }

    private fun currentThemeSnapshot(): org.json.JSONObject {
        val colors = org.json.JSONObject()
        mapOf(
            "background" to NexisDesign.backgroundColor, "surface" to NexisDesign.surfaceColor,
            "elevated" to NexisDesign.elevatedSurfaceColor, "accent" to NexisDesign.accentColor,
            "button" to NexisDesign.buttonColor, "text" to NexisDesign.textColor,
            "muted" to NexisDesign.mutedTextColor, "divider" to NexisDesign.dividerColor,
            "danger" to NexisDesign.dangerColor, "section" to NexisDesign.sectionTextColor,
            "selected" to NexisDesign.selectedColor, "handle" to NexisDesign.handleColor
        ).forEach { (key, value) -> colors.put(key, String.format("#%08X", value)) }
        return org.json.JSONObject().apply {
            put("mode", settings.getThemeMode()); put("accentPreset", settings.getAccentPreset())
            put("radius", settings.getInterfaceRadiusScale()); put("cornerStyle", settings.getInterfaceCornerStyle())
            put("homeBackground", settings.getHomeBackgroundStyle()); put("dockStyle", settings.getDockStyle())
            put("dockOpacity", settings.getDockOpacity()); put("drawerOpacity", settings.getDrawerOpacity())
            put("customEnabled", settings.isCustomThemeEnabled()); put("colors", colors)
        }
    }

    private fun promptSaveTheme(duplicate: org.json.JSONObject? = null) {
        val input = EditText(this).apply {
            setSingleLine(true); hint = "Theme name"
            setText(if (duplicate == null) "" else "Copy of " + duplicate.optString("name", "My theme"))
            NexisDesign.styleInput(this@SettingsActivity, this)
        }
        val wrap = LinearLayout(this).apply {
            setPadding(dp(20), dp(8), dp(20), 0); addView(input)
        }
        val dialog = android.app.AlertDialog.Builder(this)
            .setTitle(if (duplicate == null) "Save theme" else "Duplicate theme")
            .setView(wrap).setNegativeButton("Cancel", null).setPositiveButton("Save", null).create()
        dialog.setOnShowListener {
            NexisDesign.styleDialog(this, dialog)
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val name = input.text.toString().trim()
                if (name.isBlank()) { input.error = "Enter a theme name"; return@setOnClickListener }
                val library = try { org.json.JSONArray(settings.getSavedThemeLibrary()) } catch (_: Exception) { org.json.JSONArray() }
                if ((0 until library.length()).any { library.optJSONObject(it)?.optString("name")?.equals(name, true) == true }) {
                    input.error = "A theme with that name already exists"; return@setOnClickListener
                }
                val snapshot = duplicate?.optJSONObject("snapshot") ?: currentThemeSnapshot()
                library.put(org.json.JSONObject().put("name", name).put("snapshot", org.json.JSONObject(snapshot.toString())))
                settings.setSavedThemeLibrary(library.toString())
                dialog.dismiss(); showCategory("Theme")
            }
        }
        dialog.show()
    }

    private fun showSavedThemes() {
        val library = try { org.json.JSONArray(settings.getSavedThemeLibrary()) } catch (_: Exception) { org.json.JSONArray() }
        if (library.length() == 0) {
            android.app.AlertDialog.Builder(this).setTitle("Your themes")
                .setMessage("You haven't saved any themes yet. Save your current setup to build your own theme library.")
                .setPositiveButton("Got it", null).showNexis()
            return
        }
        val names = Array(library.length()) { i -> library.optJSONObject(i)?.optString("name", "Untitled theme") ?: "Untitled theme" }
        android.app.AlertDialog.Builder(this).setTitle("Your themes")
            .setItems(names) { _, index -> showSavedThemeActions(index) }
            .setNegativeButton("Close", null).showNexis()
    }

    private fun showSavedThemeActions(index: Int) {
        val library = try { org.json.JSONArray(settings.getSavedThemeLibrary()) } catch (_: Exception) { org.json.JSONArray() }
        val entry = library.optJSONObject(index) ?: return
        val name = entry.optString("name", "Saved theme")
        android.app.AlertDialog.Builder(this).setTitle(name)
            .setItems(arrayOf("Apply", "Rename", "Duplicate", "Delete")) { _, choice ->
                when (choice) {
                    0 -> {
                        applyThemeSnapshot(entry.optJSONObject("snapshot") ?: return@setItems)
                        Toast.makeText(this, "Theme applied", Toast.LENGTH_SHORT).show()
                    }
                    1 -> renameSavedTheme(index, entry)
                    2 -> promptSaveTheme(entry)
                    3 -> android.app.AlertDialog.Builder(this).setTitle("Delete $name?")
                        .setMessage("This saved theme will be removed from your library.")
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Delete") { _, _ ->
                            val updated = org.json.JSONArray()
                            for (i in 0 until library.length()) if (i != index) updated.put(library.getJSONObject(i))
                            settings.setSavedThemeLibrary(updated.toString())
                            showCategory("Theme")
                        }.showNexis()
                }
            }.setNegativeButton("Back") { _, _ -> showSavedThemes() }.showNexis()
    }

    private fun renameSavedTheme(index: Int, entry: org.json.JSONObject) {
        val input = EditText(this).apply {
            setSingleLine(true); setText(entry.optString("name")); NexisDesign.styleInput(this@SettingsActivity, this)
        }
        android.app.AlertDialog.Builder(this).setTitle("Rename theme").setView(input)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isNotBlank()) {
                    val library = org.json.JSONArray(settings.getSavedThemeLibrary())
                    entry.put("name", name); library.put(index, entry)
                    settings.setSavedThemeLibrary(library.toString())
                    showCategory("Theme")
                }
            }.showNexis()
    }

    private fun applyThemeSnapshot(snapshot: org.json.JSONObject) {
        settings.setThemeMode(snapshot.optInt("mode", 0))
        settings.setAccentPreset(snapshot.optInt("accentPreset", 0))
        settings.setThemePresetId("custom")
        settings.setInterfaceRadiusScale(snapshot.optInt("radius", 100))
        settings.setInterfaceCornerStyle(snapshot.optInt("cornerStyle", 1))
        settings.setHomeBackgroundStyle(snapshot.optInt("homeBackground", 0))
        settings.setDockStyle(snapshot.optInt("dockStyle", 0))
        settings.setDockOpacity(snapshot.optInt("dockOpacity", 82))
        settings.setDrawerOpacity(snapshot.optInt("drawerOpacity", 86))
        settings.clearCustomThemeColors()
        val colors = snapshot.optJSONObject("colors") ?: org.json.JSONObject()
        listOf("background", "surface", "elevated", "accent", "button", "text", "muted", "divider", "danger", "section", "selected", "handle")
            .forEach { key -> colors.optString(key, "").takeIf { it.isNotBlank() }?.let { settings.setCustomThemeColor(key, it) } }
        settings.setCustomThemeEnabled(snapshot.optBoolean("customEnabled", true))
        applyThemeRefresh()
    }

    private fun applyThemeRefresh() {
        NexisDesign.configure(this)
        NexisDesign.configureSystemBars(this)
        settings.requestThemeRefresh()
        buildSettings()
    }

    private fun resetEntireTheme() {
        val titanium = themePresets.first { it.id == "titanium" }
        settings.setThemeMode(titanium.mode); settings.setAccentPreset(titanium.accent)
        settings.clearCustomThemeColors()
        titanium.colors.forEach { (key, value) -> settings.setCustomThemeColor(key, value) }
        settings.setCustomThemeEnabled(true); settings.setThemePresetId(titanium.id)
        settings.setInterfaceCornerStyle(titanium.cornerStyle); settings.setInterfaceRadiusScale(titanium.radiusScale)
        settings.setHomeBackgroundStyle(0); settings.setDockStyle(0); settings.setDockOpacity(82); settings.setDrawerOpacity(86)
        applyThemeRefresh()
    }

    private fun addThemePresets(parent: LinearLayout) {
        val scroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
        }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val activePreset = settings.getThemePresetId()
        themePresets.forEach { preset ->
            val selected = activePreset == preset.id
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), dp(12), dp(12), dp(12))
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(Color.parseColor(preset.colors["surface"]!!))
                    cornerRadius = dp(16).toFloat()
                    setStroke(dp(if (selected) 2 else 1),
                        if (selected) Color.parseColor(preset.colors["accent"]!!) else NexisDesign.dividerColor)
                }
                isClickable = true
                isFocusable = true
                setOnClickListener { applyThemePreset(preset) }
            }
            val preview = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                background = NexisDesign.rounded(this@SettingsActivity, Color.parseColor(preset.colors["background"]!!), 9)
                setPadding(dp(7), dp(7), dp(7), dp(7))
                gravity = Gravity.CENTER_VERTICAL
            }
            listOf("accent", "elevated", "button").forEach { key ->
                val swatch = View(this).apply {
                    background = NexisDesign.rounded(this@SettingsActivity, Color.parseColor(preset.colors[key]!!), 5)
                }
                preview.addView(swatch, LinearLayout.LayoutParams(0, dp(24), 1f).apply { marginEnd = dp(5) })
            }
            card.addView(preview, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(38)))
            card.addView(NexisDesign.text(this, preset.name, 14f, Color.parseColor(preset.colors["text"]!!), true)
                .apply { setPadding(0, dp(10), 0, dp(2)) })
            card.addView(NexisDesign.text(this, preset.description, 11f, Color.parseColor(preset.colors["muted"]!!))
                .apply { minHeight = dp(30) })
            card.addView(NexisDesign.text(this, if (selected) "ACTIVE" else "TAP TO APPLY", 9f,
                Color.parseColor(preset.colors["accent"]!!), true).apply { setPadding(0, dp(8), 0, 0) })
            row.addView(card, LinearLayout.LayoutParams(dp(154), ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { marginEnd = dp(9) })
        }
        scroll.addView(row)
        parent.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(16) })
    }

    private fun applyThemePreset(preset: ThemePreset) {
        settings.setThemeMode(preset.mode)
        settings.setAccentPreset(preset.accent)
        settings.clearCustomThemeColors()
        preset.colors.forEach { (key, value) -> settings.setCustomThemeColor(key, value) }
        settings.setCustomThemeEnabled(true)
        settings.setThemePresetId(preset.id)
        settings.setDockStyle(preset.dockStyle)
        settings.setDockOpacity(preset.dockOpacity)
        settings.setDrawerOpacity(preset.drawerOpacity)
        settings.setInterfaceCornerStyle(preset.cornerStyle)
        settings.setInterfaceRadiusScale(preset.radiusScale)
        settings.setHomeBackgroundStyle(0)
        NexisDesign.configure(this)
        settings.requestThemeRefresh()
        NexisDesign.configureSystemBars(this)
        buildSettings()
    }

    private fun addThemePreview(parent: LinearLayout) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = NexisDesign.rounded(this@SettingsActivity, NexisDesign.surfaceColor, 20)
            setPadding(dp(16), dp(15), dp(16), dp(16))
        }

        val heading = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        heading.addView(NexisDesign.text(
            this, "nexis", 19f, NexisDesign.textColor, true
        ), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        heading.addView(NexisDesign.text(
            this, when (settings.getThemeMode()) {
                1 -> "MIDNIGHT"
                2 -> "LIGHT"
                else -> "TITANIUM"
            }, 10f, NexisDesign.accentColor, true
        ))
        card.addView(heading)

        card.addView(NexisDesign.text(
            this, "A preview of your current interface palette",
            12f, NexisDesign.mutedTextColor
        ).apply { setPadding(0, dp(3), 0, dp(13)) })

        val sample = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = NexisDesign.rounded(this@SettingsActivity, NexisDesign.elevatedSurfaceColor, 16)
            setPadding(dp(13), dp(12), dp(13), dp(12))
        }
        sample.addView(NexisDesign.text(
            this, "Workspace card", 14f, NexisDesign.textColor, true
        ))
        sample.addView(NexisDesign.text(
            this, "Your colors carry across Nexis",
            12f, NexisDesign.mutedTextColor
        ).apply { setPadding(0, dp(3), 0, dp(10)) })

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val primary = TextView(this).apply {
            text = "Primary action"
            textSize = 12f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(NexisDesign.textColor)
            background = NexisDesign.rounded(this@SettingsActivity, NexisDesign.buttonColor, 11)
            setPadding(dp(12), dp(9), dp(12), dp(9))
        }
        actions.addView(primary)
        val selected = TextView(this).apply {
            text = "Selected"
            textSize = 12f
            setTextColor(NexisDesign.accentColor)
            background = NexisDesign.rounded(this@SettingsActivity, NexisDesign.selectedColor, 11)
            setPadding(dp(12), dp(9), dp(12), dp(9))
        }
        actions.addView(selected, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { marginStart = dp(8) })
        sample.addView(actions)
        card.addView(sample)

        val swatches = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(13), 0, 0)
        }
        listOf(
            NexisDesign.accentColor,
            NexisDesign.backgroundColor,
            NexisDesign.surfaceColor,
            NexisDesign.elevatedSurfaceColor,
            NexisDesign.buttonColor,
            NexisDesign.selectedColor,
            NexisDesign.handleColor,
            NexisDesign.sectionTextColor,
            NexisDesign.dividerColor
        ).forEach { color ->
            val swatch = View(this).apply {
                background = NexisDesign.rounded(this@SettingsActivity, color, 8)
            }
            swatches.addView(swatch, LinearLayout.LayoutParams(0, dp(25), 1f).apply {
                marginEnd = dp(6)
            })
        }
        card.addView(swatches)
        parent.addView(card, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(8) })
    }

    private fun showIconPackPicker() {
        val packs = IconPackManager(this).discover()
        if (packs.isEmpty()) {
            val dialog = android.app.AlertDialog.Builder(this)
                .setTitle("No icon packs found")
                .setMessage("Install an icon pack that supports ADW or Nova Launcher, then return here.")
                .setPositiveButton("OK", null)
                .create()
            dialog.setOnShowListener { NexisDesign.styleDialog(this, dialog) }
            dialog.show()
            return
        }

        val selectedPackage = settings.getSelectedIconPack()
        val labels = (listOf("Default Android icons") + packs.map { it.label }).toTypedArray()
        val selected = if (selectedPackage.isBlank()) 0 else
            (packs.indexOfFirst { it.packageName == selectedPackage } + 1).coerceAtLeast(0)

        val dialog = android.app.AlertDialog.Builder(this)
            .setTitle("Choose icon pack")
            .setSingleChoiceItems(labels, selected) { shown, which ->
                settings.setSelectedIconPack(if (which == 0) "" else packs[which - 1].packageName)
                shown.dismiss()
                buildSettings()
            }
            .setNegativeButton("Cancel", null)
            .create()
        dialog.setOnShowListener { NexisDesign.styleDialog(this, dialog) }
        dialog.show()
    }

    private fun addIconShapePreview(parent: LinearLayout) {
        val scroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        IconShapeMask.labels.forEachIndexed { index, label ->
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(8), dp(10), dp(8), dp(8))
            }
            val icon = ImageView(this).apply {
                setImageDrawable(IconShapeMask.previewDrawable(index))
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
            item.addView(icon, LinearLayout.LayoutParams(dp(48), dp(48)))
            item.addView(NexisDesign.text(this, label, 10f, NexisDesign.mutedTextColor).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(5), 0, 0)
            })
            row.addView(item, LinearLayout.LayoutParams(dp(72), ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        scroll.addView(row)
        parent.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(8) })
    }

    private fun addCustomColorRow(parent: LinearLayout, label: String, key: String, color: Int) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = NexisDesign.rounded(this@SettingsActivity, NexisDesign.surfaceColor, 14)
            setPadding(dp(14), dp(11), dp(14), dp(11))
            isClickable = true
            isFocusable = true
        }
        val swatch = View(this).apply {
            background = NexisDesign.rounded(this@SettingsActivity, color, 10)
        }
        row.addView(swatch, LinearLayout.LayoutParams(dp(34), dp(34)))
        val name = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, 0, 0)
        }
        name.addView(NexisDesign.text(this, label, 14f, NexisDesign.textColor, true))
        name.addView(NexisDesign.text(this, String.format("#%06X", 0xFFFFFF and color), 12f, NexisDesign.mutedTextColor))
        row.addView(name, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.setOnClickListener { showColorEditor(label, key, color) }
        parent.addView(row, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(7) })
    }

    private fun showColorEditor(label: String, key: String, currentColor: Int) {
        val wheel = ColorWheelView(this, currentColor)
        val preview = View(this).apply {
            background = NexisDesign.rounded(this@SettingsActivity, currentColor, 12)
        }
        val hexInput = EditText(this).apply {
            setSingleLine(true)
            hint = "#RRGGBB"
            setText(String.format("#%06X", 0xFFFFFF and currentColor))
            NexisDesign.styleInput(this@SettingsActivity, this)
        }
        var syncing = false
        fun updatePreview(color: Int, updateText: Boolean) {
            preview.background = NexisDesign.rounded(this, color, 12)
            if (updateText && !syncing) {
                syncing = true
                hexInput.setText(String.format("#%06X", 0xFFFFFF and color))
                hexInput.setSelection(hexInput.text.length)
                syncing = false
            }
        }
        wheel.onColorChanged = { color -> updatePreview(color, true) }
        hexInput.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                if (syncing) return
                val raw = s?.toString()?.trim().orEmpty()
                if (raw.matches(Regex("^#?[0-9a-fA-F]{6}$"))) {
                    try {
                        val parsed = Color.parseColor(if (raw.startsWith("#")) raw else "#$raw")
                        wheel.setColor(parsed)
                        updatePreview(parsed, false)
                    } catch (_: IllegalArgumentException) {}
                }
            }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })

        val previewRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(preview, LinearLayout.LayoutParams(dp(42), dp(42)))
            addView(hexInput, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                .apply { marginStart = dp(12) })
        }
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
            addView(wheel, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(260)
            ))
            addView(previewRow, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) })
            addView(NexisDesign.text(
                this@SettingsActivity,
                "Choose a shade on the wheel, or enter a hex value",
                12f,
                NexisDesign.mutedTextColor
            ).apply { setPadding(0, dp(8), 0, 0) })
        }
        val dialog = android.app.AlertDialog.Builder(this)
            .setTitle(label)
            .setView(container)
            .setNegativeButton("Cancel", null)
            .setNeutralButton("Copy hex", null)
            .setPositiveButton("Apply", null)
            .create()
        dialog.setOnShowListener {
            NexisDesign.styleDialog(this, dialog)
            dialog.getButton(android.app.AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                val hex = String.format("#%06X", 0xFFFFFF and wheel.selectedColor)
                val clipboard = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Theme color", hex))
                dialog.getButton(android.app.AlertDialog.BUTTON_NEUTRAL).text = "Copied"
            }
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val raw = hexInput.text.toString().trim()
                val normalized = if (raw.startsWith("#")) raw else "#$raw"
                try {
                    val parsed = Color.parseColor(normalized)
                    settings.setCustomThemeColor(key, String.format("#%08X", parsed))
                    settings.setCustomThemeEnabled(true)
                    settings.setThemePresetId("custom")
                    NexisDesign.configure(this)
                    NexisDesign.configureSystemBars(this)
                    settings.requestThemeRefresh()
                    dialog.dismiss()
                    buildSettings()
                } catch (_: IllegalArgumentException) {
                    hexInput.error = "Enter a valid hex color"
                }
            }
        }
        dialog.show()
    }

    private class ColorWheelView(
        context: android.content.Context,
        initialColor: Int
    ) : View(context) {
        private val hsv = FloatArray(3)
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val bounds = RectF()
        var onColorChanged: ((Int) -> Unit)? = null
        val selectedColor: Int get() = Color.HSVToColor(hsv)

        init {
            Color.colorToHSV(initialColor, hsv)
            isFocusable = true
            contentDescription = "Color wheel picker"
        }

        fun setColor(color: Int) {
            Color.colorToHSV(color, hsv)
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val size = minOf(width, height).toFloat()
            val cx = width / 2f
            val cy = height / 2f
            val radius = size * 0.39f
            val stroke = size * 0.075f
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = stroke
            paint.shader = SweepGradient(cx, cy, intArrayOf(
                Color.RED, Color.YELLOW, Color.GREEN, Color.CYAN,
                Color.BLUE, Color.MAGENTA, Color.RED
            ), null)
            canvas.drawCircle(cx, cy, radius, paint)
            paint.shader = null

            val half = size * 0.235f
            bounds.set(cx - half, cy - half, cx + half, cy + half)
            paint.style = Paint.Style.FILL
            paint.color = Color.HSVToColor(floatArrayOf(hsv[0], 1f, 1f))
            canvas.drawRoundRect(bounds, size * 0.025f, size * 0.025f, paint)

            paint.shader = LinearGradient(
                bounds.left, bounds.top, bounds.right, bounds.top,
                Color.WHITE, Color.TRANSPARENT, Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(bounds, size * 0.025f, size * 0.025f, paint)
            paint.shader = LinearGradient(
                bounds.left, bounds.top, bounds.left, bounds.bottom,
                Color.TRANSPARENT, Color.BLACK, Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(bounds, size * 0.025f, size * 0.025f, paint)
            paint.shader = null

            val selectorX = bounds.left + hsv[1] * bounds.width()
            val selectorY = bounds.bottom - hsv[2] * bounds.height()
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = dp(2).toFloat()
            paint.color = Color.WHITE
            canvas.drawCircle(selectorX, selectorY, dp(7).toFloat(), paint)
            paint.color = Color.BLACK
            paint.strokeWidth = dp(1).toFloat()
            canvas.drawCircle(selectorX, selectorY, dp(8).toFloat(), paint)

            val angle = Math.toRadians(hsv[0].toDouble())
            val ringX = cx + kotlin.math.cos(angle).toFloat() * radius
            val ringY = cy + kotlin.math.sin(angle).toFloat() * radius
            paint.style = Paint.Style.FILL
            paint.color = Color.WHITE
            canvas.drawCircle(ringX, ringY, stroke * 0.72f, paint)
            paint.color = Color.HSVToColor(floatArrayOf(hsv[0], 1f, 1f))
            canvas.drawCircle(ringX, ringY, stroke * 0.48f, paint)
        }

        override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
            val size = minOf(width, height).toFloat()
            val cx = width / 2f
            val cy = height / 2f
            val dx = event.x - cx
            val dy = event.y - cy
            val distance = kotlin.math.sqrt(dx * dx + dy * dy)
            val radius = size * 0.39f
            val half = size * 0.235f
            when (event.action) {
                android.view.MotionEvent.ACTION_DOWN,
                android.view.MotionEvent.ACTION_MOVE -> {
                    if (distance in (radius - size * 0.09f)..(radius + size * 0.09f)) {
                        hsv[0] = ((Math.toDegrees(kotlin.math.atan2(dy, dx).toDouble()).toFloat() + 360f) % 360f)
                    } else if (kotlin.math.abs(dx) <= half && kotlin.math.abs(dy) <= half) {
                        hsv[1] = ((dx + half) / (half * 2f)).coerceIn(0f, 1f)
                        hsv[2] = (1f - (dy + half) / (half * 2f)).coerceIn(0f, 1f)
                    }
                    invalidate()
                    onColorChanged?.invoke(selectedColor)
                    return true
                }
                android.view.MotionEvent.ACTION_UP -> {
                    performClick()
                    return true
                }
            }
            return true
        }

        override fun performClick(): Boolean {
            super.performClick()
            return true
        }

        private fun dp(value: Int): Int =
            (value * resources.displayMetrics.density).toInt()
    }

    private fun addActionRow(
        parent: LinearLayout,
        title: String,
        subtitle: String,
        showChevron: Boolean = false,
        action: () -> Unit
    ) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(13), dp(14), dp(13))
            isClickable = true
            isFocusable = true
            background = NexisDesign.interactiveSurface(
                this@SettingsActivity, android.graphics.Color.TRANSPARENT, 0
            )
            setOnClickListener { action() }
        }
        val iconRes = when (title) {
            "Home Screen" -> R.drawable.ic_home
            "Dock" -> R.drawable.ic_shelf_auto_hide
            "App Drawer" -> R.drawable.ic_apps
            "Folders" -> R.drawable.ic_folder_open
            "Gestures" -> R.drawable.ic_gesture
            "Status Bar & System" -> R.drawable.ic_computer
            "Widgets" -> R.drawable.ic_widgets
            "Search" -> R.drawable.ic_info
            "App menu" -> R.drawable.ic_edit
            "Theme" -> R.drawable.ic_done
            "Animation" -> R.drawable.ic_add
            else -> 0
        }
        if (iconRes != 0) {
            val icon = ImageView(this).apply {
                setImageResource(iconRes)
                imageTintList = android.content.res.ColorStateList.valueOf(NexisDesign.accentColor)
            }
            row.addView(icon, LinearLayout.LayoutParams(dp(22), dp(22)).apply { marginEnd = dp(12) })
        }
        val labels = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        labels.addView(NexisDesign.text(this@SettingsActivity, title, 14f, NexisDesign.textColor, true))
        labels.addView(NexisDesign.text(this@SettingsActivity, subtitle, 12f, NexisDesign.mutedTextColor).apply {
            setPadding(0, dp(3), 0, 0)
        })
        row.addView(labels, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (showChevron) {
            row.addView(NexisDesign.text(
                this@SettingsActivity, "›", 23f, NexisDesign.mutedTextColor
            ).apply { gravity = Gravity.CENTER })
        }
        addGroupedItem(parent, row)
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
        row.setOnClickListener {
            val dialog = android.app.AlertDialog.Builder(this)
                .setTitle(label)
                .setSingleChoiceItems(options.toTypedArray(), selected) { shown, which ->
                    shown.dismiss()
                    onSelected(which)
                    NexisDesign.configure(this)
                    NexisDesign.configureSystemBars(this)
                    buildSettings()
                }
                .setNegativeButton("Cancel", null)
                .create()
            dialog.setOnShowListener { NexisDesign.styleDialog(this, dialog) }
            dialog.show()
        }
        addGroupedItem(parent, row)
    }

    private fun addInfoRow(parent: LinearLayout, label: String, value: String) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        row.addView(NexisDesign.text(this, label, 12f, NexisDesign.mutedTextColor))
        row.addView(NexisDesign.text(this, value, 14f, NexisDesign.textColor)
            .apply { setPadding(0, dp(4), 0, 0) })
        addGroupedItem(parent, row)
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
    }

    private fun settingsGroup(parent: LinearLayout): LinearLayout {
        return (parent.getChildAt(parent.childCount - 1) as? LinearLayout)
            ?.takeIf { it.tag == "nexis_settings_group" } ?: LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                tag = "nexis_settings_group"
                background = NexisDesign.rounded(this@SettingsActivity, NexisDesign.surfaceColor, 16)
                clipToOutline = true
                parent.addView(this, LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(10) })
            }
    }

    private fun addGroupedItem(parent: LinearLayout, item: View) {
        val group = settingsGroup(parent)
        if (group.childCount > 0) {
            val separator = View(this).apply { setBackgroundColor(NexisDesign.dividerColor) }
            group.addView(separator, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1)
            ).apply {
                marginStart = dp(14)
                marginEnd = dp(14)
            })
        }
        group.addView(item, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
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
    ): SeekBar {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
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
        addGroupedItem(parent, container)
        return slider
    }

    private fun addSwitch(
        parent: LinearLayout,
        label: String,
        initialValue: Boolean,
        onChanged: (Boolean) -> Unit
    ): Switch {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(7), dp(14), dp(7))
        }
        val toggle = Switch(this).apply {
            text = label
            textSize = 14f
            setTextColor(NexisDesign.textColor)
            isChecked = initialValue
            setOnCheckedChangeListener { _, checked -> onChanged(checked) }
        }
        row.addView(toggle, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        addGroupedItem(parent, row)
        return toggle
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
                setPadding(dp(14), dp(7), dp(14), dp(7))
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
            addGroupedItem(parent, row)
        }
    }
}
