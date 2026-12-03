package com.nexis.launcher

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

class TutorialActivity : Activity() {
    private data class Step(val title: String, val subtitle: String, val body: String, val icon: Int)

    private val steps = listOf(
        Step("Welcome to nexis", "A home screen that feels like yours.", "Your apps, widgets, folders, and shortcuts all live in one place. This quick tour shows you where to find the essentials.", R.drawable.ic_home),
        Step("Your home screen", "Pages, dock, and app drawer.", "Swipe between your home pages. Your dock keeps favorite apps close, while the app drawer gives you access to everything installed.", R.drawable.ic_home),
        Step("Arrange your apps", "Make your space work for you.", "Long-press an app to move it, place it on another page, or organize it into a folder. You can also move apps between the drawer and home screen.", R.drawable.ic_apps),
        Step("Make it yours", "Customize the details.", "Open the home editor to manage pages and widgets. Visit Settings to adjust your layout, icons, folders, appearance, and more.", R.drawable.ic_widgets),
        Step("Explore gestures", "Navigate without hunting for buttons.", "Swipe across the home screen to change pages, swipe up to open the app drawer, and use your device's system navigation gesture to go back or home.", R.drawable.ic_gesture),
        Step("You're all set", "Your space is ready.", "That's the basics. You can replay this walkthrough any time from Settings → Show tutorial.", R.drawable.ic_check)
    )

    private var page = 0
    private lateinit var progress: TextView
    private lateinit var title: TextView
    private lateinit var subtitle: TextView
    private lateinit var body: TextView
    private lateinit var icon: ImageView
    private lateinit var back: TextView
    private lateinit var next: TextView

    private fun dp(value: Int) = NexisDesign.dp(this, value)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        NexisMotion.configure(this)
        NexisDesign.configure(this)
        NexisDesign.configureSystemBars(this)
        page = savedInstanceState?.getInt("tutorial_page", 0)?.coerceIn(0, steps.lastIndex) ?: 0
        buildUi()
        renderStep()
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), dp(24), dp(24), dp(20))
            setBackgroundColor(NexisDesign.backgroundColor)
        }
        root.setOnApplyWindowInsetsListener { view, insets ->
            view.setPadding(dp(24), dp(20) + insets.systemWindowInsetTop, dp(24), dp(18) + insets.systemWindowInsetBottom)
            insets
        }
        progress = NexisDesign.text(this, "", 12f, NexisDesign.mutedTextColor, true).apply { gravity = Gravity.CENTER }
        root.addView(progress, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42)))
        root.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(22), dp(28), dp(22), dp(28))
            background = NexisDesign.rounded(this@TutorialActivity, NexisDesign.surfaceColor, 26)
        }
        icon = ImageView(this).apply {
            imageTintList = android.content.res.ColorStateList.valueOf(NexisDesign.accentColor)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        card.addView(icon, LinearLayout.LayoutParams(dp(64), dp(64)).apply { bottomMargin = dp(26) })
        title = NexisDesign.text(this, "", 25f, NexisDesign.textColor, true).apply { gravity = Gravity.CENTER; includeFontPadding = false }
        card.addView(title, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        subtitle = NexisDesign.text(this, "", 15f, NexisDesign.textColor, true).apply { gravity = Gravity.CENTER; setPadding(0, dp(10), 0, dp(12)) }
        card.addView(subtitle, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        body = NexisDesign.text(this, "", 14f, NexisDesign.mutedTextColor).apply { gravity = Gravity.CENTER; setLineSpacing(dp(3).toFloat(), 1f) }
        card.addView(body, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))

        val controls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        back = NexisDesign.text(this, "Back", 14f, NexisDesign.mutedTextColor, true).apply {
            gravity = Gravity.CENTER; setPadding(dp(10), dp(13), dp(10), dp(13)); isClickable = true; isFocusable = true
            setOnClickListener { if (page > 0) { page--; renderStep() } }
        }
        controls.addView(back, LinearLayout.LayoutParams(0, dp(48), 1f))
        val skip = NexisDesign.text(this, "Skip", 14f, NexisDesign.mutedTextColor, true).apply {
            gravity = Gravity.CENTER; setPadding(dp(10), dp(13), dp(10), dp(13)); isClickable = true; isFocusable = true
            setOnClickListener { finishTutorial() }
        }
        controls.addView(skip, LinearLayout.LayoutParams(0, dp(48), 1f))
        next = NexisDesign.text(this, "Next", 14f, NexisDesign.textColor, true).apply {
            gravity = Gravity.CENTER; setPadding(dp(16), dp(13), dp(16), dp(13))
            background = NexisDesign.rounded(this@TutorialActivity, NexisDesign.buttonColor, 18)
            isClickable = true; isFocusable = true
            setOnClickListener { if (page < steps.lastIndex) { page++; renderStep() } else finishTutorial() }
        }
        controls.addView(next, LinearLayout.LayoutParams(0, dp(48), 1f))
        root.addView(controls, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)))
        setContentView(root)
    }

    private fun renderStep() {
        val step = steps[page]
        progress.text = "GETTING STARTED  •  ${page + 1} OF ${steps.size}"
        icon.setImageResource(step.icon)
        title.text = step.title
        subtitle.text = step.subtitle
        body.text = step.body
        back.alpha = if (page == 0) 0.35f else 1f
        back.isEnabled = page > 0
        next.text = if (page == steps.lastIndex) "Get started" else "Next"
    }

    private fun finishTutorial() {
        LauncherSettings(this).setTutorialCompleted(true)
        finish()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("tutorial_page", page)
        super.onSaveInstanceState(outState)
    }
}
