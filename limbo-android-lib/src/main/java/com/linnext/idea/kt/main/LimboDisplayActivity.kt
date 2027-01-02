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

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.util.Log
import android.view.Gravity
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.PixelCopy
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.view.ContextThemeWrapper
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.textview.MaterialTextView
import com.linnext.emu.lib.R
import com.linnext.idea.kt.dialog.M3Dialogs
import com.linnext.idea.kt.files.FileUtils
import com.linnext.idea.kt.help.Help
import com.linnext.idea.kt.jni.VMExecutor
import com.linnext.idea.kt.log.Logger
import com.linnext.idea.kt.screen.ScreenUtils
import com.linnext.idea.kt.machine.Machine
import com.linnext.idea.kt.machine.MachineAction
import com.linnext.idea.kt.machine.MachineController
import com.linnext.idea.kt.machine.MachineProperty
import com.linnext.idea.kt.qmp.QmpClient
import com.linnext.idea.kt.snackbar.SnackbarUtils
import java.util.Locale

/**
 * Full-screen QEMU display.
 *
 * The page is a [LimboNativeSurface]; QEMU renders into its Surface through the
 * "native" display backend.  The action menu is opened with an edge swipe:
 *
 *  - swipe from the left/right edge  -> vertical menu docked to that side
 *  - swipe from the top/bottom edge  -> horizontal menu docked to that side
 *
 * The trigger width can be changed in Settings ("Edge gestures").
 */
