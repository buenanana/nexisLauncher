package com.nexis.launcher

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.text.Editable
import android.text.TextWatcher
import android.content.pm.ResolveInfo

class SearchActivity : Activity() {
    private lateinit var queryField: EditText
    private lateinit var results: LinearLayout
    private lateinit var empty: TextView
    private var allApps: List<ResolveInfo> = emptyList()
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private val primary: Int get() = NexisDesign.textColor
    private val muted: Int get() = NexisDesign.mutedTextColor

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val settings = LauncherSettings(this)
        NexisDesign.configure(this)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        NexisDesign.configureLauncherSystemBars(this, settings)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(22), dp(22), dp(16))
            setBackgroundColor(NexisDesign.backgroundColor)
        }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val close = TextView(this).apply {
            text = "‹"; textSize = 34f; gravity = Gravity.CENTER; setTextColor(primary)
            contentDescription = "Close search"
            setOnClickListener { finish() }
        }
        header.addView(close, LinearLayout.LayoutParams(dp(44), dp(48)))
        header.addView(TextView(this).apply {
            text = "Search"; textSize = 26f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(primary)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(header)

        queryField = EditText(this).apply {
            hint = "Search apps"; textSize = 16f; setTextColor(primary); setHintTextColor(muted)
            setSingleLine(true); imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
            background = GradientDrawable().apply {
                setColor(NexisDesign.surfaceColor)
                cornerRadius = dp(settings.getSearchCornerRadius()).toFloat()
            }
            setPadding(dp(18), 0, dp(18), 0)
        }
        root.addView(queryField, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56)).apply { topMargin = dp(18) })
        empty = TextView(this).apply {
            text = "Start typing to find an app"; textSize = 14f; gravity = Gravity.CENTER; setTextColor(muted)
        }
        root.addView(empty, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(64)))
        val scroll = android.widget.ScrollView(this).apply { isFillViewport = true; isVerticalScrollBarEnabled = false }
        results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(results)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)

        allApps = try {
            packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
                .filter { it.activityInfo.packageName != packageName }
                .sortedBy { it.loadLabel(packageManager).toString().lowercase() }
        } catch (_: Exception) { emptyList() }
        queryField.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { renderResults(s?.toString().orEmpty()) }
            override fun afterTextChanged(s: Editable?) {}
        })
        renderResults("")
        queryField.requestFocus()
        queryField.post {
            (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(queryField, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    private fun renderResults(query: String) {
        results.removeAllViews()
        val matches = allApps.filter {
            try { it.loadLabel(packageManager).toString().contains(query, true) } catch (_: Exception) { false }
        }.take(80)
        empty.text = when {
            query.isBlank() -> "Start typing to find an app"
            matches.isEmpty() -> "No apps found"
            else -> "${matches.size} matching apps"
        }
        empty.visibility = if (query.isBlank() || matches.isEmpty()) View.VISIBLE else View.GONE
        matches.forEach { info ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(8), dp(12), dp(8)); isClickable = true; isFocusable = true
                setOnClickListener {
                    val launch = packageManager.getLaunchIntentForPackage(info.activityInfo.packageName)
                    if (launch != null) try { startActivity(launch); finish() } catch (_: Exception) {}
                }
            }
            val icon = ImageView(this).apply {
                setImageDrawable(try { info.loadIcon(packageManager) } catch (_: Exception) { null })
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
            row.addView(icon, LinearLayout.LayoutParams(dp(42), dp(42)))
            val label = TextView(this).apply {
                text = try { info.loadLabel(packageManager).toString() } catch (_: Exception) { info.activityInfo.packageName }
                textSize = 15f; setTextColor(primary); maxLines = 1; setPadding(dp(14), 0, 0, 0)
            }
            row.addView(label, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            results.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(58)))
        }
    }
}
