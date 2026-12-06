package com.nexis.launcher

import android.app.Activity
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.app.AlertDialog
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.content.Context
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipDescription
import android.content.Intent
import android.content.pm.ResolveInfo
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.LayerDrawable
import android.app.WallpaperManager
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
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
import java.util.concurrent.Executors

class MainActivity : Activity() {

    private val panelColor: Int get() = NexisDesign.surfaceColor
    private val textColor: Int get() = NexisDesign.textColor
    private val mutedColor: Int get() = NexisDesign.mutedTextColor

    private lateinit var settings: LauncherSettings
    private lateinit var iconPackManager: IconPackManager

    private val backgroundExecutor = Executors.newFixedThreadPool(2)
    private val mainHandler = Handler(Looper.getMainLooper())
    private data class AppPresentation(val label: String, val iconState: Drawable.ConstantState?)
    private var appPresentation: Map<String, AppPresentation> = emptyMap()
    private var appPresentationReady = false
    private var drawerAppsBuilt = false
    private var dockView: FrameLayout? = null
    private var drawerDragZone: TextView? = null
    private var drawerDragGlow: View? = null

    private lateinit var root: FrameLayout
    private lateinit var home: LinearLayout
    private lateinit var drawer: FrameLayout
    private lateinit var editOverlay: FrameLayout
    private lateinit var pageContainer: HomeSwipeLayout
    private lateinit var homePageIndicator: TextView
    private lateinit var drawerPageIndicator: TextView
    private val dockRemoveButtons = mutableListOf<View>()
    private val wiggleAnimators = mutableListOf<ObjectAnimator>()
    private lateinit var appGrid: GridLayout
    private lateinit var horizontalPages: LinearLayout
    private lateinit var horizontalScroll: HorizontalScrollView
    private lateinit var verticalScroll: ScrollView
    private lateinit var search: EditText
    private lateinit var emptyMessage: TextView