class LimboDisplayActivity : AppCompatActivity(),
    MachineController.OnMachineStatusChangeListener,
    MachineController.OnEventListener {

    companion object {
        const val TAG = "LimboDisplayActivity"
        private const val REQUEST_RECORD_AUDIO = 9200
        private const val TAG_REMOVABLE_MENU = "menu_removable_drive"

        @JvmField
        var isResizing = false

        @JvmField
        var pendingPause = false

        @JvmField
        var pendingStop = false

        private var pendingChecked = false
    }

    private lateinit var root: FrameLayout
    private lateinit var surface: LimboNativeSurface
    private var viewListener: ViewListener? = null
    private var quit = false
    private var vmThread: Thread? = null
    private var keyboardVisible = false
    private var vmStartPending = false
    /** PixelCopy for the last frame was requested for this instance. */
    private var lastFrameRequested = false
    private var menuOverlay: FrameLayout? = null
    private lateinit var imeEditText: EditText
    private lateinit var hardKeysBar: HorizontalScrollView

    private val modifierKeys = setOf(
        KeyEvent.KEYCODE_CTRL_LEFT,
        KeyEvent.KEYCODE_ALT_LEFT,
        KeyEvent.KEYCODE_SHIFT_LEFT,
        KeyEvent.KEYCODE_META_LEFT
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // M3 predictive-back close transition (display -> configuration).
        LimboActivityCommon.configureM3CloseTransition(this)
        // Back is handled through OnBackPressedDispatcher so it works for the
        // legacy key and the predictive back gesture alike.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (menuOverlay != null) {
                    hideMenu()
                } else {
                    // The VM keeps running in the foreground service; closing
                    // the display screen returns to the configuration page.
                    finish()
                }
            }
        })
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (LimboSettingsManager.getFullscreen(this)) {
            window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        }

        root = FrameLayout(this)
        surface = LimboNativeSurface(this)
        root.addView(
            surface,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        setContentView(root)
        setupKeyboard()
        surface.requestFocus()
        surface.onEdgeSwipe = { edge -> runOnUiThread { showEdgeMenu(edge) } }

        // Pace QEMU's display timer from the real panel refresh rate.
        try {
            val hz = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                display?.refreshRate ?: 60f
            } else {
                @Suppress("DEPRECATION")
                windowManager.defaultDisplay.refreshRate
            }
            VMExecutor.nativeSetDisplayRefreshRate(hz)
        } catch (e: Throwable) {
            // Native libs not loaded yet: the backend falls back to 60 Hz.
        }

        // Restore the per-machine input/orientation settings.
        Config.keyDelay = LimboSettingsManager.getKeyPressDelay(this)
        Config.mouseButtonDelay = LimboSettingsManager.getMouseButtonDelay(this)
        ScreenUtils.updateOrientation(this, -1)

        MachineController.getInstance().addOnStatusChangeListener(this)
        MachineController.getInstance().addOnEventListener(this)
        viewListener = LimboApplication.getViewListener()

        if (requestMicrophonePermissionIfNeeded()) {
            // Wait for the mic prompt (or a short timeout) so the capture voice
            // can open on the first try; playback does not depend on it.
            vmStartPending = true
            surface.postDelayed({ startVmIfPending() }, 3000)
        } else {
            startVmThread()
        }
        handlePendingActions()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        handlePendingActions()
    }

    override fun onResume() {
        super.onResume()
        if (MachineController.getInstance().isRunning()) {
            viewListener?.onAction(MachineAction.UPDATE_NOTIFICATION, getString(R.string.VMRunning))
        }
    }

    override fun onPause() {
        // Never leave a key pressed in the guest when the screen goes away.
        VMExecutor.releaseAllKeys()
        if (MachineController.getInstance().isRunning()) {
            viewListener?.onAction(
                MachineAction.UPDATE_NOTIFICATION,
                getString(R.string.VMSuspended)
            )
        }
        // Closing the display page: keep the last ANativeWindow frame so the
        // config page can show it in the hero and fly it back.
        if (isFinishing) {
            captureLastFrame()
        }
        super.onPause()
    }

    /**
     * Copies the current frame of the QEMU ANativeWindow surface into the
     * last-frame store.  PixelCopy is the only supported way to read a
     * SurfaceView surface without touching native code; it needs API 24, so on
     * older releases the previous snapshot (if any) is kept.
     *
     * Called from onPause() while the surface still exists.  The copy is
     * asynchronous; the config page is told synchronously (armReturn) that a
     * frame is on its way and waits a few frames for it before animating.
     */
    private fun captureLastFrame() {
        if (lastFrameRequested || Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
            return
        }
        val machineName = MachineController.getInstance().getMachine()?.name ?: return
        val width = surface.width
        val height = surface.height
        if (width <= 0 || height <= 0) {
            return
        }
        val bitmap = try {
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        } catch (t: Throwable) {
            Log.w(TAG, "Could not allocate last-frame bitmap", t)
            return
        }
        lastFrameRequested = true
        DisplayFrameStore.armReturn(machineName)
        Log.d(
            TAG,
            "captureLastFrame: ${width}x${height} landscape=" +
                    "${resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE}"
        )
        try {
            PixelCopy.request(
                surface,
                bitmap,
                { result ->
                    if (result == PixelCopy.SUCCESS) {
                        Log.d(TAG, "captureLastFrame: PixelCopy ok")
                        DisplayFrameStore.publish(machineName, bitmap)
                    } else {
                        Log.w(TAG, "PixelCopy for last frame failed: $result")
                    }
                },
                Handler(Looper.getMainLooper())
            )
        } catch (t: Throwable) {
            Log.w(TAG, "PixelCopy for last frame could not be requested", t)
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        // "View Log" -> "Copy To" is started from this screen while the VM is
        // running; without this the picker result was silently dropped.
        Logger.handleLogSaveResult(this, requestCode, data)
        if (requestCode == Config.OPEN_IMAGE_FILE_REQUEST_CODE ||
            requestCode == Config.OPEN_IMAGE_FILE_ASF_REQUEST_CODE
        ) {
            val file = if (requestCode == Config.OPEN_IMAGE_FILE_ASF_REQUEST_CODE) {
                FileUtils.getFileUriFromIntent(this, data, true)
            } else {
                FileUtils.getFilePathFromIntent(this, data)
            }
            if (!file.isNullOrBlank()) {
                changeCdrom(file)
            }
        }
    }

    override fun onDestroy() {
        quit = true
        VMExecutor.releaseAllKeys()
        hideMenu()
        MachineController.getInstance().removeOnStatusChangeListener(this)
        MachineController.getInstance().removeOnEventListener(this)
        viewListener = null
        super.onDestroy()
    }

    private fun startVmThread() {
        vmThread = Thread({
            viewListener?.onAction(MachineAction.START_VM, null)
        }, "limbo-vm").also { it.start() }
    }

    /** Pause/stop requested from the config screen before this activity started. */
    private fun handlePendingActions() {
        if (pendingChecked) {
            return
        }
        pendingChecked = true
        surface.postDelayed({
            val listener = viewListener ?: return@postDelayed
            if (pendingStop) {
                pendingStop = false
                LimboActivityCommon.promptStopVM(this, listener)
            } else if (pendingPause) {
                pendingPause = false
                LimboActivityCommon.promptPause(this, listener)
            }
        }, 1000)
    }

    override fun finish() {
        // Capture while the ANativeWindow surface is still definitely alive;
        // onPause() has a fallback for finish paths that don't come through
        // here.
        captureLastFrame()
        super.finish()
        LimboActivityCommon.applyPendingM3CloseTransition(this)
    }

    /**
     * The AC97/HDA capture voice needs RECORD_AUDIO.  Without it AAudio cannot
     * open the input stream (the playback side is unaffected).
     */
    private fun requestMicrophonePermissionIfNeeded(): Boolean {
        if (!Config.enableSound) {
            return false
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.RECORD_AUDIO),
                REQUEST_RECORD_AUDIO
            )
            return true
        }
        return false
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_RECORD_AUDIO) {
            startVmIfPending()
        }
    }

    private fun startVmIfPending() {
        if (vmStartPending) {
            vmStartPending = false
            startVmThread()
        }
    }

    // ---------------------------------------------------------------- menu

    private fun showEdgeMenu(edge: LimboNativeSurface.Edge) {
        if (menuOverlay != null) {
            hideMenu()
            return
        }
        val vertical = edge == LimboNativeSurface.Edge.LEFT ||
                edge == LimboNativeSurface.Edge.RIGHT

        val items = listOf(
            MenuEntry(R.drawable.ic_menu_keyboard, "Keyboard") { toggleKeyboard() },
            MenuEntry(R.drawable.ic_menu_mouse, "Mouse") { showMouseSettings() },
            MenuEntry(R.drawable.ic_menu_volume, getString(R.string.volume)) { showVolumeDialog() },
            MenuEntry(R.drawable.ic_menu_log, "View Log") { Logger.viewLimboLog(this) },
            MenuEntry(R.drawable.ic_menu_pause, getString(R.string.Pause)) { promptPause() },
            MenuEntry(R.drawable.ic_menu_reset, getString(R.string.ResetVM)) { promptReset() },
            MenuEntry(R.drawable.ic_menu_shutdown, getString(R.string.ShutdownVM)) {
                promptShutdown()
            }
        )

        val scrim = FrameLayout(this)
        scrim.setBackgroundColor(0x66000000)
        scrim.isClickable = true
        scrim.setOnClickListener { hideMenu() }

        val panel = LinearLayout(this)
        panel.orientation = if (vertical) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        val background = GradientDrawable()
        // Transparent purple glass: 5% opacity.
        background.setColor(0x0D9C27B0.toInt())
        background.cornerRadius = dp(16).toFloat()
        panel.background = background
        panel.setPadding(dp(8), dp(8), dp(8), dp(8))

        for (entry in items) {
            panel.addView(buildMenuButton(entry, vertical))
        }

        val params = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        when (edge) {
            LimboNativeSurface.Edge.LEFT -> {
                params.gravity = Gravity.START or Gravity.CENTER_VERTICAL
                params.marginStart = dp(12)
            }
            LimboNativeSurface.Edge.RIGHT -> {
                params.gravity = Gravity.END or Gravity.CENTER_VERTICAL
                params.marginEnd = dp(12)
            }
            LimboNativeSurface.Edge.TOP -> {
                params.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                params.topMargin = dp(12)
            }
            LimboNativeSurface.Edge.BOTTOM -> {
                params.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                params.bottomMargin = dp(12)
            }
        }
        scrim.addView(panel, params)

        // Offset the panel before it is attached.  Doing this from a post()
        // runnable lets the first frame draw at the final position and then
        // snap back to the offset, which looks like a left/right jolt.
        val slide = dp(80).toFloat()
        when (edge) {
            LimboNativeSurface.Edge.LEFT -> panel.translationX = -slide
            LimboNativeSurface.Edge.RIGHT -> panel.translationX = slide
            LimboNativeSurface.Edge.TOP -> panel.translationY = -slide
            LimboNativeSurface.Edge.BOTTOM -> panel.translationY = slide
        }
        panel.alpha = 0f

        root.addView(
            scrim,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        menuOverlay = scrim
        addRemovableDriveButtonIfAvailable(panel, vertical, scrim)

        panel.post {
            panel.animate()
                .translationX(0f)
                .translationY(0f)
                .alpha(1f)
                .setDuration(180)
                .setInterpolator(DecelerateInterpolator())
                .start()
        }
    }

    private class MenuEntry(
        val icon: Int,
        val label: String,
        val action: () -> Unit
    )

    /** One icon-only action button: 48dp touch target, 24dp Material icon. */
    private fun buildMenuButton(entry: MenuEntry, vertical: Boolean): View {
        val size = dp(48)
        val button = ImageView(this)
        button.setImageResource(entry.icon)
        button.contentDescription = entry.label
        button.scaleType = ImageView.ScaleType.CENTER_INSIDE
        button.setPadding(dp(12), dp(12), dp(12), dp(12))
        button.imageTintList = ColorStateList.valueOf(Color.WHITE)
        button.isClickable = true
        button.isFocusable = true

        val mask = GradientDrawable()
        mask.setColor(Color.WHITE)
        mask.cornerRadius = dp(12).toFloat()
        button.background = RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), null, mask)

        button.setOnClickListener {
            hideMenu()
            entry.action()
        }

        val lp = LinearLayout.LayoutParams(size, size)
        if (vertical) {
            lp.topMargin = dp(2)
            lp.bottomMargin = dp(2)
        } else {
            lp.marginStart = dp(2)
            lp.marginEnd = dp(2)
        }
        button.layoutParams = lp
        return button
    }

    private fun addRemovableDriveButtonIfAvailable(
        panel: LinearLayout,
        vertical: Boolean,
        overlay: FrameLayout
    ) {
        if (!LimboSettingsManager.getEnableQmp(this)) {
            return
        }
        Thread {
            if (!QmpClient.isServerAvailable()) {
                runOnUiThread {
                    if (menuOverlay === overlay && panel.parent != null) {
                        panel.postDelayed({
                            if (menuOverlay === overlay && panel.parent != null) {
                                addRemovableDriveButtonIfAvailable(panel, vertical, overlay)
                            }
                        }, 1500)
                    }
                }
                return@Thread
            }
            runOnUiThread {
                if (menuOverlay !== overlay || panel.parent == null ||
                    panel.findViewWithTag<View>(TAG_REMOVABLE_MENU) != null
                ) {
                    return@runOnUiThread
                }
                val entry = MenuEntry(
                    R.drawable.ic_menu_removable,
                    getString(R.string.RemovableDrive)
                ) { showRemovableDriveDialog() }
                val button = buildMenuButton(entry, vertical)
                button.tag = TAG_REMOVABLE_MENU
                panel.addView(button)
            }
        }.start()
    }

    private fun showRemovableDriveDialog() {
        val machine = MachineController.getInstance().getMachine()
        val path = machine?.cdImagePath
        val current = if (path.isNullOrBlank()) {
            getString(R.string.None)
        } else {
            FileUtils.getDisplayPath(path) ?: path
        }

        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(dp(24), dp(12), dp(24), dp(8))

        val themed = ContextThemeWrapper(this, R.style.Theme_Limbo_Dialog_M3)

        val label = MaterialTextView(themed)
        label.text = getString(R.string.CDROM)
        label.textSize = 16f

        val value = MaterialTextView(themed)
        value.text = current
        value.textSize = 14f
        value.maxLines = 2
        value.ellipsize = TextUtils.TruncateAt.MIDDLE
        value.setPadding(dp(16), 0, dp(16), 0)
        value.layoutParams = LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
        )

        val change = MaterialButton(themed)
        change.text = getString(R.string.Change)
        change.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )

        row.addView(label)
        row.addView(value)
        row.addView(change)

        val dialog = M3Dialogs.builder(this)
            .setTitle(R.string.RemovableDrive)
            .setView(row)
            .create()
        change.setOnClickListener {
            dialog.dismiss()
            LimboFileManager.browse(
                this, Machine.FileType.CDROM, Config.OPEN_IMAGE_FILE_REQUEST_CODE
            )
        }
        dialog.show()
    }

    private fun changeCdrom(path: String) {
        Thread {
            val changed = MachineController.getInstance().changeRemovableDevice(
                MachineProperty.CDROM, path
            )
            runOnUiThread {
                if (!isFinishing && !isDestroyed) {
                    SnackbarUtils.showShort(
                        this,
                        getString(
                            if (changed) R.string.CDROMChanged
                            else R.string.CDROMChangeFailed
                        )
                    )
                }
            }
        }.start()
    }

    private fun showVolumeDialog() {
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val stream = AudioManager.STREAM_MUSIC
        val max = audioManager.getStreamMaxVolume(stream).coerceAtLeast(1)
        val initial = audioManager.getStreamVolume(stream).coerceIn(0, max)

        val layout = LinearLayout(this)
        layout.orientation = LinearLayout.VERTICAL
        layout.setPadding(dp(24), dp(12), dp(24), dp(8))

        val label = MaterialTextView(this)
        label.text = "${getString(R.string.volume)}: $initial/$max"
        label.textSize = 16f

        val seek = SeekBar(this)
        seek.max = max
        seek.progress = initial
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                audioManager.setStreamVolume(stream, progress, 0)
                label.text = "${getString(R.string.volume)}: $progress/$max"
            }

            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        layout.addView(label)
        layout.addView(seek)

        M3Dialogs.builder(this)
            .setTitle(R.string.volume)
            .setView(layout)
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }

    private fun hideMenu() {
        val overlay = menuOverlay ?: return
        menuOverlay = null
        overlay.animate().alpha(0f).setDuration(120).withEndAction {
            root.removeView(overlay)
        }.start()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    /**
     * Soft keyboard text input plus a row of "hard keyboard" keys shown right
     * above the IME.  The row's offset is computed from the IME inset height.
     */
    private fun setupKeyboard() {
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)

        imeEditText = EditText(this)
        imeEditText.background = null
        imeEditText.alpha = 0f
        imeEditText.isSingleLine = true
        imeEditText.inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        // Landscape IMEs go fullscreen and would cover the hard-key row.
        imeEditText.imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI or
                EditorInfo.IME_FLAG_NO_FULLSCREEN or
                EditorInfo.IME_ACTION_NONE
        imeEditText.isCursorVisible = false
        imeEditText.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                if (count > 0 && s != null) {
                    forwardText(s.subSequence(start, start + count).toString())
                }
            }

            override fun afterTextChanged(s: Editable?) {
                if (s.isNullOrEmpty()) {
                    return
                }
                // Clear outside the IME callback.  Clearing the Editable from
                // inside afterTextChanged makes some IMEs (notably Chinese
                // ones in numeric mode) re-commit the composing text in a
                // loop, which shows up as "111111..." without any input.
                imeEditText.post { imeEditText.setText("") }
            }
        })
        root.addView(
            imeEditText,
            FrameLayout.LayoutParams(dp(1), dp(1), Gravity.BOTTOM or Gravity.START)
        )

        hardKeysBar = buildHardKeysBar()
        hardKeysBar.visibility = View.GONE
        root.addView(
            hardKeysBar,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            )
        )

        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
            keyboardVisible = ime > 0
            if (keyboardVisible) {
                hardKeysBar.visibility = View.VISIBLE
                hardKeysBar.translationY = -ime.toFloat()
            } else {
                hardKeysBar.visibility = View.GONE
                hardKeysBar.translationY = 0f
            }
            insets
        }
        ViewCompat.requestApplyInsets(root)
    }

    private fun buildHardKeysBar(): HorizontalScrollView {
        val scroll = HorizontalScrollView(this)
        scroll.setBackgroundColor(0xCC1F1F1F.toInt())
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL

        val keys = listOf(
            "Esc" to KeyEvent.KEYCODE_ESCAPE,
            "Tab" to KeyEvent.KEYCODE_TAB,
            "Ctrl" to KeyEvent.KEYCODE_CTRL_LEFT,
            "Alt" to KeyEvent.KEYCODE_ALT_LEFT,
            "Shift" to KeyEvent.KEYCODE_SHIFT_LEFT,
            "Win" to KeyEvent.KEYCODE_META_LEFT,
            "←" to KeyEvent.KEYCODE_DPAD_LEFT,
            "↑" to KeyEvent.KEYCODE_DPAD_UP,
            "↓" to KeyEvent.KEYCODE_DPAD_DOWN,
            "→" to KeyEvent.KEYCODE_DPAD_RIGHT,
            "Del" to KeyEvent.KEYCODE_FORWARD_DEL,
            "Enter" to KeyEvent.KEYCODE_ENTER,
            "Ins" to KeyEvent.KEYCODE_INSERT,
            "Home" to KeyEvent.KEYCODE_MOVE_HOME,
            "End" to KeyEvent.KEYCODE_MOVE_END,
            "PgUp" to KeyEvent.KEYCODE_PAGE_UP,
            "PgDn" to KeyEvent.KEYCODE_PAGE_DOWN,
            "F1" to KeyEvent.KEYCODE_F1,
            "F2" to KeyEvent.KEYCODE_F2,
            "F3" to KeyEvent.KEYCODE_F3,
            "F4" to KeyEvent.KEYCODE_F4,
            "F5" to KeyEvent.KEYCODE_F5,
            "F6" to KeyEvent.KEYCODE_F6,
            "F7" to KeyEvent.KEYCODE_F7,
            "F8" to KeyEvent.KEYCODE_F8,
            "F9" to KeyEvent.KEYCODE_F9,
            "F10" to KeyEvent.KEYCODE_F10,
            "F11" to KeyEvent.KEYCODE_F11,
            "F12" to KeyEvent.KEYCODE_F12
        )

        for ((label, code) in keys) {
            val key = TextView(this)
            key.text = label
            key.setTextColor(Color.WHITE)
            key.textSize = 14f
            key.gravity = Gravity.CENTER
            key.setPadding(dp(14), dp(10), dp(14), dp(10))
            key.isClickable = true
            val background = GradientDrawable()
            background.setColor(0xFF303030.toInt())
            background.cornerRadius = dp(6).toFloat()
            // Ripple so a tap is visibly acknowledged on the dark bar.
            key.background = RippleDrawable(
                ColorStateList.valueOf(0x66FFFFFF),
                background,
                null
            )
            val params = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            params.marginStart = dp(4)
            params.marginEnd = dp(4)
            params.topMargin = dp(4)
            params.bottomMargin = dp(4)
            key.layoutParams = params

            if (code in modifierKeys) {
                // Modifiers are held: down on touch, up on release.
                key.setOnTouchListener { v, event ->
                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            v.isPressed = true
                            VMExecutor.keyEvent(code, true)
                            true
                        }
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                            v.isPressed = false
                            VMExecutor.keyEvent(code, false)
                            true
                        }
                        else -> false
                    }
                }
            } else {
                key.setOnClickListener {
                    VMExecutor.keyEvent(code, true)
                    VMExecutor.keyEvent(code, false)
                }
            }
            row.addView(key)
        }

        scroll.addView(row)
        return scroll
    }

    private fun forwardText(text: String) {
        val keyCharacterMap = KeyCharacterMap.load(KeyCharacterMap.VIRTUAL_KEYBOARD)
        val events = keyCharacterMap.getEvents(text.toCharArray()) ?: return
        // KeyCharacterMap returns a DOWN and an UP event for every character.
        // Sending down+up for each of them doubles the text ("m" -> "mm");
        // honour the action instead (same as the old Java sendText()).
        for (event in events) {
            val shift = event.metaState and KeyEvent.META_SHIFT_ON != 0
            when (event.action) {
                KeyEvent.ACTION_DOWN -> {
                    if (shift) {
                        VMExecutor.keyEvent(KeyEvent.KEYCODE_SHIFT_LEFT, true)
                    }
                    VMExecutor.keyEvent(event.keyCode, true)
                }
                KeyEvent.ACTION_UP -> {
                    VMExecutor.keyEvent(event.keyCode, false)
                    if (shift) {
                        VMExecutor.keyEvent(KeyEvent.KEYCODE_SHIFT_LEFT, false)
                    }
                }
            }
        }
    }

    private fun toggleKeyboard() {
        val inputMethodManager =
            getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        if (keyboardVisible) {
            inputMethodManager.hideSoftInputFromWindow(imeEditText.windowToken, 0)
            imeEditText.clearFocus()
        } else {
            imeEditText.requestFocus()
            inputMethodManager.showSoftInput(imeEditText, InputMethodManager.SHOW_FORCED)
        }
    }

    private fun showMouseSettings() {
        val layout = LinearLayout(this)
        layout.orientation = LinearLayout.VERTICAL
        layout.setPadding(dp(24), dp(16), dp(24), dp(8))

        val label = TextView(this)
        label.text = String.format(Locale.US, "Sensitivity: %.1f", Config.mouseSensitivity)
        layout.addView(label)

        val seek = SeekBar(this)
        seek.max = 20
        seek.progress = ((Config.mouseSensitivity - 0.5f) * 10f).toInt().coerceIn(0, 20)
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                Config.mouseSensitivity = 0.5f + progress / 10f
                label.text = String.format(Locale.US, "Sensitivity: %.1f", Config.mouseSensitivity)
            }

            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })
        layout.addView(seek)

        M3Dialogs.builder(this)
            .setTitle("Mouse")
            .setView(layout)
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }

    private fun promptPause() {
        viewListener?.let { LimboActivityCommon.promptPause(this, it) }
    }

    private fun promptReset() {
        viewListener?.let { LimboActivityCommon.promptResetVM(this, it) }
    }

    private fun promptShutdown() {
        viewListener?.let { LimboActivityCommon.promptStopVM(this, it) }
    }

    // ---------------------------------------------------------------- input

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val keyCode = event.keyCode
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            return super.dispatchKeyEvent(event)
        }
        when (event.action) {
            KeyEvent.ACTION_DOWN -> VMExecutor.keyEvent(keyCode, true)
            KeyEvent.ACTION_UP -> VMExecutor.keyEvent(keyCode, false)
            else -> return super.dispatchKeyEvent(event)
        }
        return true
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        surface.refreshSurfaceView()
    }

    override fun onMachineStatusChanged(
        machine: Machine?,
        status: MachineController.MachineStatus?,
        o: Any?
    ) {
        when (status) {
            MachineController.MachineStatus.SaveFailed ->
                viewListener?.let {
                    LimboActivityCommon.promptPausedErrorVM(this, o as String?, it)
                }
            MachineController.MachineStatus.SaveCompleted ->
                viewListener?.let { LimboActivityCommon.promptPausedVM(this, it) }
            else -> {}
        }
    }

    override fun onEvent(machine: Machine?, event: MachineController.Event?, o: Any?) {
        when (event) {
            MachineController.Event.MachineResolutionChanged -> surface.refreshSurfaceView()
            MachineController.Event.MachineContinued -> surface.refreshSurfaceView()
            else -> {}
        }
    }

    fun notifyFieldChange(property: MachineProperty, value: Any?) {
        viewListener?.onFieldChange(property, value)
    }

    fun notifyAction(action: MachineAction, value: Any?) {
        viewListener?.onAction(action, value)
    }

    fun openLog() {
        Logger.viewLimboLog(this)
    }
}
