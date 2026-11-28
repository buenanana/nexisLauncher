package com.nexis.launcher

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.content.Context
import android.content.ClipData
import android.content.Intent
import android.content.pm.ResolveInfo
import android.graphics.Color
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.LayerDrawable
import android.app.WallpaperManager
import android.renderscript.Allocation
import android.renderscript.Element
import android.renderscript.RenderScript
import android.renderscript.ScriptIntrinsicBlur
import android.view.ViewOutlineProvider
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.*
import android.text.TextWatcher
import android.text.Editable
import android.text.TextUtils
import kotlin.math.abs

class MainActivity : Activity() {

    private val panelColor = Color.rgb(43, 47, 56)
    private val textColor = Color.WHITE
    private val mutedColor = Color.LTGRAY

    private lateinit var settings: LauncherSettings

    private lateinit var root: FrameLayout
    private lateinit var home: LinearLayout
    private lateinit var drawer: FrameLayout
    private lateinit var editOverlay: FrameLayout
    private lateinit var pageContainer: HomeSwipeLayout
    private lateinit var pageIndicator: TextView
    private lateinit var appGrid: GridLayout
    private lateinit var search: EditText
    private lateinit var emptyMessage: TextView

    private var currentPage = 0
    private var blurredWallpaper: Bitmap? = null

    private val wallpaperPermissionRequest = 4101

    private val totalPages: Int
        get() = settings.getPageCount()

    private var drawerOpen = false
    private var editPanelOpen = false
    private var navigatingPage = false
    private var refreshOnResume = false

    private val animationDuration = 150L