    private var currentPage = 0
    private var blurredWallpaper: Bitmap? = null
    private lateinit var wallpaperManager: WallpaperManager
    private var loadedWallpaperId = -1
    private var wallpaperRequestGeneration = 0
    private val wallpaperColorsListener = WallpaperManager.OnColorsChangedListener { _, which ->
        if ((which and WallpaperManager.FLAG_SYSTEM) != 0) {
            loadWallpaperBlurAsync(force = true)
        }
    }
    private val packageChangeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != Intent.ACTION_PACKAGE_REMOVED) return
            if (intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)) return
            refreshInstalledApps()
        }
    }
    private var packageReceiverRegistered = false
    private var statusBarInset = 0
    private var navigationBarInset = 0

    private lateinit var appWidgetHost: AppWidgetHost
    private lateinit var appWidgetManager: AppWidgetManager
    private var pendingWidgetId = -1
    private var pendingWidgetPage = 0
    private val widgetBindRequest = 4202
    private val widgetConfigureRequest = 4203
    private var widgetHostListening = false

    private val wallpaperPermissionRequest = 4101

    private val totalPages: Int
        get() = settings.getPageCount()

    private var drawerOpen = false
    private var animateDrawerContents = false
    private var contextMenuOverlay: FrameLayout? = null
    private var pendingCustomIconPackage: String? = null
    private val customIconRequest = 4301
    private var editPanelOpen = false
    private var editorPage = 0
    private lateinit var pageEditorPreview: FrameLayout
    private lateinit var pageEditorIndicators: LinearLayout
    private lateinit var pageEditorPageLabel: TextView
    private var navigatingPage = false
    private var settingsSnapshotBefore: Map<String, *>? = null
    private var drawerGestureActive = false
    private var homeDrawerGestureIntent = false
    private var activeHomeDragView: View? = null
    private var activeHomeDragPackage: String? = null
    private var activeHomeDragSourcePage = -1
    private var activeHomeDragWidgetId: Int? = null
    private var widgetResizeModeId: Int? = null
    private var activeHomeWidgetDragView: View? = null
    private var dragEdgeSwitchTask: Runnable? = null

    private val animationDuration = NexisMotion.durationMedium

    private var apps: List<ResolveInfo> = emptyList()

    private fun appLabel(info: ResolveInfo): String {
        val packageName = info.activityInfo.packageName
        val custom = settings.getCustomAppLabel(packageName)
        if (custom.isNotBlank()) return custom
        return appPresentation[packageName]?.label ?: info.loadLabel(packageManager).toString()
    }

    private fun appIcon(info: ResolveInfo): Drawable {
        val customUri = settings.getCustomAppIcon(info.activityInfo.packageName)
        val customIcon = if (customUri.isNotBlank()) try {
            contentResolver.openInputStream(android.net.Uri.parse(customUri))?.use {
                Drawable.createFromStream(it, null)
            }
        } catch (_: Exception) { null } else null
        val icon = customIcon ?: iconPackManager.getIcon(info)
            ?: appPresentation[info.activityInfo.packageName]?.iconState
                ?.newDrawable(resources)?.mutate()
            ?: info.loadIcon(packageManager)

        if (settings.isMonochromeIconsEnabled()) {
            val grayscale = ColorMatrix().apply { setSaturation(0f) }
            icon.mutate().colorFilter = ColorMatrixColorFilter(grayscale)
        }
        return icon
    }

    private fun loadAppCatalogAsync() {
        if (appPresentationReady) return
        backgroundExecutor.execute {
            val discovered = try {
                packageManager.queryIntentActivities(
                    Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),
                    0
                ).filter {
                    it.activityInfo.packageName != packageName
                }.sortedBy {
                    try { it.loadLabel(packageManager).toString().lowercase() }
                    catch (_: Exception) { it.activityInfo.packageName.lowercase() }
                }
            } catch (error: Exception) {
                android.util.Log.e("NexisApps", "Unable to discover applications", error)
                emptyList()
            }

            val prepared = HashMap<String, AppPresentation>(discovered.size)
            discovered.forEach { info ->
                val appPackage = info.activityInfo.packageName
                val label = try {
                    info.loadLabel(packageManager).toString()
                } catch (_: Exception) {
                    appPackage.substringAfterLast('.')
                }
                val iconState = try {
                    info.loadIcon(packageManager).constantState
                } catch (error: Exception) {
                    android.util.Log.w("NexisApps", "Unable to cache icon for $appPackage", error)
                    null
                }
                prepared[appPackage] = AppPresentation(label, iconState)
            }

            mainHandler.post {
                if (isFinishing || isDestroyed) return@post
                apps = discovered
                appPresentation = prepared
                appPresentationReady = true

                // Rebuild only the app-dependent home content after the first frame.
                // The startup path can now render the theme and layout without scanning apps.
                if (::root.isInitialized && ::home.isInitialized) {
                    val previousHome = home
                    buildHome()
                    root.removeView(previousHome)
                    root.addView(
                        home,
                        0,
                        FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    )
                    // The app catalog rebuilds the home hierarchy after the first frame.
                    // Reapply the cached system-bar insets so the dock stays above navigation.
                    applyHomeSystemInsets()
                    updatePage()
                }

                if (::drawer.isInitialized && drawerOpen) {
                    drawerAppsBuilt = true
                    showApps(if (::search.isInitialized) search.text.toString() else "")
                }
            }
        }
    }

    private fun loadWallpaperBlurAsync(force: Boolean = false) {
        val currentWallpaperId = try {
            wallpaperManager.getWallpaperId(WallpaperManager.FLAG_SYSTEM)
        } catch (_: Exception) {
            -1
        }
        if (!force && loadedWallpaperId >= 0 && currentWallpaperId == loadedWallpaperId) {
            return
        }

        val requestGeneration = ++wallpaperRequestGeneration
        backgroundExecutor.execute {
            val result = createBlurredWallpaper()
            mainHandler.post {
                if (requestGeneration != wallpaperRequestGeneration ||
                    isFinishing || isDestroyed || result == null
                ) {
                    result?.recycle()
                    return@post
                }

                val previous = blurredWallpaper
                blurredWallpaper = result
                loadedWallpaperId = currentWallpaperId
                updateBlurredSurfaces()
                if (previous != null && previous !== result && !previous.isRecycled) {
                    previous.recycle()
                }
            }
        }
    }

    private fun createEditPanelBackground(): Drawable {
        val wallpaperBlur = blurredWallpaper
        return if (wallpaperBlur != null && !wallpaperBlur.isRecycled) {
            LayerDrawable(
                arrayOf(
                    BitmapDrawable(resources, wallpaperBlur).apply { gravity = Gravity.FILL },
                    ColorDrawable(Color.argb(125, 20, 23, 29))
                )
            )
        } else {
            ColorDrawable(Color.rgb(20, 23, 29))
        }
    }

    private fun createDrawerBackground(): Drawable {
        val wallpaperBlur = blurredWallpaper
        return if (wallpaperBlur != null) {
            LayerDrawable(
                arrayOf(
                    BitmapDrawable(resources, wallpaperBlur).apply { gravity = Gravity.FILL },
                    ColorDrawable(Color.argb(
                        (NexisDesign.drawerOpacity * 2.55f).toInt(),
                        Color.red(NexisDesign.backgroundColor),
                        Color.green(NexisDesign.backgroundColor),
                        Color.blue(NexisDesign.backgroundColor)
                    ))
                )
            )
        } else {
            ColorDrawable(Color.argb(
                (NexisDesign.drawerOpacity * 2.55f).toInt(),
                Color.red(NexisDesign.backgroundColor),
                Color.green(NexisDesign.backgroundColor),
                Color.blue(NexisDesign.backgroundColor)
            ))
        }
    }

    private fun applyDockBackground(dock: FrameLayout, iconSize: Int, cornerRadius: Int = 22) {
        when (NexisDesign.dockStyle) {
            0 -> {
                val wallpaperBlur = blurredWallpaper
                if (wallpaperBlur != null) {
                    val targetHeight = dp(iconSize + 50)
                    val screenHeight = resources.displayMetrics.heightPixels.coerceAtLeast(1)
                    val cropHeight = (targetHeight * wallpaperBlur.height / screenHeight)
                        .coerceIn(1, wallpaperBlur.height)
                    val cropTop = (wallpaperBlur.height - cropHeight).coerceAtLeast(0)
                    val dockImage = Bitmap.createBitmap(
                        wallpaperBlur, 0, cropTop, wallpaperBlur.width, cropHeight
                    )
                    val blurredLayer = BitmapDrawable(resources, dockImage).apply {
                        gravity = Gravity.FILL
                    }
                    val glassTint = ColorDrawable(
                        Color.argb((NexisDesign.dockOpacity * 2.55f).toInt(), 43, 47, 56)
                    )
                    dock.background = LayerDrawable(arrayOf(blurredLayer, glassTint))
                } else {
                    dock.background = rounded(
                        Color.argb((NexisDesign.dockOpacity * 2.55f).toInt(),
                            Color.red(panelColor), Color.green(panelColor), Color.blue(panelColor)), cornerRadius
                    )
                }
            }
            1 -> dock.background = rounded(
                        Color.argb((NexisDesign.dockOpacity * 2.55f).toInt(),
                            Color.red(panelColor), Color.green(panelColor), Color.blue(panelColor)), cornerRadius
                    )
            else -> dock.background = ColorDrawable(Color.TRANSPARENT)
        }
    }

    private fun updateBlurredSurfaces() {
        if (::drawer.isInitialized) drawer.background = createDrawerBackground()
        if (::editOverlay.isInitialized) editOverlay.background = createEditPanelBackground()
        dockView?.let { dock -> applyDockBackground(dock, settings.getDockIconSize(), settings.getDockCornerRadius()) }
    }


    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private fun applyHomeSystemInsets() {
        if (!::home.isInitialized) return
        home.setPadding(
            dp(22),
            dp(35) + statusBarInset,
            dp(22),
            dp(18) + navigationBarInset
        )
    }

    private fun navigationBarHeight(): Int {
        val resourceId = resources.getIdentifier(
            "navigation_bar_height",
            "dimen",
            "android"
        )
        return if (resourceId > 0) resources.getDimensionPixelSize(resourceId) else 0
    }

    private fun rounded(color: Int, radius: Int): GradientDrawable =
        NexisDesign.rounded(this, color, radius)

    private fun startEditWiggle(view: View, index: Int) {
        if (!editPanelOpen) return
        view.pivotX = view.width / 2f
        view.pivotY = view.height / 2f
        val animator = ObjectAnimator.ofFloat(view, View.ROTATION, -1.7f, 1.7f).apply {
            duration = 115L
            startDelay = (index % 5) * 17L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = android.view.animation.LinearInterpolator()
        }
        wiggleAnimators.add(animator)
        view.post {
            if (editPanelOpen && view.isAttachedToWindow) {
                view.pivotX = view.width / 2f
                view.pivotY = view.height / 2f
                animator.start()
            }
        }
    }

    private fun stopEditWiggle() {
        wiggleAnimators.forEach { it.cancel() }
        wiggleAnimators.clear()
    }

    private fun prepareDrawerForDrag() {
        if (drawerOpen || editPanelOpen) return
        if (search.text.isNotEmpty()) search.setText("")
        drawer.animate().cancel()
        drawer.visibility = View.VISIBLE
        drawer.translationY = (root.height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels).toFloat()
        drawer.alpha = 0.82f
    }

    private fun updateDrawerDrag(distance: Float) {
        val height = (root.height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels).toFloat()
        val offset = (height - distance).coerceIn(0f, height)
        drawer.translationY = offset
        drawer.alpha = 1f - (offset / height) * 0.18f
    }

    private fun drawerGestureThreshold(sensitivity: Int): Float {
        val normalized = (sensitivity.coerceIn(1, 100) - 1) / 99f
        // Keep opening and closing matched, with a much shorter swipe at high sensitivity.
        return 0.45f - normalized * 0.41f
    }

    private fun settleDrawer(open: Boolean) {
        val height = (root.height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels).toFloat()
        drawer.animate().cancel()
        drawer.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        drawerOpen = open
        if (open) {
            drawer.visibility = View.VISIBLE
            // Animate the app grid only for the opening transition, not on every
            // subsequent search keystroke or catalog refresh.
            animateDrawerContents = true
            // Populate on every opening route, including swipe gestures that bypass
            // showDrawer(). If discovery is still running, its completion callback
            // will render the apps once the catalog is ready.
            showApps(if (::search.isInitialized) search.text.toString() else "")
            drawerAppsBuilt = appPresentationReady
        }
        NexisMotion.enter(drawer, NexisMotion.Component.DRAWER)
            .translationY(if (open) 0f else height)
            .alpha(if (open) 1f else 0f)
            .setDuration(if (open) NexisMotion.duration(240L, NexisMotion.Component.DRAWER)
                else NexisMotion.duration(180L, NexisMotion.Component.DRAWER))
            .withEndAction {
                if (!open) {
                    drawer.visibility = View.GONE
                    drawer.translationY = 0f
                    drawer.alpha = 1f
                }
                drawer.setLayerType(View.LAYER_TYPE_NONE, null)
            }
            .start()
    }

    private fun AlertDialog.Builder.showNexis(): AlertDialog {
        val dialog = create()
        dialog.setOnShowListener {
            NexisDesign.styleDialog(this@MainActivity, dialog)
        }
        dialog.show()
        return dialog
    }

    private fun createAppIcon(info: ResolveInfo): ImageView {
        return ImageView(this).apply {
            setImageDrawable(IconShapeMask.mask(appIcon(info), settings.getIconShape()))
            scaleType = ImageView.ScaleType.FIT_CENTER
            adjustViewBounds = true
            setPadding(0, 0, 0, 0)
        }
    }

    private lateinit var startupScreen: View

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        settings = LauncherSettings(this)
        wallpaperManager = WallpaperManager.getInstance(this)
        val packageFilter = android.content.IntentFilter(Intent.ACTION_PACKAGE_REMOVED).apply {
            addDataScheme("package")
        }
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            registerReceiver(packageChangeReceiver, packageFilter, Context.RECEIVER_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(packageChangeReceiver, packageFilter)
        }
        packageReceiverRegistered = true
        iconPackManager = IconPackManager(this).apply { load(settings.getSelectedIconPack()) }
        NexisMotion.configure(this)
        NexisDesign.configure(this)
        NexisDesign.configureLauncherSystemBars(this, settings)

        appWidgetHost = AppWidgetHost(this, 1024)
        appWidgetManager = AppWidgetManager.getInstance(this)

        window.setBackgroundDrawable(ColorDrawable(NexisDesign.backgroundColor))
        startupScreen = createStartupScreen()
        setContentView(startupScreen)

        // Give Android time to draw the themed startup screen before doing heavier setup.
        startupScreen.postDelayed({
            initializeLauncherUi()
        }, 300L)
    }

    private fun createStartupScreen(): View {
        val container = FrameLayout(this).apply {
            setBackgroundColor(NexisDesign.backgroundColor)
        }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }

        val logo = TextView(this).apply {
            text = "nexis"
            textSize = 36f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            letterSpacing = 0.04f
            gravity = Gravity.CENTER
            setTextColor(NexisDesign.textColor)
        }

        val subtitle = TextView(this).apply {
            text = "Preparing your space"
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(NexisDesign.mutedTextColor)
        }

        val progress = ProgressBar(this).apply {
            isIndeterminate = true
            indeterminateTintList = android.content.res.ColorStateList.valueOf(
                NexisDesign.accentColor
            )
        }

        content.addView(logo)
        content.addView(
            subtitle,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        )
        content.addView(
            progress,
            LinearLayout.LayoutParams(dp(30), dp(30)).apply {
                topMargin = dp(28)
            }
        )

        container.addView(
            content,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        )
        return container
    }

    private fun initializeLauncherUi() {
        currentPage = settings.getDefaultHomePage()
            .coerceIn(0, totalPages - 1)

        if (android.os.Build.VERSION.SDK_INT < 33 &&
            checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            loadWallpaperBlurAsync()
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
        NexisDesign.configureLauncherSystemBars(this, settings)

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

        root.setOnDragListener { _, event ->
            if (event.clipDescription?.label?.toString() != "nexis-widget") {
                return@setOnDragListener false
            }
            val rootLocation = IntArray(2)
            val pageLocation = IntArray(2)
            root.getLocationOnScreen(rootLocation)
            pageContainer.getLocationOnScreen(pageLocation)
            val pageX = rootLocation[0] + event.x - pageLocation[0]
            val pageY = rootLocation[1] + event.y - pageLocation[1]
            val insidePage = pageX >= 0f && pageY >= 0f &&
                pageX < pageContainer.width && pageY < pageContainer.height

            when (event.action) {
                android.view.DragEvent.ACTION_DRAG_STARTED -> {
                    pageContainer.getChildAt(1)?.visibility = View.VISIBLE
                    true
                }
                android.view.DragEvent.ACTION_DRAG_LOCATION -> {
                    if (insidePage) {
                        handleHomeDragEdge(rootLocation[0] + event.x)
                        val widgetId = activeHomeDragWidgetId
                        val grid = pageContainer.getChildAt(0) as? GridLayout
                        if (widgetId != null && grid != null) {
                            updateWidgetDropPreview(grid, pageX, pageY, widgetId)
                        }
                    } else {
                        clearWidgetDropPreview()
                        cancelDragEdgeSwitch()
                    }
                    true
                }
                android.view.DragEvent.ACTION_DROP -> {
                    val widgetId = event.clipData?.getItemAt(0)?.text?.toString()?.toIntOrNull()
                    if (widgetId != null) {
                        val removeTarget = pageContainer.getChildAt(1)
                        val removeLocation = IntArray(2)
                        removeTarget?.getLocationOnScreen(removeLocation)
                        val dropOnRemove = removeTarget != null &&
                            rootLocation[0] + event.x >= removeLocation[0] &&
                            rootLocation[0] + event.x <= removeLocation[0] + removeTarget.width &&
                            rootLocation[1] + event.y >= removeLocation[1] &&
                            rootLocation[1] + event.y <= removeLocation[1] + removeTarget.height
                        if (dropOnRemove) {
                            val sourcePage = activeHomeDragSourcePage
                            if (sourcePage >= 0) {
                                settings.setWidgetIds(
                                    sourcePage,
                                    settings.getWidgetIds(sourcePage).filterNot { it == widgetId }
                                )
                                appWidgetHost.deleteAppWidgetId(widgetId)
                                widgetResizeModeId = null
                            }
                        } else if (insidePage) {
                            val grid = pageContainer.getChildAt(0) as? GridLayout
                            if (grid != null && grid.width > 0 && grid.height > 0) {
                                val position = widgetDropPosition(grid, pageX, pageY, widgetId)
                                handleHomeWidgetDrop(widgetId, position.first, position.second)
                            }
                        }
                        // A successful drop must clean up immediately; don't rely solely
                        // on ACTION_DRAG_ENDED to hide the remove target and restore state.
                        clearWidgetDropPreview()
                        finishHomeShortcutDrag()
                        updatePage()
                    }
                    true
                }
                android.view.DragEvent.ACTION_DRAG_ENDED -> {
                    clearWidgetDropPreview()
                    // Rebuild only after drag state is cleared. This makes the remove
                    // target visibility and resize handles reflect the settled state.
                    finishHomeShortcutDrag()
                    updatePage()
                    true
                }
                else -> true
            }
        }

        buildEditPanel()

        root.setOnApplyWindowInsetsListener { _, insets ->
            statusBarInset = insets.systemWindowInsetTop
            // LAYOUT_HIDE_NAVIGATION can report a zero bottom inset on some Android
            // versions/configurations. Keep at least the device's navigation-bar height.
            navigationBarInset = maxOf(
                insets.systemWindowInsetBottom,
                navigationBarHeight()
            )
            applyHomeSystemInsets()
            insets
        }

        setContentView(root)
        root.alpha = 0f
        if (!settings.hasCompletedTutorial()) {
            root.post {
                if (!isFinishing && !isDestroyed && !settings.hasCompletedTutorial()) {
                    startActivity(Intent(this, TutorialActivity::class.java))
                }
            }
        }
        NexisMotion.enter(root, NexisMotion.Component.HOME)
            .alpha(1f)
            .setDuration(NexisMotion.duration(180L, NexisMotion.Component.HOME))
            .start()
        updatePage()
        loadAppCatalogAsync()
        UpdateChecker.checkAutomatically(this)
    }

    private fun createBlurredWallpaper(): Bitmap? {
        var renderScript: RenderScript? = null
        var input: Allocation? = null
        var output: Allocation? = null
        var blur: ScriptIntrinsicBlur? = null

        return try {
            val wallpaper = WallpaperManager.getInstance(this).drawable ?: return null
            val metrics = resources.displayMetrics
            // Keep the processed image at quarter resolution. BitmapDrawable scales it
            // for display, avoiding an unnecessary full-screen bitmap allocation.
            val width = (metrics.widthPixels / 4).coerceAtLeast(1)
            val height = (metrics.heightPixels / 4).coerceAtLeast(1)
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)

            Canvas(bitmap).also {
                wallpaper.setBounds(0, 0, width, height)
                wallpaper.draw(it)
            }

            renderScript = RenderScript.create(this)
            input = Allocation.createFromBitmap(renderScript, bitmap)
            output = Allocation.createTyped(renderScript, input.type)
            blur = ScriptIntrinsicBlur.create(renderScript, Element.U8_4(renderScript))
            blur.setRadius(18f)
            blur.setInput(input)
            blur.forEach(output)
            output.copyTo(bitmap)
            bitmap
        } catch (error: Exception) {
            android.util.Log.e("NexisBlur", "Failed to create blurred wallpaper", error)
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

    override fun onStart() {
        super.onStart()
        try {
            wallpaperManager.addOnColorsChangedListener(wallpaperColorsListener, mainHandler)
        } catch (error: Exception) {
            android.util.Log.w("NexisWallpaper", "Unable to observe wallpaper changes", error)
        }
        try {
            appWidgetHost.startListening()
            widgetHostListening = true
        } catch (_: Exception) {
            widgetHostListening = false
        }
    }

    override fun onStop() {
        try {
            wallpaperManager.removeOnColorsChangedListener(wallpaperColorsListener)
        } catch (_: Exception) {}
        if (widgetHostListening) {
            try { appWidgetHost.stopListening() } catch (_: Exception) {}
            widgetHostListening = false
        }
        super.onStop()
    }

    override fun onDestroy() {
        if (packageReceiverRegistered) {
            try { unregisterReceiver(packageChangeReceiver) } catch (_: Exception) {}
            packageReceiverRegistered = false
        }
        backgroundExecutor.shutdownNow()
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && ::settings.isInitialized) {
            NexisDesign.configureLauncherSystemBars(this, settings)
        }
    }

    // REFRESH AFTER SETTINGS

    override fun onResume() {
        super.onResume()

        val previousSettings = settingsSnapshotBefore
        settingsSnapshotBefore = null
        val changedKeys = if (previousSettings != null) {
            val currentSettings = getSharedPreferences("nexis_launcher_settings", MODE_PRIVATE).all
                .mapValues { (_, value) -> if (value is Set<*>) value.toSet() else value }
            (previousSettings.keys + currentSettings.keys)
                .filterTo(mutableSetOf()) { it != "theme_refresh_pending" && previousSettings[it] != currentSettings[it] }
        } else {
            emptySet()
        }
        val themeRefreshRequested = settings.consumeThemeRefresh()
        if (themeRefreshRequested && changedKeys.isNotEmpty()) {
            settings.setCurrentPage(currentPage)
            recreate()
            return
        }
        if (changedKeys.isNotEmpty()) applySettingsChanges(changedKeys)

        if (android.os.Build.VERSION.SDK_INT < 33 &&
            checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            // Wallpaper IDs catch changes made in Settings or the wallpaper picker,
            // including cases where the color listener does not fire.
            loadWallpaperBlurAsync()
        }
    }

    private fun applySettingsChanges(changedKeys: Set<String>) {
        val homeChanged = changedKeys.any { it.startsWith("home_") || it == "clock_visible" }
        val dockChanged = changedKeys.any { it.startsWith("dock_") }
        val drawerChanged = changedKeys.any { it.startsWith("drawer_") || it.startsWith("search_") }
        val iconsChanged = changedKeys.any {
            it in setOf("icon_shape", "selected_icon_pack", "icon_size", "monochrome_icons_enabled") ||
                it.startsWith("custom_app_icon_")
        }
        val appsChanged = "hidden_apps" in changedKeys || "demo_mode_enabled" in changedKeys
        val pageChanged = homeChanged || iconsChanged ||
            changedKeys.any { it.startsWith("widget_") || it.startsWith("folder_") }

        if (pageChanged) {
            updatePage()
            if (::home.isInitialized) {
                home.setBackgroundColor(
                    if (settings.getHomeBackgroundStyle() == 1) NexisDesign.backgroundColor
                    else Color.TRANSPARENT
                )
                val clockArea = home.getChildAt(0) as? LinearLayout
                clockArea?.visibility = if (settings.getClockVisible()) View.VISIBLE else View.GONE
                (clockArea?.getChildAt(0) as? TextClock)?.textSize = settings.getHomeClockSize().toFloat()
                (clockArea?.getChildAt(1) as? TextClock)?.visibility =
                    if (settings.getHomeDateVisible()) View.VISIBLE else View.GONE
            }
        }

        if (dockChanged || iconsChanged) refreshDock()
        if (drawerChanged || iconsChanged) refreshDrawer()

        if (appsChanged && drawerAppsBuilt && ::search.isInitialized) {
            showApps(search.text.toString())
        }

        if (changedKeys.any {
                it.startsWith("status_bar_") || it.startsWith("navigation_bar_") ||
                    it == "immersive_sticky_enabled"
            }) {
            NexisDesign.configureLauncherSystemBars(this, settings)
        }

        if (changedKeys.any { it.startsWith("motion_") }) NexisMotion.configure(this)
    }

    private fun refreshDrawer() {
        if (!::root.isInitialized || !::drawer.isInitialized) return
        val parent = drawer.parent as? ViewGroup ?: return
        val index = parent.indexOfChild(drawer)
        val params = drawer.layoutParams
        val query = if (::search.isInitialized) search.text.toString() else ""
        parent.removeView(drawer)
        buildDrawer()
        parent.addView(drawer, index.coerceAtLeast(0), params)
        drawer.visibility = View.GONE
        drawerOpen = false
        drawerAppsBuilt = false
        if (appPresentationReady) {
            showApps(query)
            drawerAppsBuilt = true
        }
    }

    private fun refreshInstalledApps() {
        if (!::settings.isInitialized) return
        // Keep the page selected by the user while rebuilding app-backed home content.
        currentPage = currentPage.coerceIn(0, totalPages - 1)
        settings.setCurrentPage(currentPage)
        appPresentationReady = false
        drawerAppsBuilt = false
        loadAppCatalogAsync()
    }

    private fun openSettings() {
        settingsSnapshotBefore = getSharedPreferences("nexis_launcher_settings", MODE_PRIVATE).all
            .mapValues { (_, value) -> if (value is Set<*>) value.toSet() else value }
        startActivity(
            Intent(this, SettingsActivity::class.java)
        )
    }

    // HOME SCREEN

    private fun buildHome() {
        home = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(
                if (settings.getHomeBackgroundStyle() == 1) NexisDesign.backgroundColor
                else Color.TRANSPARENT
            )
            setPadding(dp(22), dp(35), dp(22), dp(18))
        }

        val clock = TextClock(this).apply {
            format12Hour = "h:mm"
            format24Hour = "HH:mm"
            textSize = settings.getHomeClockSize().toFloat()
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
            visibility = if (settings.getHomeDateVisible()) View.VISIBLE else View.GONE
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
                "up" -> performHomeGesture(settings.getSwipeUpAction())
                "down" -> performHomeGesture(settings.getSwipeDownAction())
                "double" -> performHomeGesture(settings.getDoubleTapAction())
                "left" -> changePage(1)
                "right" -> changePage(-1)
            }
        }

        pageContainer.setBackgroundColor(Color.TRANSPARENT)

        // Long-press home screen to open edit panel

        pageContainer.isLongClickable = true

        pageContainer.setOnLongClickListener {
            if (!homeDrawerGestureIntent) showEditPanel()
            true
        }

        // Widget drag events are handled by the persistent root view. The page is rebuilt
        // during edge switching, so it must not own the drag lifecycle.

        homePageIndicator = TextView(this).apply {
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(mutedColor)
            setPadding(0, dp(10), 0, dp(12))
        }

        // DOCK

        val dockIconSize = settings.getDockIconSize()
        val dockCornerRadius = settings.getDockCornerRadius()
        val dockItemSpacing = settings.getDockItemSpacing()
        val dockLabelSpacing = settings.getDockLabelSpacing()

        val dockColumns = settings.getDockColumns().coerceAtMost(settings.getDockIconCount())
        val dockRows = (settings.getDockIconCount() + dockColumns - 1) / dockColumns
        val dockCellHeight = dockIconSize +
            if (settings.getDockLabelsVisible()) settings.getDockLabelSize() + dockLabelSpacing + 16 else 12
        val dockHeight = dockRows * dockCellHeight + 20 + dockItemSpacing * 2
        val dock = object : FrameLayout(this) {
            private val dockClipPath = android.graphics.Path()
            private val dockClipBounds = android.graphics.RectF()

            override fun draw(canvas: Canvas) {
                if (width <= 0 || height <= 0) {
                    super.draw(canvas)
                    return
                }
                dockClipPath.reset()
                dockClipBounds.set(0f, 0f, width.toFloat(), height.toFloat())
                val radius = dp(dockCornerRadius).toFloat()
                dockClipPath.addRoundRect(
                    dockClipBounds,
                    radius,
                    radius,
                    android.graphics.Path.Direction.CW
                )
                val saveCount = canvas.save()
                canvas.clipPath(dockClipPath)
                super.draw(canvas)
                canvas.restoreToCount(saveCount)
            }
        }.apply {
            setPadding(dp(8), dp(10 + dockItemSpacing), dp(8), dp(10 + dockItemSpacing))
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: android.graphics.Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, dp(dockCornerRadius).toFloat())
                }
            }
            clipToOutline = true
        }
        dockView = dock
        applyDockBackground(dock, dockIconSize, dockCornerRadius)

        dockRemoveButtons.clear()
        val dockGrid = GridLayout(this).apply {
            columnCount = dockColumns
            rowCount = dockRows
            useDefaultMargins = false
            alignmentMode = GridLayout.ALIGN_BOUNDS
        }
        findDockApps().take(settings.getDockIconCount()).forEachIndexed { index, info ->

            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                isClickable = true
                isFocusable = true
                setPadding(dp(8), dp(4), dp(8), dp(4))

                setOnClickListener {
                    launchApp(info)
                }
                setOnLongClickListener {
                    val packageName = info.activityInfo.packageName
                    val clip = ClipData.newPlainText("nexis-dock-app", packageName)
                    startDragAndDrop(clip, View.DragShadowBuilder(this), packageName, 0)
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
                text = appLabel(info)
                textSize = settings.getDockLabelSize().toFloat()
                visibility = if (settings.getDockLabelsVisible()) View.VISIBLE else View.GONE
                setTextColor(textColor)
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }

            item.addView(label, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = if (settings.getDockLabelsVisible()) dp(dockLabelSpacing) else 0
            })

            val cell = GridLayout.LayoutParams(
                GridLayout.spec(index / dockColumns),
                GridLayout.spec(index % dockColumns, 1f)
            ).apply {
                width = 0
                height = dp(dockCellHeight)
                setMargins(dp(dockItemSpacing), dp(dockItemSpacing / 2), dp(dockItemSpacing), dp(dockItemSpacing / 2))
            }
            val dockItem = FrameLayout(this).apply {
                alpha = 0f
                scaleX = 0.92f
                scaleY = 0.92f
            }
            dockItem.addView(item, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            ))
            val removeButton = ImageView(this).apply {
                setImageResource(R.drawable.ic_remove_app)
                imageTintList = android.content.res.ColorStateList.valueOf(Color.WHITE)
                background = rounded(Color.argb(225, 150, 45, 55), 20)
                setPadding(dp(4), dp(4), dp(4), dp(4))
                contentDescription = "Remove dock app"
                visibility = View.GONE
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    val updated = if (settings.hasCustomDock()) {
                        settings.getDockPackages().toMutableList()
                    } else {
                        findDockApps().map { it.activityInfo.packageName }.toMutableList()
                    }
                    updated.remove(info.activityInfo.packageName)
                    settings.setDockPackages(updated)
                    refreshDock()
                }
            }
            dockRemoveButtons.add(removeButton)
            dockItem.addView(removeButton, FrameLayout.LayoutParams(
                dp(25), dp(25), Gravity.TOP or Gravity.END
            ))
            dockGrid.addView(dockItem, cell)
            dockItem.post {
                NexisMotion.enter(dockItem, NexisMotion.Component.DOCK)
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(NexisMotion.duration(180L, NexisMotion.Component.DOCK))
                    .start()
            }
        }
        dock.addView(dockGrid, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        ))
        dock.setOnDragListener { view, event ->
            when (event.action) {
                android.view.DragEvent.ACTION_DRAG_STARTED -> {
                    val description = event.clipDescription
                    description != null && description.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN)
                }
                android.view.DragEvent.ACTION_DRAG_ENTERED -> {
                    view.alpha = 0.78f
                    true
                }
                android.view.DragEvent.ACTION_DRAG_EXITED -> {
                    view.alpha = 1f
                    true
                }
                android.view.DragEvent.ACTION_DROP -> {
                    val packageName = event.clipData?.getItemAt(0)?.text?.toString().orEmpty()
                    val installed = apps.any { it.activityInfo.packageName == packageName }
                    if (installed) {
                        val dockPackages = if (settings.hasCustomDock()) {
                            settings.getDockPackages().toMutableList()
                        } else {
                            findDockApps().map { it.activityInfo.packageName }.toMutableList()
                        }

                        val sourceIndex = dockPackages.indexOf(packageName)
                        if (sourceIndex >= 0) dockPackages.removeAt(sourceIndex)

                        val columns = dockColumns.coerceAtLeast(1)
                        val rows = dockRows.coerceAtLeast(1)
                        val cellWidth = (dockGrid.width.toFloat() / columns).coerceAtLeast(1f)
                        val cellHeight = (dockGrid.height.toFloat() / rows).coerceAtLeast(1f)
                        val targetColumn = ((event.x - dock.paddingLeft) / cellWidth)
                            .toInt().coerceIn(0, columns - 1)
                        val targetRow = ((event.y - dock.paddingTop) / cellHeight)
                            .toInt().coerceIn(0, rows - 1)
                        val targetIndex = (targetRow * columns + targetColumn)
                            .coerceIn(0, dockPackages.size)

                        dockPackages.add(targetIndex, packageName)
                        while (dockPackages.size > settings.getDockIconCount()) {
                            dockPackages.removeAt(dockPackages.lastIndex)
                        }

                        settings.setDockPackages(dockPackages)
                        refreshDock()
                    }
                    true
                }
                android.view.DragEvent.ACTION_DRAG_ENDED -> {
                    view.alpha = 1f
                    true
                }
                else -> true
            }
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

        home.addView(homePageIndicator)

        home.addView(
            dock,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(dockHeight)
            )
        )
    }

    private fun findDockApps(): List<ResolveInfo> {
        val configured = settings.getDockPackages()
        if (settings.hasCustomDock()) {
            return configured.mapNotNull { packageName ->
                apps.firstOrNull { it.activityInfo.packageName == packageName }
            }
        }

        val preferred = listOf(
            "phone",
            "messages",
            "chrome",
            "camera"
        )

        val selected = mutableListOf<ResolveInfo>()

        preferred.forEach { keyword ->
            val match = apps.firstOrNull {
                appLabel(it)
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

    private fun homePageSwipeThreshold(): Float {
        val normalized = (settings.getHomePageSensitivity() - 1) / 99f
        return dp((90f - normalized * 78f).toInt()).toFloat()
    }

    private fun changePage(direction: Int) {
        if (navigatingPage || drawerOpen || editPanelOpen) return

        val nextPage = currentPage + direction

        if (nextPage !in 0 until totalPages) return

        navigatingPage = true
        pageContainer.setLayerType(View.LAYER_TYPE_HARDWARE, null)

        val exitDistance = if (direction > 0) {
            -pageContainer.width.toFloat()
        } else {
            pageContainer.width.toFloat()
        }

        NexisMotion.animate(pageContainer, NexisMotion.Component.HOME)
            .translationX(exitDistance)
            .alpha(0.25f)
            .setDuration(NexisMotion.duration(120L, NexisMotion.Component.HOME))
            .withEndAction {

                currentPage = nextPage
                settings.setCurrentPage(currentPage)
                updatePage()

                pageContainer.translationX = -exitDistance

                NexisMotion.animate(pageContainer, NexisMotion.Component.HOME)
                    .translationX(0f)
                    .alpha(1f)
                    .setDuration(NexisMotion.duration(180L, NexisMotion.Component.HOME))
                    .withEndAction {
                        navigatingPage = false
                        pageContainer.setLayerType(View.LAYER_TYPE_NONE, null)
                    }
                    .start()
            }
            .start()
    }

    private fun gridCellBackground(highlight: Boolean = false): GradientDrawable {
        return GradientDrawable().apply {
            setColor(
                if (highlight) Color.argb(45, 255, 255, 255)
                else Color.TRANSPARENT
            )
            cornerRadius = dp(12).toFloat()
            if (editPanelOpen) {
                setStroke(
                    dp(1),
                    Color.argb(if (highlight) 190 else 85, 255, 255, 255)
                )
            }
        }
    }

    private fun animateGridCellHighlight(cell: View, highlighted: Boolean) {
        val transition = android.graphics.drawable.TransitionDrawable(
            arrayOf(
                gridCellBackground(!highlighted),
                gridCellBackground(highlighted)
            )
        ).apply { isCrossFadeEnabled = true }
        cell.background = transition
        transition.startTransition(150)
    }

    private fun updatePage() {
        stopEditWiggle()
        pageContainer.removeAllViews()

        val columns = settings.getHomeGridColumns()
        val rows = settings.getHomeGridRows()
        val capacity = columns * rows
        val slots = settings.getHomeShortcutGrid(currentPage, 64)
        val widgetLayouts = prepareWidgetGridLayout(columns, rows, slots)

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
            visibility = if (editPanelOpen || activeHomeDragWidgetId != null) View.VISIBLE else View.GONE
        }

        repeat(capacity) { index ->
            val packageName = slots[index]
            val cell = FrameLayout(this).apply {
                setPadding(dp(3), dp(4), dp(3), dp(4))
                background = gridCellBackground()
            }

            if (packageName.isNotBlank()) {
                if (packageName.startsWith("folder:")) {
                    val folderId = packageName.substringAfter(":")
                    val folderItem = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER
                        setPadding(dp(2), dp(4), dp(2), dp(4))
                        isClickable = true
                        isFocusable = true
                        setOnClickListener { showFolder(folderId) }
                        setOnLongClickListener {
                            startHomeShortcutDrag(this, packageName)
                        }
                    }
                    val appearance = settings.getFolderAppearance(folderId)
                    val previewStyle = settings.getFolderPreviewStyle(folderId)
                    val previewRadius = settings.getFolderCornerRadius(folderId)
                    val previewOpacity = settings.getFolderOpacity(folderId)
                    val previewColor = when (appearance) {
                        1 -> Color.rgb(95, 105, 120)
                        2 -> NexisDesign.selectedColor
                        else -> Color.rgb(90, 96, 108)
                    }
                    val previewColumns = if (previewStyle == 1) 3 else if (previewStyle == 2) 1 else 2
                    val previewRows = if (previewStyle == 2) 1 else if (previewStyle == 1) 3 else 2
                    val preview = GridLayout(this).apply {
                        columnCount = previewColumns
                        rowCount = previewRows
                        background = IconShapeMask.shapeBackground(
                            Color.argb(previewOpacity * 150 / 100, Color.red(previewColor), Color.green(previewColor), Color.blue(previewColor)),
                            settings.getIconShape(),
                            previewRadius,
                            resources.displayMetrics.density
                        )
                        setPadding(dp(5), dp(5), dp(5), dp(5))
                        clipChildren = true
                        clipToPadding = true
                        clipToOutline = true
                        isFocusable = false
                    }
                    val previewApps = settings.getFolderApps(folderId).take(
                        if (previewStyle == 2) 1 else if (previewStyle == 1) 9 else 4
                    )
                    val previewCellDp = 50f / previewColumns
                    val previewIconDp = (previewCellDp * 0.72f).toInt().coerceAtLeast(8)
                    previewApps.forEachIndexed { previewIndex, appPackage ->
                        val appInfo = apps.firstOrNull { it.activityInfo.packageName == appPackage }
                        val previewCell = FrameLayout(this).apply {
                            clipChildren = true
                            clipToPadding = true
                            isFocusable = false
                        }
                        val previewIcon = if (appInfo != null) createAppIcon(appInfo) else ImageView(this)
                        previewIcon.apply {
                            scaleType = ImageView.ScaleType.FIT_CENTER
                            adjustViewBounds = false
                            setPadding(0, 0, 0, 0)
                        }
                        previewCell.addView(previewIcon, FrameLayout.LayoutParams(
                            dp(previewIconDp),
                            dp(previewIconDp),
                            Gravity.CENTER
                        ))
                        val previewRow = previewIndex / previewColumns
                        val previewColumn = previewIndex % previewColumns
                        preview.addView(previewCell, GridLayout.LayoutParams(
                            GridLayout.spec(previewRow, 1, 1f),
                            GridLayout.spec(previewColumn, 1, 1f)
                        ).apply {
                            width = 0
                            height = 0
                        })
                    }
                    folderItem.addView(preview, LinearLayout.LayoutParams(dp(60), dp(60)))
                    val folderLabel = TextView(this).apply {
                        text = settings.getFolderName(folderId)
                        textSize = settings.getHomeLabelSize().toFloat()
                        setTextColor(textColor)
                        gravity = Gravity.CENTER
                        maxLines = 2
                        ellipsize = TextUtils.TruncateAt.END
                        visibility = if (settings.getHomeLabelsVisible()) View.VISIBLE else View.GONE
                    }
                    folderItem.addView(folderLabel)
                    if (editPanelOpen) startEditWiggle(folderItem, index)
                    cell.addView(folderItem, FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    ))
                    if (editPanelOpen) {
                        val removeButton = ImageView(this).apply {
                            setImageResource(R.drawable.ic_remove_app)
                            imageTintList = android.content.res.ColorStateList.valueOf(Color.WHITE)
                            background = rounded(Color.argb(225, 150, 45, 55), 20)
                            setPadding(dp(4), dp(4), dp(4), dp(4))
                            contentDescription = "Remove folder"
                            setOnClickListener {
                                slots[index] = ""
                                settings.deleteFolder(folderId)
                                settings.setHomeShortcutGrid(currentPage, slots, 64)
                                updatePage()
                            }
                        }
                        cell.addView(removeButton, FrameLayout.LayoutParams(dp(25), dp(25), Gravity.TOP or Gravity.END))
                    }
                } else {
                val info = apps.firstOrNull {
                    it.activityInfo.packageName == packageName
                }
                if (info != null) {
                    val item = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER
                        // Preserve room for the icon label inside the fixed-height grid row.
                        setPadding(dp(2), 0, dp(2), 0)
                        isClickable = true
                        isFocusable = true
                        setOnClickListener {
                            if (widgetResizeModeId != null) {
                                widgetResizeModeId = null
                                updatePage()
                                return@setOnClickListener
                            }
                            if (editPanelOpen) {
                                showShortcutOptions(packageName)
                            } else {
                                launchApp(info)
                            }
                        }
                        attachAppPressHandling(this, info, true)
                    }

                    if (editPanelOpen) startEditWiggle(item, index)
                    item.addView(
                        createAppIcon(info),
                        LinearLayout.LayoutParams(
                            dp(settings.getHomeIconSize()),
                            dp(settings.getHomeIconSize())
                        )
                    )

                    val label = TextView(this).apply {
                        text = appLabel(info)
                        textSize = settings.getHomeLabelSize().toFloat()
                        setTextColor(textColor)
                        gravity = Gravity.CENTER
                        maxLines = 2
                        ellipsize = TextUtils.TruncateAt.END
                        visibility = if (settings.getHomeLabelsVisible()) View.VISIBLE else View.GONE
                        setPadding(0, dp(settings.getHomeLabelSpacing()), 0, 0)
                    }
                    item.addView(label)

                    cell.addView(
                        item,
                        FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    )

                    if (editPanelOpen) {
                        val removeButton = ImageView(this).apply {
                            setImageResource(R.drawable.ic_remove_app)
                            imageTintList = android.content.res.ColorStateList.valueOf(Color.WHITE)
                            background = rounded(Color.argb(225, 150, 45, 55), 20)
                            setPadding(dp(4), dp(4), dp(4), dp(4))
                            contentDescription = "Remove app"
                            isClickable = true
                            isFocusable = true
                            setOnClickListener {
                                settings.removeHomeShortcut(currentPage, packageName)
                                updatePage()
                            }
                        }
                        cell.addView(
                            removeButton,
                            FrameLayout.LayoutParams(
                                dp(25),
                                dp(25),
                                Gravity.TOP or Gravity.END
                            )
                        )
                    }
                }
                }
            } else if (editPanelOpen) {
                val addHint = TextView(this).apply {
                    text = "+\nAdd app"
                    textSize = 12f
                    setTextColor(Color.argb(190, 255, 255, 255))
                    gravity = Gravity.CENTER
                    isClickable = false
                }
                cell.addView(
                    addHint,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                )
                cell.isClickable = true
                cell.isFocusable = true
                cell.setOnClickListener {
                    showAppPicker(index)
                }
            }

            var folderPreview: View? = null
            fun clearFolderPreview() {
                folderPreview?.let { cell.removeView(it) }
                folderPreview = null
                cell.getChildAt(0)?.let {
                    it.animate().cancel()
                    it.scaleX = 1f
                    it.scaleY = 1f
                    it.alpha = 1f
                }
            }
            cell.setOnDragListener { _, event ->
                if (event.clipDescription?.label?.toString() == "nexis-widget") {
                    return@setOnDragListener false
                }
                when (event.action) {
                    android.view.DragEvent.ACTION_DRAG_STARTED -> true
                    android.view.DragEvent.ACTION_DRAG_LOCATION -> {
                        val location = IntArray(2)
                        cell.getLocationOnScreen(location)
                        handleHomeDragEdge(location[0] + event.x)
                        true
                    }
                    android.view.DragEvent.ACTION_DRAG_ENTERED -> {
                        animateGridCellHighlight(cell, true)
                        val dragged = event.clipData?.getItemAt(0)?.text?.toString().orEmpty()
                        val sourceIndex = slots.indexOf(dragged)
                        val destination = slots[index]
                        if (sourceIndex >= 0 && sourceIndex != index &&
                            destination.isNotBlank() && !destination.startsWith("folder:") &&
                            !dragged.startsWith("folder:")
                        ) {
                            val firstInfo = apps.firstOrNull { it.activityInfo.packageName == dragged }
                            val secondInfo = apps.firstOrNull { it.activityInfo.packageName == destination }
                            if (firstInfo != null && secondInfo != null) {
                                val preview = LinearLayout(this@MainActivity).apply {
                                    orientation = LinearLayout.HORIZONTAL
                                    gravity = Gravity.CENTER
                                    setPadding(dp(7), dp(7), dp(7), dp(7))
                                    background = NexisDesign.interactiveSurface(
                                        this@MainActivity, NexisDesign.elevatedSurfaceColor, NexisDesign.radiusMedium
                                    )
                                    elevation = dp(8).toFloat()
                                    addView(createAppIcon(firstInfo), LinearLayout.LayoutParams(dp(27), dp(27)))
                                    addView(createAppIcon(secondInfo), LinearLayout.LayoutParams(dp(27), dp(27))
                                        .apply { marginStart = dp(4) })
                                    scaleX = 0.82f
                                    scaleY = 0.82f
                                    alpha = 0f
                                }
                                folderPreview = preview
                                cell.addView(preview, FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.WRAP_CONTENT,
                                    ViewGroup.LayoutParams.WRAP_CONTENT,
                                    Gravity.CENTER
                                ))
                                NexisMotion.enter(preview).scaleX(1f).scaleY(1f).alpha(1f)
                                    .setDuration(NexisMotion.durationQuick).start()
                                val sourceGrid = pageContainer.getChildAt(0) as? ViewGroup
                                val sourceCell = sourceGrid?.getChildAt(sourceIndex) as? ViewGroup
                                val sourceView = sourceCell?.getChildAt(0)
                                if (sourceView != null) {
                                    NexisMotion.animate(sourceView).scaleX(0.88f).scaleY(0.88f).alpha(0.45f)
                                        .setDuration(NexisMotion.durationQuick).start()
                                }
                                cell.getChildAt(0)?.let { targetView ->
                                    NexisMotion.animate(targetView).scaleX(0.88f).scaleY(0.88f).alpha(0.35f)
                                        .setDuration(NexisMotion.durationQuick).start()
                                }
                            }
                        }
                        true
                    }
                    android.view.DragEvent.ACTION_DRAG_EXITED -> {
                        animateGridCellHighlight(cell, false)
                        clearFolderPreview()
                        true
                    }
                    android.view.DragEvent.ACTION_DROP -> {
                        clearFolderPreview()
                        if (event.clipDescription?.label?.toString() == "nexis-widget") {
                            // Let the page-level widget drop target handle placement.
                            // Consuming this here prevents handleHomeWidgetDrop() from running.
                            return@setOnDragListener false
                        }
                        val draggedPackage = event.clipData
                            .getItemAt(0).text?.toString().orEmpty()
                        val source = slots.indexOf(draggedPackage)
                        val crossPageSource = activeHomeDragSourcePage
                        if (activeHomeDragPackage == draggedPackage &&
                            crossPageSource >= 0 && crossPageSource != currentPage &&
                            !draggedPackage.startsWith("folder:")
                        ) {
                            val sourceSlots = settings.getHomeShortcutGrid(crossPageSource, 64)
                            val originalIndex = sourceSlots.indexOf(draggedPackage)
                            if (originalIndex >= 0) {
                                val destinationPackage = slots[index]
                                when {
                                    destinationPackage.isBlank() -> slots[index] = draggedPackage
                                    destinationPackage.startsWith("folder:") ->
                                        settings.addToFolder(destinationPackage.substringAfter(":"), draggedPackage)
                                    destinationPackage != draggedPackage -> {
                                        val folderId = settings.createFolder(currentPage, draggedPackage, destinationPackage)
                                        if (folderId != null) slots[index] = "folder:$folderId"
                                    }
                                }
                                if (slots[index].isNotBlank() || destinationPackage.startsWith("folder:")) {
                                    sourceSlots[originalIndex] = ""
                                    settings.setHomeShortcutGrid(crossPageSource, sourceSlots, 64)
                                    settings.setHomeShortcutGrid(currentPage, slots, 64)
                                    updatePage()
                                }
                            }
                        } else if (source < 0 && draggedPackage.isNotBlank() &&
                            !draggedPackage.startsWith("folder:") &&
                            apps.any { it.activityInfo.packageName == draggedPackage }
                        ) {
                            val destinationPackage = slots[index]
                            when {
                                destinationPackage.isBlank() -> {
                                    slots[index] = draggedPackage
                                }
                                destinationPackage.startsWith("folder:") -> {
                                    settings.addToFolder(destinationPackage.substringAfter(":"), draggedPackage)
                                }
                                destinationPackage != draggedPackage -> {
                                    val folderId = settings.createFolder(
                                        currentPage, draggedPackage, destinationPackage
                                    )
                                    if (folderId != null) slots[index] = "folder:$folderId"
                                }
                            }
                            settings.setHomeShortcutGrid(currentPage, slots, 64)
                            updatePage()
                        } else if (source >= 0 && source != index) {
                            val destinationPackage = slots[index]
                            when {
                                destinationPackage.isBlank() -> {
                                    slots[index] = draggedPackage
                                    slots[source] = ""
                                }
                                destinationPackage.startsWith("folder:") -> {
                                    val folderId = destinationPackage.substringAfter(":")
                                    if (draggedPackage.startsWith("folder:")) {
                                        val sourceId = draggedPackage.substringAfter(":")
                                        settings.getFolderApps(sourceId).forEach { settings.addToFolder(folderId, it) }
                                        settings.deleteFolder(sourceId)
                                    } else settings.addToFolder(folderId, draggedPackage)
                                    slots[source] = ""
                                }
                                draggedPackage.startsWith("folder:") -> {
                                    val folderId = draggedPackage.substringAfter(":")
                                    settings.addToFolder(folderId, destinationPackage)
                                    slots[index] = draggedPackage
                                    slots[source] = ""
                                }
                                else -> {
                                    val folderId = settings.createFolder(currentPage, draggedPackage, destinationPackage)
                                    if (folderId != null) {
                                        slots[index] = "folder:$folderId"
                                        slots[source] = ""
                                    }
                                }
                            }
                            settings.setHomeShortcutGrid(currentPage, slots, 64)
                            updatePage()
                        }
                        true
                    }
                    android.view.DragEvent.ACTION_DRAG_ENDED -> {
                        cell.background = gridCellBackground()
                        clearFolderPreview()
                        finishHomeShortcutDrag()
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
                val itemSpacing = dp(settings.getHomeItemSpacing())
                setMargins(itemSpacing, itemSpacing, itemSpacing, itemSpacing)
            }
            grid.addView(cell, params)
        }

        grid.setOnDragListener { _, event ->
            if (event.clipDescription?.label?.toString() == "nexis-widget") {
                return@setOnDragListener false
            }
            when (event.action) {
                android.view.DragEvent.ACTION_DRAG_STARTED -> {
                    if (activeHomeDragWidgetId == null) removeTarget.visibility = View.VISIBLE
                    true
                }
                android.view.DragEvent.ACTION_DRAG_LOCATION -> {
                    if (activeHomeDragWidgetId == null) {
                        val location = IntArray(2)
                        grid.getLocationOnScreen(location)
                        handleHomeDragEdge(location[0] + event.x)
                    }
                    true
                }
                android.view.DragEvent.ACTION_DROP -> true
                android.view.DragEvent.ACTION_DRAG_ENDED -> {
                    if (activeHomeDragWidgetId == null) {
                        removeTarget.visibility =
                            if (editPanelOpen) View.VISIBLE else View.GONE
                        finishHomeShortcutDrag()
                    }
                    true
                }
                else -> true
            }
        }

        removeTarget.setOnDragListener { _, event ->
            if (event.clipDescription?.label?.toString() == "nexis-widget") {
                return@setOnDragListener false
            }
            when (event.action) {
                android.view.DragEvent.ACTION_DRAG_STARTED -> true
                android.view.DragEvent.ACTION_DROP -> {
                    if (event.clipDescription?.label?.toString() == "nexis-widget") {
                        val widgetId = event.clipData?.getItemAt(0)?.text?.toString()?.toIntOrNull()
                        val sourcePage = activeHomeDragSourcePage
                        if (widgetId != null && sourcePage >= 0) {
                            val sourceIds = settings.getWidgetIds(sourcePage).filterNot { it == widgetId }
                            settings.setWidgetIds(sourcePage, sourceIds)
                            appWidgetHost.deleteAppWidgetId(widgetId)
                            updatePage()
                        }
                        return@setOnDragListener true
                    }
                    val packageName = event.clipData
                        .getItemAt(0).text?.toString().orEmpty()
                    val dockPackages = if (settings.hasCustomDock()) {
                        settings.getDockPackages().toMutableList()
                    } else {
                        findDockApps().map { it.activityInfo.packageName }.toMutableList()
                    }
                    if (dockPackages.remove(packageName)) {
                        settings.setDockPackages(dockPackages)
                        recreate()
                    } else {
                        settings.removeHomeShortcut(currentPage, packageName)
                        updatePage()
                    }
                    true
                }
                else -> true
            }
        }

        addWidgetsToGrid(grid, columns, rows, widgetLayouts)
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

        if (slots.take(capacity).none { it.isNotBlank() } && !editPanelOpen && settings.getWidgetIds(currentPage).isEmpty()) {
            val empty = TextView(this).apply {
                text = "Long-press an app in the drawer\nto add it here"
                textSize = 12f
                letterSpacing = 0.04f
                setTextColor(mutedColor)
                gravity = Gravity.CENTER
                isLongClickable = true
                setOnLongClickListener {
                    if (!homeDrawerGestureIntent) showEditPanel()
                    true
                }
            }
            pageContainer.addView(
                empty,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
        }

        homePageIndicator.text =
            "○  ".repeat(currentPage) + "●  " +
            "○  ".repeat(totalPages - currentPage - 1)
    }

    // HOME SCREEN EDIT PANEL

    private fun buildEditPanel() {
        editOverlay = FrameLayout(this).apply {
            background = createEditPanelBackground()
            visibility = View.GONE
            isClickable = true
            isFocusable = true
        }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), statusBarInset + dp(20), dp(22), navigationBarInset + dp(18))
        }

        content.addView(TextView(this).apply {
            text = "Home screen"
            textSize = 25f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(textColor)
        })
        content.addView(TextView(this).apply {
            text = "Your pages"
            textSize = 13f
            setTextColor(mutedColor)
            setPadding(0, dp(4), 0, dp(14))
        })

        pageEditorPreview = FrameLayout(this)
        content.addView(pageEditorPreview, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        content.addView(TextView(this).apply {
            text = "DEFAULT HOME PAGE"
            textSize = 10f
            letterSpacing = 0.12f
            gravity = Gravity.CENTER
            setTextColor(mutedColor)
            setPadding(0, dp(8), 0, dp(5))
        })
        pageEditorIndicators = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(2), 0, dp(12))
        }
        content.addView(pageEditorIndicators)

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        fun addEditorAction(iconRes: Int, label: String, action: () -> Unit, emphasized: Boolean = false) {
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                isClickable = true
                isFocusable = true
                background = NexisDesign.interactiveSurface(
                    this@MainActivity,
                    if (emphasized) NexisDesign.accentColor else NexisDesign.elevatedSurfaceColor,
                    NexisDesign.radiusMedium
                )
                setPadding(dp(4), dp(8), dp(4), dp(8))
                setOnClickListener { action() }
            }
            val icon = ImageView(this).apply {
                setImageResource(iconRes)
                imageTintList = android.content.res.ColorStateList.valueOf(
                    if (emphasized) Color.WHITE else textColor
                )
                scaleType = ImageView.ScaleType.FIT_CENTER
                contentDescription = label
            }
            item.addView(icon, LinearLayout.LayoutParams(dp(25), dp(25)))
            item.addView(TextView(this).apply {
                text = label
                textSize = 11f
                gravity = Gravity.CENTER
                setTextColor(if (emphasized) Color.WHITE else mutedColor)
                setPadding(0, dp(3), 0, 0)
            })
            actions.addView(item, LinearLayout.LayoutParams(0, dp(62), 1f).apply {
                setMargins(dp(4), 0, dp(4), 0)
            })
        }

        addEditorAction(R.drawable.ic_settings, "Settings", {
            closeEditPanel()
            openSettings()
        })
        addEditorAction(R.drawable.ic_widgets, "Widgets", {
            showWidgetPicker()
        })
        addEditorAction(R.drawable.ic_done, "Done", {
            closeEditPanel()
        }, true)

        content.addView(actions)
        editOverlay.addView(content, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        root.addView(editOverlay, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
    }

    private fun captureHomePagePreview(page: Int): Bitmap? {
        val originalPage = currentPage
        val originalEditMode = editPanelOpen
        return try {
            editPanelOpen = false
            currentPage = page
            updatePage()
            val width = pageContainer.width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
            val height = pageContainer.height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels
            pageContainer.measure(
                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
            )
            pageContainer.layout(0, 0, width, height)
            val previewWidth = width.coerceAtLeast(1)
            val previewHeight = height.coerceAtLeast(1)
            val bitmap = Bitmap.createBitmap(previewWidth, previewHeight, Bitmap.Config.ARGB_8888)
            // Keep the preview transparent so the live launcher wallpaper stays
            // stationary underneath the sliding page content.
            val canvas = Canvas(bitmap)
            pageContainer.draw(canvas)
            bitmap
        } catch (_: Exception) {
            null
        } finally {
            currentPage = originalPage
            editPanelOpen = originalEditMode
            updatePage()
        }
    }

    private fun renderPageEditor() {
        if (!::pageEditorPreview.isInitialized || !::pageEditorIndicators.isInitialized) return
        pageEditorPreview.removeAllViews()
        pageEditorIndicators.removeAllViews()

        val pageCount = totalPages
        editorPage = editorPage.coerceIn(0, pageCount - 1)
        val strip = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            clipToPadding = false
            setPadding(dp(2), dp(8), dp(18), dp(8))
        }
        val pages = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        repeat(pageCount) { index ->
            val card = FrameLayout(this).apply {
                background = rounded(NexisDesign.surfaceColor, 22)
                clipToOutline = true
                elevation = dp(if (index == editorPage) 7 else 2).toFloat()
                alpha = 0f
                scaleX = 0.94f
                scaleY = 0.94f
                translationY = dp(18).toFloat()
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    editorPage = index
                    renderPageEditor()
                }
            }
            val preview = captureHomePagePreview(index)
            if (preview != null) {
                card.addView(ImageView(this).apply {
                    setImageBitmap(preview)
                    scaleType = ImageView.ScaleType.FIT_XY
                    contentDescription = "Preview of home page ${index + 1}"
                }, FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
                ))
            } else {
                card.addView(TextView(this).apply {
                    text = "Page ${index + 1}"
                    gravity = Gravity.CENTER
                    setTextColor(mutedColor)
                }, FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
                ))
            }

            if (index == editorPage) {
                card.foreground = android.graphics.drawable.GradientDrawable().apply {
                    setColor(Color.TRANSPARENT)
                    setStroke(dp(2), NexisDesign.accentColor)
                    cornerRadius = dp(22).toFloat()
                }
            }

            if (pageCount > 1) {
                val delete = ImageView(this).apply {
                    setImageResource(R.drawable.ic_remove_app)
                    imageTintList = android.content.res.ColorStateList.valueOf(Color.WHITE)
                    background = rounded(Color.argb(210, 40, 43, 50), 18)
                    setPadding(dp(6), dp(6), dp(6), dp(6))
                    contentDescription = "Delete page ${index + 1}"
                    setOnClickListener {
                        AlertDialog.Builder(this@MainActivity)
                            .setTitle("Delete Page ${index + 1}?")
                            .setMessage("Apps and widgets on this page will be removed.")
                            .setNegativeButton("Cancel", null)
                            .setPositiveButton("Delete") { _, _ ->
                                val oldDefault = settings.getDefaultHomePage()
                                settings.removePage(index).forEach { appWidgetHost.deleteAppWidgetId(it) }
                                val newDefault = when {
                                    oldDefault == index -> 0
                                    oldDefault > index -> oldDefault - 1
                                    else -> oldDefault
                                }.coerceIn(0, totalPages - 1)
                                settings.setDefaultHomePage(newDefault)
                                editorPage = editorPage.coerceAtMost(totalPages - 1)
                                renderPageEditor()
                            }
                            .showNexis()
                    }
                }
                card.addView(delete, FrameLayout.LayoutParams(dp(32), dp(32), Gravity.TOP or Gravity.END).apply {
                    setMargins(0, dp(8), dp(8), 0)
                })
            }

            val pageTag = TextView(this).apply {
                text = "PAGE ${index + 1}"
                textSize = 9f
                letterSpacing = 0.08f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setBackgroundColor(Color.argb(165, 20, 23, 29))
                setPadding(dp(8), dp(4), dp(8), dp(4))
            }
            card.addView(pageTag, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            ).apply { bottomMargin = dp(8) })

            pages.addView(card, LinearLayout.LayoutParams(dp(190), dp(340)).apply {
                setMargins(dp(5), dp(4), dp(11), dp(4))
            })
            NexisMotion.enter(card, NexisMotion.Component.PAGE)
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .translationY(0f)
                .setStartDelay(index * 38L)
                .setDuration(NexisMotion.duration(260L, NexisMotion.Component.PAGE))
                .start()
        }

        val addPage = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            alpha = 0f
            scaleX = 0.94f
            scaleY = 0.94f
            translationY = dp(18).toFloat()
            background = NexisDesign.interactiveSurface(
                this@MainActivity, NexisDesign.elevatedSurfaceColor, NexisDesign.radiusLarge
            )
            isClickable = true
            isFocusable = true
            contentDescription = "Add page"
            setOnClickListener {
                if (totalPages >= 10) {
                    Toast.makeText(this@MainActivity, "You can have up to 10 pages", Toast.LENGTH_SHORT).show()
                } else {
                    settings.setPageCount(totalPages + 1)
                    editorPage = totalPages - 1
                    renderPageEditor()
                }
            }
        }
        val addIcon = ImageView(this).apply {
            setImageResource(R.drawable.ic_add)
            imageTintList = android.content.res.ColorStateList.valueOf(textColor)
            contentDescription = "Add page"
        }
        addPage.addView(addIcon, LinearLayout.LayoutParams(dp(34), dp(34)))
        addPage.addView(TextView(this).apply {
            text = "Add page"
            textSize = 12f
            setTextColor(mutedColor)
            gravity = Gravity.CENTER
            setPadding(0, dp(7), 0, 0)
        })
        pages.addView(addPage, LinearLayout.LayoutParams(dp(130), dp(340)).apply {
            setMargins(dp(2), dp(4), dp(5), dp(4))
        })
        NexisMotion.enter(addPage, NexisMotion.Component.PAGE)
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .translationY(0f)
            .setStartDelay(pageCount * 38L)
            .setDuration(NexisMotion.duration(280L, NexisMotion.Component.PAGE))
            .start()

        strip.addView(pages, ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        pageEditorPreview.addView(strip, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        strip.post {
            val target = pages.getChildAt(editorPage)
            if (target != null) strip.smoothScrollTo((target.left - dp(2)).coerceAtLeast(0), 0)
        }

        val defaultPage = settings.getDefaultHomePage().coerceIn(0, totalPages - 1)
        repeat(totalPages) { index ->
            val indicator = TextView(this).apply {
                text = if (index == defaultPage) "●" else "○"
                textSize = 17f
                gravity = Gravity.CENTER
                alpha = 0f
                scaleX = 0.75f
                scaleY = 0.75f
                setTextColor(if (index == defaultPage) NexisDesign.accentColor else mutedColor)
                setPadding(dp(5), 0, dp(5), 0)
                contentDescription = "Set page ${index + 1} as default"
                setOnClickListener {
                    settings.setDefaultHomePage(index)
                    renderPageEditor()
                }
            }
            pageEditorIndicators.addView(indicator)
            NexisMotion.enter(indicator, NexisMotion.Component.PAGE)
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setStartDelay(index * 32L)
                .setDuration(NexisMotion.duration(190L, NexisMotion.Component.PAGE))
                .start()
        }
    }

    private fun addEditOption(
        parent: LinearLayout,
        iconRes: Int,
        label: String,
        action: () -> Unit
    ) {
        val item = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            background = NexisDesign.interactiveSurface(this@MainActivity, NexisDesign.elevatedSurfaceColor, NexisDesign.radiusMedium)
            setPadding(dp(3), dp(5), dp(3), dp(5))

            setOnClickListener {
                action()
            }
        }

        val icon = ImageView(this).apply {
            setImageResource(iconRes)
            imageTintList = android.content.res.ColorStateList.valueOf(textColor)
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = label
            setPadding(dp(10), dp(10), dp(10), dp(10))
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
            ).apply {
                setMargins(dp(4), dp(2), dp(4), dp(2))
            }
        )
    }

    private fun refreshDock() {
        if (!::home.isInitialized || !::pageContainer.isInitialized) return

        val existingHome = home
        val existingPageContainer = pageContainer
        val existingIndicator = homePageIndicator
        val existingDock = dockView
        val dockParent = existingDock?.parent as? ViewGroup
        val dockLayoutParams = existingDock?.layoutParams

        // Rebuild the dock view only. The Activity and home-screen page stay alive.
        buildHome()
        val replacementDock = dockView

        // buildHome() attaches the replacement dock to its temporary home layout.
        // Detach it before moving it into the live home layout.
        (replacementDock?.parent as? ViewGroup)?.removeView(replacementDock)

        home = existingHome
        pageContainer = existingPageContainer
        homePageIndicator = existingIndicator

        if (dockParent != null && replacementDock != null && dockLayoutParams != null) {
            val index = dockParent.indexOfChild(existingDock)
            dockParent.removeView(existingDock)
            dockParent.addView(replacementDock, index.coerceAtLeast(0), dockLayoutParams)
        }
        updateDockEditControls()
    }

    private fun addDrawerDropTarget(parent: LinearLayout, title: String, addToDock: Boolean) {
        val target = TextView(this).apply {
            text = title
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(textColor)
            background = NexisDesign.interactiveSurface(
                this@MainActivity, NexisDesign.surfaceColor, 16
            )
            setPadding(dp(12), dp(11), dp(12), dp(11))
            setOnDragListener { view, event ->
                when (event.action) {
                    android.view.DragEvent.ACTION_DRAG_STARTED ->
                        event.clipDescription?.label == "nexis-drawer-app"
                    android.view.DragEvent.ACTION_DRAG_ENTERED -> {
                        view.background = NexisDesign.interactiveSurface(
                            this@MainActivity, NexisDesign.selectedColor, 16
                        )
                        true
                    }
                    android.view.DragEvent.ACTION_DRAG_EXITED,
                    android.view.DragEvent.ACTION_DRAG_ENDED -> {
                        view.background = NexisDesign.interactiveSurface(
                            this@MainActivity, NexisDesign.surfaceColor, 16
                        )
                        true
                    }
                    android.view.DragEvent.ACTION_DROP -> {
                        val packageName = event.clipData?.getItemAt(0)?.text?.toString().orEmpty()
                        val installed = apps.any { it.activityInfo.packageName == packageName }
                        if (!installed) return@setOnDragListener false

                        if (addToDock) {
                            val dockPackages = if (settings.hasCustomDock()) {
                                settings.getDockPackages().toMutableList()
                            } else {
                                findDockApps().map { it.activityInfo.packageName }.toMutableList()
                            }
                            dockPackages.remove(packageName)
                            if (dockPackages.size >= settings.getDockIconCount()) {
                                Toast.makeText(this@MainActivity, "The dock is full", Toast.LENGTH_SHORT).show()
                                return@setOnDragListener true
                            }
                            dockPackages.add(packageName)
                            settings.setDockPackages(dockPackages)
                            refreshDock()
                        } else {
                            val slots = settings.getHomeShortcutGrid(currentPage, 64)
                            val emptySlot = slots.indexOfFirst { it.isBlank() }
                            if (emptySlot < 0) {
                                Toast.makeText(this@MainActivity, "No free space on this home screen", Toast.LENGTH_SHORT).show()
                                return@setOnDragListener true
                            }
                            slots[emptySlot] = packageName
                            settings.setHomeShortcutGrid(currentPage, slots, 64)
                            updatePage()
                        }

                        closeDrawer()
                        true
                    }
                    else -> true
                }
            }
        }
        parent.addView(target, LinearLayout.LayoutParams(
            0, dp(46), 1f
        ).apply {
            if (addToDock) leftMargin = dp(6) else rightMargin = dp(6)
        })
    }

    private fun updateDockEditControls() {
        dockRemoveButtons.forEach { button ->
            button.visibility = if (editPanelOpen) View.VISIBLE else View.GONE
        }
    }

    private fun showEditPanel() {
        if (drawerOpen || editPanelOpen) return

        editPanelOpen = true
        editorPage = currentPage
        updatePage()
        updateDockEditControls()
        editOverlay.visibility = View.VISIBLE
        editOverlay.alpha = 0f
        editOverlay.translationY = dp(18).toFloat()

        editOverlay.post { renderPageEditor() }
        NexisMotion.enter(editOverlay, NexisMotion.Component.OVERLAY)
            .alpha(1f)
            .translationY(0f)
            .setDuration(NexisMotion.durationMedium)
            .start()
    }

    private fun closeEditPanel() {
        if (!editPanelOpen) return

        currentPage = editorPage.coerceIn(0, totalPages - 1)
        settings.setCurrentPage(currentPage)
        editPanelOpen = false
        updatePage()
        updateDockEditControls()

        NexisMotion.animate(editOverlay, NexisMotion.Component.OVERLAY)
            .alpha(0f)
            .translationY(dp(14).toFloat())
            .setDuration(NexisMotion.durationQuick)
            .withEndAction {
                editOverlay.visibility = View.GONE
                editOverlay.alpha = 1f
                editOverlay.translationY = 0f
            }
            .start()
    }

    private fun showAppPicker(targetIndex: Int?) {
        val names = apps.map { appLabel(it) }.toTypedArray()
        if (apps.isEmpty()) {
            Toast.makeText(this, "No applications found", Toast.LENGTH_SHORT).show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Add app to home screen")
            .setItems(names) { _, selected ->
                val packageName = apps[selected].activityInfo.packageName
                val columns = settings.getHomeGridColumns()
                val rows = settings.getHomeGridRows()
                val capacity = columns * rows
                val slots = settings.getHomeShortcutGrid(currentPage, 64)
                if (slots.contains(packageName)) {
                    Toast.makeText(this, "This app is already on this page", Toast.LENGTH_SHORT).show()
                } else {
                    val target = if (targetIndex != null) {
                        if (targetIndex in 0 until capacity &&
                            slots[targetIndex].isBlank() &&
                            !isWidgetCellOccupied(currentPage, targetIndex, columns, rows)
                        ) targetIndex else null
                    } else {
                        (0 until capacity).firstOrNull {
                            slots[it].isBlank() && !isWidgetCellOccupied(currentPage, it, columns, rows)
                        }
                    }
                    if (target == null) {
                        Toast.makeText(this, "No free grid space is available", Toast.LENGTH_SHORT).show()
                    } else {
                        slots[target] = packageName
                        settings.setHomeShortcutGrid(currentPage, slots, 64)
                        updatePage()
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .showNexis()
    }

    private fun showFolder(folderId: String) {
        val folderPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(14))
        }
        fun applyFolderBackground() {
            val base = when (settings.getFolderAppearance(folderId)) {
                1 -> Color.rgb(70, 80, 94)
                2 -> NexisDesign.selectedColor
                else -> NexisDesign.surfaceColor
            }
            val opacity = settings.getFolderOpacity(folderId) * 255 / 100
            val color = Color.argb(opacity, Color.red(base), Color.green(base), Color.blue(base))
            folderPanel.background = IconShapeMask.shapeBackground(
                color, settings.getIconShape(), settings.getFolderCornerRadius(folderId),
                resources.displayMetrics.density
            )
        }
        applyFolderBackground()

        val workspace = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        folderPanel.addView(workspace)
        val dialog = AlertDialog.Builder(this)
            .setView(folderPanel)
            .create().apply {
                setCanceledOnTouchOutside(true)
            }
        var editing = false
        var refreshFolderAfterDrag = false
        var renderFolderContent: (() -> Unit)? = null

        fun beginFolderRename() {
            val input = EditText(this).apply {
                setSingleLine(true)
                isFocusable = true
                isFocusableInTouchMode = true
                hint = "Folder name"
                setText(settings.getFolderName(folderId))
                setSelection(text.length)
                imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_DONE
                NexisDesign.styleInput(this@MainActivity, this)
            }
            val renameDialog = AlertDialog.Builder(this)
                .setTitle("Rename folder")
                .setView(input)
                .setPositiveButton("Save") { _, _ ->
                    val name = input.text.toString().trim()
                    if (name.isNotEmpty()) settings.setFolderName(folderId, name)
                    renderFolderContent?.invoke()
                    updatePage()
                }
                .setNegativeButton("Cancel", null)
                .create()

            renameDialog.setOnShowListener {
                NexisDesign.styleDialog(this, renameDialog)
                renameDialog.window?.setSoftInputMode(
                    WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
                        WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
                )
                renameDialog.window?.setLayout(
                    minOf(dp(360), resources.displayMetrics.widthPixels - dp(40)),
                    WindowManager.LayoutParams.WRAP_CONTENT
                )
                input.requestFocus()
                input.post {
                    val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
                    imm.showSoftInput(input, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
                }
            }
            renameDialog.show()
            renameDialog.window?.setSoftInputMode(
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
                    WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
            )
        }

        fun renderFolder() {
            workspace.removeAllViews()
            val header = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val title = NexisDesign.text(
                this, settings.getFolderName(folderId), 19f, textColor, true
            ).apply {
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setOnClickListener { beginFolderRename() }
                contentDescription = "Rename folder"
            }
            header.addView(title, LinearLayout.LayoutParams(0, dp(44), 1f))

            val more = TextView(this).apply {
                text = "⋮"
                textSize = 24f
                gravity = Gravity.CENTER
                setTextColor(textColor)
                contentDescription = "Folder options"
                background = NexisDesign.interactiveSurface(
                    this@MainActivity, NexisDesign.surfaceColor, NexisDesign.radiusLarge
                )
                setOnClickListener { anchor ->
                    val menu = android.widget.PopupMenu(this@MainActivity, anchor)
                    menu.menu.add("Rename folder").setOnMenuItemClickListener {
                        beginFolderRename()
                        true
                    }
                    menu.menu.add("Add apps").setOnMenuItemClickListener {
                        val current = settings.getFolderApps(folderId).filter { it.isNotBlank() }
                        val available = apps.filterNot { current.contains(it.activityInfo.packageName) }
                        if (available.isEmpty()) {
                            Toast.makeText(this@MainActivity, "No more apps are available to add", Toast.LENGTH_SHORT).show()
                        } else {
                            AlertDialog.Builder(this@MainActivity)
                                .setTitle("Add to folder")
                                .setItems(available.map { appLabel(it) }.toTypedArray()) { _, selected ->
                                    settings.addToFolder(folderId, available[selected].activityInfo.packageName)
                                    renderFolder()
                                    updatePage()
                                }
                                .setNegativeButton("Cancel", null)
                                .showNexis()
                        }
                        true
                    }
                    menu.menu.add(if (editing) "Finish rearranging" else "Rearrange apps").setOnMenuItemClickListener {
                        editing = !editing
                        renderFolder()
                        true
                    }
                    menu.menu.add("Grid size").setOnMenuItemClickListener {
                        showFolderGridSettings(folderId)
                        true
                    }
                    menu.menu.add("Appearance").setOnMenuItemClickListener {
                        val choices = arrayOf("Standard", "Frosted", "Accent")
                        AlertDialog.Builder(this@MainActivity)
                            .setTitle("Folder appearance")
                            .setSingleChoiceItems(choices, settings.getFolderAppearance(folderId)) { d, which ->
                                settings.setFolderAppearance(folderId, which)
                                applyFolderBackground()
                                d.dismiss()
                                updatePage()
                            }
                            .setNegativeButton("Close", null)
                            .showNexis()
                        true
                    }
                    menu.show()
                }
            }
            header.addView(more, LinearLayout.LayoutParams(dp(40), dp(40)))
            workspace.addView(header, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) })

            if (editing) {
                workspace.addView(NexisDesign.text(
                    this, "Drag apps to rearrange or move them out of the folder", 11f, mutedColor
                ).apply { setPadding(0, 0, 0, dp(8)) })
            }

            val columns = settings.getFolderGridColumns(folderId).coerceIn(2, 5)
            val rows = settings.getFolderGridRows(folderId).coerceIn(2, 5)
            val capacity = columns * rows
            val packages = settings.getFolderApps(folderId).filter { it.isNotBlank() }.toMutableList()
            val grid = GridLayout(this).apply {
                columnCount = columns
                rowCount = rows
                useDefaultMargins = false
            }

            fun removeFolderApp(packageName: String, moveToHome: Boolean) {
                val slots = settings.getHomeShortcutGrid(currentPage, 64)
                val folderIndex = slots.indexOf("folder:$folderId")
                var target: Int? = null
                if (moveToHome) {
                    val limit = (settings.getHomeGridColumns() * settings.getHomeGridRows()).coerceAtMost(64)
                    target = (0 until limit).firstOrNull { it != folderIndex && slots[it].isBlank() }
                    if (target == null) {
                        Toast.makeText(this, "No free home screen space", Toast.LENGTH_SHORT).show()
                        return
                    }
                }
                val remaining = settings.getFolderApps(folderId).filterNot { it == packageName }
                if (remaining.size <= 1) {
                    if (folderIndex >= 0) slots[folderIndex] = remaining.firstOrNull().orEmpty()
                    settings.deleteFolder(folderId)
                } else {
                    settings.setFolderApps(folderId, remaining)
                    renderFolder()
                }
                if (moveToHome && target != null) slots[target] = packageName
                settings.setHomeShortcutGrid(currentPage, slots, 64)
                updatePage()
            }

            repeat(capacity) { index ->
                val packageName = packages.getOrNull(index).orEmpty()
                val cell = FrameLayout(this).apply {
                    background = if (editing) NexisDesign.interactiveSurface(
                        this@MainActivity, NexisDesign.elevatedSurfaceColor, NexisDesign.radiusSmall
                    ) else ColorDrawable(Color.TRANSPARENT)
                    setPadding(dp(2), dp(2), dp(2), dp(2))
                    setOnDragListener { _, event ->
                        when (event.action) {
                            android.view.DragEvent.ACTION_DRAG_STARTED ->
                                event.clipDescription?.label == "nexis-folder-app"
                            android.view.DragEvent.ACTION_DRAG_ENTERED -> {
                                if (editing) background = rounded(NexisDesign.selectedColor, NexisDesign.radiusSmall)
                                true
                            }
                            android.view.DragEvent.ACTION_DRAG_EXITED -> {
                                background = if (editing) NexisDesign.interactiveSurface(
                                    this@MainActivity, NexisDesign.elevatedSurfaceColor, NexisDesign.radiusSmall
                                ) else ColorDrawable(Color.TRANSPARENT)
                                true
                            }
                            android.view.DragEvent.ACTION_DROP -> {
                                if (!editing) return@setOnDragListener false
                                val dragged = event.clipData.getItemAt(0).text?.toString().orEmpty()
                                val from = packages.indexOf(dragged)
                                if (from >= 0 && dragged != packageName) {
                                    if (packageName.isNotBlank()) java.util.Collections.swap(packages, from, index)
                                    else {
                                        // Remove first, then clamp against the shortened list.
                                        // Evaluating the insertion index before removeAt() can leave
                                        // it one past the new end of the list.
                                        val movedPackage = packages.removeAt(from)
                                        packages.add(index.coerceIn(0, packages.size), movedPackage)
                                    }
                                    settings.setFolderApps(folderId, packages.filter { it.isNotBlank() })
                                    // Wait until Android has finished dispatching the drag.
                                    // Rebuilding the grid during DROP can invalidate its drop targets.
                                    refreshFolderAfterDrag = true
                                }
                                true
                            }
                            android.view.DragEvent.ACTION_DRAG_ENDED -> {
                                background = if (editing) NexisDesign.interactiveSurface(
                                    this@MainActivity, NexisDesign.elevatedSurfaceColor, NexisDesign.radiusSmall
                                ) else ColorDrawable(Color.TRANSPARENT)
                                if (refreshFolderAfterDrag) {
                                    refreshFolderAfterDrag = false
                                    workspace.post {
                                        if (dialog.isShowing) renderFolder()
                                    }
                                }
                                true
                            }
                            else -> true
                        }
                    }
                }

                if (packageName.isNotBlank()) {
                    val info = apps.firstOrNull { it.activityInfo.packageName == packageName }
                    if (info != null) {
                        val item = LinearLayout(this).apply {
                            orientation = LinearLayout.VERTICAL
                            gravity = Gravity.CENTER
                            setPadding(dp(3), dp(3), dp(3), dp(3))
                            isClickable = true
                            isFocusable = true
                            setOnClickListener {
                                if (editing) {
                                    AlertDialog.Builder(this@MainActivity)
                                        .setTitle(appLabel(info))
                                        .setItems(arrayOf("Remove from folder", "Move to home screen")) { _, action ->
                                            removeFolderApp(packageName, action == 1)
                                        }
                                        .setNegativeButton("Cancel", null)
                                        .showNexis()
                                } else launchApp(info)
                            }
                            if (editing) setOnLongClickListener {
                                val clip = ClipData.newPlainText("nexis-folder-app", packageName)
                                startDragAndDrop(clip, View.DragShadowBuilder(this), packageName, 0)
                            }
                        }
                        item.addView(createAppIcon(info), LinearLayout.LayoutParams(dp(48), dp(48)))
                        item.addView(TextView(this).apply {
                            text = appLabel(info)
                            textSize = 11f
                            setTextColor(textColor)
                            gravity = Gravity.CENTER
                            maxLines = 2
                            ellipsize = TextUtils.TruncateAt.END
                        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(32)))
                        cell.addView(item, FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
                        ))
                    }
                } else if (editing) {
                    cell.addView(TextView(this).apply {
                        text = "+"
                        textSize = 25f
                        setTextColor(mutedColor)
                        gravity = Gravity.CENTER
                    }, FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
                    ))
                }

                grid.addView(cell, GridLayout.LayoutParams(
                    GridLayout.spec(index / columns, 1f),
                    GridLayout.spec(index % columns, 1f)
                ).apply {
                    width = 0
                    height = dp(100)
                    setMargins(dp(3), dp(3), dp(3), dp(3))
                })
                if (packageName.isNotBlank()) {
                    cell.alpha = 0f
                    cell.scaleX = 0.94f
                    cell.scaleY = 0.94f
                    cell.animate().cancel()
                    cell.postDelayed({
                        if (cell.parent === grid) {
                            cell.animate()
                                .alpha(1f)
                                .scaleX(1f)
                                .scaleY(1f)
                                .setDuration(190L)
                                .setInterpolator(android.view.animation.DecelerateInterpolator())
                                .start()
                        }
                    }, index * 16L)
                }
            }

            if (editing) {
                val moveOut = TextView(this).apply {
                    text = "Move app to home screen"
                    textSize = 12f
                    gravity = Gravity.CENTER
                    setTextColor(NexisDesign.accentColor)
                    background = NexisDesign.interactiveSurface(
                        this@MainActivity, NexisDesign.selectedColor, NexisDesign.radiusMedium
                    )
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                    setOnDragListener { _, event ->
                        when (event.action) {
                            android.view.DragEvent.ACTION_DRAG_STARTED ->
                                event.clipDescription?.label == "nexis-folder-app"
                            android.view.DragEvent.ACTION_DROP -> {
                                val dragged = event.clipData.getItemAt(0).text?.toString().orEmpty()
                                if (dragged.isNotBlank()) removeFolderApp(dragged, true)
                                true
                            }
                            else -> true
                        }
                    }
                }
                workspace.addView(moveOut, LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(40)
                ).apply { topMargin = dp(6) })
            }

            val availableHeightDp = (resources.displayMetrics.heightPixels /
                resources.displayMetrics.density * 0.52f).toInt().coerceIn(220, 380)
            val gridHeightDp = minOf(rows * 106, availableHeightDp)
            workspace.addView(ScrollView(this).apply {
                isFillViewport = false
                clipToPadding = false
                addView(grid, ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ))
            }, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(gridHeightDp)
            ))
        }

        pageContainer.setOnDragListener { _, event ->
            when (event.action) {
                android.view.DragEvent.ACTION_DRAG_STARTED ->
                    editing && event.clipDescription?.label == "nexis-folder-app"
                android.view.DragEvent.ACTION_DROP -> {
                    if (!editing) false else {
                        val dragged = event.clipData.getItemAt(0).text?.toString().orEmpty()
                        val columns = settings.getHomeGridColumns()
                        val rows = settings.getHomeGridRows()
                        val column = ((event.x / pageContainer.width.coerceAtLeast(1)) * columns).toInt().coerceIn(0, columns - 1)
                        val row = ((event.y / pageContainer.height.coerceAtLeast(1)) * rows).toInt().coerceIn(0, rows - 1)
                        val slots = settings.getHomeShortcutGrid(currentPage, 64)
                        val target = row * columns + column
                        if (target in slots.indices && slots[target].isBlank()) {
                            val remaining = settings.getFolderApps(folderId).filterNot { it == dragged }
                            val folderIndex = slots.indexOf("folder:$folderId")
                            if (remaining.size <= 1) {
                                if (folderIndex >= 0) slots[folderIndex] = remaining.firstOrNull().orEmpty()
                                settings.deleteFolder(folderId)
                                dialog.dismiss()
                            } else settings.setFolderApps(folderId, remaining)
                            slots[target] = dragged
                            settings.setHomeShortcutGrid(currentPage, slots, 64)
                            updatePage()
                            renderFolder()
                        }
                        true
                    }
                }
                else -> true
            }
        }
        dialog.setOnDismissListener { pageContainer.setOnDragListener(null) }
        renderFolderContent = { renderFolder() }
        renderFolder()
        dialog.setOnShowListener {
            NexisDesign.styleDialog(this, dialog)
            dialog.window?.let { window ->
                window.setDimAmount(0.34f)
                window.setWindowAnimations(android.R.style.Animation_Dialog)
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                    window.setBackgroundBlurRadius(dp(24))
                }
            }
            dialog.window?.setLayout(
                minOf(dp(380), resources.displayMetrics.widthPixels - dp(32)),
                WindowManager.LayoutParams.WRAP_CONTENT
            )
            // A compact scale-and-fade makes the folder feel like it opens
            // from the home screen without changing its existing dialog layout.
            folderPanel.alpha = 0f
            folderPanel.scaleX = 0.94f
            folderPanel.scaleY = 0.94f
            folderPanel.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(210L)
                .setInterpolator(android.view.animation.DecelerateInterpolator())
                .start()
        }
        dialog.show()
        dialog.window?.let { window ->
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            window.setLayout(
                minOf(dp(380), resources.displayMetrics.widthPixels - dp(32)),
                WindowManager.LayoutParams.WRAP_CONTENT
            )
        }
    }

    private fun showFolderGridSettings(folderId: String) {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(8))
        }
        fun addGridControl(label: String, initial: Int): SeekBar {
            val valueLabel = NexisDesign.text(this, "$label · $initial", 13f, Color.WHITE, true)
            val slider = SeekBar(this).apply {
                max = 3
                progress = initial - 2
                NexisDesign.styleSeekBar(this@MainActivity, this)
            }
            slider.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                    valueLabel.text = "$label · ${progress + 2}"
                }
                override fun onStartTrackingTouch(seekBar: SeekBar) {}
                override fun onStopTrackingTouch(seekBar: SeekBar) {}
            })
            panel.addView(valueLabel)
            panel.addView(slider)
            return slider
        }
        val columns = addGridControl("Columns", settings.getFolderGridColumns(folderId))
        val rows = addGridControl("Rows", settings.getFolderGridRows(folderId))
        AlertDialog.Builder(this)
            .setTitle("Folder grid size")
            .setView(panel)
            .setPositiveButton("Save") { _, _ ->
                settings.setFolderGridSize(folderId, columns.progress + 2, rows.progress + 2)
                updatePage()
            }
            .setNegativeButton("Cancel", null)
            .showNexis()
    }

    private fun showDockManager() {
        val installed = apps
        val current = (if (settings.hasCustomDock()) settings.getDockPackages() else findDockApps().map { it.activityInfo.packageName }).toMutableList()
        val labels = installed.map { appLabel(it) }.toTypedArray()
        val checked = BooleanArray(installed.size) { current.contains(installed[it].activityInfo.packageName) }
        AlertDialog.Builder(this)
            .setTitle("Choose dock apps (up to ${settings.getDockIconCount()})")
            .setMultiChoiceItems(labels, checked) { dialog, which, isChecked ->
                val packageName = installed[which].activityInfo.packageName
                if (isChecked) {
                    if (current.size >= settings.getDockIconCount()) {
                        (dialog as AlertDialog).listView.setItemChecked(which, false)
                        Toast.makeText(this, "The dock supports up to ${settings.getDockIconCount()} apps", Toast.LENGTH_SHORT).show()
                    } else if (!current.contains(packageName)) current.add(packageName)
                } else current.remove(packageName)
            }
            .setPositiveButton("Save") { _, _ ->
                settings.setDockPackages(current)
                recreate()
            }
            .setNeutralButton("Reorder") { _, _ -> showDockOrderDialog(current) }
            .setNegativeButton("Cancel", null)
            .showNexis()
    }

    private fun showDockOrderDialog(packages: MutableList<String>) {
        val valid = packages.filter { packageName -> apps.any { it.activityInfo.packageName == packageName } }.toMutableList()
        val labels = valid.map { packageName ->
            appLabel(apps.first { it.activityInfo.packageName == packageName })
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Dock order")
            .setItems(labels) { _, selected ->
                val packageName = valid[selected]
                AlertDialog.Builder(this)
                    .setTitle(labels[selected])
                    .setItems(arrayOf("Move left", "Move right", "Remove")) { _, action ->
                        when (action) {
                            0 -> if (selected > 0) java.util.Collections.swap(valid, selected, selected - 1)
                            1 -> if (selected < valid.lastIndex) java.util.Collections.swap(valid, selected, selected + 1)
                            2 -> valid.removeAt(selected)
                        }
                        settings.setDockPackages(valid)
                        showDockOrderDialog(valid)
                    }
                    .setNegativeButton("Cancel", null)
                    .showNexis()
            }
            .setPositiveButton("Done") { _, _ ->
                settings.setDockPackages(valid)
                recreate()
            }
            .setNegativeButton("Cancel", null)
.showNexis()
    }

    private fun showWidgetPicker() {
        val providers = appWidgetManager.installedProviders
            .sortedWith(compareBy<AppWidgetProviderInfo> {
                try {
                    packageManager.getApplicationLabel(
                        packageManager.getApplicationInfo(it.provider.packageName, 0)
                    ).toString().lowercase()
                } catch (_: Exception) {
                    it.provider.packageName.lowercase()
                }
            }.thenBy { it.loadLabel(packageManager).toString().lowercase() })

        if (providers.isEmpty()) {
            Toast.makeText(this, "No widgets are available", Toast.LENGTH_SHORT).show()
            return
        }

        val groups = providers.groupBy { it.provider.packageName }
        var pickerDialog: AlertDialog? = null
        val expandedPackages = mutableSetOf<String>()
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(8), dp(18), dp(8))
        }
        val searchInput = EditText(this).apply {
            hint = "Search apps and widgets"
            isSingleLine = true
            textSize = 14f
            NexisDesign.styleInput(this@MainActivity, this)
        }
        content.addView(searchInput, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(48)
        ).apply { bottomMargin = dp(12) })

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
        }
        val groupList = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        scroll.addView(groupList)
        content.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(440)
        ))

        fun widgetPreview(info: AppWidgetProviderInfo): Drawable? {
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                try {
                    info.loadPreviewImage(this, resources.displayMetrics.densityDpi)?.let { return it }
                } catch (_: Exception) {}
            }
            if (info.previewImage != 0) {
                try {
                    packageManager.getDrawable(info.provider.packageName, info.previewImage, null)
                        ?.let { return it }
                } catch (_: Exception) {}
            }
            return null
        }

        fun addWidgetCard(info: AppWidgetProviderInfo, row: LinearLayout) {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = NexisDesign.interactiveSurface(this@MainActivity, panelColor, NexisDesign.radiusMedium)
                setPadding(dp(10), dp(10), dp(10), dp(10))
            }
            val previewFrame = FrameLayout(this).apply {
                background = rounded(NexisDesign.elevatedSurfaceColor, NexisDesign.radiusSmall)
            }
            val preview = ImageView(this).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                val drawable = widgetPreview(info)
                if (drawable != null) {
                    setImageDrawable(drawable)
                    contentDescription = "${info.loadLabel(packageManager)} preview"
                } else {
                    try {
                        setImageDrawable(info.loadIcon(this@MainActivity, resources.displayMetrics.densityDpi))
                    } catch (_: Exception) {
                        setImageDrawable(null)
                    }
                    setPadding(dp(30), dp(22), dp(30), dp(22))
                    alpha = 0.85f
                    contentDescription = "Widget preview unavailable"
                }
            }
            previewFrame.addView(preview, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            ))
            card.addView(previewFrame, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(104)
            ))

            card.addView(NexisDesign.text(
                this, info.loadLabel(packageManager).toString(), 13f, textColor, true
            ).apply {
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                setPadding(0, dp(9), 0, dp(3))
            })
            val widthDp = info.minWidth.coerceAtLeast(1)
            val heightDp = info.minHeight.coerceAtLeast(1)
            val columns = kotlin.math.ceil(widthDp / 72f).toInt().coerceAtLeast(1)
            val rows = kotlin.math.ceil(heightDp / 72f).toInt().coerceAtLeast(1)
            card.addView(NexisDesign.text(
                this, "${columns} × ${rows} cells · ${widthDp} × ${heightDp} dp",
                10f, mutedColor
            ).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END })

            val add = TextView(this).apply {
                text = "Add widget"
                textSize = 12f
                gravity = Gravity.CENTER
                setTextColor(NexisDesign.accentColor)
                background = NexisDesign.interactiveSurface(
                    this@MainActivity, NexisDesign.elevatedSurfaceColor, NexisDesign.radiusSmall
                )
                isClickable = true
                isFocusable = true
                setPadding(dp(8), dp(9), dp(8), dp(9))
                setOnClickListener {
                    pickerDialog?.dismiss()
                    beginWidgetBinding(info)
                }
            }
            card.addView(add, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) })
            row.addView(card, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(dp(3), dp(3), dp(3), dp(8))
            })
        }

        fun renderGroups(query: String) {
            groupList.removeAllViews()
            val normalized = query.trim().lowercase()
            val matchingGroups = groups.entries.mapNotNull { entry ->
                val matching = entry.value.filter { info ->
                    normalized.isEmpty() ||
                        info.loadLabel(packageManager).toString().lowercase().contains(normalized) ||
                        entry.key.lowercase().contains(normalized) ||
                        try {
                            packageManager.getApplicationLabel(
                                packageManager.getApplicationInfo(entry.key, 0)
                            ).toString().lowercase().contains(normalized)
                        } catch (_: Exception) { false }
                }
                if (matching.isEmpty()) null else entry.key to matching
            }

            if (matchingGroups.isEmpty()) {
                groupList.addView(NexisDesign.text(
                    this, "No matching widgets", 14f, mutedColor
                ).apply {
                    gravity = Gravity.CENTER
                    setPadding(0, dp(36), 0, dp(36))
                })
                return
            }

            matchingGroups.forEach { (packageName, items) ->
                val appName = try {
                    packageManager.getApplicationLabel(
                        packageManager.getApplicationInfo(packageName, 0)
                    ).toString()
                } catch (_: Exception) {
                    items.first().loadLabel(packageManager).toString()
                }
                val expanded = normalized.isNotEmpty() || expandedPackages.contains(packageName)
                val header = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    background = NexisDesign.interactiveSurface(
                        this@MainActivity, NexisDesign.surfaceColor, NexisDesign.radiusMedium
                    )
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        if (!expandedPackages.add(packageName)) expandedPackages.remove(packageName)
                        renderGroups(searchInput.text.toString())
                    }
                }
                val appIcon = ImageView(this).apply {
                    try { setImageDrawable(packageManager.getApplicationIcon(packageName)) }
                    catch (_: Exception) { setImageDrawable(items.first().loadIcon(this@MainActivity, resources.displayMetrics.densityDpi)) }
                    scaleType = ImageView.ScaleType.FIT_CENTER
                }
                header.addView(appIcon, LinearLayout.LayoutParams(dp(34), dp(34)))
                val labels = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(11), 0, 0, 0)
                }
                labels.addView(NexisDesign.text(this, appName, 14f, textColor, true))
                labels.addView(NexisDesign.text(
                    this, "${items.size} ${if (items.size == 1) "widget" else "widgets"}",
                    11f, mutedColor
                ))
                header.addView(labels, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                header.addView(NexisDesign.text(
                    this, if (expanded) "⌃" else "⌄", 20f, mutedColor
                ).apply { gravity = Gravity.CENTER })
                groupList.addView(header, LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(5); bottomMargin = dp(5) })

                if (expanded) {
                    val horizontal = HorizontalScrollView(this).apply {
                        isHorizontalScrollBarEnabled = false
                        clipToPadding = false
                        setPadding(0, 0, dp(2), 0)
                    }
                    val cards = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                    items.forEach { info -> addWidgetCard(info, cards) }
                    horizontal.addView(cards)
                    groupList.addView(horizontal)
                }
            }
        }

        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                renderGroups(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })

        val dialog = AlertDialog.Builder(this)
            .setTitle("Widgets")
            .setView(content)
            .setNegativeButton("Done", null)
            .create()
        pickerDialog = dialog
        dialog.setOnShowListener {
            NexisDesign.styleDialog(this, dialog)
            dialog.window?.setLayout(
                (resources.displayMetrics.widthPixels - dp(32)).coerceAtLeast(dp(280)),
                (resources.displayMetrics.heightPixels * 0.82f).toInt()
            )
        }
        renderGroups("")
        dialog.show()
        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels - dp(32)).coerceAtLeast(dp(280)),
            (resources.displayMetrics.heightPixels * 0.82f).toInt()
        )
    }

    private fun beginWidgetBinding(provider: AppWidgetProviderInfo) {
        pendingWidgetPage = currentPage
        pendingWidgetId = appWidgetHost.allocateAppWidgetId()
        if (appWidgetManager.bindAppWidgetIdIfAllowed(pendingWidgetId, provider.provider)) {
            finishWidgetBinding()
        } else {
            val bindIntent = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, pendingWidgetId)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider.provider)
            try {
                startActivityForResult(bindIntent, widgetBindRequest)
            } catch (_: Exception) {
                appWidgetHost.deleteAppWidgetId(pendingWidgetId)
                pendingWidgetId = -1
                Toast.makeText(this, "Unable to add this widget", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun finishWidgetBinding() {
        if (pendingWidgetId < 0) return
        val info = appWidgetManager.getAppWidgetInfo(pendingWidgetId)
        if (info?.configure != null) {
            val configureIntent = Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)
                .setComponent(info.configure)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, pendingWidgetId)
            try {
                startActivityForResult(configureIntent, widgetConfigureRequest)
            } catch (_: Exception) {
                savePendingWidget()
            }
        } else savePendingWidget()
    }

    private fun savePendingWidget() {
        if (pendingWidgetId < 0) return
        val ids = settings.getWidgetIds(pendingWidgetPage).toMutableList()
        if (!ids.contains(pendingWidgetId)) ids.add(pendingWidgetId)
        settings.setWidgetIds(pendingWidgetPage, ids)
        val info = appWidgetManager.getAppWidgetInfo(pendingWidgetId)
        if (info != null) {
            val defaultHeight = (info.minHeight / resources.displayMetrics.density).toInt().coerceIn(120, 280)
            settings.setWidgetHeight(pendingWidgetId, defaultHeight)
        }
        pendingWidgetId = -1
        currentPage = pendingWidgetPage
        settings.setCurrentPage(currentPage)
        updatePage()
    }

    @Deprecated("Deprecated in Android")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        when (requestCode) {
            widgetBindRequest -> {
                if (resultCode == RESULT_OK) finishWidgetBinding()
                else if (pendingWidgetId >= 0) {
                    appWidgetHost.deleteAppWidgetId(pendingWidgetId)
                    pendingWidgetId = -1
                }
            }
            widgetConfigureRequest -> {
                if (resultCode == RESULT_OK) savePendingWidget()
                else if (pendingWidgetId >= 0) {
                    appWidgetHost.deleteAppWidgetId(pendingWidgetId)
                    pendingWidgetId = -1
                }
            }
            customIconRequest -> {
                val targetPackage = pendingCustomIconPackage
                val uri = data?.data
                if (resultCode == RESULT_OK && targetPackage != null && uri != null) {
                    try {
                        contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    } catch (_: Exception) {}
                    settings.setCustomAppIcon(targetPackage, uri.toString())
                    updatePage()
                    if (drawerOpen) showApps(if (::search.isInitialized) search.text.toString() else "")
                }
                pendingCustomIconPackage = null
            }
        }
    }

    private data class WidgetGridPlacement(
        val column: Int,
        val row: Int,
        val columnSpan: Int,
        val rowSpan: Int
    )

    private fun prepareWidgetGridLayout(
        columns: Int,
        rows: Int,
        slots: MutableList<String>
    ): Map<Int, WidgetGridPlacement> {
        val capacity = columns * rows
        val occupied = BooleanArray(capacity)
        val placements = linkedMapOf<Int, WidgetGridPlacement>()

        fun canPlace(column: Int, row: Int, width: Int, height: Int): Boolean {
            if (column < 0 || row < 0 || column + width > columns || row + height > rows) return false
            for (y in row until row + height) {
                for (x in column until column + width) {
                    if (occupied[y * columns + x]) return false
                }
            }
            return true
        }

        fun findPlacement(width: Int, height: Int): WidgetGridPlacement? {
            for (y in 0..(rows - height)) {
                for (x in 0..(columns - width)) {
                    if (canPlace(x, y, width, height)) return WidgetGridPlacement(x, y, width, height)
                }
            }
            return null
        }

        settings.getWidgetIds(currentPage).forEach { widgetId ->
            if (appWidgetManager.getAppWidgetInfo(widgetId) == null) return@forEach
            val saved = settings.getWidgetGridLayout(widgetId)
            val wantedWidth = saved[2].coerceIn(1, columns)
            val wantedHeight = saved[3].coerceIn(1, rows)
            var placement: WidgetGridPlacement? = null
            if (saved[0] >= 0 && saved[1] >= 0 &&
                canPlace(saved[0], saved[1], wantedWidth, wantedHeight)
            ) {
                placement = WidgetGridPlacement(saved[0], saved[1], wantedWidth, wantedHeight)
            } else {
                for (height in wantedHeight downTo 1) {
                    for (width in wantedWidth downTo 1) {
                        placement = findPlacement(width, height)
                        if (placement != null) break
                    }
                    if (placement != null) break
                }
            }
            if (placement != null) {
                placements[widgetId] = placement
                for (y in placement.row until placement.row + placement.rowSpan) {
                    for (x in placement.column until placement.column + placement.columnSpan) {
                        occupied[y * columns + x] = true
                    }
                }
                settings.setWidgetGridLayout(widgetId, placement.column, placement.row, placement.columnSpan, placement.rowSpan)
            }
        }

        var shortcutsChanged = false
        for (index in 0 until minOf(capacity, slots.size)) {
            if (!occupied[index] || slots[index].isBlank()) continue
            val destination = (0 until capacity).firstOrNull {
                !occupied[it] && slots[it].isBlank()
            } ?: (capacity until slots.size).firstOrNull { slots[it].isBlank() }
            if (destination != null) {
                slots[destination] = slots[index]
                slots[index] = ""
                shortcutsChanged = true
            }
        }
        if (shortcutsChanged) settings.setHomeShortcutGrid(currentPage, slots, 64)
        return placements
    }

    private fun isWidgetCellOccupied(page: Int, index: Int, columns: Int, rows: Int): Boolean {
        val column = index % columns
        val row = index / columns
        return settings.getWidgetIds(page).any { widgetId ->
            val saved = settings.getWidgetGridLayout(widgetId)
            val startColumn = saved[0]
            val startRow = saved[1]
            val width = saved[2].coerceIn(1, columns)
            val height = saved[3].coerceIn(1, rows)
            startColumn >= 0 && startRow >= 0 &&
                column >= startColumn && column < startColumn + width &&
                row >= startRow && row < startRow + height
        }
    }

    private fun isWidgetRectAvailable(
        widgetId: Int, column: Int, row: Int, columnSpan: Int, rowSpan: Int,
        columns: Int, rows: Int
    ): Boolean {
        if (column < 0 || row < 0 || column + columnSpan > columns || row + rowSpan > rows) return false
        return settings.getWidgetIds(currentPage).filter { it != widgetId }.none { otherId ->
            val other = settings.getWidgetGridLayout(otherId)
            val otherColumn = other[0]
            val otherRow = other[1]
            val otherWidth = other[2].coerceIn(1, columns)
            val otherHeight = other[3].coerceIn(1, rows)
            otherColumn >= 0 && otherRow >= 0 &&
                column < otherColumn + otherWidth && column + columnSpan > otherColumn &&
                row < otherRow + otherHeight && row + rowSpan > otherRow
        }
    }

    private fun addWidgetsToGrid(
        grid: GridLayout, columns: Int, rows: Int,
        placements: Map<Int, WidgetGridPlacement>
    ) {
        settings.getWidgetIds(currentPage).forEach { widgetId ->
            val info = appWidgetManager.getAppWidgetInfo(widgetId) ?: return@forEach
            val placement = placements[widgetId] ?: return@forEach
            var column = placement.column
            var row = placement.row
            var columnSpan = placement.columnSpan
            var rowSpan = placement.rowSpan
            val widgetBackground = when (settings.getWidgetBackgroundStyle()) {
                1 -> NexisDesign.surfaceColor
                2 -> NexisDesign.accentColor
                else -> Color.WHITE
            }
            val widgetAlpha = (settings.getWidgetBackgroundOpacity() * 255 / 100).coerceIn(0, 255)
            val wrapper = FrameLayout(this).apply {
                tag = "nexis-widget-$widgetId"
                background = rounded(Color.argb(widgetAlpha, Color.red(widgetBackground), Color.green(widgetBackground), Color.blue(widgetBackground)), settings.getWidgetCornerRadius())
                clipToOutline = true
                elevation = if (settings.isWidgetShadowEnabled()) dp(5).toFloat() else 0f
            }
            try {
                val hostView = appWidgetHost.createView(this, widgetId, info)
                hostView.setAppWidget(widgetId, info)
                attachWidgetDragListeners(hostView, wrapper, widgetId)
                wrapper.addView(hostView, FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
                ))
            } catch (_: Exception) {
                wrapper.addView(TextView(this).apply {
                    text = "Widget unavailable"
                    setTextColor(textColor)
                    gravity = Gravity.CENTER
                }, FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
                ))
            }

            attachWidgetDragListeners(wrapper, wrapper, widgetId)
            if (widgetResizeModeId == widgetId) {
                val selectionOutline = View(this).apply {
                    background = GradientDrawable().apply {
                        setColor(Color.TRANSPARENT)
                        setStroke(dp(2), NexisDesign.accentColor)
                        cornerRadius = dp(settings.getWidgetCornerRadius()).toFloat()
                    }
                    alpha = 0f
                    isClickable = false
                    isFocusable = false
                }
                wrapper.addView(selectionOutline, FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                ))
                selectionOutline.animate().alpha(1f)
                    .setDuration(NexisMotion.durationQuick).start()

                fun addResizeHandle(handleGravity: Int, edge: String) {
                    val handle = View(this).apply {
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.OVAL
                            setColor(NexisDesign.handleColor)
                        }
                        elevation = dp(7).toFloat()
                        contentDescription = "Resize widget $edge edge"
                    }
                    val handleParams = FrameLayout.LayoutParams(dp(18), dp(18), handleGravity)
                    handle.alpha = 0f
                    handle.scaleX = 0.72f
                    handle.scaleY = 0.72f
                    wrapper.addView(handle, handleParams)
                    handle.animate().alpha(1f).scaleX(1f).scaleY(1f)
                        .setDuration(NexisMotion.durationQuick).start()
                    handle.setOnTouchListener(object : View.OnTouchListener {
                        var downX = 0f
                        var downY = 0f
                        var startColumn = 0
                        var startRow = 0
                        var startColumns = 0
                        var startRows = 0
                        override fun onTouch(view: View, event: MotionEvent): Boolean {
                            val cellWidth = (grid.width.toFloat() / columns).coerceAtLeast(1f)
                            val cellHeight = (grid.height.toFloat() / rows).coerceAtLeast(1f)
                            when (event.action) {
                                MotionEvent.ACTION_DOWN -> {
                                    view.parent?.requestDisallowInterceptTouchEvent(true)
                                    downX = event.rawX; downY = event.rawY
                                    startColumn = column; startRow = row
                                    startColumns = columnSpan; startRows = rowSpan
                                    return true
                                }
                                MotionEvent.ACTION_MOVE -> {
                                    val dx = ((event.rawX - downX) / cellWidth).toInt()
                                    val dy = ((event.rawY - downY) / cellHeight).toInt()
                                    var nextColumn = startColumn
                                    var nextRow = startRow
                                    var nextColumns = startColumns
                                    var nextRows = startRows
                                    when (edge) {
                                        "left" -> {
                                            nextColumn = (startColumn + dx).coerceIn(0, startColumn + startColumns - 1)
                                            nextColumns = startColumns - (nextColumn - startColumn)
                                        }
                                        "right" -> nextColumns = (startColumns + dx).coerceIn(1, columns - startColumn)
                                        "top" -> {
                                            nextRow = (startRow + dy).coerceIn(0, startRow + startRows - 1)
                                            nextRows = startRows - (nextRow - startRow)
                                        }
                                        "bottom" -> nextRows = (startRows + dy).coerceIn(1, rows - startRow)
                                    }
                                    if (isWidgetRectAvailable(widgetId, nextColumn, nextRow, nextColumns, nextRows, columns, rows)) {
                                        column = nextColumn; row = nextRow
                                        columnSpan = nextColumns; rowSpan = nextRows
                                        applyWidgetGridParams(grid, wrapper, row, column, rowSpan, columnSpan)
                                    }
                                    return true
                                }
                                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                                    view.parent?.requestDisallowInterceptTouchEvent(false)
                                    settings.setWidgetGridLayout(widgetId, column, row, columnSpan, rowSpan)
                                    grid.post { updatePage() }
                                    return true
                                }
                            }
                            return true
                        }
                    })
                }
                addResizeHandle(Gravity.CENTER_VERTICAL or Gravity.START, "left")
                addResizeHandle(Gravity.CENTER_VERTICAL or Gravity.END, "right")
                addResizeHandle(Gravity.TOP or Gravity.CENTER_HORIZONTAL, "top")
                addResizeHandle(Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL, "bottom")
            }

            val params = GridLayout.LayoutParams(
                GridLayout.spec(row, rowSpan, 1f),
                GridLayout.spec(column, columnSpan, 1f)
            ).apply {
                width = 0; height = 0
                setMargins(dp(2), dp(2), dp(2), dp(2))
            }
            grid.addView(wrapper, params)
        }
    }

    private fun applyWidgetGridParams(
        grid: GridLayout, wrapper: View, row: Int, column: Int, rowSpan: Int, columnSpan: Int
    ) {
        val params = GridLayout.LayoutParams(
            GridLayout.spec(row, rowSpan, 1f),
            GridLayout.spec(column, columnSpan, 1f)
        ).apply {
            width = 0; height = 0
            setMargins(dp(2), dp(2), dp(2), dp(2))
        }
        wrapper.layoutParams = params
        grid.requestLayout()
    }

    private fun showWidgetOptions(widgetId: Int) {
        val ids = settings.getWidgetIds(currentPage)
        if (!ids.contains(widgetId)) return
        AlertDialog.Builder(this)
            .setTitle("Remove widget?")
            .setMessage("This removes the widget from this home screen.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Remove") { _, _ ->
                settings.setWidgetIds(currentPage, ids.filterNot { it == widgetId })
                appWidgetHost.deleteAppWidgetId(widgetId)
                updatePage()
            }
            .showNexis()
    }

    private fun showShortcutOptions(packageName: String) {
        AlertDialog.Builder(this)
            .setTitle("Home screen shortcut")
            .setItems(arrayOf("Move to another page", "Remove shortcut")) { _, choice ->
                when (choice) {
                    0 -> {
                        val pages = (0 until totalPages).filter { it != currentPage }
                        if (pages.isEmpty()) {
                            Toast.makeText(this, "There are no other pages", Toast.LENGTH_SHORT).show()
                            return@setItems
                        }
                        val labels = pages.map { "Page ${it + 1}" }.toTypedArray()
                        AlertDialog.Builder(this)
                            .setTitle("Move to page")
                            .setItems(labels) { _, selected ->
                                val destinationPage = pages[selected]
                                val capacity = settings.getHomeGridColumns() * settings.getHomeGridRows()
                                val destination = settings.getHomeShortcutGrid(destinationPage, 64)
                                val emptyIndex = (0 until capacity).firstOrNull {
                                    destination[it].isBlank()
                                }
                                if (destination.contains(packageName)) {
                                    Toast.makeText(this, "That page already has this app", Toast.LENGTH_SHORT).show()
                                } else if (emptyIndex == null) {
                                    Toast.makeText(this, "That page is full", Toast.LENGTH_SHORT).show()
                                } else {
                                    val source = settings.getHomeShortcutGrid(currentPage, 64)
                                    val sourceIndex = source.indexOf(packageName)
                                    if (sourceIndex >= 0) {
                                        source[sourceIndex] = ""
                                        destination[emptyIndex] = packageName
                                        settings.setHomeShortcutGrid(currentPage, source, 64)
                                        settings.setHomeShortcutGrid(destinationPage, destination, 64)
                                        updatePage()
                                    }
                                }
                            }
                            .setNegativeButton("Cancel", null)
                            .showNexis()
                    }
                    1 -> {
                        settings.removeHomeShortcut(currentPage, packageName)
                        updatePage()
                    }
                }
            }
            .setNegativeButton("Cancel", null)
.showNexis()
    }

    private fun showPageManager() {
        val pageLabels = (0 until totalPages).map {
            "Page ${it + 1}" + if (it == currentPage) "  • Current" else ""
        }.toTypedArray()

        AlertDialog.Builder(this)
            .setTitle("Manage pages")
            .setItems(pageLabels) { _, selected ->
                currentPage = selected
                settings.setCurrentPage(currentPage)
                updatePage()
            }
            .setPositiveButton("Add page") { _, _ ->
                if (totalPages >= 10) {
                    Toast.makeText(this, "You can have up to 10 pages", Toast.LENGTH_SHORT).show()
                } else {
                    currentPage = totalPages
                    settings.setPageCount(totalPages + 1)
                    settings.setCurrentPage(currentPage)
                    updatePage()
                }
            }
            .setNegativeButton("Delete current") { _, _ ->
                if (totalPages <= 1) {
                    Toast.makeText(this, "You need to keep at least one page", Toast.LENGTH_SHORT).show()
                } else {
                    AlertDialog.Builder(this)
                        .setTitle("Delete Page ${currentPage + 1}?")
                        .setMessage("Shortcuts on this page will be removed.")
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Delete") { _, _ ->
                            settings.removePage(currentPage).forEach { appWidgetHost.deleteAppWidgetId(it) }
                            currentPage = currentPage.coerceAtMost(totalPages - 1)
                            settings.setCurrentPage(currentPage)
                            updatePage()
                        }
                        .showNexis()
                }
            }
            .setNeutralButton("Done", null)
