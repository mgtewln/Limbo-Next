/*
Copyright (C) Max Kastanas 2012

 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 2 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program; if not, write to the Free Software
 * Foundation, Inc., 59 Temple Place, Suite 330, Boston, MA  02111-1307  USA
 *
 */
package com.linnext.idea.kt.main

import android.app.Activity
import android.content.DialogInterface
import android.widget.ScrollView
import android.widget.TextView
import com.linnext.emu.lib.R
import com.linnext.idea.kt.dialog.DialogUtils
import com.linnext.idea.kt.dialog.M3Dialogs
import com.linnext.idea.kt.files.FileUtils
import com.linnext.idea.kt.help.Help
import com.linnext.idea.kt.install.Installer
import com.linnext.idea.kt.machine.Machine
import com.linnext.idea.kt.machine.MachineAction
import com.linnext.idea.kt.snackbar.SnackbarUtils
import java.io.IOException
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.content.Context
import android.os.Environment
import android.util.Log
import android.provider.Settings
import androidx.core.app.ActivityCompat
import java.util.ArrayList

object LimboActivityCommon {
    private const val TAG = "LimboActivityCommon"
    private var storageDialogShown = false

    /**
     * Android 11+ requires "All files access" (MANAGE_EXTERNAL_STORAGE) for the
     * disk images, BIOS files and logs Limbo keeps outside its sandbox.
     * On older releases the READ/WRITE_EXTERNAL_STORAGE runtime permission is
     * requested instead.
     */
    @JvmStatic
    fun ensureStorageAccess(activity: Activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (Environment.isExternalStorageManager() || storageDialogShown) {
                return
            }
            storageDialogShown = true
            M3Dialogs.builder(activity)
                .setTitle(R.string.StorageAccessTitle)
                .setMessage(R.string.StorageAccessMessage)
                .setPositiveButton(R.string.StorageAccessOpenSettings) { _, _ ->
                    openAllFilesSettings(activity)
                }
                .setNegativeButton(R.string.StorageAccessLater, null)
                .show()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
            activity.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                activity,
                arrayOf(
                    Manifest.permission.WRITE_EXTERNAL_STORAGE,
                    Manifest.permission.READ_EXTERNAL_STORAGE
                ),
                1001
            )
        }
    }

    /** Android 13+: needed to show the foreground-service notification. */
    @JvmStatic
    /**
     * Ask once for the battery-optimization exemption.  While the emulator is
     * in the foreground this mostly protects against Doze/app-standby caps;
     * the system dialog is only shown once (flag persisted in prefs).
     */
    fun ensureBatteryOptimizationExemption(activity: Activity) {
        try {
            val pm = activity.getSystemService(Context.POWER_SERVICE) as PowerManager
            if (pm.isIgnoringBatteryOptimizations(activity.packageName)) return
            val prefs = activity.getSharedPreferences("limbo_prefs", Context.MODE_PRIVATE)
            if (prefs.getBoolean("battery_exemption_asked", false)) return
            prefs.edit().putBoolean("battery_exemption_asked", true).apply()
            activity.startActivity(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + activity.packageName))
            )
        } catch (e: Exception) {
            Log.e(TAG, "Cannot request battery optimization exemption", e)
        }
    }

    fun ensureNotificationPermission(activity: Activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                activity,
                arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                1002
            )
        }
    }

    private fun openAllFilesSettings(activity: Activity) {
        try {
            activity.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:" + activity.packageName)
                )
            )
        } catch (e: Exception) {
            try {
                activity.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            } catch (e2: Exception) {
                Log.e(TAG, "Cannot open All files access settings", e2)
            }
        }
    }

    @JvmStatic
    fun promptStopVM(activity: Activity, viewListener: ViewListener) {
        activity.runOnUiThread {
            M3Dialogs.builder(activity).setTitle(R.string.ShutdownVM)
                .setMessage(R.string.ShutdownVMWarning)
                .setPositiveButton(activity.getString(android.R.string.ok)) { _, _ ->
                    viewListener.onAction(MachineAction.STOP_VM, null)
                }
                .setNegativeButton(activity.getString(android.R.string.cancel)) { _, _ ->
                }
                .show()
        }
    }

    @JvmStatic
    fun promptPausedErrorVM(activity: Activity, msg: String?, viewListener: ViewListener) {
        activity.runOnUiThread {
            val message = msg ?: activity.getString(R.string.CouldNotPauseVMViewLogFileDetails)
            M3Dialogs.builder(activity).setTitle(R.string.Error).setMessage(message)
                .setPositiveButton(activity.getString(android.R.string.ok)) { _, _ ->
                    val t = Thread {
                        viewListener.onAction(MachineAction.CONTINUE_VM, 0)
                    }
                    t.start()
                }.show()
        }
    }

    @JvmStatic
    fun promptPause(activity: Activity, viewListener: ViewListener) {
        if (!LimboSettingsManager.getEnableQmp(activity)) {
            SnackbarUtils.showShort(
                activity,
                activity.getString(R.string.EnableQMPForSavingVMState)
            )
            return
        }

        activity.runOnUiThread {
            val alertDialog = M3Dialogs.builder(activity).create()
            alertDialog.setTitle(activity.getString(R.string.PauseVM))
            val stateView = TextView(activity)
            stateView.setText(R.string.pauseVMWarning)
            stateView.setPadding(20, 20, 20, 20)
            alertDialog.setView(stateView)

            alertDialog.setButton(
                DialogInterface.BUTTON_POSITIVE, activity.getString(R.string.Pause)
            ) { _, _ ->
                viewListener.onAction(MachineAction.PAUSE_VM, null)
            }
            alertDialog.show()
        }
    }

    @JvmStatic
    fun promptResetVM(activity: Activity, viewListener: ViewListener) {
        activity.runOnUiThread {
            M3Dialogs.builder(activity).setTitle(R.string.ResetVM)
                .setMessage(R.string.ResetVMWarning)
                .setPositiveButton(activity.getString(android.R.string.yes)) { _, _ ->
                    viewListener.onAction(MachineAction.RESET_VM, null)
                }
                .setNegativeButton(activity.getString(android.R.string.no)) { _, _ ->
                }
                .show()
        }
    }

    @JvmStatic
    fun promptPausedVM(activity: Activity, viewListener: ViewListener) {
        activity.runOnUiThread {
            M3Dialogs.builder(activity).setCancelable(false).setTitle(R.string.Paused)
                .setMessage(R.string.VMPausedPressOkToExit)
                .setPositiveButton(R.string.Ok) { _, _ ->
                    viewListener.onAction(MachineAction.STOP_VM, null)
                }.show()
        }
    }

    @JvmStatic
    fun promptMachinesImported(activity: Activity, machines: ArrayList<Machine>) {
        activity.runOnUiThread {
            DialogUtils.UIAlert(
                activity, activity.getString(R.string.importMachines),
                activity.getString(R.string.machinesImported) +
                        ": " + machines.size + "\n" +
                        activity.getString(R.string.reassignDiskFilesInstructions),
                16, false,
                activity.getString(android.R.string.ok),
                DialogInterface.OnClickListener { _, _ -> },
                null, null, null, null
            )
        }
    }

    @JvmStatic
    fun promptLicense(activity: Activity, title: String?, body: String?) {
        activity.runOnUiThread {
            val alertDialog = M3Dialogs.builder(activity).create()
            alertDialog.setTitle(title)

            val textView = TextView(activity)
            textView.setText(body)
            textView.setTextSize(10f)
            textView.setPadding(20, 20, 20, 20)

            val scrollView = ScrollView(activity)
            scrollView.addView(textView)

            alertDialog.setView(scrollView)
            alertDialog.setButton(
                DialogInterface.BUTTON_POSITIVE,
                activity.getString(R.string.IAcknowledge)
            ) { _, _ ->
                if (LimboSettingsManager.isFirstLaunch(activity)) {
                    Installer.installFiles(activity, true)
                    Help.showHelp(activity)
                    showChangelog(activity)
                }
                LimboSettingsManager.setFirstLaunch(activity)
            }
            alertDialog.setOnCancelListener {
                if (LimboSettingsManager.isFirstLaunch(activity)) {
                    if (activity.parent != null) {
                        activity.parent.finish()
                    } else {
                        activity.finish()
                    }
                }
            }
            alertDialog.show()
        }
    }

    @JvmStatic
    fun tapNotSupported(activity: Activity, userid: String?) {
        activity.runOnUiThread {
            DialogUtils.UIAlert(
                activity, activity.getString(R.string.tapUserId) + ": " + userid,
                activity.getString(R.string.tapNotSupportInstructions)
            )
        }
    }

    @JvmStatic
    fun promptTap(activity: Activity, userid: String?) {
        val okListener = DialogInterface.OnClickListener { _, _ ->
        }

        activity.runOnUiThread {
            DialogUtils.UIAlert(
                activity,
                activity.getString(R.string.TapDeviceFound),
                activity.getString(R.string.tunDeviceWarning) + ": " + userid + "\n",
                16, false, activity.getString(android.R.string.ok), okListener,
                null, null, null, null
            )
        }
    }

    @JvmStatic
    fun onNetworkUser(activity: Activity) {
        val okListener = DialogInterface.OnClickListener { _, _ ->
        }

        activity.runOnUiThread {
            DialogUtils.UIAlert(
                activity,
                activity.getString(R.string.network),
                activity.getString(R.string.externalNetworkWarning),
                16, false, activity.getString(android.R.string.ok), okListener,
                null, null, null, null
            )
        }
    }

    @JvmStatic
    fun showChangelog(activity: Activity) {
        try {
            val alertDialog = M3Dialogs.builder(activity).create()
            alertDialog.setTitle(activity.getString(R.string.CHANGELOG))
            alertDialog.setCanceledOnTouchOutside(false)
            val textView = TextView(activity)
            textView.setPadding(20, 20, 20, 20)
            textView.setText(FileUtils.LoadFile(activity, "CHANGELOG", false))
            val view = ScrollView(activity)
            view.addView(textView)
            alertDialog.setView(view)
            alertDialog.setButton(
                DialogInterface.BUTTON_POSITIVE,
                activity.getString(android.R.string.ok),
                null as DialogInterface.OnClickListener?
            )
            alertDialog.show()
        } catch (e: IOException) {
            e.printStackTrace()
        }
    }

    // ------------------------------------------------------------------
    // Material 3 predictive-back window transitions
    // ------------------------------------------------------------------

    /**
     * Registers the Material 3 back animation for the CLOSE direction only:
     * the page being closed shrinks and fades out while the page underneath
     * grows back from 92% and fades in (see res/anim/m3_back_enter.xml and
     * m3_back_exit.xml).
     *
     * The OPEN direction is deliberately left untouched so entering an
     * activity (in particular a cold start of the launcher page) keeps the
     * normal platform animation and does not zoom.  Only available from
     * API 34; older releases use [applyPendingM3CloseTransition] from the
     * activity's finish() override.
     */
    @JvmStatic
    fun configureM3CloseTransition(activity: Activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            activity.overrideActivityTransition(
                Activity.OVERRIDE_TRANSITION_CLOSE,
                R.anim.m3_back_enter,
                R.anim.m3_back_exit
            )
        }
    }

    /**
     * API < 34 fallback for [configureM3CloseTransition].  Must be called right
     * after finish() (see the activities' finish() overrides).
     */
    @JvmStatic
    fun applyPendingM3CloseTransition(activity: Activity) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            @Suppress("DEPRECATION")
            activity.overridePendingTransition(R.anim.m3_back_enter, R.anim.m3_back_exit)
        }
    }

    /**
     * Registers a no-op CLOSE transition instead of [configureM3CloseTransition]
     * (res/anim/hero_return_instant.xml).
     *
     * Used by the config page when it is opened from a machine row: closing it
     * then plays the hero return flight in the list window (see
     * HomeActivity.startHeroReturn()), and the M3 close must not run at the
     * same time.  The M3 close animates the whole window, including the page
     * underneath (it scales back from 92%), which would scale the flying hero
     * and move the row the flight lands on.
     *
     * Called from onCreate() and repeated from finish() so the choice does not
     * depend on when the platform reads the override.  API < 34 finishes use
     * overridePendingTransition(0, 0) instead.
     */
    @JvmStatic
    fun configureInstantCloseTransition(activity: Activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            activity.overrideActivityTransition(
                Activity.OVERRIDE_TRANSITION_CLOSE,
                R.anim.hero_return_instant,
                R.anim.hero_return_instant
            )
        }
    }
}
