package com.nexis.launcher

import android.app.Activity
import android.os.Bundle
import android.content.Context
import android.content.Intent
import android.content.pm.ResolveInfo
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.WindowManager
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

    private lateinit var root: FrameLayout
    private lateinit var home: LinearLayout
    private lateinit var drawer: SwipeFrameLayout
    private lateinit var pageContainer: SwipeFrameLayout
    private lateinit var pageIndicator: TextView
    private lateinit var appGrid: GridLayout
    private lateinit var search: EditText
    private lateinit var emptyMessage: TextView

    private var currentPage = 0
    private val totalPages = 2
    private var drawerOpen = false
    private var navigatingPage = false

    private val animationDuration = 240L

    private val apps: List<ResolveInfo> by lazy {
        packageManager.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(
                Intent.CATEGORY_LAUNCHER
            ), 0
        ).filter {
            it.activityInfo.packageName != packageName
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.addFlags(
            WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER
        )

        window.setBackgroundDrawableResource(
            android.R.color.transparent
        )

        window.decorView.setBackgroundColor(Color.TRANSPARENT)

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

        setContentView(root)
        updatePage()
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
        }

        pageContainer = SwipeFrameLayout(
            this,
            setOf("up", "left", "right")
        ) { direction ->

            when (direction) {
                "up" -> showDrawer()
                "left" -> changePage(1)
                "right" -> changePage(-1)
            }
        }

        pageContainer.setBackgroundColor(Color.TRANSPARENT)

        pageIndicator = TextView(this).apply {
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(mutedColor)
            setPadding(0, dp(10), 0, dp(12))
        }

        val dock = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = rounded(panelColor, 22)
            setPadding(dp(8), dp(10), dp(8), dp(10))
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

            val icon = ImageView(this).apply {
                setImageDrawable(info.loadIcon(packageManager))
                scaleType = ImageView.ScaleType.FIT_CENTER
            }

            item.addView(
                icon,
                LinearLayout.LayoutParams(dp(38), dp(38))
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
                LinearLayout.LayoutParams(0, dp(58), 1f)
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
                dp(78)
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

    private fun changePage(direction: Int) {
        if (navigatingPage || drawerOpen) return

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

        val pageLabel = TextView(this).apply {
            text = if (currentPage == 0) {
                "YOUR SPACE"
            } else {
                "PAGE ${currentPage + 1}"
            }

            textSize = 12f
            letterSpacing = 0.18f
            setTextColor(mutedColor)
            gravity = Gravity.CENTER
        }

        pageContainer.addView(
            pageLabel,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        pageIndicator.text =
            "●  ".repeat(currentPage + 1) +
            "○  ".repeat(totalPages - currentPage - 1)
    }

    // APP DRAWER

    private fun buildDrawer() {

        drawer = SwipeFrameLayout(
            this,
            setOf("down")
        ) { direction ->
            if (direction == "down") {
                closeDrawer()
            }
        }

        drawer.setBackgroundColor(
            Color.argb(218, 25, 28, 34)
        )

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(35), dp(18), dp(18))
            setBackgroundColor(Color.TRANSPARENT)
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

        appGrid = GridLayout(this).apply {
            columnCount = 4
            useDefaultMargins = false
        }

        emptyMessage = TextView(this).apply {
            text = "No applications found"
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(mutedColor)
            visibility = View.GONE
        }

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(appGrid)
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
            search,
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
            }

            val icon = ImageView(this).apply {
                setImageDrawable(info.loadIcon(packageManager))
                scaleType = ImageView.ScaleType.FIT_CENTER
            }

            item.addView(
                icon,
                LinearLayout.LayoutParams(dp(48), dp(48))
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
                height = dp(88)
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
        if (drawerOpen) return

        drawerOpen = true
        search.setText("")

        drawer.animate().cancel()
        drawer.visibility = View.VISIBLE
        drawer.alpha = 0f
        drawer.translationY = root.height.toFloat()

        drawer.animate()
            .translationY(0f)
            .alpha(1f)
            .setDuration(animationDuration)
            .setInterpolator(AccelerateDecelerateInterpolator())
            .start()
    }

    private fun closeDrawer() {
        if (!drawerOpen) return

        drawerOpen = false

        drawer.animate().cancel()

        drawer.animate()
            .translationY(root.height.toFloat())
            .alpha(0f)
            .setDuration(animationDuration)
            .setInterpolator(AccelerateDecelerateInterpolator())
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
        if (drawerOpen) {
            closeDrawer()
        } else {
            super.onBackPressed()
        }
    }

    // SWIPE DETECTION

    private inner class SwipeFrameLayout(
        context: Context,
        private val allowedDirections: Set<String>,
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

                        val horizontal = abs(dx) > abs(dy) * 1.2f
                        val vertical = abs(dy) > abs(dx) * 1.2f

                        val shouldIntercept =
                            (horizontal &&
                                abs(dx) > touchSlop &&
                                (if (dx < 0) "left" else "right")
                                    in allowedDirections) ||
                            (vertical &&
                                abs(dy) > touchSlop &&
                                (if (dy < 0) "up" else "down")
                                    in allowedDirections)

                        if (shouldIntercept) return true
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

                        val direction = if (
                            abs(dy) > abs(dx) * 1.2f
                        ) {
                            if (dy < 0) "up" else "down"
                        } else if (
                            abs(dx) > abs(dy) * 1.2f
                        ) {
                            if (dx < 0) "left" else "right"
                        } else {
                            ""
                        }

                        val distance = maxOf(
                            abs(dx),
                            abs(dy)
                        )

                        if (
                            distance > dp(35) &&
                            direction in allowedDirections
                        ) {
                            onSwipe(direction)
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
