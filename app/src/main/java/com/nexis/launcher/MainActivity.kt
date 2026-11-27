
package com.nexis.launcher

import android.app.Activity
import android.os.Bundle
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.*
import android.text.TextWatcher
import android.text.Editable
import kotlin.math.abs

class MainActivity : Activity() {

    private val bg = Color.rgb(23, 26, 32)
    private val panel = Color.rgb(38, 42, 50)
    private val white = Color.WHITE
    private val muted = Color.LTGRAY

    private lateinit var root: FrameLayout
    private lateinit var home: LinearLayout
    private lateinit var drawer: LinearLayout
    private lateinit var pageContainer: LinearLayout
    private lateinit var pageIndicator: TextView

    private var currentPage = 0
    private val totalPages = 2
    private var drawerOpen = false

    private var startX = 0f
    private var startY = 0f

    private val apps by lazy {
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

        root = FrameLayout(this).apply {
            setBackgroundColor(bg)
        }

        createHome()
        createDrawer()

        setContentView(root)
        showHome()
    }

    private fun createHome() {
        home = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(30), dp(22), dp(18))
            setBackgroundColor(bg)
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(0, dp(35), 0, dp(45))
        }

        val clock = TextClock(this).apply {
            format12Hour = "h:mm"
            format24Hour = "HH:mm"
            textSize = 58f
            typeface = Typeface.create(
                "sans-serif-medium", Typeface.NORMAL
            )
            setTextColor(white)
            gravity = Gravity.CENTER
        }

        val date = TextClock(this).apply {
            format12Hour = "EEEE, MMMM d"
            format24Hour = "EEEE, MMMM d"
            textSize = 13f
            setTextColor(muted)
            gravity = Gravity.CENTER
        }

        header.addView(clock)
        header.addView(date)

        pageContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }

        pageIndicator = TextView(this).apply {
            textSize = 13f
            setTextColor(muted)
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, dp(12))
        }

        val dock = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = rounded(panel, 22)
            setPadding(dp(8), dp(12), dp(8), dp(12))
        }

        val dockNames = listOf("Phone", "Messages", "Chrome", "Camera")

        dockNames.forEach { name ->
            val app = apps.firstOrNull {
                it.loadLabel(packageManager).toString()
                    .equals(name, ignoreCase = true)
            }

            val item = TextView(this).apply {
                text = if (app != null) {
                    app.loadLabel(packageManager).toString()
                } else {
                    name
                }
                textSize = 10f
                setTextColor(white)
                gravity = Gravity.CENTER
                isClickable = true
                setPadding(dp(5), dp(8), dp(5), dp(8))

                setOnClickListener {
                    if (app != null) launchApp(app)
                }
            }

            dock.addView(
                item,
                LinearLayout.LayoutParams(0, dp(48), 1f)
            )
        }

        val drawerButton = TextView(this).apply {
            text = "↑  APPLICATIONS"
            textSize = 11f
            letterSpacing = 0.15f
            setTextColor(muted)
            gravity = Gravity.CENTER
            setPadding(0, dp(15), 0, dp(5))
            setOnClickListener { showDrawer() }
        }

        home.addView(header)
        home.addView(
            pageContainer,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )
        home.addView(pageIndicator)
        home.addView(dock)
        home.addView(drawerButton)

        updatePage()
    }

    private fun updatePage() {
        pageContainer.removeAllViews()

        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }

        val message = TextView(this).apply {
            text = if (currentPage == 0) {
                "YOUR SPACE"
            } else {
                "PAGE ${currentPage + 1}"
            }
            textSize = 12f
            letterSpacing = 0.2f
            setTextColor(muted)
            gravity = Gravity.CENTER
        }

        page.addView(message)

        pageContainer.addView(
            page,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        pageIndicator.text = buildString {
            repeat(totalPages) { index ->
                append(if (index == currentPage) "●  " else "○  ")
            }
        }
    }

    private fun createDrawer() {
        drawer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(28), dp(18), dp(12))
            setBackgroundColor(bg)
            visibility = View.GONE
        }

        val title = TextView(this).apply {
            text = "NEXIS"
            textSize = 30f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(white)
        }

        val subtitle = TextView(this).apply {
            text = "APPLICATIONS"
            textSize = 11f
            letterSpacing = 0.2f
            setTextColor(muted)
            setPadding(0, dp(4), 0, dp(20))
        }

        val search = EditText(this).apply {
            hint = "Search applications..."
            textSize = 14f
            setTextColor(white)
            setHintTextColor(muted)
            setSingleLine(true)
            background = rounded(panel, 14)
            setPadding(dp(14), 0, dp(14), 0)
        }

        val scroll = ScrollView(this)
        val grid = GridLayout(this).apply {
            columnCount = 4
            useDefaultMargins = false
        }

        fun showApps(query: String = "") {
            grid.removeAllViews()

            val filtered = apps.filter {
                it.loadLabel(packageManager).toString()
                    .contains(query, ignoreCase = true)
            }

            filtered.forEach { info ->
                val item = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    setPadding(dp(3), dp(12), dp(3), dp(12))

                    setOnClickListener {
                        launchApp(info)
                    }
                }

                val icon = ImageView(this).apply {
                    setImageDrawable(info.loadIcon(packageManager))
                    scaleType = ImageView.ScaleType.FIT_CENTER
                }

                item.addView(icon, LinearLayout.LayoutParams(
                    dp(48), dp(48)
                ))

                val name = TextView(this).apply {
                    text = info.loadLabel(packageManager).toString()
                    textSize = 10f
                    setTextColor(white)
                    gravity = Gravity.CENTER
                    maxLines = 2
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    setPadding(0, dp(6), 0, 0)
                }

                item.addView(name)

                val params = GridLayout.LayoutParams().apply {
                    width = 0
                    height = dp(88)
                    columnSpec = GridLayout.spec(
                        GridLayout.UNDEFINED, 1f
                    )
                }

                grid.addView(item, params)
            }
        }

        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(
                s: CharSequence?, start: Int,
                count: Int, after: Int
            ) {}

            override fun onTextChanged(
                s: CharSequence?, start: Int,
                before: Int, count: Int
            ) {
                showApps(s.toString())
            }

            override fun afterTextChanged(s: Editable?) {}
        })

        showApps()
        scroll.addView(grid)

        drawer.addView(title)
        drawer.addView(subtitle)
        drawer.addView(search)

        drawer.addView(
            scroll,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        root.addView(
            drawer,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
    }

    private fun launchApp(info: android.content.pm.ResolveInfo) {
        val intent = packageManager.getLaunchIntentForPackage(
            info.activityInfo.packageName
        )

        if (intent != null) {
            try {
                startActivity(intent)
            } catch (_: Exception) {
                Toast.makeText(
                    this, "Unable to open application",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun showHome() {
        drawerOpen = false
        drawer.visibility = View.GONE
        home.visibility = View.VISIBLE

        if (home.parent == null) {
            root.addView(home)
        }

        home.bringToFront()
    }

    private fun showDrawer() {
        drawerOpen = true
        home.visibility = View.GONE
        drawer.visibility = View.VISIBLE
        drawer.bringToFront()
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                startX = event.x
                startY = event.y
            }

            MotionEvent.ACTION_UP -> {
                val dx = event.x - startX
                val dy = event.y - startY

                if (abs(dx) > dp(90) && abs(dx) > abs(dy)) {
                    if (!drawerOpen) {
                        if (dx < 0 && currentPage < totalPages - 1) {
                            currentPage++
                            updatePage()
                        } else if (dx > 0 && currentPage > 0) {
                            currentPage--
                            updatePage()
                        }
                    }
                }

                if (dy < -dp(100) && abs(dy) > abs(dx)) {
                    if (!drawerOpen) showDrawer()
                }

                if (dy > dp(100) && abs(dy) > abs(dx)) {
                    if (drawerOpen) showHome()
                }
            }
        }

        return super.dispatchTouchEvent(event)
    }

    override fun onBackPressed() {
        if (drawerOpen) {
            showHome()
        } else {
            super.onBackPressed()
        }
    }
}
