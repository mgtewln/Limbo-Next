package com.linnext.emu

import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.ImageButton
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.textview.MaterialTextView
import com.linnext.emu.lib.R
import com.linnext.idea.kt.files.FileUtils
import com.linnext.idea.kt.main.LimboSettingsManager

/**
 * First-run onboarding: welcome, license, auto-update, and changelog.
 * Shown once before the machine list; the completion flag lives in
 * LimboSettingsManager so later launches go straight to LimboEmuHomeActivity.
 */
class LimboEmuWelcomeActivity : AppCompatActivity() {

    private var currentPage = 0
    private val pageIds = intArrayOf(
        R.id.welcome_page_welcome,
        R.id.welcome_page_license,
        R.id.welcome_page_auto_update,
        R.id.welcome_page_changelog,
    )

    private lateinit var backButton: ImageButton
    private lateinit var nextButton: ImageButton
    private lateinit var licenseText: MaterialTextView
    private lateinit var changelogText: MaterialTextView
    private lateinit var autoUpdateSwitch: MaterialSwitch

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_welcome)

        val root = findViewById<View>(R.id.welcome_root)
        setupWindow(root)

        backButton = findViewById(R.id.welcome_back)
        nextButton = findViewById(R.id.welcome_next)
        licenseText = findViewById(R.id.welcome_license_text)
        changelogText = findViewById(R.id.welcome_changelog_text)
        autoUpdateSwitch = findViewById(R.id.welcome_auto_update)

        loadText(licenseText, "LICENSE")
        loadText(changelogText, "CHANGELOG")

        autoUpdateSwitch.isChecked = LimboSettingsManager.getAutoUpdate(this)
        autoUpdateSwitch.setOnCheckedChangeListener { _, checked ->
            LimboSettingsManager.setAutoUpdate(this, checked)
        }

        backButton.setOnClickListener {
            if (currentPage > 0) {
                showPage(currentPage - 1)
            }
        }
        nextButton.setOnClickListener {
            if (currentPage >= pageIds.lastIndex) {
                finishOnboarding()
            } else {
                showPage(currentPage + 1)
            }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (currentPage > 0) {
                    showPage(currentPage - 1)
                } else {
                    finish()
                }
            }
        })

        currentPage = savedInstanceState?.getInt(KEY_PAGE, 0) ?: 0
        showPage(currentPage, false)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_PAGE, currentPage)
    }

    private fun loadText(view: MaterialTextView, asset: String) {
        view.text = try {
            FileUtils.LoadFile(this, asset, false)
        } catch (e: Exception) {
            getString(R.string.welcome_load_error)
        }
    }

    private fun showPage(index: Int, animate: Boolean = true) {
        val target = index.coerceIn(0, pageIds.lastIndex)
        val oldPageIndex = currentPage
        val pages = pageIds.map { findViewById<View>(it) }
        val oldPage = pages.getOrNull(oldPageIndex)
        val newPage = pages[target]

        // Cancel a transition still in flight before starting another one.
        for (page in pages) {
            page.animate().cancel()
            page.translationX = 0f
            page.alpha = 1f
        }

        if (!animate || oldPageIndex == target || oldPage == null) {
            for (i in pageIds.indices) {
                pages[i].visibility = if (i == target) View.VISIBLE else View.GONE
            }
        } else {
            val forward = target > oldPageIndex
            val distance = resources.displayMetrics.density * 28f
            for (i in pageIds.indices) {
                if (i != oldPageIndex && i != target) {
                    pages[i].visibility = View.GONE
                }
            }
            oldPage.visibility = View.VISIBLE
            newPage.visibility = View.VISIBLE
            newPage.alpha = 0f
            newPage.translationX = if (forward) distance else -distance

            oldPage.animate()
                .alpha(0f)
                .translationX(if (forward) -distance else distance)
                .setDuration(180L)
                .withEndAction {
                    oldPage.visibility = View.GONE
                    oldPage.alpha = 1f
                    oldPage.translationX = 0f
                }
                .start()
            newPage.animate()
                .alpha(1f)
                .translationX(0f)
                .setDuration(220L)
                .start()
        }

        currentPage = target
        backButton.visibility = if (currentPage == 0) View.INVISIBLE else View.VISIBLE
        nextButton.contentDescription = getString(
            if (currentPage == pageIds.lastIndex) R.string.welcome_finish
            else R.string.welcome_next
        )
    }

    private fun finishOnboarding() {
        LimboSettingsManager.setAutoUpdate(this, autoUpdateSwitch.isChecked)
        LimboSettingsManager.setWelcomeCompleted(this)
        // The legacy first-launch popups are now handled by this flow.
        LimboSettingsManager.setFirstLaunch(this)
        startActivity(Intent(this, LimboEmuHomeActivity::class.java))
        finish()
    }

    @Suppress("DEPRECATION")
    private fun setupWindow(root: View) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            window.statusBarColor = ContextCompat.getColor(this, R.color.m3_primary)
            return
        }

        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                Color.TRANSPARENT
            } else {
                ContextCompat.getColor(this, R.color.m3_primary)
            }
        val isNight = (resources.configuration.uiMode and
                Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !isNight
            isAppearanceLightNavigationBars = !isNight
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            view.setPadding(0, bars.top, 0, bars.bottom)
            insets
        }
    }

    companion object {
        private const val KEY_PAGE = "welcome_page"
    }
}
