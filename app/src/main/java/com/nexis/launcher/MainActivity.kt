package com.nexis.launcher

import android.app.Activity
import android.os.Bundle
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.ViewGroup
import android.widget.*

class MainActivity : Activity() {

    private val bgColor = Color.rgb(25, 28, 34)
    private val textColor = Color.WHITE
    private val mutedColor = Color.LTGRAY

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bgColor)
            setPadding(dp(18), dp(24), dp(18), dp(12))
        }

        val header = TextView(this).apply {
            text = "NEXIS DRAWER TEST"
            textSize = 30f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(textColor)
        }

        val subtitle = TextView(this).apply {
            text = "APPLICATIONS"
            textSize = 11f
            letterSpacing = 0.2f
            setTextColor(mutedColor)
            setPadding(0, dp(4), 0, dp(20))
        }

        val search = EditText(this).apply {
            hint = "Search applications..."
            textSize = 14f
            setTextColor(textColor)
            setHintTextColor(mutedColor)
            setSingleLine(true)
            background = GradientDrawable().apply {
                setColor(Color.rgb(43, 47, 56))
                cornerRadius = dp(14).toFloat()
            }
            setPadding(dp(14), 0, dp(14), 0)
        }

        val scroll = ScrollView(this)

        val grid = GridLayout(this).apply {
            columnCount = 4
            useDefaultMargins = false
        }

        val apps = packageManager.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(
                Intent.CATEGORY_LAUNCHER
            ), 0
        ).filter {
            it.activityInfo.packageName != packageName
        }.sortedBy {
            it.loadLabel(packageManager).toString().lowercase()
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
                    isClickable = true
                    isFocusable = true

                    setOnClickListener {
                        val intent = packageManager.getLaunchIntentForPackage(
                            info.activityInfo.packageName
                        )

                        if (intent != null) {
                            try {
                                startActivity(intent)
                            } catch (_: Exception) {
                                Toast.makeText(
                                    this@MainActivity,
                                    "Unable to open application",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        } else {
                            Toast.makeText(
                                this@MainActivity,
                                "Unable to find launch activity",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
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

            if (filtered.isEmpty()) {
                Toast.makeText(
                    this,
                    "No applications found",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        search.addTextChangedListener(
            object : android.text.TextWatcher {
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

                override fun afterTextChanged(
                    s: android.text.Editable?
                ) {}
            }
        )

        showApps()

        scroll.addView(grid)

        root.addView(header)
        root.addView(subtitle)

        root.addView(
            search,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(48)
            )
        )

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
}
