/*
Copyright (C) Max Kastanas 2012

 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 2 of the License, or
 * (at your option) any later version.

 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.

 * You should have received a copy of the GNU General Public License
 * along with this program; if not, write to the Free Software
 * Foundation, Inc., 59 Temple Place, Suite 330, Boston, MA  02111-1307  USA
 *
 */
package com.linnext.idea.kt.main

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.DialogInterface
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.os.Bundle
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.MenuItem
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.widget.CheckBox
import android.widget.ImageButton
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.ActionMenuView
import androidx.core.content.ContextCompat
import androidx.drawerlayout.widget.DrawerLayout
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.card.MaterialCardView
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.navigation.NavigationView
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.linnext.emu.lib.R
import com.linnext.idea.kt.dialog.M3Dialogs
import com.linnext.idea.kt.files.FileUtils
import com.linnext.idea.kt.help.Help
import com.linnext.idea.kt.install.Installer
import com.linnext.idea.kt.log.Logger
import com.linnext.idea.kt.machine.BIOSImporter
import com.linnext.idea.kt.machine.MachineController
import com.linnext.idea.kt.machine.MachineImporter
import com.linnext.idea.kt.machine.MachineOpenHelper
import com.linnext.idea.kt.snackbar.SnackbarUtils
import com.linnext.idea.kt.ui.M3PopupMenu
import com.linnext.idea.kt.ui.RadialScrimView
import java.io.IOException
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Machine list and entry point of the app. Each machine opens [LimboActivity]
 * (the configuration screen) with the machine name as an extra.
 */
open class HomeActivity : AppCompatActivity() {

    private lateinit var drawer: DrawerLayout
    private lateinit var navigationView: NavigationView
    private lateinit var machineList: RecyclerView
    private lateinit var emptyView: TextView
    private lateinit var adapter: MachineAdapter

    private lateinit var toolbar: MaterialToolbar
    private lateinit var homeFab: FloatingActionButton
    private lateinit var fabActions: ViewGroup
    private lateinit var fabSelect: FloatingActionButton
    private lateinit var fabNew: FloatingActionButton
    private lateinit var scrim: RadialScrimView
    private lateinit var menuDelete: MenuItem
    private lateinit var menuDone: MenuItem
    private var fabExpanded = false
    private var scrimAnimator: ValueAnimator? = null
    private var selectionMode = false
    private val selectedNames = LinkedHashSet<String>()
    private var fabDefaultTint: ColorStateList? = null