    private val apps: List<ResolveInfo> by lazy {
        packageManager.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(
                Intent.CATEGORY_LAUNCHER
            ), 0
        ).filter {
            it.activityInfo.packageName != packageName &&
            !settings.isAppHidden(it.activityInfo.packageName)
        }.sortedBy {
            it.loadLabel(packageManager).toString().lowercase()
        }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private fun rounded(color: Int, radius: Int): GradientDrawable {
        return GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
        }
    }

    private fun createAppIcon(info: ResolveInfo): ImageView {
        return ImageView(this).apply {
            setImageDrawable(info.loadIcon(packageManager))
            scaleType = ImageView.ScaleType.FIT_CENTER
            adjustViewBounds = true
            setPadding(0, 0, 0, 0)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        settings = LauncherSettings(this)

        currentPage = settings.getCurrentPage()
            .coerceIn(0, totalPages - 1)

        if (android.os.Build.VERSION.SDK_INT < 33 &&
            checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            blurredWallpaper = createBlurredWallpaper()
        } else if (android.os.Build.VERSION.SDK_INT < 33) {
            requestPermissions(
                arrayOf(android.Manifest.permission.READ_EXTERNAL_STORAGE),
                wallpaperPermissionRequest
            )
        }

        window.addFlags(
            WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER
        )

        window.setBackgroundDrawableResource(
            android.R.color.transparent
        )

        buildHome()
        buildDrawer()

        root = FrameLayout(this).apply {
            setBackgroundColor(Color.TRANSPARENT)

            addView(
                home,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )

            addView(
                drawer,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
        }

        drawer.visibility = View.GONE

        buildEditPanel()

        setContentView(root)
        updatePage()
    }

    private fun createBlurredWallpaper(): Bitmap? {
        var renderScript: RenderScript? = null
        var input: Allocation? = null
        var output: Allocation? = null
        var blur: ScriptIntrinsicBlur? = null

        return try {
            val wallpaper = WallpaperManager.getInstance(this).drawable
                ?: run {
                    android.util.Log.e("NexisBlur", "WallpaperManager returned a null drawable")
                    Toast.makeText(
                        this,
                        "Nexis blur diagnostic: wallpaper drawable is null",
                        Toast.LENGTH_LONG
                    ).show()
                    return null
                }
            val metrics = resources.displayMetrics
            val width = (metrics.widthPixels / 4).coerceAtLeast(1)
            val height = (metrics.heightPixels / 4).coerceAtLeast(1)
            val bitmap = Bitmap.createBitmap(
                width,
                height,
                Bitmap.Config.ARGB_8888
            )

            Canvas(bitmap).also {
                wallpaper.setBounds(0, 0, width, height)
                wallpaper.draw(it)
            }

            renderScript = RenderScript.create(this)
            input = Allocation.createFromBitmap(renderScript, bitmap)
            output = Allocation.createTyped(renderScript, input.type)
            blur = ScriptIntrinsicBlur.create(
                renderScript,
                Element.U8_4(renderScript)
            )
            blur.setRadius(18f)
            blur.setInput(input)
            blur.forEach(output)
            output.copyTo(bitmap)

            Bitmap.createScaledBitmap(
                bitmap,
                metrics.widthPixels,
                metrics.heightPixels,
                true
            )
        } catch (error: Exception) {
            android.util.Log.e("NexisBlur", "Failed to create blurred wallpaper", error)
            Toast.makeText(
                this,
                "Nexis blur diagnostic: ${error.javaClass.simpleName}: ${error.message ?: "no details"}",
                Toast.LENGTH_LONG
            ).show()
            null
        } finally {
            blur?.destroy()
            output?.destroy()
            input?.destroy()
            renderScript?.destroy()
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)

        if (requestCode == wallpaperPermissionRequest &&
            grantResults.isNotEmpty() &&
            grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            recreate()
        }
    }

    // REFRESH AFTER SETTINGS

    override fun onResume() {
        super.onResume()

        if (refreshOnResume) {
            refreshOnResume = false
            recreate()
        }
    }

    private fun openSettings() {
        refreshOnResume = true

        startActivity(
            Intent(this, SettingsActivity::class.java)
        )
    }

    // HOME SCREEN

    private fun buildHome() {
        home = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.TRANSPARENT)
            setPadding(dp(22), dp(35), dp(22), dp(18))
        }

        val clock = TextClock(this).apply {
            format12Hour = "h:mm"
            format24Hour = "HH:mm"
            textSize = 54f
            typeface = Typeface.create(
                "sans-serif",
                Typeface.NORMAL
            )
            setTextColor(textColor)
        }

        val date = TextClock(this).apply {
            format12Hour = "EEEE, MMMM d"
            format24Hour = "EEEE, MMMM d"
            textSize = 14f
            setTextColor(mutedColor)
        }

        val clockArea = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL

            addView(clock)
            addView(date)

            visibility = if (settings.getClockVisible()) {
                View.VISIBLE
            } else {
                View.GONE
            }
        }

        pageContainer = HomeSwipeLayout(this) { direction ->
            when (direction) {
                "up" -> showDrawer()
                "left" -> changePage(1)
                "right" -> changePage(-1)
            }
        }

        pageContainer.setBackgroundColor(Color.TRANSPARENT)

        // Long-press home screen to open edit panel

        pageContainer.isLongClickable = true

        pageContainer.setOnLongClickListener {
            showEditPanel()
            true
        }

        pageIndicator = TextView(this).apply {
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(mutedColor)
            setPadding(0, dp(10), 0, dp(12))
        }

        // DOCK

        val dockIconSize = (
            settings.getIconSize() * 0.85f
        ).toInt().coerceIn(32, 72)

        val dock = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(10), dp(8), dp(10))

            val wallpaperBlur = blurredWallpaper
            if (wallpaperBlur != null) {
                val dockHeight = dp(dockIconSize + 50)
                val cropTop = (
                    wallpaperBlur.height - dockHeight - dp(18)
                ).coerceIn(0, wallpaperBlur.height - 1)
                val cropHeight = (wallpaperBlur.height - cropTop)
                    .coerceAtLeast(1)
                val dockImage = Bitmap.createBitmap(
                    wallpaperBlur,
                    0,
                    cropTop,
                    wallpaperBlur.width,
                    cropHeight
                )
                background = BitmapDrawable(resources, dockImage).apply {
                    gravity = Gravity.FILL
                }
                foreground = rounded(
                    Color.argb(82, 43, 47, 56),
                    22
                )
                clipToOutline = true
                outlineProvider = object : ViewOutlineProvider() {
                    override fun getOutline(
                        view: View,
                        outline: android.graphics.Outline
                    ) {
                        outline.setRoundRect(
                            0,
                            0,
                            view.width,
                            view.height,
                            dp(22).toFloat()
                        )
                    }
                }
            } else {
                background = rounded(panelColor, 22)
            }
        }

        findDockApps().forEach { info ->

            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                isClickable = true
                isFocusable = true
                setPadding(dp(8), dp(4), dp(8), dp(4))

                setOnClickListener {
                    launchApp(info)
                }
            }

            val icon = createAppIcon(info)

            item.addView(
                icon,
                LinearLayout.LayoutParams(
                    dp(dockIconSize),
                    dp(dockIconSize)
                )
            )

            val label = TextView(this).apply {
                text = info.loadLabel(packageManager).toString()
                textSize = 9f
                setTextColor(textColor)
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }

            item.addView(label)

            dock.addView(
                item,
                LinearLayout.LayoutParams(
                    0,
                    dp(dockIconSize + 30),
                    1f
                )
            )
        }

        home.addView(clockArea)

        home.addView(
            pageContainer,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        home.addView(pageIndicator)

        home.addView(
            dock,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(dockIconSize + 50)
            )
        )
    }

    private fun findDockApps(): List<ResolveInfo> {
        val preferred = listOf(
            "phone",
            "messages",
            "chrome",
            "camera"
        )

        val selected = mutableListOf<ResolveInfo>()

        preferred.forEach { keyword ->
            val match = apps.firstOrNull {
                it.loadLabel(packageManager).toString()
                    .contains(keyword, ignoreCase = true)
            }

            if (match != null && !selected.contains(match)) {
                selected.add(match)
            }
        }

        if (selected.isEmpty()) {
            return apps.take(4)
        }

        return selected
    }

    // HOME PAGE NAVIGATION

    private fun changePage(direction: Int) {
        if (navigatingPage || drawerOpen || editPanelOpen) return

        val nextPage = currentPage + direction

        if (nextPage !in 0 until totalPages) return

        navigatingPage = true

        val exitDistance = if (direction > 0) {
            -pageContainer.width.toFloat()
        } else {
            pageContainer.width.toFloat()
        }

        pageContainer.animate().cancel()

        pageContainer.animate()
            .translationX(exitDistance)
            .alpha(0.25f)
            .setDuration(110)
            .setInterpolator(AccelerateDecelerateInterpolator())
            .withEndAction {

                currentPage = nextPage
                settings.setCurrentPage(currentPage)
                updatePage()

                pageContainer.translationX = -exitDistance

                pageContainer.animate()
                    .translationX(0f)
                    .alpha(1f)
                    .setDuration(150)
                    .setInterpolator(
                        AccelerateDecelerateInterpolator()
                    )
                    .withEndAction {
                        navigatingPage = false
                    }
                    .start()
            }
            .start()
    }

    private fun updatePage() {
        pageContainer.removeAllViews()

        val columns = settings.getHomeGridColumns()
        val rows = settings.getHomeGridRows()
        val capacity = columns * rows
        val slots = settings.getHomeShortcutGrid(currentPage, 64)

        val grid = GridLayout(this).apply {
            columnCount = columns
            rowCount = rows
            useDefaultMargins = false
            setPadding(dp(2), dp(8), dp(2), dp(8))
        }

        val removeTarget = TextView(this).apply {
            text = "Drop here to remove"
            textSize = 12f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dp(18), dp(10), dp(18), dp(10))
            background = rounded(Color.argb(220, 150, 45, 55), 18)
            visibility = View.GONE
        }

        repeat(capacity) { index ->
            val packageName = slots[index]
            val cell = FrameLayout(this).apply {
                setPadding(dp(3), dp(4), dp(3), dp(4))
                background = rounded(Color.argb(18, 255, 255, 255), 12)
            }

            if (packageName.isNotBlank()) {
                val info = apps.firstOrNull {
                    it.activityInfo.packageName == packageName
                }
                if (info != null) {
                    val item = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER
                        setPadding(dp(2), dp(4), dp(2), dp(4))
                        isClickable = true
                        isFocusable = true
                        setOnClickListener { launchApp(info) }
                        setOnLongClickListener {
                            val clip = ClipData.newPlainText("nexis-shortcut", packageName)
                            startDragAndDrop(
                                clip,
                                View.DragShadowBuilder(this),
                                packageName,
                                0
                            )
                        }
                    }

                    item.addView(
                        createAppIcon(info),
                        LinearLayout.LayoutParams(dp(56), dp(56))
                    )

                    val label = TextView(this).apply {
                        text = info.loadLabel(packageManager).toString()
                        textSize = 10f
                        setTextColor(textColor)
                        gravity = Gravity.CENTER
                        maxLines = 2
                        ellipsize = TextUtils.TruncateAt.END
                        setPadding(0, dp(5), 0, 0)
                    }
                    item.addView(label)

                    cell.addView(
                        item,
                        FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    )
                }
            }

            cell.setOnDragListener { _, event ->
                when (event.action) {
                    android.view.DragEvent.ACTION_DRAG_STARTED -> true
                    android.view.DragEvent.ACTION_DRAG_ENTERED -> {
                        cell.background = rounded(
                            Color.argb(55, 255, 255, 255),
                            12
                        )
                        true
                    }
                    android.view.DragEvent.ACTION_DRAG_EXITED -> {
                        cell.background = rounded(
                            Color.argb(18, 255, 255, 255),
                            12
                        )
                        true
                    }
                    android.view.DragEvent.ACTION_DROP -> {
                        val draggedPackage = event.clipData
                            .getItemAt(0).text?.toString().orEmpty()
                        val source = slots.indexOf(draggedPackage)
                        if (source >= 0 && source != index) {
                            val destinationPackage = slots[index]
                            slots[index] = draggedPackage
                            slots[source] = destinationPackage
                            settings.setHomeShortcutGrid(
                                currentPage,
                                slots,
                                64
                            )
                            updatePage()
                        }
                        true
                    }
                    android.view.DragEvent.ACTION_DRAG_ENDED -> {
                        cell.background = rounded(
                            Color.argb(18, 255, 255, 255),
                            12
                        )
                        true
                    }
                    else -> true
                }
            }

            val params = GridLayout.LayoutParams(
                GridLayout.spec(index / columns, 1f),
                GridLayout.spec(index % columns, 1f)
            ).apply {
                width = 0
                height = 0
                setMargins(dp(3), dp(3), dp(3), dp(3))
            }
            grid.addView(cell, params)
        }

        grid.setOnDragListener { _, event ->
            when (event.action) {
                android.view.DragEvent.ACTION_DRAG_STARTED -> {
                    removeTarget.visibility = View.VISIBLE
                    true
                }
                android.view.DragEvent.ACTION_DRAG_ENDED -> {
                    removeTarget.visibility = View.GONE
                    true
                }
                else -> true
            }
        }

        removeTarget.setOnDragListener { _, event ->
            when (event.action) {
                android.view.DragEvent.ACTION_DRAG_STARTED -> true
                android.view.DragEvent.ACTION_DROP -> {
                    val packageName = event.clipData
                        .getItemAt(0).text?.toString().orEmpty()
                    settings.removeHomeShortcut(currentPage, packageName)
                    updatePage()
                    true
                }
                else -> true
            }
        }

        pageContainer.addView(
            grid,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        pageContainer.addView(
            removeTarget,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            ).apply {
                bottomMargin = dp(12)
            }
        )

        if (slots.take(capacity).none { it.isNotBlank() }) {
            val empty = TextView(this).apply {
                text = "Long-press an app in the drawer\\nto add it here"
                textSize = 12f
                letterSpacing = 0.04f
                setTextColor(mutedColor)
                gravity = Gravity.CENTER
                isLongClickable = true
                setOnLongClickListener { showEditPanel(); true }
            }
            pageContainer.addView(
                empty,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
        }

        pageIndicator.text =
            "○  ".repeat(currentPage) + "●  " +
            "○  ".repeat(totalPages - currentPage - 1)
    }

    // HOME SCREEN EDIT PANEL

    private fun buildEditPanel() {
        editOverlay = FrameLayout(this).apply {
            setBackgroundColor(Color.argb(150, 0, 0, 0))
            visibility = View.GONE

            setOnClickListener {
                closeEditPanel()
            }
        }

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(
                Color.rgb(35, 39, 47),
                26
            )
            setPadding(dp(18), dp(18), dp(18), dp(22))
            isClickable = true
            isFocusable = true
        }

        val title = TextView(this).apply {
            text = "Customize Nexis"
            textSize = 19f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(textColor)
            gravity = Gravity.CENTER
        }

        panel.addView(
            title,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(42)
            )
        )

        val options = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        addEditOption(
            options,
            "▧",
            "Wallpaper"
        ) {
            closeEditPanel()

            Toast.makeText(
                this,
                "Wallpaper customization is coming soon",
                Toast.LENGTH_SHORT
            ).show()
        }

        addEditOption(
            options,
            "▦",
            "Widgets"
        ) {
            closeEditPanel()

            Toast.makeText(
                this,
                "Widget support is coming soon",
                Toast.LENGTH_SHORT
            ).show()
        }

        addEditOption(
            options,
            "⚙",
            "Settings"
        ) {
            closeEditPanel()
            openSettings()
        }

        addEditOption(
            options,
            "▤",
            "Home screen"
        ) {
            closeEditPanel()
            openSettings()
        }

        panel.addView(
            options,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(100)
            )
        )

        val closeButton = TextView(this).apply {
            text = "Done"
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(textColor)
            background = rounded(panelColor, 14)
            isClickable = true
            isFocusable = true

            setOnClickListener {
                closeEditPanel()
            }
        }

        panel.addView(
            closeButton,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(44)
            )
        )

        val panelParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM
        ).apply {
            setMargins(
                dp(14),
                0,
                dp(14),
                dp(18)
            )
        }

        editOverlay.addView(panel, panelParams)

        root.addView(
            editOverlay,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
    }

    private fun addEditOption(
        parent: LinearLayout,
        symbol: String,
        label: String,
        action: () -> Unit
    ) {
        val item = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            setPadding(dp(3), dp(5), dp(3), dp(5))

            setOnClickListener {
                action()
            }
        }

        val icon = TextView(this).apply {
            text = symbol
            textSize = 27f
            gravity = Gravity.CENTER
            setTextColor(textColor)
        }

        item.addView(
            icon,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(48)
            )
        )

        val name = TextView(this).apply {
            text = label
            textSize = 10f
            gravity = Gravity.CENTER
            setTextColor(mutedColor)
            maxLines = 1
        }

        item.addView(name)

        parent.addView(
            item,
            LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.MATCH_PARENT,
                1f
            )
        )
    }

    private fun showEditPanel() {
        if (drawerOpen || editPanelOpen) return

        editPanelOpen = true
        editOverlay.visibility = View.VISIBLE
        editOverlay.alpha = 0f

        editOverlay.animate()
            .alpha(1f)
            .setDuration(160)
            .setInterpolator(DecelerateInterpolator())
            .start()
    }

    private fun closeEditPanel() {
        if (!editPanelOpen) return

        editPanelOpen = false

        editOverlay.animate()
            .alpha(0f)
            .setDuration(130)
            .withEndAction {
                editOverlay.visibility = View.GONE
                editOverlay.alpha = 1f
            }
            .start()
    }

    // APP DRAWER

    private fun buildDrawer() {
        drawer = FrameLayout(this).apply {
            val wallpaperBlur = blurredWallpaper
            background = if (wallpaperBlur != null) {
                LayerDrawable(
                    arrayOf(
                        BitmapDrawable(resources, wallpaperBlur).apply {
                            gravity = Gravity.FILL
                        },
                        ColorDrawable(Color.argb(168, 25, 28, 34))
                    )
                )
            } else {
                ColorDrawable(Color.argb(218, 25, 28, 34))
            }
        }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), 0, dp(18), dp(18))
            setBackgroundColor(Color.TRANSPARENT)
        }

        // Swipe-down grab area

        val handleArea = FrameLayout(this).apply {
            isClickable = true
        }

        val handle = View(this).apply {
            background = rounded(
                Color.argb(150, 220, 220, 220),
                10
            )
        }

        handleArea.addView(
            handle,
            FrameLayout.LayoutParams(
                dp(42),
                dp(4),
                Gravity.CENTER
            )
        )

        var handleStartY = 0f

        handleArea.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    handleStartY = event.rawY
                    true
                }

                MotionEvent.ACTION_UP -> {
                    val distance = event.rawY - handleStartY

                    if (distance > dp(18)) {
                        closeDrawer()
                    }

                    true
                }

                MotionEvent.ACTION_CANCEL -> true
                else -> true
            }
        }

        search = EditText(this).apply {
            hint = "Search applications..."
            textSize = 14f
            setTextColor(textColor)
            setHintTextColor(mutedColor)
            setSingleLine(true)
            background = rounded(panelColor, 14)
            setPadding(dp(14), 0, dp(14), 0)
        }

        // SETTINGS BUTTON

        val settingsButton = TextView(this).apply {
            text = "⚙"
            textSize = 24f
            gravity = Gravity.CENTER
            setTextColor(textColor)
            background = rounded(panelColor, 14)
            isClickable = true
            isFocusable = true

            setOnClickListener {
                openSettings()
            }
        }

        val searchRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        searchRow.addView(
            search,
            LinearLayout.LayoutParams(
                0,
                dp(48),
                1f
            )
        )

        val buttonParams = LinearLayout.LayoutParams(
            dp(48),
            dp(48)
        ).apply {
            marginStart = dp(9)
        }

        searchRow.addView(
            settingsButton,
            buttonParams
        )

        appGrid = GridLayout(this).apply {
            columnCount = settings.getGridColumns()
            useDefaultMargins = false
        }

        emptyMessage = TextView(this).apply {
            text = "No applications found"
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(mutedColor)
            visibility = View.GONE
        }

        var scrollStartX = 0f
        var scrollStartY = 0f

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false

            addView(appGrid)

            setOnTouchListener { _, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        scrollStartX = event.x
                        scrollStartY = event.y
                    }

                    MotionEvent.ACTION_UP -> {
                        val dx = event.x - scrollStartX
                        val dy = event.y - scrollStartY

                        val verticalSwipe =
                            dy > dp(35) &&
                            abs(dy) > abs(dx) * 1.2f

                        if (scrollY == 0 && verticalSwipe) {
                            closeDrawer()
                        }
                    }
                }

                false
            }
        }

        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(
                s: CharSequence?,
                start: Int,
                count: Int,
                after: Int
            ) {}

            override fun onTextChanged(
                s: CharSequence?,
                start: Int,
                before: Int,
                count: Int
            ) {
                showApps(s.toString())
            }

            override fun afterTextChanged(s: Editable?) {}
        })

        content.addView(
            handleArea,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(34)
            )
        )

        content.addView(
            searchRow,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(48)
            )
        )

        content.addView(
            emptyMessage,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(55)
            )
        )

        content.addView(
            scroll,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        drawer.addView(
            content,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        showApps("")
    }

    private fun showApps(query: String) {
        appGrid.removeAllViews()

        val filtered = apps.filter {
            it.loadLabel(packageManager).toString()
                .contains(query, ignoreCase = true)
        }

        emptyMessage.visibility =
            if (filtered.isEmpty()) View.VISIBLE else View.GONE

        filtered.forEach { info ->

            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(3), dp(12), dp(3), dp(12))
                isClickable = true
                isFocusable = true

                setOnClickListener {
                    launchApp(info)
                }

                // Long-press to add an app to the home screen or hide it

                setOnLongClickListener {
                    val appName = info.loadLabel(
                        packageManager
                    ).toString()
                    val appPackage = info.activityInfo.packageName

                    AlertDialog.Builder(this@MainActivity)
                        .setTitle(appName)
                        .setItems(arrayOf(
                            "Add to home screen",
                            "Hide from app drawer"
                        )) { _, choice ->
                            when (choice) {
                                0 -> {
                                    if (settings.addHomeShortcut(currentPage, appPackage)) {
                                        updatePage()
                                        Toast.makeText(
                                            this@MainActivity,
                                            "Added to home screen",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    } else {
                                        Toast.makeText(
                                            this@MainActivity,
                                            "This app is already on this page",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                                1 -> {
                                    settings.hideApp(appPackage)
                                    recreate()
                                }
                            }
                        }
                        .setNegativeButton("Cancel", null)
                        .show()

                    true
                }
            }

            val iconSize = dp(settings.getIconSize())

            val icon = ImageView(this).apply {
                setImageDrawable(info.loadIcon(packageManager))
                scaleType = ImageView.ScaleType.FIT_CENTER
            }

            item.addView(
                icon,
                LinearLayout.LayoutParams(
                    iconSize,
                    iconSize
                )
            )

            val name = TextView(this).apply {
                text = info.loadLabel(packageManager).toString()
                textSize = 10f
                setTextColor(textColor)
                gravity = Gravity.CENTER
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                setPadding(0, dp(6), 0, 0)
            }

            item.addView(name)

            val params = GridLayout.LayoutParams().apply {
                width = 0
                height = ViewGroup.LayoutParams.WRAP_CONTENT
                columnSpec = GridLayout.spec(
                    GridLayout.UNDEFINED,
                    1f
                )
            }

            appGrid.addView(item, params)
        }
    }

    // APP LAUNCHING

    private fun launchApp(info: ResolveInfo) {
        val intent = packageManager.getLaunchIntentForPackage(
            info.activityInfo.packageName
        )

        if (intent != null) {
            try {
                startActivity(intent)
            } catch (_: Exception) {
                Toast.makeText(
                    this,
                    "Unable to open application",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    // DRAWER ANIMATIONS

    private fun showDrawer() {
        if (drawerOpen || editPanelOpen) return

        drawerOpen = true

        if (search.text.isNotEmpty()) {
            search.setText("")
        }

        drawer.animate().cancel()

        drawer.visibility = View.VISIBLE
        drawer.alpha = 0f

        val distance = if (root.height > 0) {
            root.height.toFloat()
        } else {
            resources.displayMetrics.heightPixels.toFloat()
        }

        drawer.translationY = distance

        drawer.animate()
            .translationY(0f)
            .alpha(1f)
            .setDuration(animationDuration)
            .setInterpolator(DecelerateInterpolator())
            .start()
    }

    private fun closeDrawer() {
        if (!drawerOpen) return

        drawerOpen = false

        drawer.animate().cancel()

        val distance = if (root.height > 0) {
            root.height.toFloat()
        } else {
            resources.displayMetrics.heightPixels.toFloat()
        }

        drawer.animate()
            .translationY(distance)
            .alpha(0f)
            .setDuration(animationDuration)
            .setInterpolator(DecelerateInterpolator())
            .withEndAction {
                drawer.visibility = View.GONE
                drawer.translationY = 0f
                drawer.alpha = 1f
            }
            .start()
    }

    // BACK BUTTON

    @Deprecated("Deprecated in Android")
    override fun onBackPressed() {
        when {
            editPanelOpen -> closeEditPanel()
            drawerOpen -> closeDrawer()
            else -> super.onBackPressed()
        }
    }

    // HOME SCREEN SWIPE DETECTION

    private inner class HomeSwipeLayout(
        context: Context,
        private val onSwipe: (String) -> Unit
    ) : FrameLayout(context) {

        private var startX = 0f
        private var startY = 0f
        private var tracking = false

        private val touchSlop =
            ViewConfiguration.get(context).scaledTouchSlop

        override fun onInterceptTouchEvent(
            event: MotionEvent
        ): Boolean {
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = event.x
                    startY = event.y
                    tracking = true
                }

                MotionEvent.ACTION_MOVE -> {
                    if (tracking) {
                        val dx = event.x - startX
                        val dy = event.y - startY

                        val horizontal =
                            abs(dx) > abs(dy) * 1.2f

                        val vertical =
                            abs(dy) > abs(dx) * 1.2f

                        if (
                            (horizontal && abs(dx) > touchSlop) ||
                            (vertical && dy < -touchSlop)
                        ) {
                            return true
                        }
                    }
                }

                MotionEvent.ACTION_CANCEL -> {
                    tracking = false
                }
            }

            return super.onInterceptTouchEvent(event)
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = event.x
                    startY = event.y
                    tracking = true
                    return true
                }

                MotionEvent.ACTION_UP -> {
                    if (tracking) {
                        val dx = event.x - startX
                        val dy = event.y - startY

                        if (
                            abs(dx) > dp(35) &&
                            abs(dx) > abs(dy) * 1.2f
                        ) {
                            onSwipe(
                                if (dx < 0) "left" else "right"
                            )
                        } else if (
                            dy < -dp(35) &&
                            abs(dy) > abs(dx) * 1.2f
                        ) {
                            onSwipe("up")
                        }
                    }

                    tracking = false
                    return true
                }

                MotionEvent.ACTION_CANCEL -> {
                    tracking = false
                    return true
                }
            }

            return true
        }
    }
}
