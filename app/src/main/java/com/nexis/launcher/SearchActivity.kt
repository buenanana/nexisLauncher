package com.nexis.launcher

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.GridLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.text.Editable
import android.text.TextWatcher
import android.content.pm.ResolveInfo

class SearchActivity : Activity() {
    private lateinit var queryField: EditText
    private lateinit var results: GridLayout
    private lateinit var recentSection: LinearLayout
    private lateinit var empty: TextView
    private lateinit var settings: LauncherSettings
    private var allApps: List<ResolveInfo> = emptyList()
    private var animateSearchChanges = false
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private val primary: Int get() = NexisDesign.textColor
    private val muted: Int get() = NexisDesign.mutedTextColor
    private val historyPrefs by lazy { getSharedPreferences("nexis_search_history", Context.MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = LauncherSettings(this)
        NexisMotion.configure(this)
        NexisDesign.configure(this)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        NexisDesign.configureLauncherSystemBars(this, settings)

        val statusBarInset = resources.getIdentifier("status_bar_height", "dimen", "android")
            .takeIf { it > 0 }?.let { resources.getDimensionPixelSize(it) } ?: dp(24)
        val navigationBarInset = resources.getIdentifier("navigation_bar_height", "dimen", "android")
            .takeIf { it > 0 }?.let { resources.getDimensionPixelSize(it) } ?: dp(24)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            setPadding(dp(20), statusBarInset + dp(12), dp(20), navigationBarInset + dp(8))
            setBackgroundColor(NexisDesign.backgroundColor)
        }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val back = ImageView(this).apply {
            setImageResource(R.drawable.ic_arrow_back)
            imageTintList = android.content.res.ColorStateList.valueOf(primary)
            contentDescription = "Close search"
            scaleType = ImageView.ScaleType.CENTER
            setPadding(dp(10), dp(10), dp(10), dp(10))
            background = NexisDesign.interactiveSurface(this@SearchActivity, NexisDesign.backgroundColor, NexisDesign.radiusMedium)
            isClickable = true
            isFocusable = true
            setOnClickListener { finish() }
        }
        header.addView(back, LinearLayout.LayoutParams(dp(44), dp(44)))
        val heading = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, 0, 0) }
        heading.addView(NexisDesign.text(this, "Search", 24f, primary, true))
        heading.addView(NexisDesign.text(this, "Find an app", 13f, muted))
        header.addView(heading, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(header)

        val searchSurface = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = NexisDesign.interactiveSurface(this@SearchActivity, NexisDesign.surfaceColor, settings.getSearchCornerRadius())
            setPadding(dp(16), 0, dp(14), 0)
        }
        val searchIcon = ImageView(this).apply {
            setImageResource(R.drawable.ic_search)
            imageTintList = android.content.res.ColorStateList.valueOf(muted)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            contentDescription = "Search"
        }
        searchSurface.addView(searchIcon, LinearLayout.LayoutParams(dp(24), dp(24)))
        queryField = EditText(this).apply {
            hint = "Search apps"
            textSize = 16f
            setTextColor(primary)
            setHintTextColor(muted)
            setSingleLine(true)
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
            background = null
            setPadding(dp(12), 0, 0, 0)
        }
        searchSurface.addView(queryField, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        root.addView(searchSurface, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(settings.getSearchHeight() + 8)).apply {
            topMargin = dp(18)
            bottomMargin = dp(22)
        })

        val scroll = ScrollView(this).apply { isFillViewport = true; isVerticalScrollBarEnabled = false }
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        recentSection = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(recentSection)
        empty = TextView(this).apply {
            text = "No apps found"; textSize = 14f; gravity = Gravity.CENTER; setTextColor(muted); visibility = View.GONE
        }
        content.addView(empty, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(76)))
        results = GridLayout(this).apply {
            columnCount = 3
            alignmentMode = GridLayout.ALIGN_BOUNDS
            useDefaultMargins = false
            clipChildren = false
            clipToPadding = false
        }
        content.addView(results, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
        listOf(header, searchSurface).forEachIndexed { index, view ->
            view.alpha = 0f
            view.translationY = dp(8).toFloat()
            NexisMotion.enter(view, NexisMotion.Component.SEARCH)
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(index * 45L)
                .setDuration(NexisMotion.duration(180L, NexisMotion.Component.SEARCH))
                .start()
        }

        allApps = try {
            packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
                .filter { it.activityInfo.packageName != packageName }
                .sortedBy { it.loadLabel(packageManager).toString().lowercase() }
        } catch (_: Exception) { emptyList() }
        queryField.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { animateSearchChanges = true; renderResults(s?.toString().orEmpty()) }
            override fun afterTextChanged(s: Editable?) {}
        })
        renderResults("")
        queryField.requestFocus()
        queryField.post {
            (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(queryField, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    private fun recentSearches(): List<String> {
        val stored = historyPrefs.getStringSet("queries", emptySet()).orEmpty()
        return stored.sortedByDescending { historyPrefs.getLong("time_$it", 0L) }.take(6)
    }

    private fun rememberSearch(query: String) {
        val value = query.trim()
        if (value.isEmpty()) return
        val items = recentSearches().filterNot { it.equals(value, true) }.toMutableList()
        items.add(0, value)
        val editor = historyPrefs.edit().putStringSet("queries", items.take(6).toSet())
        editor.putLong("time_$value", System.currentTimeMillis()).apply()
    }

    private fun renderRecentSearches() {
        recentSection.removeAllViews()
        val searches = recentSearches()
        if (searches.isEmpty()) return
        val heading = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        heading.addView(NexisDesign.text(this, "Recent searches", 16f, primary, true),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        heading.addView(NexisDesign.text(this, "RECENT", 10f, muted, true))
        recentSection.addView(heading, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(12)
        })
        val chips = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        searches.forEach { term ->
            val chip = TextView(this).apply {
                text = term; textSize = 13f; setTextColor(primary); gravity = Gravity.CENTER; maxLines = 1
                background = NexisDesign.interactiveSurface(this@SearchActivity, NexisDesign.surfaceColor, NexisDesign.radiusMedium)
                setPadding(dp(14), dp(10), dp(14), dp(10))
                isClickable = true; isFocusable = true
                setOnClickListener { queryField.setText(term); queryField.setSelection(queryField.text.length) }
            }
            chips.addView(chip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40)).apply { marginEnd = dp(8) })
        }
        recentSection.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(chips)
        })
    }

    private fun renderResults(query: String) {
        results.removeAllViews()
        val searching = query.isNotBlank()
        val recentTargetVisibility = if (searching) View.GONE else View.VISIBLE
        if (recentSection.visibility != recentTargetVisibility) {
            recentSection.animate().cancel()
            if (animateSearchChanges && recentTargetVisibility == View.VISIBLE) {
                recentSection.visibility = View.VISIBLE
                recentSection.alpha = 0f
                recentSection.translationY = dp(6).toFloat()
                NexisMotion.enter(recentSection, NexisMotion.Component.SEARCH)
                    .alpha(1f)
                    .translationY(0f)
                    .setDuration(NexisMotion.duration(170L, NexisMotion.Component.SEARCH))
                    .start()
            } else if (animateSearchChanges) {
                NexisMotion.animate(recentSection, NexisMotion.Component.SEARCH)
                    .alpha(0f)
                    .translationY(-dp(4).toFloat())
                    .setDuration(NexisMotion.duration(130L, NexisMotion.Component.SEARCH))
                    .withEndAction {
                        if (queryField.text.isNotBlank()) recentSection.visibility = View.GONE
                        recentSection.alpha = 1f
                        recentSection.translationY = 0f
                    }
                    .start()
            } else {
                recentSection.visibility = recentTargetVisibility
            }
        }
        if (!searching) renderRecentSearches()
        val matches = if (searching) allApps.filter {
            try { it.loadLabel(packageManager).toString().contains(query, true) } catch (_: Exception) { false }
        }.take(80) else emptyList()
        val showEmpty = searching && matches.isEmpty()
        if (showEmpty && empty.visibility != View.VISIBLE) {
            empty.visibility = View.VISIBLE
            empty.alpha = if (animateSearchChanges) 0f else 1f
            if (animateSearchChanges) {
                NexisMotion.enter(empty, NexisMotion.Component.SEARCH)
                    .alpha(1f)
                    .setDuration(NexisMotion.duration(160L, NexisMotion.Component.SEARCH))
                    .start()
            }
        } else if (!showEmpty && empty.visibility == View.VISIBLE) {
            if (animateSearchChanges) {
                NexisMotion.animate(empty, NexisMotion.Component.SEARCH)
                    .alpha(0f)
                    .setDuration(NexisMotion.duration(110L, NexisMotion.Component.SEARCH))
                    .withEndAction { empty.visibility = View.GONE; empty.alpha = 1f }
                    .start()
            } else {
                empty.visibility = View.GONE
            }
        }
        val columnWidth = (resources.displayMetrics.widthPixels - dp(40)) / 3
        matches.forEachIndexed { index, info ->
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                clipChildren = false
                clipToPadding = false
                setPadding(dp(6), dp(8), dp(6), dp(8))
                background = NexisDesign.interactiveSurface(this@SearchActivity, NexisDesign.backgroundColor, NexisDesign.radiusMedium)
                isClickable = true; isFocusable = true
                setOnClickListener {
                    rememberSearch(query)
                    val launch = packageManager.getLaunchIntentForPackage(info.activityInfo.packageName)
                    if (launch != null) try { startActivity(launch); finish() } catch (_: Exception) {}
                }
            }
            val icon = ImageView(this).apply {
                setImageDrawable(try { info.loadIcon(packageManager) } catch (_: Exception) { null })
                scaleType = ImageView.ScaleType.FIT_CENTER
                adjustViewBounds = true
                clipToOutline = false
            }
            cell.addView(icon, LinearLayout.LayoutParams(dp(56), dp(56)))
            val label = TextView(this).apply {
                text = try { info.loadLabel(packageManager).toString() } catch (_: Exception) { info.activityInfo.packageName }
                textSize = 12f; setTextColor(primary); gravity = Gravity.CENTER; maxLines = 2
                ellipsize = android.text.TextUtils.TruncateAt.END
                setPadding(0, dp(8), 0, 0)
            }
            cell.addView(label, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(38)))
            results.addView(cell, GridLayout.LayoutParams(
                GridLayout.spec(GridLayout.UNDEFINED),
                GridLayout.spec(GridLayout.UNDEFINED, 1f)
            ).apply { width = columnWidth; height = dp(116) })
            if (animateSearchChanges) {
                cell.alpha = 0f
                cell.scaleX = 0.96f
                cell.scaleY = 0.96f
                cell.translationY = dp(7).toFloat()
                NexisMotion.enter(cell, NexisMotion.Component.SEARCH)
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .translationY(0f)
                    .setStartDelay((index * 12L).coerceAtMost(84L))
                    .setDuration(NexisMotion.duration(170L, NexisMotion.Component.SEARCH))
                    .start()
            }
        }
        animateSearchChanges = false
    }
}