.showNexis()
    }

    // APP DRAWER

    private fun searchBackgroundColor(): Int {
        val color = when (settings.getSearchStyle()) {
            1 -> NexisDesign.surfaceColor
            2 -> NexisDesign.accentColor
            else -> panelColor
        }
        val alpha = if (settings.getSearchStyle() == 0) 160 else 230
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
    }

    private fun buildDrawer() {
        drawer = FrameLayout(this).apply {
            background = createDrawerBackground()
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: android.graphics.Outline) {
                    outline.setRoundRect(
                        0, 0, view.width, view.height, dp(28).toFloat()
                    )
                }
            }
            clipToOutline = true
        }

        // Decorative drag feedback: white at the top, fading to transparent.
        drawerDragGlow = View(this).apply {
            isClickable = false
            visibility = View.GONE
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.argb(82, 255, 255, 255), Color.TRANSPARENT)
            )
        }
        drawer.addView(drawerDragGlow, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(112), Gravity.TOP
        ))

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), 0, dp(18), dp(18))
            setBackgroundColor(Color.TRANSPARENT)
        }

        // Swipe-down grab area

        val handleArea = FrameLayout(this).apply {
            isClickable = true
            setOnApplyWindowInsetsListener { view, insets ->
                val topInset = insets.systemWindowInsetTop
                view.setPadding(0, topInset, 0, 0)
                val params = view.layoutParams
                params.height = dp(34) + topInset
                view.layoutParams = params
                insets
            }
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
                    drawerGestureActive = true
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (drawerGestureActive) {
                        val distance = (event.rawY - handleStartY).coerceAtLeast(0f)
                        val height = (root.height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels).toFloat()
                        drawer.translationY = distance.coerceAtMost(height)
                        drawer.alpha = 1f - (drawer.translationY / height) * 0.18f
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (drawerGestureActive) {
                        val distance = (event.rawY - handleStartY).coerceAtLeast(0f)
                        val height = (root.height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels).toFloat()
                        val closeThreshold = height * drawerGestureThreshold(settings.getDrawerCloseSensitivity())
                        settleDrawer(distance < closeThreshold)
                    }
                    drawerGestureActive = false
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    if (drawerGestureActive) settleDrawer(true)
                    drawerGestureActive = false
                    true
                }
                else -> true
            }
        }

        search = EditText(this).apply {
            hint = "Search applications..."
            // The drawer search field is an entry point to the dedicated immersive search.
            // Keep it out of text-edit mode so the first tap reliably opens SearchActivity.
            isFocusable = false
            isFocusableInTouchMode = false
            isCursorVisible = false
            isLongClickable = false
            setOnClickListener {
                startActivity(Intent(this@MainActivity, SearchActivity::class.java))
            }
            textSize = 14f
            setTextColor(textColor)
            setHintTextColor(mutedColor)
            setSingleLine(true)
            background = rounded(searchBackgroundColor(), settings.getSearchCornerRadius())
            setPadding(dp(14), 0, dp(14), 0)
        }

        // SETTINGS BUTTON

        val settingsButton = FrameLayout(this).apply {
            background = rounded(panelColor, 14)
            isClickable = true
            isFocusable = true
            val icon = ImageView(this@MainActivity).apply {
                setImageResource(R.drawable.ic_settings)
                imageTintList = android.content.res.ColorStateList.valueOf(textColor)
                scaleType = ImageView.ScaleType.CENTER
            }
            addView(icon, FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
            setOnClickListener { openSettings() }
        }

        val searchHeight = dp(settings.getSearchHeight())
        val searchRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = if (settings.getDrawerSearchVisible()) View.VISIBLE else View.GONE
        }

        searchRow.addView(
            search,
            LinearLayout.LayoutParams(
                0,
                searchHeight,
                1f
            )
        )

        val buttonParams = LinearLayout.LayoutParams(
            dp(settings.getSearchHeight()),
            dp(settings.getSearchHeight())
        ).apply {
            marginStart = dp(9)
        }

        if (settings.isSearchSettingsButtonVisible()) {
            searchRow.addView(settingsButton, buttonParams)
        }

        appGrid = GridLayout(this).apply {
            columnCount = settings.getDrawerColumns()
            useDefaultMargins = false
        }
        horizontalPages = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }

        var horizontalStartX = 0f
        var horizontalStartY = 0f
        var horizontalStartScrollX = 0
        var horizontalCloseTracking = false
        horizontalScroll = object : HorizontalScrollView(this) {
            private val gestureSlop = ViewConfiguration.get(context).scaledTouchSlop
            override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        horizontalStartX = event.x
                        horizontalStartY = event.rawY
                        horizontalStartScrollX = scrollX
                        horizontalCloseTracking = false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = event.x - horizontalStartX
                        val dy = event.rawY - horizontalStartY
                        if (dy > gestureSlop && abs(dy) > abs(dx) * 1.2f) {
                            horizontalCloseTracking = true
                            return true
                        }
                    }
                }
                return super.onInterceptTouchEvent(event)
            }
            override fun onTouchEvent(event: MotionEvent): Boolean {
                when (event.action) {
                    MotionEvent.ACTION_MOVE -> if (horizontalCloseTracking) {
                        val distance = (event.rawY - horizontalStartY).coerceAtLeast(0f)
                        val h = (root.height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels).toFloat()
                        drawer.translationY = distance.coerceAtMost(h)
                        drawer.alpha = 1f - (drawer.translationY / h) * 0.18f
                        return true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (horizontalCloseTracking) {
                            val distance = (event.rawY - horizontalStartY).coerceAtLeast(0f)
                            val h = (root.height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels).toFloat()
                            val threshold = h * drawerGestureThreshold(settings.getDrawerCloseSensitivity())
                            settleDrawer(distance < threshold)
                            horizontalCloseTracking = false
                            return true
                        }
                        val fingerDelta = event.x - horizontalStartX
                        post {
                            val pageWidth = horizontalPages.getChildAt(0)?.width?.takeIf { it > 0 }
                                ?: width.coerceAtLeast(1)
                            val sensitivity = settings.getDrawerPageSensitivity()
                            val normalized = (sensitivity - 1) / 99f
                            val requiredDistance = pageWidth * (0.45f - normalized * 0.37f)
                            val startPage = ((horizontalStartScrollX + pageWidth / 2) / pageWidth).coerceAtLeast(0)
                            val targetPage = when {
                                fingerDelta <= -requiredDistance -> startPage + 1
                                fingerDelta >= requiredDistance -> startPage - 1
                                else -> ((scrollX + pageWidth / 2) / pageWidth)
                            }.coerceIn(0, (horizontalPages.childCount - 1).coerceAtLeast(0))
                            smoothScrollTo(targetPage * pageWidth, 0)
                        }
                    }
                    MotionEvent.ACTION_CANCEL -> {
                        if (horizontalCloseTracking) settleDrawer(true)
                        horizontalCloseTracking = false
                    }
                }
                return if (horizontalCloseTracking) true else super.onTouchEvent(event)
            }
        }.apply {
            isFillViewport = true
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            visibility = if (settings.getDrawerLayout() == 1) View.VISIBLE else View.GONE
            addView(horizontalPages, ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT
            ))
        }

        var scrollStartX = 0f
        var scrollStartY = 0f
        var listCloseTracking = false
        verticalScroll = object : ScrollView(this) {
            private val gestureSlop = ViewConfiguration.get(context).scaledTouchSlop
            override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        scrollStartX = event.x
                        scrollStartY = event.rawY
                        listCloseTracking = false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = event.x - scrollStartX
                        val dy = event.rawY - scrollStartY
                        if (scrollY <= 0 && dy > gestureSlop && abs(dy) > abs(dx) * 1.2f) {
                            listCloseTracking = true
                            return true
                        }
                    }
                }
                return super.onInterceptTouchEvent(event)
            }
            override fun onTouchEvent(event: MotionEvent): Boolean {
                when (event.action) {
                    MotionEvent.ACTION_MOVE -> if (listCloseTracking) {
                        val distance = (event.rawY - scrollStartY).coerceAtLeast(0f)
                        val h = (root.height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels).toFloat()
                        drawer.translationY = distance.coerceAtMost(h)
                        drawer.alpha = 1f - (drawer.translationY / h) * 0.18f
                        return true
                    }
                    MotionEvent.ACTION_UP -> if (listCloseTracking) {
                        val distance = (event.rawY - scrollStartY).coerceAtLeast(0f)
                        val h = (root.height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels).toFloat()
                        val threshold = h * drawerGestureThreshold(settings.getDrawerCloseSensitivity())
                        settleDrawer(distance < threshold)
                        listCloseTracking = false
                        return true
                    }
                    MotionEvent.ACTION_CANCEL -> {
                        if (listCloseTracking) settleDrawer(true)
                        listCloseTracking = false
                    }
                }
                return if (listCloseTracking) true else super.onTouchEvent(event)
            }
        }.apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            addView(appGrid, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ))
        }
        drawerPageIndicator = TextView(this).apply {
            textSize = 12f
            gravity = Gravity.CENTER
            setTextColor(mutedColor)
            setPadding(0, dp(5), 0, dp(7))
            visibility = View.GONE
        }

        emptyMessage = TextView(this).apply {
            text = "No applications found"
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(mutedColor)
            visibility = View.GONE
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
            verticalScroll,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        )
        content.addView(
            horizontalScroll,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        )
        content.addView(
            drawerPageIndicator,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(10)
            }
        )

        drawer.addView(
            content,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        val topDragZone = TextView(this).apply {
            // This is an invisible drop target, not a visible header or panel.
            background = ColorDrawable(Color.TRANSPARENT)
            visibility = View.GONE
            setOnDragListener { _, event ->
                when (event.action) {
                    android.view.DragEvent.ACTION_DRAG_STARTED ->
                        event.clipDescription?.label == "nexis-drawer-app"
                    android.view.DragEvent.ACTION_DRAG_ENTERED -> {
                        // Move the drawer out of the pointer's way while keeping it attached.
                        // This lets the underlying home cells and dock receive the drop.
                        drawer.animate().cancel()
                        drawerOpen = false
                        drawer.translationY = (root.height.takeIf { it > 0 }
                            ?: resources.displayMetrics.heightPixels).toFloat()
                        drawer.alpha = 1f
                        drawer.setLayerType(View.LAYER_TYPE_NONE, null)
                        true
                    }
                    android.view.DragEvent.ACTION_DRAG_ENDED -> {
                        drawerDragGlow?.visibility = View.GONE
                        drawer.visibility = View.GONE
                        drawer.translationY = 0f
                        drawer.alpha = 1f
                        true
                    }
                    else -> true
                }
            }
        }
        drawerDragZone = topDragZone
        val baseDragZoneHeight = dp(34 + if (settings.getDrawerSearchVisible()) 48 else 0)
        topDragZone.setOnApplyWindowInsetsListener { view, insets ->
            val params = view.layoutParams
            params.height = baseDragZoneHeight + insets.systemWindowInsetTop
            view.layoutParams = params
            insets
        }
        drawer.addView(topDragZone, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, baseDragZoneHeight + statusBarInset, Gravity.TOP
        ))
        // The full-screen drawer intentionally has no drag listener. It must not
        // capture drags that have moved over the home screen behind it.

    }

    private fun showApps(query: String) {
        appGrid.removeAllViews()
        horizontalPages.removeAllViews()
        if (!appPresentationReady) {
            emptyMessage.text = "Loading applications..."
            emptyMessage.visibility = View.VISIBLE
            return
        }

        // Apply hidden-app preferences when rendering, not while building the cache.
        // This keeps the cached catalog complete and prevents stale hidden-app snapshots.
        val hiddenApps = settings.getHiddenApps()
        val demoMode = settings.isDemoModeEnabled()
        val matchingApps = apps.filter { info ->
            val appInfo = info.activityInfo.applicationInfo
            val isSystemApp = (appInfo.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0 ||
                (appInfo.flags and android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
            info.activityInfo.packageName !in hiddenApps &&
                (!demoMode || isSystemApp) &&
                appLabel(info).contains(query, ignoreCase = true)
        }
        val filtered = when (settings.getDrawerSortOrder()) {
            1 -> matchingApps.sortedByDescending { appLabel(it).lowercase() }
            2 -> matchingApps.sortedBy { it.activityInfo.packageName.lowercase() }
            else -> matchingApps.sortedBy { appLabel(it).lowercase() }
        }

        emptyMessage.text = "No applications found"
        emptyMessage.visibility =
            if (filtered.isEmpty()) View.VISIBLE else View.GONE

        val horizontalMode = settings.getDrawerLayout() == 1
        verticalScroll.visibility = if (horizontalMode) View.GONE else View.VISIBLE
        horizontalScroll.visibility = if (horizontalMode) View.VISIBLE else View.GONE
        drawerPageIndicator.visibility = View.GONE
        val columns = settings.getDrawerColumns()
        val rowsPerPage = 5
        val pageCapacity = columns * rowsPerPage
        val gridPages = mutableListOf<GridLayout>()
        if (horizontalMode && filtered.isNotEmpty()) {
            val pageWidth = (resources.displayMetrics.widthPixels - dp(36)).coerceAtLeast(dp(220))
            val pageCount = (filtered.size + pageCapacity - 1) / pageCapacity
            repeat(pageCount) {
                val pageGrid = GridLayout(this).apply {
                    columnCount = columns
                    rowCount = rowsPerPage
                    useDefaultMargins = false
                    alignmentMode = GridLayout.ALIGN_BOUNDS
                }
                horizontalPages.addView(pageGrid, LinearLayout.LayoutParams(
                    pageWidth, ViewGroup.LayoutParams.MATCH_PARENT
                ))
                gridPages.add(pageGrid)
            }
            drawerPageIndicator.text = "1  /  " + pageCount
            drawerPageIndicator.visibility = View.VISIBLE
            horizontalScroll.scrollTo(0, 0)
        }

        filtered.forEachIndexed { index, info ->
            val targetGrid = if (horizontalMode) gridPages.getOrNull(index / pageCapacity) ?: appGrid else appGrid

            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                val itemSpacing = dp(settings.getDrawerItemSpacing())
                setPadding(dp(3), itemSpacing, dp(3), itemSpacing)
                isClickable = true
                isFocusable = true

                setOnClickListener {
                    launchApp(info)
                }

                attachAppPressHandling(this, info, false)
            }

            val iconSize = dp(settings.getDrawerIconSize())

            val icon = ImageView(this).apply {
                setImageDrawable(IconShapeMask.mask(appIcon(info), settings.getIconShape()))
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
                text = appLabel(info)
                textSize = settings.getDrawerLabelSize().toFloat()
                setTextColor(textColor)
                gravity = Gravity.CENTER
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                setPadding(0, dp(6), 0, 0)
                visibility = if (settings.getDrawerLabelsVisible()) View.VISIBLE else View.GONE
            }

            if (settings.getDrawerLabelsVisible()) item.addView(name)

            val params = GridLayout.LayoutParams().apply {
                width = 0
                height = ViewGroup.LayoutParams.WRAP_CONTENT
                columnSpec = GridLayout.spec(
                    if (horizontalMode) index % columns else GridLayout.UNDEFINED,
                    1f
                )
                if (horizontalMode) {
                    rowSpec = GridLayout.spec((index % pageCapacity) / columns, GridLayout.TOP)
                }
            }
            targetGrid.addView(item, params)
            if (animateDrawerContents) {
                item.alpha = 0f
                item.scaleX = 0.92f
                item.scaleY = 0.92f
                item.translationY = dp(10).toFloat()
                NexisMotion.enter(item, NexisMotion.Component.DRAWER)
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .translationY(0f)
                    .setStartDelay((index * 18L).coerceAtMost(240L))
                    .setDuration(NexisMotion.duration(220L, NexisMotion.Component.DRAWER))
                    .start()
            }
        }
        animateDrawerContents = false
        appGrid.requestLayout()
        appGrid.invalidate()
        gridPages.forEach { it.requestLayout(); it.invalidate() }
        if (horizontalMode && gridPages.isNotEmpty()) {
            horizontalScroll.setOnScrollChangeListener { _, scrollX, _, _, _ ->
                val pageWidth = horizontalPages.getChildAt(0)?.width?.takeIf { it > 0 }
                    ?: horizontalScroll.width.coerceAtLeast(1)
                val page = ((scrollX + pageWidth / 2) / pageWidth + 1).coerceIn(1, gridPages.size)
                drawerPageIndicator.text = page.toString() + "  /  " + gridPages.size
            }
        }
    }

    private fun cancelDragEdgeSwitch() {
        dragEdgeSwitchTask?.let(mainHandler::removeCallbacks)
        dragEdgeSwitchTask = null
    }

    private fun handleHomeDragEdge(screenX: Float) {
        val dragKey = activeHomeDragPackage ?: activeHomeDragWidgetId?.let { "widget:$it" } ?: return
        val edgeSize = dp(42).toFloat()
        val screenWidth = resources.displayMetrics.widthPixels.toFloat()
        val direction = when {
            screenX < edgeSize && currentPage > 0 -> -1
            screenX > screenWidth - edgeSize && currentPage < totalPages - 1 -> 1
            else -> 0
        }
        if (direction == 0) {
            cancelDragEdgeSwitch()
            return
        }
        if (dragEdgeSwitchTask != null) return
        val task = Runnable {
            dragEdgeSwitchTask = null
            val currentDragKey = activeHomeDragPackage ?: activeHomeDragWidgetId?.let { "widget:$it" }
            if (currentDragKey != dragKey) return@Runnable
            val nextPage = currentPage + direction
            if (nextPage !in 0 until totalPages) return@Runnable
            currentPage = nextPage
            settings.setCurrentPage(currentPage)
            updatePage()
        }
        dragEdgeSwitchTask = task
        mainHandler.postDelayed(task, 650L)
    }

    private fun startHomeShortcutDrag(source: View, packageName: String): Boolean {
        val clip = ClipData.newPlainText("nexis-shortcut", packageName)
        val started = source.startDragAndDrop(
            clip,
            View.DragShadowBuilder(source),
            packageName,
            0
        )
        if (started) {
            activeHomeDragPackage = packageName
            activeHomeDragWidgetId = null
            activeHomeDragSourcePage = currentPage
            activeHomeDragView = source
            source.parent?.let { parent ->
                if (parent is View) parent.background = gridCellBackground(true)
            }
            NexisMotion.animate(source)
                .alpha(0.18f)
                .scaleX(0.88f)
                .scaleY(0.88f)
                .setDuration(NexisMotion.durationQuick)
                .start()
        }
        return started
    }

    private fun attachWidgetDragListeners(view: View, dragSource: View, widgetId: Int) {
        view.isLongClickable = true
        view.setOnLongClickListener {
            widgetResizeModeId = null
            startHomeWidgetDrag(dragSource, widgetId)
        }
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                attachWidgetDragListeners(view.getChildAt(index), dragSource, widgetId)
            }
        }
    }

    private fun startHomeWidgetDrag(source: View, widgetId: Int): Boolean {
        val clip = ClipData.newPlainText("nexis-widget", widgetId.toString())
        val started = source.startDragAndDrop(
            clip,
            View.DragShadowBuilder(source),
            widgetId,
            0
        )
        if (started) {
            widgetResizeModeId = null
            activeHomeDragPackage = null
            activeHomeDragWidgetId = widgetId
            activeHomeDragSourcePage = currentPage
            activeHomeWidgetDragView = source
            NexisMotion.animate(source)
                .alpha(0.2f)
                .scaleX(0.96f)
                .scaleY(0.96f)
                .setDuration(NexisMotion.durationQuick)
                .start()
        }
        return started
    }

    private fun widgetDropPosition(
        grid: GridLayout,
        pageX: Float,
        pageY: Float,
        widgetId: Int
    ): Pair<Int, Int> {
        val saved = settings.getWidgetGridLayout(widgetId)
        val columns = settings.getHomeGridColumns()
        val rows = settings.getHomeGridRows()
        val spanColumns = saved[2].coerceIn(1, columns)
        val spanRows = saved[3].coerceIn(1, rows)
        val pageLocation = IntArray(2)
        val gridLocation = IntArray(2)
        pageContainer.getLocationOnScreen(pageLocation)
        grid.getLocationOnScreen(gridLocation)
        val localX = pageLocation[0] + pageX - gridLocation[0]
        val localY = pageLocation[1] + pageY - gridLocation[1]
        val cellWidth = (grid.width.toFloat() / columns).coerceAtLeast(1f)
        val cellHeight = (grid.height.toFloat() / rows).coerceAtLeast(1f)
        val column = (localX / cellWidth - spanColumns / 2f).toInt()
            .coerceIn(0, (columns - spanColumns).coerceAtLeast(0))
        val row = (localY / cellHeight - spanRows / 2f).toInt()
            .coerceIn(0, (rows - spanRows).coerceAtLeast(0))
        return column to row
    }

    private fun updateWidgetDropPreview(
        grid: GridLayout,
        pageX: Float,
        pageY: Float,
        widgetId: Int
    ) {
        val saved = settings.getWidgetGridLayout(widgetId)
        val columns = settings.getHomeGridColumns()
        val rows = settings.getHomeGridRows()
        val spanColumns = saved[2].coerceIn(1, columns)
        val spanRows = saved[3].coerceIn(1, rows)
        val position = widgetDropPosition(grid, pageX, pageY, widgetId)
        val column = position.first
        val row = position.second
        val available = isWidgetRectAvailable(
            widgetId, column, row, spanColumns, spanRows, columns, rows
        )
        val previewTag = "nexis-widget-drop-preview"
        var preview = grid.findViewWithTag<View>(previewTag)
        if (preview == null) {
            preview = View(this).apply {
                tag = previewTag
                isClickable = false
                isFocusable = false
                elevation = dp(10).toFloat()
            }
            grid.addView(preview)
        }
        preview.background = GradientDrawable().apply {
            cornerRadius = dp(14).toFloat()
            setColor(Color.argb(available.let { if (it) 72 else 42 }, 255, 255, 255))
            setStroke(dp(2), if (available) NexisDesign.accentColor else Color.RED)
        }
        val stateTag = "$column:$row:$spanColumns:$spanRows"
        if (preview.contentDescription != stateTag) {
            preview.contentDescription = stateTag
            preview.layoutParams = GridLayout.LayoutParams(
                GridLayout.spec(row, spanRows, 1f),
                GridLayout.spec(column, spanColumns, 1f)
            ).apply {
                width = 0
                height = 0
                setMargins(dp(2), dp(2), dp(2), dp(2))
            }
        }
        preview.visibility = View.VISIBLE
    }

    private fun clearWidgetDropPreview() {
        (pageContainer.getChildAt(0) as? GridLayout)
            ?.findViewWithTag<View>("nexis-widget-drop-preview")
            ?.let { (it.parent as? ViewGroup)?.removeView(it) }
    }

    private fun handleHomeWidgetDrop(widgetId: Int, targetColumn: Int, targetRow: Int) {
        val sourcePage = activeHomeDragSourcePage
        if (sourcePage < 0 || activeHomeDragWidgetId != widgetId) return
        val saved = settings.getWidgetGridLayout(widgetId)
        val columns = settings.getHomeGridColumns()
        val rows = settings.getHomeGridRows()
        val spanColumns = saved[2].coerceIn(1, columns)
        val spanRows = saved[3].coerceIn(1, rows)
        val maxColumn = (columns - spanColumns).coerceAtLeast(0)
        val maxRow = (rows - spanRows).coerceAtLeast(0)
        val wantedColumn = targetColumn.coerceIn(0, maxColumn)
        val wantedRow = targetRow.coerceIn(0, maxRow)
        var best: Pair<Int, Int>? = null
        var bestDistance = Int.MAX_VALUE
        for (row in 0..maxRow) {
            for (column in 0..maxColumn) {
                if (!isWidgetRectAvailable(widgetId, column, row, spanColumns, spanRows, columns, rows)) continue
                val distance = abs(column - wantedColumn) + abs(row - wantedRow)
                if (distance < bestDistance) {
                    best = column to row
                    bestDistance = distance
                }
            }
        }
        if (best == null) {
            Toast.makeText(this, "There isn't enough room for this widget on that page", Toast.LENGTH_SHORT).show()
            return
        }
        if (sourcePage != currentPage) {
            val sourceIds = settings.getWidgetIds(sourcePage).filterNot { it == widgetId }
            val destinationIds = settings.getWidgetIds(currentPage).toMutableList()
            if (!destinationIds.contains(widgetId)) destinationIds.add(widgetId)
            settings.setWidgetIds(sourcePage, sourceIds)
            settings.setWidgetIds(currentPage, destinationIds)
        }
        settings.setWidgetGridLayout(widgetId, best.first, best.second, spanColumns, spanRows)
        widgetResizeModeId = widgetId
    }

    private fun finishHomeShortcutDrag() {
        activeHomeDragView?.let { source ->
            source.animate().cancel()
            source.alpha = 1f
            source.scaleX = 1f
            source.scaleY = 1f
            (source.parent as? View)?.background = gridCellBackground()
        }
        activeHomeWidgetDragView?.let { source ->
            source.animate().cancel()
            source.alpha = 1f
            source.scaleX = 1f
            source.scaleY = 1f
        }
        activeHomeDragView = null
        activeHomeWidgetDragView = null
        activeHomeDragPackage = null
        activeHomeDragWidgetId = null
        activeHomeDragSourcePage = -1
        cancelDragEdgeSwitch()
    }

    private fun attachAppPressHandling(view: View, info: ResolveInfo, fromHome: Boolean) {
        val handler = Handler(Looper.getMainLooper())
        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop * 1.5f
        var downX = 0f
        var downY = 0f
        var longPressHandled = false
        var menuOpened = false
        var dragArmed = false
        var dragging = false
        var longPressTask: Runnable? = null
        var menuTask: Runnable? = null

        view.setOnTouchListener { touched, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    // Drawer scrolling belongs to its ScrollView. Home icons keep
                    // intercept disabled because their drag gesture is immediate.
                    if (fromHome) touched.parent?.requestDisallowInterceptTouchEvent(true)
                    downX = event.rawX
                    downY = event.rawY
                    longPressHandled = false
                    menuOpened = false
                    dragArmed = false
                    dragging = false
                    longPressTask?.let(handler::removeCallbacks)
                    menuTask?.let(handler::removeCallbacks)

                    val task = Runnable {
                        if (!touched.isAttachedToWindow || dragging) return@Runnable
                        longPressHandled = true
                        if (fromHome) {
                            if (!editPanelOpen) {
                                menuOpened = true
                                showAppContextMenu(touched, info, true)
                            }
                        } else {
                            // A drawer icon must be held before it can be dragged.
                            // If the user keeps holding without moving, show its menu.
                            dragArmed = true
                            touched.parent?.requestDisallowInterceptTouchEvent(true)
                            val delayedMenu = Runnable {
                                if (touched.isAttachedToWindow && !dragging && dragArmed) {
                                    menuOpened = true
                                    showAppContextMenu(touched, info, false)
                                }
                            }
                            menuTask = delayedMenu
                            handler.postDelayed(delayedMenu, 250L)
                        }
                    }
                    longPressTask = task
                    handler.postDelayed(task, ViewConfiguration.getLongPressTimeout().toLong())
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    if (menuOpened) {
                        true
                    } else {
                        val dx = event.rawX - downX
                        val dy = event.rawY - downY
                        val movedPastSlop = kotlin.math.hypot(dx.toDouble(), dy.toDouble()) > touchSlop

                        if (fromHome) {
                            if (longPressHandled) {
                                true
                            } else if (movedPastSlop) {
                                longPressTask?.let(handler::removeCallbacks)
                                dragging = true
                                val packageName = info.activityInfo.packageName
                                startHomeShortcutDrag(touched, packageName)
                                true
                            } else false
                        } else {
                            if (!dragArmed) {
                                // Let the drawer scroll normally; moving before the
                                // hold timeout cancels the possibility of a drag.
                                if (movedPastSlop) {
                                    longPressTask?.let(handler::removeCallbacks)
                                    longPressTask = null
                                }
                                false
                            } else if (movedPastSlop && !dragging) {
                                menuTask?.let(handler::removeCallbacks)
                                menuTask = null
                                dragging = true
                                val packageName = info.activityInfo.packageName
                                val clip = ClipData.newPlainText("nexis-drawer-app", packageName)
                                drawerDragZone?.visibility = View.VISIBLE
                                drawerDragGlow?.visibility = View.VISIBLE
                                drawerDragGlow?.alpha = 1f
                                val started = touched.startDragAndDrop(
                                    clip, View.DragShadowBuilder(touched), packageName, 0
                                )
                                if (!started) {
                                    drawerDragZone?.visibility = View.GONE
                                    drawerDragGlow?.visibility = View.GONE
                                }
                                true
                            } else dragging || longPressHandled
                        }
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    touched.parent?.requestDisallowInterceptTouchEvent(false)
                    longPressTask?.let(handler::removeCallbacks)
                    menuTask?.let(handler::removeCallbacks)
                    longPressTask = null
                    menuTask = null
                    dragging || menuOpened || longPressHandled
                }
                else -> dragging || menuOpened
            }
        }
    }

    private fun showAppContextMenu(anchor: View, info: ResolveInfo, fromHome: Boolean) {
        contextMenuOverlay?.let { root.removeView(it) }
        val packageName = info.activityInfo.packageName
        val overlay = FrameLayout(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            isClickable = true
            setOnClickListener { root.removeView(this); contextMenuOverlay = null }
        }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = NexisDesign.rounded(this@MainActivity, NexisDesign.elevatedSurfaceColor, 22)
            elevation = dp(18).toFloat()
            setPadding(dp(13), dp(12), dp(13), dp(12))
            isClickable = true
            setOnClickListener { }
        }
        val heading = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val appIconView = createAppIcon(info)
        appIconView.setOnLongClickListener {
            val clip = ClipData.newPlainText("nexis-drawer-app", packageName)
            drawerDragZone?.visibility = View.VISIBLE
            drawerDragGlow?.visibility = View.VISIBLE
            drawerDragGlow?.alpha = 1f
            val started = appIconView.startDragAndDrop(
                clip, View.DragShadowBuilder(appIconView), packageName, 0
            )
            if (!started) {
                drawerDragZone?.visibility = View.GONE
                drawerDragGlow?.visibility = View.GONE
            }
            root.removeView(overlay); contextMenuOverlay = null
            true
        }
        heading.addView(appIconView, LinearLayout.LayoutParams(dp(42), dp(42)))
        heading.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), 0, 0, 0)
            addView(NexisDesign.text(this@MainActivity, appLabel(info), 15f, textColor, true))
            addView(NexisDesign.text(this@MainActivity, packageName, 10f, mutedColor))
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        card.addView(heading)
        card.addView(View(this).apply { setBackgroundColor(NexisDesign.dividerColor) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).apply { topMargin=dp(10); bottomMargin=dp(7) })
        fun action(key: String, glyph: String, label: String, callback: () -> Unit) {
            if (!settings.isContextActionVisible(key)) return
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(10), 0, dp(10), 0)
                background = NexisDesign.interactiveSurface(this@MainActivity, NexisDesign.surfaceColor, 13)
                isClickable = true
                setOnClickListener { root.removeView(overlay); contextMenuOverlay = null; callback() }
            }
            val actionIcon = ImageView(this).apply {
                setImageResource(
                    when (key) {
                        "app_info" -> R.drawable.ic_info
                        "edit" -> R.drawable.ic_edit
                        "add_home" -> R.drawable.ic_add_home
                        "uninstall" -> R.drawable.ic_block
                        else -> R.drawable.ic_remove_app
                    }
                )
                imageTintList = android.content.res.ColorStateList.valueOf(NexisDesign.accentColor)
                scaleType = ImageView.ScaleType.FIT_CENTER
                contentDescription = label
            }
            row.addView(actionIcon, LinearLayout.LayoutParams(dp(22), dp(22)).apply {
                rightMargin = dp(8)
            })
            row.addView(NexisDesign.text(this, label, 13f, textColor, true))
            card.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42)).apply { bottomMargin=dp(5) })
        }
        action("app_info", "ⓘ", "App info") {
            try { startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:$packageName"))) } catch (_: Exception) {}
        }
        action("uninstall", "⛔", "Uninstall") {
            try { startActivity(Intent(Intent.ACTION_UNINSTALL_PACKAGE, android.net.Uri.parse("package:$packageName"))) } catch (_: Exception) {}
        }
        action("edit", "✎", "Edit") {
            val input = EditText(this).apply {
                setSingleLine(true); setText(settings.getCustomAppLabel(packageName).ifBlank { appLabel(info) })
                hint = "App name"; NexisDesign.styleInput(this@MainActivity, this)
            }
            val chooseIcon = TextView(this).apply {
                text = "Choose icon"; gravity = Gravity.CENTER; setTextColor(NexisDesign.accentColor)
                setPadding(0, dp(14), 0, dp(8))
                setOnClickListener {
                    pendingCustomIconPackage = packageName
                    val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE); type = "image/*"
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
                    }
                    startActivityForResult(pick, customIconRequest)
                }
            }
            val panel = LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(8),dp(4),dp(8),dp(4)); addView(input); addView(chooseIcon) }
            AlertDialog.Builder(this).setTitle("Edit app").setView(panel)
                .setPositiveButton("Save") { _, _ ->
                    settings.setCustomAppLabel(packageName, input.text.toString().trim())
                    updatePage()
                    if (drawerOpen) showApps(if (::search.isInitialized) search.text.toString() else "")
                }.setNegativeButton("Cancel", null).showNexis()
        }
        if (fromHome) action("remove", "×", "Remove") {
            settings.removeHomeShortcut(currentPage, packageName); updatePage()
        } else action("add_home", "+", "Add to home") {
            if (settings.addHomeShortcut(currentPage, packageName)) updatePage()
            else Toast.makeText(this, "Already on this page or page is full", Toast.LENGTH_SHORT).show()
        }
        overlay.addView(card, FrameLayout.LayoutParams(dp(236), ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(overlay, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        contextMenuOverlay = overlay
        val pos = IntArray(2); anchor.getLocationInWindow(pos)
        overlay.post {
            val rootPos = IntArray(2); root.getLocationInWindow(rootPos)
            val w = dp(236); val h = card.height.takeIf { it>0 } ?: dp(240)
            val x = (pos[0]-rootPos[0]+anchor.width/2-w/2).coerceIn(dp(8),(root.width-w-dp(8)).coerceAtLeast(dp(8)))
            val below = pos[1]-rootPos[1]+anchor.height+dp(8)
            val y = if (below+h<root.height-dp(8)) below else (pos[1]-rootPos[1]-h-dp(8)).coerceAtLeast(dp(8))
            (card.layoutParams as FrameLayout.LayoutParams).apply { leftMargin=x; topMargin=y; gravity=Gravity.TOP or Gravity.START }.also { card.layoutParams=it }
            card.alpha=0f; card.translationY=dp(8).toFloat()
            card.animate().alpha(1f).translationY(0f).setDuration(170).start()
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
        if (!drawerAppsBuilt) {
            showApps(if (::search.isInitialized) search.text.toString() else "")
            if (appPresentationReady) drawerAppsBuilt = true
        }
        prepareDrawerForDrag()
        settleDrawer(true)
    }

    private fun closeDrawer() {
        if (!drawerOpen) return
        settleDrawer(false)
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

    private fun performHomeGesture(action: Int) {
        when (action) {
            1 -> showDrawer()
            2 -> startActivity(Intent(this, SearchActivity::class.java))
            3 -> openSettings()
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
        private var drawerTracking = false
        private var downGestureTracking = false
        private var pageSwipePreview: ImageView? = null
        private var pageSwipeDirection = 0
        private var pageSwipeChildren: List<View> = emptyList()
        private var lastTapTime = 0L
        private var lastTapX = 0f
        private var lastTapY = 0f

        private val touchSlop =
            ViewConfiguration.get(context).scaledTouchSlop
        private var dismissingWidgetResizeTap = false

        private fun beginPageSwipe(deltaX: Float): Boolean {
            if (pageSwipePreview != null || width <= 0 || height <= 0) return pageSwipePreview != null
            val direction = if (deltaX < 0f) 1 else -1
            val targetPage = currentPage + direction
            if (targetPage !in 0 until totalPages) return false

            val previewBitmap = captureHomePagePreview(targetPage) ?: return false
            pageSwipeDirection = direction
            pageSwipeChildren = (0 until childCount).map { getChildAt(it) }
            val preview = ImageView(context).apply {
                setImageBitmap(previewBitmap)
                scaleType = ImageView.ScaleType.FIT_XY
                isClickable = false
                isFocusable = false
                elevation = dp(1).toFloat()
            }
            addView(preview, FrameLayout.LayoutParams(width, height).apply {
                leftMargin = if (direction > 0) width else -width
                topMargin = 0
            })
            pageSwipePreview = preview
            updatePageSwipe(deltaX)
            return true
        }

        private fun updatePageSwipe(deltaX: Float) {
            pageSwipeChildren.forEach { it.translationX = deltaX }
            pageSwipePreview?.translationX = deltaX
        }

        private fun finishPageSwipe(commit: Boolean) {
            val preview = pageSwipePreview ?: return
            val distance = width.toFloat()
            val currentTarget = if (commit) -pageSwipeDirection * distance else 0f
            val previewTarget = if (commit) -pageSwipeDirection * distance else 0f
            val duration = NexisMotion.duration(if (commit) 150L else 120L, NexisMotion.Component.HOME)
            val animators = mutableListOf<android.animation.Animator>()
            pageSwipeChildren.forEach { child ->
                animators.add(ObjectAnimator.ofFloat(child, View.TRANSLATION_X, child.translationX, currentTarget).apply {
                    this.duration = duration
                    interpolator = DecelerateInterpolator()
                })
            }
            animators.add(ObjectAnimator.ofFloat(preview, View.TRANSLATION_X, preview.translationX, previewTarget).apply {
                this.duration = duration
                interpolator = DecelerateInterpolator()
            })
            android.animation.AnimatorSet().apply {
                playTogether(animators)
                addListener(object : android.animation.AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: android.animation.Animator) {
                        if (pageSwipePreview !== preview) return
                        removeView(preview)
                        preview.setImageDrawable(null)
                        pageSwipePreview = null
                        pageSwipeChildren.forEach { it.translationX = 0f }
                        pageSwipeChildren = emptyList()
                        if (commit) {
                            currentPage = (currentPage + pageSwipeDirection).coerceIn(0, totalPages - 1)
                            settings.setCurrentPage(currentPage)
                            updatePage()
                        }
                        pageSwipeDirection = 0
                    }
                })
            }.start()
        }

        override fun dispatchTouchEvent(event: MotionEvent): Boolean {
            if (dismissingWidgetResizeTap) {
                if (event.actionMasked == MotionEvent.ACTION_UP ||
                    event.actionMasked == MotionEvent.ACTION_CANCEL) {
                    dismissingWidgetResizeTap = false
                }
                return true
            }
            if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                val selectedWidgetId = widgetResizeModeId
                if (selectedWidgetId != null) {
                    val selectedWidget = findViewWithTag<View>("nexis-widget-$selectedWidgetId")
                    val bounds = android.graphics.Rect()
                    if (selectedWidget != null) {
                        selectedWidget.getDrawingRect(bounds)
                        offsetDescendantRectToMyCoords(selectedWidget, bounds)
                        // Include the widget and its edge handles in the resize-mode hit area.
                        bounds.inset(-dp(20), -dp(20))
                    }
                    if (selectedWidget == null || !bounds.contains(event.x.toInt(), event.y.toInt())) {
                        widgetResizeModeId = null
                        dismissingWidgetResizeTap = true
                        post { updatePage() }
                        return true
                    }
                }
            }
            return super.dispatchTouchEvent(event)
        }

        override fun onInterceptTouchEvent(
            event: MotionEvent
        ): Boolean {
            // While editing, let widget move/resize handles receive horizontal gestures.
            if (editPanelOpen) return false

            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = event.x
                    startY = event.y
                    tracking = true
                    homeDrawerGestureIntent = false
                }

                MotionEvent.ACTION_MOVE -> {
                    if (tracking) {
                        val dx = event.x - startX
                        val dy = event.y - startY
                        if (dy < -dp(2) && abs(dy) > abs(dx) * 1.1f) {
                            homeDrawerGestureIntent = true
                            pageContainer.cancelLongPress()
                        }

                        val horizontal =
                            abs(dx) > abs(dy) * 1.2f

                        val vertical =
                            abs(dy) > abs(dx) * 1.2f

                        if (
                            (horizontal && abs(dx) > touchSlop) ||
                            (vertical && dy < -touchSlop) ||
                            (vertical && dy > touchSlop)
                        ) {
                            return true
                        }
                    }
                }

                MotionEvent.ACTION_UP -> {
                    val dx = event.x - startX
                    val dy = event.y - startY
                    if (tracking && abs(dx) < touchSlop && abs(dy) < touchSlop) {
                        val now = android.os.SystemClock.uptimeMillis()
                        val closeToLast = kotlin.math.hypot((event.x - lastTapX).toDouble(), (event.y - lastTapY).toDouble()) < dp(48)
                        if (now - lastTapTime in 1..320 && closeToLast) {
                            onSwipe("double")
                            lastTapTime = 0L
                        } else {
                            lastTapTime = now
                            lastTapX = event.x
                            lastTapY = event.y
                        }
                    }
                    tracking = false
                    homeDrawerGestureIntent = false
                }
                MotionEvent.ACTION_CANCEL -> {
                    tracking = false
                    homeDrawerGestureIntent = false
                }
            }

            return super.onInterceptTouchEvent(event)
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            super.onTouchEvent(event)
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = event.x
                    startY = event.y
                    tracking = true
                    drawerTracking = false
                    downGestureTracking = false
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (tracking) {
                        val dx = event.x - startX
                        val dy = event.y - startY
                        if (abs(dx) > touchSlop && abs(dx) > abs(dy) * 1.2f) {
                            if (pageSwipePreview == null) beginPageSwipe(dx)
                            if (pageSwipePreview != null) updatePageSwipe(dx)
                        }
                        if (dy > touchSlop && abs(dy) > abs(dx) * 1.2f) {
                            downGestureTracking = true
                        } else if (
                            settings.getSwipeUpAction() == 1 &&
                            dy < -touchSlop && abs(dy) > abs(dx) * 1.2f
                        ) {
                            if (!drawerTracking) {
                                drawerTracking = true
                                prepareDrawerForDrag()
                            }
                            updateDrawerDrag(-dy)
                        }
                    }
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    if (tracking) {
                        val dx = event.x - startX
                        val dy = event.y - startY
                        if (downGestureTracking && dy > dp(35) && abs(dy) > abs(dx) * 1.2f) {
                            onSwipe("down")
                        } else if (drawerTracking) {
                            val height = (root.height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels).toFloat()
                            val progress = -dy / height
                            if (progress >= drawerGestureThreshold(settings.getDrawerOpenSensitivity())) {
                                // Finish from the current drag position instead of routing through
                                // showDrawer(), which resets the drawer to the bottom of the screen.
                                settleDrawer(true)
                            } else {
                                settleDrawer(false)
                            }
                        } else if (pageSwipePreview != null) {
                            finishPageSwipe(
                                abs(dx) > homePageSwipeThreshold() &&
                                    abs(dx) > abs(dy) * 1.2f &&
                                    (if (dx < 0) 1 else -1) == pageSwipeDirection
                            )
                        } else if (abs(dx) > homePageSwipeThreshold() && abs(dx) > abs(dy) * 1.2f) {
                            onSwipe(if (dx < 0) "left" else "right")
                        } else if (dy < -dp(35) && abs(dy) > abs(dx) * 1.2f) {
                            onSwipe("up")
                        }
                    }
                    tracking = false
                    drawerTracking = false
                    downGestureTracking = false
                    homeDrawerGestureIntent = false
                    return true
                }
                MotionEvent.ACTION_CANCEL -> {
                    if (pageSwipePreview != null) finishPageSwipe(false)
                    if (drawerTracking) settleDrawer(false)
                    tracking = false
                    drawerTracking = false
                    homeDrawerGestureIntent = false
                    return true
                }
            }
            return true
        }
    }
}