    // Config page -> list hero return flight.  The row whose hero is flying
    // back keeps its icon/name/status icon transparent until the overlay
    // copies land, so nothing is drawn twice and no half transparent copy is
    // left behind.
    private var heroReturnName: String? = null
    private var heroReturnAnimator: ValueAnimator? = null
    private var heroReturnOverlay: ViewGroup? = null
    private val heroReturnHiddenViews = ArrayList<View>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_home)
        LimboActivityCommon.ensureStorageAccess(this)
        LimboActivityCommon.ensureNotificationPermission(this)
        LimboActivityCommon.ensureBatteryOptimizationExemption(this)
        LimboApplication.setupEnv(this)

        drawer = findViewById(R.id.home_drawer)
        navigationView = findViewById(R.id.home_nav)
        machineList = findViewById(R.id.home_machine_list)
        emptyView = findViewById(R.id.home_empty)

        toolbar = findViewById(R.id.home_toolbar)
        toolbar.setNavigationOnClickListener { drawer.openDrawer(navigationView) }
        toolbar.inflateMenu(R.menu.home_selection_menu)
        menuDelete = toolbar.menu.findItem(R.id.action_delete)
        menuDone = toolbar.menu.findItem(R.id.action_done)
        menuDelete.isVisible = false
        menuDone.isVisible = false
        toolbar.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.action_delete -> {
                    deleteSelected()
                    true
                }
                R.id.action_done -> {
                    exitSelectionMode()
                    true
                }
                else -> false
            }
        }

        adapter = MachineAdapter()
        machineList.layoutManager = LinearLayoutManager(this)
        machineList.adapter = adapter

        navigationView.setNavigationItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_home_settings -> openSettings()
                R.id.nav_home_new_vm -> promptCreateMachine()
                R.id.nav_home_changelog -> LimboActivityCommon.showChangelog(this)
                R.id.nav_home_viewlog -> Logger.viewLimboLog(this)
                R.id.nav_home_bios -> showBiosOptions()
                R.id.nav_home_import -> {
                    if (MachineController.getInstance().isRunning()) {
                        SnackbarUtils.showShort(this, getString(R.string.VMRunning))
                    } else {
                        MachineImporter.promptImportMachines(this)
                    }
                }
                R.id.nav_home_license -> showLicense()
                R.id.nav_home_help -> Help.showHelp(this)
                R.id.nav_home_exit -> exitApp()
            }
            drawer.closeDrawers()
            true
        }

        homeFab = findViewById(R.id.home_fab)
        fabActions = findViewById(R.id.home_fab_actions)
        fabSelect = findViewById(R.id.home_fab_select)
        fabNew = findViewById(R.id.home_fab_new)
        scrim = findViewById(R.id.home_scrim)
        fabDefaultTint = homeFab.imageTintList
        applyFabOrientation()

        homeFab.setOnClickListener {
            if (selectionMode) {
                deleteSelected()
            } else {
                toggleFab()
            }
        }
        fabSelect.setOnClickListener {
            collapseFab()
            enterSelectionMode()
        }
        fabNew.setOnClickListener {
            collapseFab()
            promptCreateMachine()
        }
        scrim.setOnClickListener { collapseFab() }

        registerBackHandler()
    }

    override fun onResume() {
        super.onResume()
        // Coming back from the config page: replay its hero flying into the
        // row it was opened from instead of just showing the row elements.
        // The list is refreshed when that flight ends.
        val heroReturn = HeroTransfer.consume()
        if (heroReturn == null || !startHeroReturn(heroReturn)) {
            refreshMachines()
        }
    }

    override fun onPause() {
        // The flight lives entirely in this window; when the list is paused
        // (home pressed, another activity opened) drop it and restore the row.
        cancelHeroReturn()
        super.onPause()
    }

    override fun onDestroy() {
        cancelHeroReturn()
        HeroTransfer.clear()
        super.onDestroy()
    }

    /**
     * Vertical list navigation: D-pad up/down move the highlighted machine,
     * center/enter opens it. Handled before the RecyclerView so focus search
     * cannot scroll the list without updating the selection.
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val drawerOpen = this::drawer.isInitialized &&
                this::navigationView.isInitialized &&
                drawer.isDrawerOpen(navigationView)
        if (!selectionMode && !drawerOpen && event.action == KeyEvent.ACTION_DOWN) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_DOWN -> {
                    moveSelection(1)
                    return true
                }
                KeyEvent.KEYCODE_DPAD_UP -> {
                    moveSelection(-1)
                    return true
                }
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                    val name = adapter.currentSelection() ?: return false
                    if (adapter.positionOf(name) >= 0) {
                        openMachineFromRow(name)
                        return true
                    }
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun moveSelection(delta: Int) {
        val position = adapter.moveSelection(delta)
        if (position >= 0) {
            machineList.scrollToPosition(position)
        }
    }

    /**
     * The machine list is the launcher page: back first exits selection mode,
     * then closes the drawer, and only then leaves the app.  Registered via
     * OnBackPressedDispatcher so it also applies to the predictive back
     * gesture on API 33+.
     */
    private fun registerBackHandler() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (selectionMode) {
                    exitSelectionMode()
                    return
                }
                if (this@HomeActivity::drawer.isInitialized &&
                    drawer.isDrawerOpen(navigationView)
                ) {
                    drawer.closeDrawers()
                    return
                }
                // Root/launcher page: this is what actually leaves the app.
                finish()
            }
        })
    }

    // ---------------------------------------------------------------------
    // FAB expand/collapse (same pattern as the config page controls)
    // ---------------------------------------------------------------------

    private fun toggleFab() {
        setFabExpanded(!fabExpanded)
    }

    private fun collapseFab() {
        if (fabExpanded) {
            setFabExpanded(false)
        }
    }

    private fun setFabExpanded(expanded: Boolean) {
        if (!::fabActions.isInitialized || !::homeFab.isInitialized) {
            return
        }
        fabExpanded = expanded
        val density = resources.displayMetrics.density
        val offset = 24f * density

        if (expanded) {
            positionScrim()
            scrim.visibility = View.VISIBLE
            animateScrim(1f, 260)
            fabActions.visibility = View.VISIBLE
            for (i in 0 until fabActions.childCount) {
                val child = fabActions.getChildAt(i)
                child.alpha = 0f
                child.scaleX = 0.4f
                child.scaleY = 0.4f
                child.translationY = offset
                child.animate()
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .translationY(0f)
                    .setStartDelay((i * 40).toLong())
                    .setDuration(180)
                    .setInterpolator(DecelerateInterpolator())
                    .start()
            }
        } else {
            for (i in 0 until fabActions.childCount) {
                val child = fabActions.getChildAt(i)
                child.animate()
                    .alpha(0f)
                    .scaleX(0.4f)
                    .scaleY(0.4f)
                    .translationY(offset)
                    .setStartDelay(((fabActions.childCount - 1 - i) * 30).toLong())
                    .setDuration(150)
                    .start()
            }
            fabActions.postDelayed({
                if (!fabExpanded) {
                    fabActions.visibility = View.GONE
                }
            }, 320)
            animateScrim(0f, 180) {
                if (!fabExpanded) {
                    scrim.visibility = View.GONE
                }
            }
        }

        if (!selectionMode) {
            homeFab.animate()
                .rotation(if (expanded) 45f else 0f)
                .setDuration(200)
                .start()
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        applyFabOrientation()
    }

    /** Landscape is too short for a vertical stack of mini FABs. */
    private fun applyFabOrientation() {
        if (!::fabActions.isInitialized) {
            return
        }
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        (fabActions as LinearLayout).orientation =
            if (landscape) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        val gap = (12 * resources.displayMetrics.density).toInt()
        for (i in 0 until fabActions.childCount) {
            val child = fabActions.getChildAt(i)
            val params = child.layoutParams as LinearLayout.LayoutParams
            params.bottomMargin = if (landscape) 0 else gap
            params.marginEnd = if (landscape) gap else 0
            child.layoutParams = params
        }
    }

    private fun positionScrim() {
        val root = findViewById<View>(R.id.home_coordinator) ?: return
        val rootLocation = IntArray(2)
        val fabLocation = IntArray(2)
        root.getLocationInWindow(rootLocation)
        homeFab.getLocationInWindow(fabLocation)
        scrim.setCenter(
            fabLocation[0] - rootLocation[0] + homeFab.width / 2f,
            fabLocation[1] - rootLocation[1] + homeFab.height / 2f
        )
    }

    private fun animateScrim(target: Float, duration: Long, endAction: (() -> Unit)? = null) {
        scrimAnimator?.cancel()
        val start = scrim.revealProgress
        val animator = ValueAnimator.ofFloat(start, target)
        animator.duration = duration
        animator.interpolator =
            if (target > start) DecelerateInterpolator() else AccelerateInterpolator()
        animator.addUpdateListener { scrim.revealProgress = it.animatedValue as Float }
        animator.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                endAction?.invoke()
            }
        })
        animator.start()
        scrimAnimator = animator
    }

    // ---------------------------------------------------------------------
    // Multi-select mode
    // ---------------------------------------------------------------------

    private fun enterSelectionMode() {
        if (selectionMode) {
            return
        }
        collapseFab()
        selectionMode = true
        selectedNames.clear()

        drawer.setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_CLOSED)
        animateNavIconOut()
        menuDelete.isVisible = true
        menuDone.isVisible = true

        adapter.selectionMode = true
        adapter.selectedNames = selectedNames
        adapter.notifyDataSetChanged()

        homeFab.setImageResource(R.drawable.delete)
        homeFab.imageTintList =
            ColorStateList.valueOf(ContextCompat.getColor(this, R.color.m3_error))
        homeFab.contentDescription = getString(R.string.Delete)
        updateSelectionTitle()
        afterToolbarLayout { animateToolbarContentIn() }
    }

    private fun exitSelectionMode() {
        if (!selectionMode) {
            return
        }
        selectionMode = false
        selectedNames.clear()

        drawer.setDrawerLockMode(DrawerLayout.LOCK_MODE_UNLOCKED)
        animateNavIconIn()
        animateToolbarContentOut {
            menuDelete.isVisible = false
            menuDone.isVisible = false
            toolbar.title = getString(R.string.app_name)
            afterToolbarLayout { animateToolbarTitleInFromLeft() }
        }

        adapter.selectionMode = false
        adapter.selectedNames = emptySet()
        adapter.notifyDataSetChanged()

        homeFab.setImageResource(R.drawable.ic_add)
        homeFab.imageTintList = fabDefaultTint
        homeFab.contentDescription = getString(R.string.NewVirtualMachine)
        homeFab.rotation = 0f
    }

    private fun updateSelectionTitle() {
        toolbar.title = getString(R.string.selectedCount, selectedNames.size)
    }

    private fun toggleSelection(name: String) {
        if (!selectedNames.remove(name)) {
            selectedNames.add(name)
        }
        val position = adapter.positionOf(name)
        if (position >= 0) {
            adapter.notifyItemChanged(position)
        }
        updateSelectionTitle()
    }

    private fun deleteSelected() {
        if (selectedNames.isEmpty()) {
            SnackbarUtils.showShort(this, getString(R.string.SelectAMachineFirst))
            return
        }
        M3Dialogs.builder(this)
            .setTitle(R.string.Delete)
            .setMessage(R.string.deleteSelectedMachines)
            .setPositiveButton(android.R.string.yes) { _, _ ->
                val names = selectedNames.toList()
                Thread {
                    var deleted = 0
                    var skippedRunning = 0
                    for (name in names) {
                        if (isRunningMachine(name)) {
                            skippedRunning++
                            continue
                        }
                        val machine = MachineOpenHelper.getInstance()?.getMachine(name)
                            ?: continue
                        MachineController.getInstance().deleteMachine(machine)
                        if (MachineController.getInstance().getMachine()?.name == name) {
                            MachineController.getInstance().setMachine(null)
                        }
                        deleted++
                    }
                    runOnUiThread {
                        exitSelectionMode()
                        refreshMachines()
                        if (deleted == 0 && skippedRunning > 0) {
                            SnackbarUtils.showShort(this, getString(R.string.VMRunning))
                        } else {
                            SnackbarUtils.showShort(this, getString(R.string.MachineDeleted))
                        }
                    }
                }.start()
            }
            .setNegativeButton(android.R.string.no, null)
            .show()
    }

    private fun animateNavIconOut() {
        val nav = if (toolbar.childCount > 0) toolbar.getChildAt(0) else null
        if (nav is ImageButton && nav.width > 0) {
            nav.animate()
                .translationX(-nav.width.toFloat())
                .alpha(0f)
                .setDuration(180)
                .withEndAction { if (selectionMode) toolbar.navigationIcon = null }
                .start()
        } else {
            toolbar.navigationIcon = null
        }
    }

    private fun animateNavIconIn() {
        toolbar.navigationIcon = ContextCompat.getDrawable(this, R.drawable.ic_menu)
        afterToolbarLayout {
            val nav = if (toolbar.childCount > 0) toolbar.getChildAt(0) else null
            if (nav is ImageButton) {
                nav.translationX = -nav.width.toFloat()
                nav.alpha = 0f
                nav.animate().translationX(0f).alpha(1f).setDuration(180).start()
            }
        }
    }

    // ---------------------------------------------------------------------
    // Toolbar content animation (hamburger slides left, selection content
    // slides in from the right, and back)
    // ---------------------------------------------------------------------

    private fun afterToolbarLayout(action: () -> Unit) {
        val observer = toolbar.viewTreeObserver
        if (!observer.isAlive) {
            action()
            return
        }
        observer.addOnGlobalLayoutListener(object : ViewTreeObserver.OnGlobalLayoutListener {
            override fun onGlobalLayout() {
                toolbar.viewTreeObserver.removeOnGlobalLayoutListener(this)
                action()
            }
        })
    }

    private fun findToolbarActionMenu(): View? {
        for (i in 0 until toolbar.childCount) {
            val child = toolbar.getChildAt(i)
            if (child is ActionMenuView) {
                return child
            }
        }
        return null
    }

    private fun findToolbarTitle(): TextView? {
        val title = toolbar.title?.toString()
        var fallback: TextView? = null
        for (i in 0 until toolbar.childCount) {
            val child = toolbar.getChildAt(i)
            if (child is TextView && child !is android.widget.Button) {
                if (fallback == null) {
                    fallback = child
                }
                if (title != null && child.text?.toString() == title) {
                    return child
                }
            }
        }
        return fallback
    }

    private fun animateToolbarContentIn() {
        val density = resources.displayMetrics.density
        val views = listOfNotNull(findToolbarTitle(), findToolbarActionMenu())
        views.forEachIndexed { index, view ->
            view.translationX = 32f * density
            view.alpha = 0f
            view.animate()
                .translationX(0f)
                .alpha(1f)
                .setStartDelay((index * 40).toLong())
                .setDuration(220)
                .setInterpolator(DecelerateInterpolator())
                .start()
        }
    }

    private fun animateToolbarContentOut(onEnd: () -> Unit) {
        val density = resources.displayMetrics.density
        val views = listOfNotNull(findToolbarTitle(), findToolbarActionMenu())
        if (views.isEmpty()) {
            onEnd()
            return
        }
        var remaining = views.size
        for (view in views) {
            view.animate()
                .translationX(32f * density)
                .alpha(0f)
                .setDuration(150)
                .withEndAction {
                    remaining--
                    if (remaining == 0) {
                        onEnd()
                    }
                }
                .start()
        }
    }

    private fun animateToolbarTitleInFromLeft() {
        val density = resources.displayMetrics.density
        val title = findToolbarTitle() ?: return
        title.translationX = -24f * density
        title.alpha = 0f
        title.animate()
            .translationX(0f)
            .alpha(1f)
            .setDuration(200)
            .setInterpolator(DecelerateInterpolator())
            .start()
    }

    private fun refreshMachines() {
        Thread {
            val names = MachineController.getInstance().getStoredMachines()
            runOnUiThread {
                adapter.submit(names)
                emptyView.visibility = if (names.isEmpty()) View.VISIBLE else View.GONE
                machineList.visibility = if (names.isEmpty()) View.GONE else View.VISIBLE
                if (selectionMode) {
                    selectedNames.retainAll(names.toSet())
                    adapter.notifyDataSetChanged()
                    updateSelectionTitle()
                }
            }
        }.start()
    }

    private fun openSettings() {
        startActivity(Intent(this, LimboSettingsManager::class.java))
    }

    private fun showBiosOptions() {
        val options = arrayOf(
            getString(R.string.InstallRoms),
            getString(R.string.ImportBIOSFile)
        )
        M3Dialogs.builder(this)
            .setTitle(R.string.BIOSConfiguration)
            .setItems(options) { _, which ->
                if (which == 0) {
                    Installer.installFiles(this, true)
                } else {
                    BIOSImporter.promptImportBIOSFile(this)
                }
            }
            .show()
    }

    private fun showLicense() {
        try {
            LimboActivityCommon.promptLicense(
                this,
                Config.APP_NAME + " " + LimboApplication.getLimboVersionString() +
                        " " + "QEMU" + " " + LimboApplication.getQemuVersionString(),
                FileUtils.LoadFile(this, "LICENSE", false)
            )
        } catch (e: IOException) {
            e.printStackTrace()
        }
    }

    private fun exitApp() {
        if (MachineController.getInstance().isRunning()) {
            MachineController.getInstance().stopvm()
        }
        finishAffinity()
    }

    /**
     * Opens the config page. The on-screen rect of the tapped row's icon, name
     * and status icon is passed along so the config page can start its hero
     * exactly there and fly it to the top of the page (see setupHero() in
     * LimboActivity).  The same row is the target of the reverse flight that
     * HomeActivity.onResume() plays when the config page is closed.
     */
    private fun openMachine(
        name: String,
        iconView: View? = null,
        nameView: TextView? = null,
        statusView: View? = null
    ) {
        val configClass = Config.clientClass ?: return
        val current = MachineController.getInstance().getMachine()
        if (MachineController.getInstance().isRunning() && current?.name != name) {
            SnackbarUtils.showShort(this, getString(R.string.VMRunning))
            return
        }

        val intent = Intent(this, configClass)
            .putExtra(Config.EXTRA_MACHINE_NAME, name)

        if (iconView == null || nameView == null) {
            startActivity(intent)
            return
        }

        val iconRect = HeroTransfer.screenRect(iconView)
        val textRect = HeroTransfer.textScreenRect(nameView)
        if (iconRect == null || textRect == null) {
            startActivity(intent)
            return
        }

        intent.putExtra(Config.EXTRA_HERO_TRANSITION, true)
            .putExtra(Config.EXTRA_HERO_ICON_RECT, iconRect)
            .putExtra(Config.EXTRA_HERO_TEXT_RECT, textRect)
        val statusRect = statusView?.let { HeroTransfer.screenRect(it) }
        if (statusRect != null) {
            intent.putExtra(Config.EXTRA_HERO_STATUS_RECT, statusRect)
        }
        startActivity(intent)
    }

    /** Uses the visible row views so the hero entrance can start from the row. */
    private fun openMachineFromRow(name: String) {
        if (selectionMode) {
            return
        }
        val position = adapter.positionOf(name)
        val holder = if (position >= 0) {
            machineList.findViewHolderForAdapterPosition(position) as? MachineAdapter.Holder
        } else {
            null
        }
        if (holder != null) {
            openMachine(name, holder.icon, holder.name, holder.statusIcon)
        } else {
            openMachine(name)
        }
    }

    // ------------------------------------------------------------------
    // Config page -> list hero return flight
    // ------------------------------------------------------------------

    /**
     * Flies the config page's hero (icon card, machine name, status icon) back
     * into the row it was opened from.
     *
     * The config page cannot hand back a result (it just calls finish()), so
     * LimboActivity.finish() publishes the hero's current on-screen rects
     * through [HeroTransfer] and this method replays the flight as soon as the
     * list is resumed.  Three overlay copies are added to this window and moved
     * from the hero rects to the row rects; the row's own icon/name/status
     * icon stay transparent until the copies land exactly on them, so nothing
     * is drawn twice and the last frame is the row itself.
     *
     * @return true when the flight was started; the caller then refreshes the
     *         list when it ends instead of immediately.
     */
    private fun startHeroReturn(snapshot: HeroTransfer.Snapshot): Boolean {
        if (isFinishing || isDestroyed) {
            return false
        }
        val position = adapter.positionOf(snapshot.machineName)
        if (position < 0) {
            return false
        }
        val holder = machineList.findViewHolderForAdapterPosition(position)
            as? MachineAdapter.Holder ?: return false
        if (!holder.itemView.isAttachedToWindow) {
            return false
        }
        val content = findViewById<ViewGroup>(android.R.id.content) ?: return false
        val iconStart = snapshot.iconRect
        val nameStart = snapshot.nameRect
        val statusStart = snapshot.statusRect
        val iconTarget = HeroTransfer.screenRect(holder.icon) ?: return false
        val nameTarget = HeroTransfer.screenRect(holder.name) ?: return false
        val statusTarget = if (statusStart != null) {
            HeroTransfer.screenRect(holder.statusIcon) ?: return false
        } else {
            null
        }
        val origin = IntArray(2)
        content.getLocationOnScreen(origin)

        // The copies take their look from the row (the destination) so the
        // frame that lands is indistinguishable from the row underneath; only
        // the geometry starts at the hero's rect.
        val rowPlay = holder.icon.getChildAt(0) as? ImageView
        val rowPlaySize = (rowPlay?.width ?: 0).takeIf { it > 0 } ?: dp(VM_PLAY_ICON_SIZE_DP)
        val rowNameTextSize = holder.name.textSize
        val rowIconRadius = holder.icon.radius
        val playDrawable = rowPlay?.drawable?.constantState?.newDrawable(resources)

        val overlay = FrameLayout(this)
        overlay.isClickable = false
        overlay.isFocusable = false
        overlay.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        // Draw above the toolbar and the FAB for the whole flight (the overlay
        // itself has no background, so the elevation casts no shadow).
        overlay.elevation = dp(24).toFloat()

        val iconCard = MaterialCardView(this)
        iconCard.cardElevation = 0f
        iconCard.strokeWidth = 0
        iconCard.setCardBackgroundColor(holder.icon.cardBackgroundColor)
        iconCard.radius = snapshot.iconRadius
        val playView = ImageView(this)
        playView.setImageDrawable(playDrawable)
        playView.scaleType = ImageView.ScaleType.FIT_CENTER
        iconCard.addView(
            playView,
            FrameLayout.LayoutParams(snapshot.playIconSize, snapshot.playIconSize, Gravity.CENTER)
        )
        overlay.addView(iconCard, FrameLayout.LayoutParams(1, 1))

        val nameView = TextView(this)
        nameView.text = holder.name.text
        nameView.setTextColor(holder.name.currentTextColor)
        nameView.setTextSize(TypedValue.COMPLEX_UNIT_PX, snapshot.nameTextSize)
        nameView.typeface = holder.name.typeface
        nameView.letterSpacing = holder.name.letterSpacing
        nameView.includeFontPadding = holder.name.includeFontPadding
        nameView.gravity = Gravity.START or Gravity.CENTER_VERTICAL
        nameView.maxLines = 1
        nameView.ellipsize = TextUtils.TruncateAt.END
        overlay.addView(nameView, FrameLayout.LayoutParams(1, 1))

        var statusView: ImageView? = null
        if (statusStart != null) {
            val copy = ImageView(this)
            copy.setImageDrawable(
                holder.statusIcon.drawable?.constantState?.newDrawable(resources)
            )
            copy.imageTintList = holder.statusIcon.imageTintList
            copy.scaleType = ImageView.ScaleType.FIT_CENTER
            overlay.addView(copy, FrameLayout.LayoutParams(1, 1))
            statusView = copy
        }

        content.addView(
            overlay,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        heroReturnName = snapshot.machineName
        heroReturnOverlay = overlay
        heroReturnHiddenViews.clear()
        heroReturnHiddenViews.add(holder.icon)
        heroReturnHiddenViews.add(holder.name)
        if (statusView != null) {
            heroReturnHiddenViews.add(holder.statusIcon)
        }
        heroReturnHiddenViews.forEach { it.alpha = 0f }

        val nameTextSizeChanges = abs(snapshot.nameTextSize - rowNameTextSize) > 0.5f
        val statusCopy = statusView
        val animator = ValueAnimator.ofFloat(0f, 1f)
        animator.duration = HERO_RETURN_DURATION
        animator.interpolator = FastOutSlowInInterpolator()
        animator.addUpdateListener { animation ->
            val fraction = animation.animatedFraction
            applyFlightFrame(iconCard, iconStart, iconTarget, origin, fraction)
            applyFlightFrame(nameView, nameStart, nameTarget, origin, fraction)
            if (statusCopy != null && statusStart != null && statusTarget != null) {
                applyFlightFrame(statusCopy, statusStart, statusTarget, origin, fraction)
            }
            iconCard.radius =
                snapshot.iconRadius + (rowIconRadius - snapshot.iconRadius) * fraction
            val playSize = (snapshot.playIconSize +
                    (rowPlaySize - snapshot.playIconSize) * fraction)
                .roundToInt().coerceAtLeast(1)
            val playParams = playView.layoutParams as FrameLayout.LayoutParams
            if (playParams.width != playSize || playParams.height != playSize) {
                playParams.width = playSize
                playParams.height = playSize
                playView.layoutParams = playParams
            }
            if (nameTextSizeChanges) {
                nameView.setTextSize(
                    TypedValue.COMPLEX_UNIT_PX,
                    snapshot.nameTextSize +
                            (rowNameTextSize - snapshot.nameTextSize) * fraction
                )
            }
        }
        animator.addListener(object : AnimatorListenerAdapter() {
            private var canceled = false

            override fun onAnimationCancel(animation: Animator) {
                canceled = true
            }

            override fun onAnimationEnd(animation: Animator) {
                if (canceled) {
                    return
                }
                heroReturnAnimator = null
                landHeroReturn()
            }
        })
        heroReturnAnimator = animator
        animator.start()
        return true
    }

    /** Landing: reveal the row's own views, then drop the overlay copies. */
    private fun landHeroReturn() {
        heroReturnName = null
        heroReturnHiddenViews.forEach { it.alpha = 1f }
        heroReturnHiddenViews.clear()
        heroReturnOverlay?.let { overlay ->
            (overlay.parent as? ViewGroup)?.removeView(overlay)
        }
        heroReturnOverlay = null
        // The config page may have renamed/removed the machine while it was
        // open, so re-read the list now that the row is visible again.
        refreshMachines()
    }

    /** Drops a flight in progress (list paused/finished) and restores the row. */
    private fun cancelHeroReturn() {
        val animator = heroReturnAnimator
        heroReturnAnimator = null
        animator?.cancel()
        heroReturnName = null
        heroReturnHiddenViews.forEach { it.alpha = 1f }
        heroReturnHiddenViews.clear()
        heroReturnOverlay?.let { overlay ->
            (overlay.parent as? ViewGroup)?.removeView(overlay)
        }
        heroReturnOverlay = null
    }

    /**
     * Places an overlay view at the interpolated screen rect between [start]
     * and [end] (both `[x, y, width, height]` in screen coordinates),
     * converted into the coordinate space of [origin] (this window's content
     * view), which keeps the flight exact even when the window is inset by the
     * system bars.
     */
    private fun applyFlightFrame(
        view: View,
        start: IntArray,
        end: IntArray,
        origin: IntArray,
        fraction: Float
    ) {
        val params = view.layoutParams as FrameLayout.LayoutParams
        params.width = (start[2] + (end[2] - start[2]) * fraction).roundToInt().coerceAtLeast(1)
        params.height = (start[3] + (end[3] - start[3]) * fraction).roundToInt().coerceAtLeast(1)
        params.leftMargin = (start[0] + (end[0] - start[0]) * fraction).roundToInt() - origin[0]
        params.topMargin = (start[1] + (end[1] - start[1]) * fraction).roundToInt() - origin[1]
        view.layoutParams = params
    }

    private fun promptCreateMachine() {
        if (MachineController.getInstance().isRunning()) {
            SnackbarUtils.showShort(this, getString(R.string.VMRunning))
            return
        }
        val content = LayoutInflater.from(this).inflate(R.layout.dialog_machine_name, null)
        val inputLayout = content.findViewById<TextInputLayout>(R.id.machine_name_layout)
        val input = content.findViewById<TextInputEditText>(R.id.machine_name_input)
        inputLayout.hint = getString(R.string.VirtualMachineName)

        val dialog = M3Dialogs.builder(this)
            .setTitle(R.string.NewVirtualMachine)
            .setView(content)
            .setPositiveButton(android.R.string.ok, null)
            .setNegativeButton(android.R.string.cancel, null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                val name = input.text?.toString()?.trim().orEmpty()
                if (name.isEmpty()) {
                    inputLayout.error = getString(R.string.MachineNameCannotBeEmpty)
                    return@setOnClickListener
                }
                if (MachineController.getInstance().getStoredMachines().contains(name)) {
                    inputLayout.error = getString(R.string.VMNameExistsChooseAnother)
                    return@setOnClickListener
                }
                dialog.dismiss()
                if (MachineController.getInstance().createVM(name)) {
                    SnackbarUtils.showShort(
                        this,
                        getString(R.string.VirtualMachineCreated) + ": " + name
                    )
                    refreshMachines()
                }
            }
        }
        dialog.show()
    }

    private fun promptRenameMachine(oldName: String) {
        if (isRunningMachine(oldName)) {
            SnackbarUtils.showShort(this, getString(R.string.VMRunning))
            return
        }
        val content = LayoutInflater.from(this).inflate(R.layout.dialog_machine_name, null)
        val inputLayout = content.findViewById<TextInputLayout>(R.id.machine_name_layout)
        val input = content.findViewById<TextInputEditText>(R.id.machine_name_input)
        inputLayout.hint = getString(R.string.VirtualMachineName)
        input.setText(oldName)
        input.setSelection(oldName.length)

        val dialog = M3Dialogs.builder(this)
            .setTitle(R.string.RenameVirtualMachine)
            .setView(content)
            .setPositiveButton(android.R.string.ok, null)
            .setNegativeButton(android.R.string.cancel, null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                val name = input.text?.toString()?.trim().orEmpty()
                if (name.isEmpty()) {
                    inputLayout.error = getString(R.string.MachineNameCannotBeEmpty)
                    return@setOnClickListener
                }
                if (name == oldName) {
                    dialog.dismiss()
                    return@setOnClickListener
                }
                if (MachineController.getInstance().getStoredMachines().contains(name)) {
                    inputLayout.error = getString(R.string.VMNameExistsChooseAnother)
                    return@setOnClickListener
                }
                dialog.dismiss()
                Thread {
                    val renamed = MachineController.getInstance().renameMachine(oldName, name)
                    runOnUiThread {
                        if (renamed) {
                            SnackbarUtils.showShort(
                                this,
                                getString(R.string.VirtualMachineRenamed) + ": " + name
                            )
                            refreshMachines()
                        } else {
                            SnackbarUtils.showShort(
                                this,
                                getString(R.string.VMNameExistsChooseAnother)
                            )
                        }
                    }
                }.start()
            }
        }
        dialog.show()
    }

    private fun promptDeleteMachine(name: String) {
        if (isRunningMachine(name)) {
            SnackbarUtils.showShort(this, getString(R.string.VMRunning))
            return
        }
        M3Dialogs.builder(this)
            .setTitle(getString(R.string.DeleteVM) + ": " + name)
            .setMessage(R.string.deleteVMWarning)
            .setPositiveButton(android.R.string.yes) { _, _ ->
                Thread {
                    val machine = MachineOpenHelper.getInstance()?.getMachine(name)
                    if (machine != null) {
                        MachineController.getInstance().deleteMachine(machine)
                        if (MachineController.getInstance().getMachine()?.name == name) {
                            MachineController.getInstance().setMachine(null)
                        }
                    }
                    runOnUiThread {
                        SnackbarUtils.showShort(
                            this,
                            getString(R.string.MachineDeleted) + ": " + name
                        )
                        refreshMachines()
                    }
                }.start()
            }
            .setNegativeButton(android.R.string.no, null)
            .show()
    }

    private fun isRunningMachine(name: String): Boolean {
        val current = MachineController.getInstance().getMachine()
        return current?.name == name && MachineController.getInstance().isRunning()
    }

    private fun showMachineActions(anchor: View, name: String) {
        M3PopupMenu.show(
            this,
            anchor,
            listOf(getString(R.string.Rename), getString(R.string.Delete))
        ) { which ->
            if (which == 0) {
                promptRenameMachine(name)
            } else {
                promptDeleteMachine(name)
            }
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode == Config.OPEN_IMPORT_FILE_REQUEST_CODE ||
            requestCode == Config.OPEN_IMPORT_FILE_ASF_REQUEST_CODE
        ) {
            val file = if (requestCode == Config.OPEN_IMPORT_FILE_ASF_REQUEST_CODE) {
                FileUtils.getFileUriFromIntent(this, data, false)
            } else {
                FileUtils.getFilePathFromIntent(this, data)
            }
            if (file != null) {
                Thread {
                    MachineController.getInstance().importMachines(file)
                    runOnUiThread { refreshMachines() }
                }.start()
            }
        } else if (requestCode == Config.OPEN_IMPORT_BIOS_FILE_REQUEST_CODE ||
            requestCode == Config.OPEN_IMPORT_BIOS_FILE_ASF_REQUEST_CODE
        ) {
            val file = if (requestCode == Config.OPEN_IMPORT_BIOS_FILE_ASF_REQUEST_CODE) {
                FileUtils.getFileUriFromIntent(this, data, false)
            } else {
                FileUtils.getFilePathFromIntent(this, data)
            }
            if (file != null) {
                BIOSImporter.importBIOSFile(this, file)
            }
        } else if (requestCode == Config.OPEN_LOG_FILE_DIR_REQUEST_CODE ||
            requestCode == Config.OPEN_LOG_FILE_DIR_ASF_REQUEST_CODE
        ) {
            Logger.handleLogSaveResult(this, requestCode, data)
        }
    }

    private inner class MachineAdapter : RecyclerView.Adapter<MachineAdapter.Holder>() {

        private val names = ArrayList<String>()

        var selectionMode = false
        var selectedNames: Set<String> = emptySet()

        /** Name of the machine highlighted by the vertical up/down selection. */
        private var selectedName: String? = null

        fun submit(items: List<String>) {
            names.clear()
            names.addAll(items)
            if (selectedName == null || !names.contains(selectedName)) {
                selectedName = names.firstOrNull()
            }
            notifyDataSetChanged()
        }

        fun positionOf(name: String): Int = names.indexOf(name)

        fun currentSelection(): String? {
            if (names.isEmpty()) {
                return null
            }
            val current = selectedName
            if (current != null && names.contains(current)) {
                return current
            }
            val first = names[0]
            selectedName = first
            return first
        }

        fun select(name: String) {
            if (selectedName == name) {
                return
            }
            val previous = selectedName
            selectedName = name
            val oldPosition = names.indexOf(previous)
            if (oldPosition >= 0) {
                notifyItemChanged(oldPosition)
            }
            val newPosition = names.indexOf(name)
            if (newPosition >= 0) {
                notifyItemChanged(newPosition)
            }
        }

        /** Moves the highlight by [delta] and returns the new position. */
        fun moveSelection(delta: Int): Int {
            if (names.isEmpty()) {
                return -1
            }
            val current = currentSelection() ?: return -1
            val index = names.indexOf(current).coerceAtLeast(0)
            val next = (index + delta).coerceIn(0, names.size - 1)
            select(names[next])
            return next
        }

        private fun isHighlighted(name: String): Boolean =
            !selectionMode && currentSelection() == name

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_machine, parent, false)
            return Holder(view)
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val name = names[position]
            val selecting = selectionMode
            val highlighted = isHighlighted(name)
            holder.name.text = name
            holder.check.visibility = if (selecting) View.VISIBLE else View.GONE
            holder.check.isChecked = selectedNames.contains(name)
            holder.actions.visibility = if (selecting) View.GONE else View.VISIBLE
            holder.statusIcon.setImageResource(
                if (isRunningMachine(name)) R.drawable.on else R.drawable.off
            )
            // A hero is flying back into this row: keep its copies hidden until
            // the flight lands (see startHeroReturn()).
            val heroLanding = heroReturnName == name
            val targetAlpha = if (heroLanding) 0f else 1f
            holder.icon.alpha = targetAlpha
            holder.name.alpha = targetAlpha
            holder.statusIcon.alpha = targetAlpha
            applyHighlight(holder, highlighted)
            holder.row.setOnClickListener {
                if (selectionMode) {
                    toggleSelection(name)
                } else {
                    select(name)
                    openMachine(name, holder.icon, holder.name, holder.statusIcon)
                }
            }
            holder.row.setOnFocusChangeListener { _, hasFocus ->
                if (hasFocus && !selectionMode) {
                    select(name)
                }
            }
            holder.actions.setOnClickListener { showMachineActions(it, name) }
        }

        private fun applyHighlight(holder: Holder, highlighted: Boolean) {
            val context = holder.itemView.context
            holder.card.strokeWidth = dp(if (highlighted) 2 else 1)
            holder.card.strokeColor = ContextCompat.getColor(
                context,
                if (highlighted) R.color.m3_primary else R.color.m3_outline_variant
            )
            holder.card.setCardBackgroundColor(
                ContextCompat.getColor(
                    context,
                    if (highlighted) R.color.vm_item_selected_container else R.color.m3_surface
                )
            )
        }

        override fun getItemCount(): Int = names.size

        inner class Holder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            val card: MaterialCardView = itemView as MaterialCardView
            val row: View = itemView.findViewById(R.id.machine_row)
            val icon: MaterialCardView = itemView.findViewById(R.id.machine_icon)
            val name: TextView = itemView.findViewById(R.id.machine_name)
            val check: CheckBox = itemView.findViewById(R.id.machine_check)
            val actions: View = itemView.findViewById(R.id.machine_actions)
            val statusIcon: android.widget.ImageView =
                itemView.findViewById(R.id.machine_status_icon)
        }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density + 0.5f).toInt()

    private companion object {
        private const val TAG = "HomeActivity"

        /** Duration of the config -> list hero flight (same as the entrance). */
        private const val HERO_RETURN_DURATION = 280L

        /** Fallback for the row play icon size (dimen/vm_play_icon_size). */
        private const val VM_PLAY_ICON_SIZE_DP = 16
    }
}
