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

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Activity
import android.app.NotificationManager
import android.content.Context
import android.content.DialogInterface
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Point
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.StrictMode
import android.util.Log
import com.linnext.idea.kt.jni.VMExecutor
import android.view.Display
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageButton
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.widget.ImageView
import android.widget.LinearLayout
import com.linnext.idea.kt.ui.M3ExposedDropdown
import com.linnext.idea.kt.ui.RadialScrimView
import android.widget.TextView
import androidx.appcompat.app.ActionBar
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import androidx.transition.AutoTransition
import androidx.transition.TransitionManager
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.widget.NestedScrollView
import androidx.drawerlayout.widget.DrawerLayout
import com.linnext.emu.lib.R
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.navigation.NavigationView
import com.google.android.material.card.MaterialCardView
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.linnext.idea.kt.dialog.DialogUtils
import com.linnext.idea.kt.dialog.M3Dialogs
import com.linnext.idea.kt.files.FileInstaller
import com.linnext.idea.kt.files.FileUtils
import com.linnext.idea.kt.keyboard.KeyboardUtils
import com.linnext.idea.kt.log.Logger
import com.linnext.idea.kt.machine.ArchDefinitions
import com.linnext.idea.kt.machine.BIOSImporter
import com.linnext.idea.kt.machine.Machine
import com.linnext.idea.kt.machine.Machine.FileType
import com.linnext.idea.kt.machine.MachineAction
import com.linnext.idea.kt.machine.MachineController
import com.linnext.idea.kt.machine.MachineController.MachineStatus
import com.linnext.idea.kt.machine.MachineExporter
import com.linnext.idea.kt.machine.MachineFilePaths
import com.linnext.idea.kt.machine.MachineProperty
import com.linnext.idea.kt.snackbar.SnackbarUtils
import com.linnext.idea.kt.ui.SpinnerAdapter
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.ArrayList
import java.util.Hashtable
import java.util.Observable
import java.util.Observer
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

open class LimboActivity : AppCompatActivity(),
    MachineController.OnMachineStatusChangeListener,
    MachineController.OnEventListener, Observer {

    @JvmField
    var parent: View? = null

    private var machineLoaded = false
    private var machineName: String? = null
    private lateinit var configDrawer: DrawerLayout
    private lateinit var configNav: NavigationView
    private var browseFileType: FileType? = null
    /** Pending MediaStore write request for a read-only disk image. */
    private var pendingWriteDriveFileType: FileType? = null
    private var pendingWriteDrivePath: String? = null

    //Widgets
    private lateinit var mStatus: ImageView
    private lateinit var mDNS: EditText
    private lateinit var mHOSTFWD: EditText
    private lateinit var mAppend: EditText
    private lateinit var mExtraParams: EditText
    private lateinit var mCPU: M3ExposedDropdown
    private lateinit var mMachineType: M3ExposedDropdown
    private lateinit var mCPUNum: M3ExposedDropdown
    private lateinit var mKernel: M3ExposedDropdown
    private lateinit var mInitrd: M3ExposedDropdown

    // HDD
    private lateinit var mHDAOptions: ImageView
    private lateinit var mHDA: M3ExposedDropdown
    private lateinit var mHDBOptions: ImageView
    private lateinit var mHDB: M3ExposedDropdown
    private lateinit var mHDCOptions: ImageView
    private lateinit var mHDC: M3ExposedDropdown
    private lateinit var mHDDOptions: ImageView
    private lateinit var mHDD: M3ExposedDropdown
    private lateinit var mSharedFolder: M3ExposedDropdown

    //removable
    private lateinit var mCD: M3ExposedDropdown
    private lateinit var mFDA: M3ExposedDropdown
    private lateinit var mFDB: M3ExposedDropdown
    private lateinit var mSD: M3ExposedDropdown
    private lateinit var mCDenable: CheckBox
    private lateinit var mFDAenable: CheckBox
    private lateinit var mFDBenable: CheckBox
    private lateinit var mSDenable: CheckBox
    private lateinit var mCDOptions: ImageView

    // misc
    private lateinit var mRamSize: M3ExposedDropdown
    private lateinit var mBootDevices: M3ExposedDropdown
    private lateinit var mNetworkCard: M3ExposedDropdown
    private lateinit var mNetConfig: M3ExposedDropdown
    private lateinit var mVGAConfig: M3ExposedDropdown
    private lateinit var mFirmware: M3ExposedDropdown
    private lateinit var mSoundCard: M3ExposedDropdown
    private lateinit var mAccel: M3ExposedDropdown
    private lateinit var mThread: M3ExposedDropdown
    private lateinit var mTbCache: M3ExposedDropdown
    private lateinit var mArch: M3ExposedDropdown
    private lateinit var mThreadRow: View
    private lateinit var mTbCacheRow: View
    private lateinit var mBoardDetails: View

    private val accelValues = arrayOf("none", "tcg", "kvm")
    private val accelLabels = arrayOf("None", "TCG", "KVM")
    private val threadValues = arrayOf("single", "multi")
    private val threadLabels = arrayOf("Single", "Multi")
    private val tbCacheValues = intArrayOf(
        512, 1024, 1536, 2048, 2560, 3072, 3584, 4096, 4608, 5120, 5632, 6144
    )
    private val firmwareValues = arrayOf("SeaBIOS", "UEFI")
    private val firmwareLabels = arrayOf("SeaBIOS (default)", "UEFI (OVMF + CSMWrap)")
    private lateinit var mKeyboard: M3ExposedDropdown
    private lateinit var mMouse: M3ExposedDropdown

    // buttons
    private lateinit var mStart: ImageButton
    private lateinit var mPause: ImageButton
    private lateinit var mStop: ImageButton
    private lateinit var mRestart: ImageButton
    private lateinit var mControlFab: FloatingActionButton
    private lateinit var mControlActions: ViewGroup
    private lateinit var mControlScrim: RadialScrimView
    private var mScrimAnimator: ValueAnimator? = null
    private var mControlsExpanded = false

    // Play -> fullscreen -> fade hand-off played before the display activity
    // (ANativeWindow) is started.  See startVmPlayTransition().
    private var playTransition: PlayTransitionOverlay? = null
    /** The overlay rectangle has finished expanding to full screen. */
    private var playTransitionCovered = false
    /** The machine validation/directory preparation in onStartButton() is done. */
    private var playTransitionPreflightDone = false
    /** The native libraries needed by the display are loaded. */
    private var playTransitionLibsDone = false
    /** The display activity was already started from the fade. */
    private var playTransitionLaunching = false

    // Display -> config return: last VM frame flying back into the hero.
    private var frameReturnOverlay: FrameReturnOverlay? = null
    /** Set by onActivityResult when the display activity returned. */
    private var displayReturnPending = false
    private var displayReturnAttempts = 0
    /** Guards the delayed/waiting return animation against a paused page. */
    private var configResumed = false
    /** Content size the BottomSheet geometry was last computed for. */
    private var sheetLayoutWidth = 0
    private var sheetLayoutHeight = 0

    //sections
    private var mCPUSectionDetails: LinearLayout? = null
    private var mStorageSectionDetails: LinearLayout? = null
    private var mUserInterfaceSectionDetails: LinearLayout? = null
    private var mAdvancedSectionDetails: LinearLayout? = null
    private var mBootSectionDetails: LinearLayout? = null
    private var mGraphicsSectionDetails: LinearLayout? = null
    private var mRemovableStorageSectionDetails: LinearLayout? = null
    private var mNetworkSectionDetails: LinearLayout? = null
    private var mAudioSectionDetails: LinearLayout? = null
    private var mArchSectionDetails: LinearLayout? = null
    private var mAccelSectionDetails: LinearLayout? = null

    //summary
    private lateinit var mUISectionSummary: TextView
    private lateinit var mCPUSectionSummary: TextView
    private lateinit var mStorageSectionSummary: TextView
    private lateinit var mRemovableStorageSectionSummary: TextView
    private lateinit var mGraphicsSectionSummary: TextView
    private lateinit var mAudioSectionSummary: TextView
    private lateinit var mNetworkSectionSummary: TextView
    private lateinit var mBootSectionSummary: TextView
    private lateinit var mAdvancedSectionSummary: TextView
    private lateinit var mArchSectionSummary: TextView
    private lateinit var mAccelSectionSummary: TextView

    //layouts
    private lateinit var mScrollView: NestedScrollView
    private lateinit var mHeroContainer: View
    private lateinit var mHeroBody: View
    private lateinit var mHeroIcon: MaterialCardView
    private lateinit var mHeroName: TextView
    private lateinit var mHeroStatusIcon: ImageView
    /** Guards the config -> list hand-off so it is published at most once. */
    private var heroReturnPublished = false
    /** Set when the machine was deleted from this page: no row to fly back to. */
    private var skipHeroReturn = false
    private lateinit var mConfigSheet: View
    private lateinit var mSheetBehavior: BottomSheetBehavior<View>
    private var viewListener: ViewListener? = null

    fun changeStatus(status_changed: MachineStatus?) {
        runOnUiThread {
            if (MachineController.getInstance().isRunning() ||
                status_changed == MachineStatus.Running
            ) {
                mStatus.setImageResource(R.drawable.on)
                // The display activity is paused while the config activity is in the background.
                enableRemovableDiskValues(false)
                unlockRemovableDevices(false)
                enableNonRemovableDeviceOptions(false)
            } else if (status_changed == MachineStatus.Ready ||
                status_changed == MachineStatus.Stopped
            ) {
                mStatus.setImageResource(R.drawable.off)
                unlockRemovableDevices(true)
                enableRemovableDiskValues(true)
                enableNonRemovableDeviceOptions(true)
            } else if (status_changed == MachineStatus.Saving) {
                mStatus.setImageResource(R.drawable.on)
                unlockRemovableDevices(false)
                enableRemovableDiskValues(false)
                enableNonRemovableDeviceOptions(false)
            } else if (status_changed == MachineStatus.Paused) {
                mStatus.setImageResource(R.drawable.on)
                unlockRemovableDevices(false)
                enableRemovableDiskValues(false)
                enableNonRemovableDeviceOptions(false)
            }
        }
    }

    private fun onTap() {
        val userid = LimboApplication.getUserId(this)
        if (!File("/dev/net/tun").exists()) {
            LimboActivityCommon.tapNotSupported(this, userid)
            return
        }
        LimboActivityCommon.promptTap(this, userid)
    }

    fun setUserPressed(pressed: Boolean) {
        if (pressed) {
            setupMiscOptions()
            setupNonRemovableDiskListeners()
            enableRemovableDiskListeners()
        } else {
            disableListeners()
            disableRemovableDiskListeners()
        }
    }

    private fun disableRemovableDiskListeners() {
        disableRemovableDiskListener(mCDenable, mCD)
        disableRemovableDiskListener(mCDenable, mCD)
        disableRemovableDiskListener(mCDenable, mCD)
        disableRemovableDiskListener(mCDenable, mCD)
    }

    private fun disableRemovableDiskListener(enableDrive: CheckBox, spinner: M3ExposedDropdown) {
        enableDrive.setOnCheckedChangeListener(null)
        spinner.setOnItemSelectedListener(null)
    }

    private fun enableRemovableDiskListeners() {
        enableRemovableDiskListener(
            mCD, mCDenable, mCDOptions, MachineProperty.CDROM, FileType.CDROM
        )
        enableRemovableDiskListener(
            mFDA, mFDAenable, null, MachineProperty.FDA, FileType.FDA
        )
        enableRemovableDiskListener(
            mFDB, mFDBenable, null, MachineProperty.FDB, FileType.FDB
        )
        enableRemovableDiskListener(
            mSD, mSDenable, null, MachineProperty.SD, FileType.SD
        )
    }

    private fun enableRemovableDiskListener(
        spinner: M3ExposedDropdown,
        driveEnable: CheckBox,
        driveOptions: ImageView?,
        driveName: MachineProperty,
        fileType: FileType
    ) {
        setupSpinner(spinner) { position ->
            if (getMachine() == null) {
                return@setupSpinner
            }
            val value = getSpinnerValue(spinner, position)
            if (position == 1 && driveEnable.isChecked) {
                browseFileType = fileType
                LimboFileManager.browse(
                    this, browseFileType, Config.OPEN_IMAGE_FILE_REQUEST_CODE
                )
                spinner.setSelection(0)
            } else {
                notifyFieldChange(
                    MachineProperty.REMOVABLE_DRIVE,
                    arrayOf<Any?>(driveName, value)
                )
            }
        }
        driveEnable.setOnCheckedChangeListener { _, isChecked ->
            spinner.isEnabled = isChecked
            notifyFieldChange(
                MachineProperty.DRIVE_ENABLED,
                arrayOf<Any?>(driveName, isChecked)
            )
            triggerUpdateSpinner(spinner)
        }
        if (driveOptions != null) {
            driveOptions.setOnClickListener {
                if (driveEnable.isChecked) {
                    promptDriveInterface(driveName)
                }
            }
        }
    }

    private fun setupMiscOptions() {
        setupSpinner(mCPU) { position ->
            if (getMachine() == null) {
                return@setupSpinner
            }
            val cpu = getSpinnerValue(mCPU, position)
            notifyFieldChange(MachineProperty.CPU, cpu)
        }

        setupSpinner(mMachineType) { position ->
            if (getMachine() == null) {
                return@setupSpinner
            }
            val machineType = getSpinnerValue(mMachineType, position)
            notifyFieldChange(MachineProperty.MACHINETYPE, machineType)
        }

        setupSpinner(mCPUNum) { position ->
            if (getMachine() == null) {
                return@setupSpinner
            }
            val cpuNum = getSpinnerValue(mCPUNum, position)
            notifyFieldChange(MachineProperty.CPUNUM, if (cpuNum == "Auto") "0" else cpuNum)
        }

        setupSpinner(mRamSize) { position ->
            if (getMachine() == null) {
                return@setupSpinner
            }
            val ram = getSpinnerValue(mRamSize, position)
            notifyFieldChange(MachineProperty.MEMORY, ram)
        }

        setupSpinner(mAccel) { position ->
            if (getMachine() == null) {
                return@setupSpinner
            }
            val accel = accelValues[position]
            setThreadRowVisible(accel == "tcg", true)
            notifyFieldChange(MachineProperty.ACCEL, accel)
        }

        setupSpinner(mArch) { position ->
            val arch = Config.Arch.aarch64
            if (LimboSettingsManager.getGuestArch(this) != arch) {
                LimboSettingsManager.setGuestArch(this, arch)
                SnackbarUtils.showLong(this, getString(R.string.ArchRestartRequired))
            }
            updateArchSummary()
        }

        setupSpinner(mThread) { position ->
            if (getMachine() == null) {
                return@setupSpinner
            }
            notifyFieldChange(MachineProperty.THREAD, threadValues[position])
        }

        setupSpinner(mTbCache) { position ->
            if (getMachine() == null) {
                return@setupSpinner
            }
            notifyFieldChange(MachineProperty.TB_CACHE, tbCacheValues[position])
        }

        setupSpinner(mKernel) { position ->
            if (getMachine() == null) {
                return@setupSpinner
            }
            val kernel = getSpinnerValue(mKernel, position)
            if (position == 0) {
                notifyFieldChange(MachineProperty.KERNEL, null)
            } else if (position == 1) {
                browseFileType = FileType.KERNEL
                LimboFileManager.browse(
                    this, browseFileType, Config.OPEN_IMAGE_FILE_REQUEST_CODE
                )
                mKernel.setSelection(0)
            } else if (position > 1) {
                notifyFieldChange(MachineProperty.KERNEL, kernel)
            }
        }

        setupSpinner(mInitrd) { position ->
            if (getMachine() == null) {
                return@setupSpinner
            }
            val initrd = getSpinnerValue(mInitrd, position)
            if (position == 0) {
                notifyFieldChange(MachineProperty.INITRD, initrd)
            } else if (position == 1) {
                browseFileType = FileType.INITRD
                LimboFileManager.browse(
                    this, browseFileType, Config.OPEN_IMAGE_FILE_REQUEST_CODE
                )
                mInitrd.setSelection(0)
            } else if (position > 1) {
                notifyFieldChange(MachineProperty.INITRD, initrd)
            }
        }

        setupSpinner(mBootDevices) { position ->
            if (getMachine() == null) {
                return@setupSpinner
            }
            val bootDev = getSpinnerValue(mBootDevices, position)
            notifyFieldChange(MachineProperty.BOOT_CONFIG, bootDev)
        }

        setupSpinner(mFirmware) { position ->
            if (getMachine() == null) {
                return@setupSpinner
            }
            if (position < 0 || position >= firmwareValues.size) {
                return@setupSpinner
            }
            notifyFieldChange(MachineProperty.FIRMWARE, firmwareValues[position])
        }

        setupSpinner(mNetConfig) { position ->
            if (getMachine() == null) {
                return@setupSpinner
            }
            val netcfg = getSpinnerValue(mNetConfig, position)
            notifyFieldChange(MachineProperty.NETCONFIG, netcfg)
            if (position > 0 && getMachine()!!.paused == 0 &&
                MachineController.getInstance().getCurrStatus() != MachineStatus.Running
            ) {
                mNetworkCard.isEnabled = true
                mDNS.isEnabled = true
                mHOSTFWD.isEnabled = true
            } else {
                mNetworkCard.isEnabled = false
                mDNS.isEnabled = false
                mHOSTFWD.isEnabled = false
            }

            if (netcfg == "TAP") {
                onTap()
            } else if (netcfg == "User") {
                LimboActivityCommon.onNetworkUser(this)
            }
        }

        setupSpinner(mNetworkCard) { position ->
            if (getMachine() == null) {
                return@setupSpinner
            }
            if (position < 0 || position >= mNetworkCard.count) {
                mNetworkCard.setSelection(0)
                return@setupSpinner
            }
            val niccfg = getSpinnerValue(mNetworkCard, position)
            notifyFieldChange(MachineProperty.NICCONFIG, niccfg)
        }

        setupSpinner(mVGAConfig) { position ->
            if (getMachine() == null) {
                return@setupSpinner
            }
            val vgacfg = getSpinnerValue(mVGAConfig, position)
            notifyFieldChange(MachineProperty.VGA, vgacfg)
        }

        setupSpinner(mSoundCard) { position ->
            if (getMachine() == null) {
                return@setupSpinner
            }
            val sndcfg = getSpinnerValue(mSoundCard, position)
            notifyFieldChange(MachineProperty.SOUNDCARD, sndcfg)
        }

        mDNS.setOnFocusChangeListener { _, hasFocus ->
            if (getMachine() == null) {
                return@setOnFocusChangeListener
            }
            if (!hasFocus) {
                setDNSServer(mDNS.text.toString())
                LimboSettingsManager.setDNSServer(this, mDNS.text.toString())
            }
        }

        mHOSTFWD.setOnFocusChangeListener { _, hasFocus ->
            if (getMachine() == null) {
                return@setOnFocusChangeListener
            }
            if (!hasFocus) {
                notifyFieldChange(MachineProperty.HOSTFWD, mHOSTFWD.text.toString())
            }
        }

        mAppend.setOnFocusChangeListener { _, hasFocus ->
            if (getMachine() == null) {
                return@setOnFocusChangeListener
            }
            if (!hasFocus) {
                notifyFieldChange(MachineProperty.APPEND, mAppend.text.toString())
            }
        }

        mExtraParams.setOnFocusChangeListener { _, hasFocus ->
            if (getMachine() == null) {
                return@setOnFocusChangeListener
            }
            if (!hasFocus) {
                notifyFieldChange(
                    MachineProperty.EXTRA_PARAMS, mExtraParams.text.toString()
                )
            }
        }

        val resetClickListener = View.OnClickListener { view ->
            view.isFocusableInTouchMode = true
            view.isFocusable = true
        }

        mDNS.setOnClickListener(resetClickListener)
        mAppend.setOnClickListener(resetClickListener)
        mHOSTFWD.setOnClickListener(resetClickListener)
        mExtraParams.setOnClickListener(resetClickListener)
        setupSpinner(mKeyboard) { position ->
            if (getMachine() == null) {
                return@setupSpinner
            }
            val keyboardCfg = getSpinnerValue(mKeyboard, position)
            notifyFieldChange(MachineProperty.KEYBOARD, keyboardCfg)
        }

        setupSpinner(mMouse) { position ->
            val mouseCfg = getSpinnerValue(mMouse, position)
            notifyFieldChange(MachineProperty.MOUSE, mouseCfg)
        }
    }

    private fun setArchOptions() {
        if (!machineLoaded) {
            populateMachineType(getMachine()!!.machineType)
            populateCPUs(getMachine()!!.cpu)
            populateNetDevices(getMachine()!!.networkCard)
        }
    }


    private fun setupNonRemovableDiskListeners() {
        setupNonRemovableDiskListener(mHDA, mHDAOptions, MachineProperty.HDA, FileType.HDA)
        setupNonRemovableDiskListener(mHDB, mHDBOptions, MachineProperty.HDB, FileType.HDB)
        setupNonRemovableDiskListener(mHDC, mHDCOptions, MachineProperty.HDC, FileType.HDC)
        setupNonRemovableDiskListener(mHDD, mHDDOptions, MachineProperty.HDD, FileType.HDD)
        setupSharedFolderDisk()
    }

    private fun setupNonRemovableDiskListener(
        diskSpinner: M3ExposedDropdown,
        diskImage: ImageView,
        machineDriveName: MachineProperty,
        diskFileType: FileType
    ) {
        setupSpinner(diskSpinner) { position ->
            if (getMachine() == null) {
                return@setupSpinner
            }

            val hdName = getSpinnerValue(diskSpinner, position)
            if (position == 1) {
                promptImageName(this, diskFileType)
                diskSpinner.setSelection(0)
            } else if (position == 2) {
                browseFileType = diskFileType
                LimboFileManager.browse(
                    this, browseFileType, Config.OPEN_IMAGE_FILE_REQUEST_CODE
                )
                diskSpinner.setSelection(0)
            } else {
                notifyFieldChange(
                    MachineProperty.NON_REMOVABLE_DRIVE,
                    arrayOf<Any?>(machineDriveName, hdName)
                )
            }
        }

        diskImage.setOnClickListener {
            promptDriveInterface(machineDriveName)
        }
    }

    private fun promptDriveInterface(machineDriveName: MachineProperty) {
        if (getMachine() == null) {
            return
        }

        // NVMe only makes sense for hard disks, not for CD-ROM drives.
        val items = if (machineDriveName == MachineProperty.CDROM) {
            arrayOf("ide", "scsi")
        } else {
            arrayOf("ide", "scsi", "virtio-blk", "nvme")
        }
        val mBuilder = M3Dialogs.builder(this)
        mBuilder.setTitle("$machineDriveName " + getString(R.string.Interface))
        val driveInterface = getMachineInterface(machineDriveName, items)
        mBuilder.setSingleChoiceItems(
            items, driveInterface
        ) { dialog, i ->
            notifyFieldChange(
                MachineProperty.MEDIA_INTERFACE,
                arrayOf<Any?>(machineDriveName, items[i])
            )
            dialog.dismiss()
        }
        val alertDialog = mBuilder.create()
        alertDialog.show()
    }

    private fun getMachineInterface(
        machineDriveName: MachineProperty,
        items: Array<String>
    ): Int {
        var hdInterfaceStr: String? = null
        when (machineDriveName) {
            MachineProperty.HDA -> hdInterfaceStr = getMachine()!!.hdaInterface
            MachineProperty.HDB -> hdInterfaceStr = getMachine()!!.hdbInterface
            MachineProperty.HDC -> hdInterfaceStr = getMachine()!!.hdcInterface
            MachineProperty.HDD -> hdInterfaceStr = getMachine()!!.hddInterface
            MachineProperty.CDROM -> hdInterfaceStr = getMachine()!!.getCDInterface()
            else -> {
            }
        }
        // Machines saved before the rename store "virtio"; treat it as virtio-blk.
        if (hdInterfaceStr == "virtio") {
            hdInterfaceStr = "virtio-blk"
        }
        for (i in items.indices) {
            if (items[i] == hdInterfaceStr) {
                return i
            }
        }
        return 0
    }

    fun setupSharedFolderDisk() {
        setupSpinner(mSharedFolder) { position ->
            if (getMachine() == null) {
                return@setupSpinner
            }

            val shared_folder = getSpinnerValue(mSharedFolder, position)
            if (position == 0) {
                notifyFieldChange(MachineProperty.SHARED_FOLDER, shared_folder)
            } else if (position == 1) {
                browseFileType = FileType.SHARED_DIR
                LimboFileManager.browse(
                    this, browseFileType, Config.OPEN_SHARED_DIR_REQUEST_CODE
                )
                mSharedFolder.setSelection(0)
            } else if (position > 1) {
                notifyFieldChange(MachineProperty.SHARED_FOLDER, shared_folder)
            }
        }
    }

    @Synchronized
    protected fun setDNSServer(string: String) {
        val resolvConf = File(LimboApplication.getBasefileDir() + "/etc/resolv.conf")
        var fileStream: FileOutputStream? = null
        try {
            fileStream = FileOutputStream(resolvConf)
            val str = "nameserver $string\n\n"
            val data = str.toByteArray()
            fileStream.write(data)
        } catch (ex: Exception) {
            Log.e(TAG, "Could not write DNS to file: $ex")
        } finally {
            if (fileStream != null) {
                try {
                    fileStream.close()
                } catch (e: IOException) {
                    e.printStackTrace()
                }
            }
        }
    }

    private fun disableListeners() {
        mKeyboard.setOnItemSelectedListener(null)
        mMouse.setOnItemSelectedListener(null)
        mMachineType.setOnItemSelectedListener(null)
        mCPU.setOnItemSelectedListener(null)
        mCPUNum.setOnItemSelectedListener(null)
        mRamSize.setOnItemSelectedListener(null)
        mAccel.setOnItemSelectedListener(null)
        mArch.setOnItemSelectedListener(null)
        mThread.setOnItemSelectedListener(null)
        mTbCache.setOnItemSelectedListener(null)
        mHDA.setOnItemSelectedListener(null)
        mHDB.setOnItemSelectedListener(null)
        mHDC.setOnItemSelectedListener(null)
        mHDD.setOnItemSelectedListener(null)
        mSharedFolder.setOnItemSelectedListener(null)
        mBootDevices.setOnItemSelectedListener(null)
        mFirmware.setOnItemSelectedListener(null)
        mKernel.setOnItemSelectedListener(null)
        mInitrd.setOnItemSelectedListener(null)
        mAppend.setOnFocusChangeListener(null)
        mVGAConfig.setOnItemSelectedListener(null)
        mSoundCard.setOnItemSelectedListener(null)
        mNetConfig.setOnItemSelectedListener(null)
        mNetworkCard.setOnItemSelectedListener(null)
        mDNS.setOnFocusChangeListener(null)
        mHOSTFWD.setOnFocusChangeListener(null)
        mExtraParams.setOnFocusChangeListener(null)
    }

    public override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // M3 predictive-back close transition (config -> machine list).  When
        // the page was opened from a machine row it closes with the hero
        // return flight instead (see finish()), so the generic close is
        // replaced by a no-op one from the start.
        val heroOpenedFromRow = intent.getBooleanExtra(Config.EXTRA_HERO_TRANSITION, false) &&
                !intent.getStringExtra(Config.EXTRA_MACHINE_NAME).isNullOrEmpty()
        if (heroOpenedFromRow) {
            LimboActivityCommon.configureInstantCloseTransition(this)
        } else {
            LimboActivityCommon.configureM3CloseTransition(this)
        }
        registerM3BackHandler()
        LimboActivityCommon.ensureStorageAccess(this)
        machineName = intent.getStringExtra(Config.EXTRA_MACHINE_NAME)
        if (machineName == null) {
            finish()
            return
        }
        setupAppEnvironment()
        clearNotifications()
        setupStrictMode()
        setContentView(R.layout.limbo_main)
        setupHero(savedInstanceState)
        setupConfigSheet()
        setupConfigDrawer()
        setupWidgets()
        setupController()
        setupDiskMapping()
        createListeners()
        populateAttributesUI()
        setupToolbar()
        checkLog()
        checkAndLoadLibs()
        setupListeners()
        loadMachineFromIntent()
    }

    private fun setupConfigDrawer() {
        configDrawer = findViewById(R.id.config_drawer)
        configNav = findViewById(R.id.config_nav)
        configNav.setNavigationItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_config_settings -> showSettings()
                R.id.nav_config_delete -> promptDeleteMachine()
                R.id.nav_config_export -> MachineExporter.promptExport(this)
                R.id.nav_config_viewlog -> Logger.viewLimboLog(this)
            }
            configDrawer.closeDrawers()
            true
        }
    }

    /**
     * Config-page hero (horizontal rounded rectangle + VM name + status icon).
     *
     * The hero is the collapsing app-bar content (config_hero inside the
     * AppBarLayout): it scrolls away with the cards and comes back when the
     * user scrolls down, so the scroll layout is no longer translated by
     * hand.  The machine name is always filled in (plain launches have no
     * flight extras and still need a header).  When the list -> config flight
     * is requested, the icon, the name and the status icon start at the tapped
     * row's on-screen rect (passed by HomeActivity) and animate to their final
     * place.
     */
    private fun setupHero(savedInstanceState: Bundle?) {
        mHeroContainer = findViewById(R.id.config_hero)
        mHeroIcon = findViewById(R.id.config_hero_icon)
        mHeroName = findViewById(R.id.config_hero_name)
        mHeroBody = findViewById(R.id.config_hero_body)
        // The status icon lives in the capsule row; setupWidgets() binds the
        // same view to mStatus later on.
        mHeroStatusIcon = findViewById(R.id.statusVal)

        // Let the screenshot fill the hero card edge-to-edge (the card's
        // default corner-overlap padding would otherwise inset it) and show
        // the last VM frame when the machine has already run.
        mHeroIcon.setContentPadding(0, 0, 0, 0)
        mHeroIcon.setPreventCornerOverlap(false)
        loadLastFrameFromDisk()

        // The play key in the middle of the hero rectangle starts the VM with
        // the expand -> fade hand-off (see startVmPlayTransition()).
        findViewById<ImageView>(R.id.config_hero_play)?.setOnClickListener {
            if (playTransition != null) {
                return@setOnClickListener
            }
            // Ignore taps while the hero entrance/exit flight is transforming
            // the card; the overlay copy must start from the settled rect.
            if (mHeroIcon.scaleX != 1f || mHeroIcon.scaleY != 1f ||
                mHeroIcon.alpha != 1f
            ) {
                return@setOnClickListener
            }
            val startRect = HeroTransfer.screenRect(mHeroIcon) ?: return@setOnClickListener
            val playView = findViewById<ImageView>(R.id.config_hero_play)
            val playSize = if (playView.width > 0) {
                playView.width
            } else {
                resources.getDimensionPixelSize(R.dimen.vm_hero_play_icon_size)
            }
            if (::mControlFab.isInitialized) {
                collapseControls()
            }
            currentFocus?.clearFocus()
            startVmPlayTransition(startRect, mHeroIcon.radius, playSize)
        }

        // Plain launches have no hero extras; the header still shows the name.
        mHeroName.text = machineName

        val showHeroTransition = intent.getBooleanExtra(Config.EXTRA_HERO_TRANSITION, false) &&
                !machineName.isNullOrEmpty()
        if (!showHeroTransition) {
            return
        }

        if (savedInstanceState == null) {
            // Laid out but not drawn yet, so the config page is visible first.
            // Only the hero body is hidden: the toolbar is a fixed sibling
            // above config_hero and has to stay visible while the icon/name
            // fly in.
            mHeroBody.alpha = 0f
            mHeroIcon.alpha = 0f
            mHeroName.alpha = 0f
            mHeroStatusIcon.alpha = 0f
            window.decorView.postDelayed({ startHeroEntrance() }, HERO_START_DELAY)
        }
        // Rotation/recreation: no replay, the settled layout is already shown.
    }

    /** Runs after the config page has been laid out (and drawn once). */
    private fun startHeroEntrance() {
        if (isFinishing || isDestroyed || !::mHeroContainer.isInitialized ||
            !::mHeroBody.isInitialized
        ) {
            return
        }
        // Keep the hero body hidden until the start transforms are applied, so
        // the final position/size is never drawn for one frame before the
        // entrance starts.
        mHeroBody.post {
            if (isFinishing || isDestroyed) {
                return@post
            }
            val startRect = intent.getIntArrayExtra(Config.EXTRA_HERO_ICON_RECT)
            val textRect = intent.getIntArrayExtra(Config.EXTRA_HERO_TEXT_RECT)
            val statusRect = intent.getIntArrayExtra(Config.EXTRA_HERO_STATUS_RECT)

            val iconTarget = IntArray(2)
            val nameTarget = IntArray(2)
            val statusTarget = IntArray(2)
            mHeroIcon.getLocationOnScreen(iconTarget)
            mHeroName.getLocationOnScreen(nameTarget)
            mHeroStatusIcon.getLocationOnScreen(statusTarget)

            applyStartRect(
                mHeroIcon,
                startRect,
                iconTarget
            )
            applyStartRect(
                mHeroName,
                textRect,
                nameTarget
            )
            applyStartRect(
                mHeroStatusIcon,
                statusRect,
                statusTarget
            )

            // Reveal the body (card is still at its start rect, the capsule
            // row simply arrives with it) then fly icon + name + status icon
            // into place.
            mHeroBody.alpha = 1f

            val motion = FastOutSlowInInterpolator()
            mHeroIcon.animate()
                .scaleX(1f)
                .scaleY(1f)
                .translationX(0f)
                .translationY(0f)
                .alpha(1f)
                .setDuration(HERO_MOTION_DURATION)
                .setInterpolator(motion)
                .start()
            mHeroName.animate()
                .scaleX(1f)
                .scaleY(1f)
                .translationX(0f)
                .translationY(0f)
                .alpha(1f)
                .setDuration(HERO_MOTION_DURATION)
                .setInterpolator(motion)
                .start()
            mHeroStatusIcon.animate()
                .scaleX(1f)
                .scaleY(1f)
                .translationX(0f)
                .translationY(0f)
                .alpha(1f)
                .setDuration(HERO_MOTION_DURATION)
                .setInterpolator(motion)
                .start()
        }
    }

    /**
     * The config cards live in a draggable bottom sheet (BottomSheetBehavior).
     *
     * Collapsed it keeps only the drag handle (peek); expanded it takes about
     * half of the content height, but never rises above the hero. While the
     * sheet slides, the hero follows it by CONFIG_HERO_SHEET_SHIFT_DP (down
     * when collapsed, back up when expanded) so the two move as one surface
     * and never overlap. The toolbar keeps a higher elevation and is declared
     * last in limbo_main.xml, so it is always drawn on top.
     */
    private fun setupConfigSheet() {
        mConfigSheet = findViewById(R.id.config_sheet)
        mSheetBehavior = BottomSheetBehavior.from(mConfigSheet)
        mSheetBehavior.isHideable = false
        mSheetBehavior.isFitToContents = false

        // Z-order: FAB cluster above the sheet and the scrim, toolbar above
        // everything (the toolbar has 8dp in limbo_main.xml).  The <include>
        // tag does not apply android:elevation to control_cluster, so set it
        // here.
        findViewById<View>(R.id.control_cluster)?.elevation = dpToPx(5f)

        // The sheet starts collapsed (handle only); keep the hero in its
        // "collapsed" position until the sheet starts to expand.
        mHeroContainer.translationY = dpToPx(CONFIG_HERO_SHEET_SHIFT_DP)

        findViewById<View>(R.id.config_sheet_header).setOnClickListener {
            mSheetBehavior.state =
                if (mSheetBehavior.state == BottomSheetBehavior.STATE_EXPANDED ||
                    mSheetBehavior.state == BottomSheetBehavior.STATE_HALF_EXPANDED
                ) {
                    BottomSheetBehavior.STATE_COLLAPSED
                } else {
                    BottomSheetBehavior.STATE_EXPANDED
                }
        }

        mSheetBehavior.addBottomSheetCallback(object : BottomSheetBehavior.BottomSheetCallback() {
            override fun onStateChanged(bottomSheet: View, newState: Int) {
                if (!::mHeroContainer.isInitialized) {
                    return
                }
                // Snap the follow offset to the settled state as well, in case
                // the last onSlide event stops short of 0/1.
                when (newState) {
                    BottomSheetBehavior.STATE_EXPANDED ->
                        mHeroContainer.translationY = heroSheetOffset(1f)
                    BottomSheetBehavior.STATE_COLLAPSED ->
                        mHeroContainer.translationY = heroSheetOffset(0f)
                }
            }

            override fun onSlide(bottomSheet: View, slideOffset: Float) {
                if (!::mHeroContainer.isInitialized) {
                    return
                }
                // 0 = collapsed, 1 = expanded. Keep the hero centred in the
                // free area above the sheet at either end of the drag.
                mHeroContainer.translationY = heroSheetOffset(slideOffset)
            }
        })

        // The first layout has not happened yet: size the sheet once the
        // content height and the hero's real bottom edge are known.
        findViewById<View>(R.id.config_content).post { layoutConfigSheet() }
    }

    /**
     * Sizes the bottom sheet to ~half of the config content and caps its
     * expanded top just below the hero, so sheet and hero can never overlap.
     */
    /**
     * Hero translation for a given sheet fraction (0 = collapsed, 1 = expanded):
     * keeps the hero vertically centred in the free area above the sheet.
     */
    private fun heroSheetOffset(slideOffset: Float): Float {
        if (!::mHeroContainer.isInitialized || !::mConfigSheet.isInitialized ||
            !::mSheetBehavior.isInitialized
        ) {
            return 0f
        }
        val content = findViewById<View>(R.id.config_content) ?: return 0f
        val contentH = content.height
        val heroH = mHeroContainer.height
        if (contentH <= 0 || heroH <= 0) {
            return 0f
        }
        val toolbarH = mHeroContainer.top.toFloat()
        val sheetTopCollapsed = (contentH - mSheetBehavior.peekHeight).toFloat()
        val sheetExpandedTop = if (mSheetBehavior.expandedOffset > 0) {
            mSheetBehavior.expandedOffset.toFloat()
        } else {
            (contentH - mConfigSheet.height).toFloat()
        }
        val f = slideOffset.coerceIn(0f, 1f)
        val rawSheetTop = sheetTopCollapsed + (sheetExpandedTop - sheetTopCollapsed) * f
        // After a rotation the sheet height/offset may still belong to the old
        // orientation, producing a top above the hero or below the content.
        // Keep the sheet inside [hero bottom, content bottom] so the hero can
        // never be translated away from the visible page.
        val maxTop = contentH.toFloat()
        val minTop = (toolbarH + heroH).coerceAtMost(maxTop)
        val sheetTop = rawSheetTop.coerceIn(minTop, maxTop)
        if (abs(sheetTop - rawSheetTop) > 1f) {
            Log.w(
                TAG,
                "heroSheetOffset: clamped sheetTop $rawSheetTop -> $sheetTop " +
                        "(content=$contentH hero=$heroH toolbar=$toolbarH " +
                        "expandedOffset=${mSheetBehavior.expandedOffset})"
            )
        }
        val targetCenter = (toolbarH + sheetTop) / 2f
        val baseCenter = toolbarH + heroH / 2f
        return targetCenter - baseCenter
    }

    private fun layoutConfigSheet() {
        if (isFinishing || isDestroyed) {
            return
        }
        if (!::mSheetBehavior.isInitialized || !::mHeroContainer.isInitialized) {
            return
        }
        val content = findViewById<View>(R.id.config_content) ?: return
        val contentHeight = content.height
        if (contentHeight <= 0 || mHeroContainer.height <= 0) {
            content.post { layoutConfigSheet() }
            return
        }
        val halfTop = (contentHeight * CONFIG_SHEET_HEIGHT_FRACTION).toInt()
        val heroGap = dpToPx(CONFIG_SHEET_HERO_GAP_DP)
        val sheetTop = maxOf(halfTop, (mHeroContainer.bottom + heroGap).toInt())
        val sheetHeight = contentHeight - sheetTop
        if (sheetHeight <= 0) {
            return
        }
        sheetLayoutWidth = content.width
        sheetLayoutHeight = content.height
        Log.d(
            TAG,
            "layoutConfigSheet content=$contentHeight hero=${mHeroContainer.height} " +
                    "toolbar=${mHeroContainer.top} sheetTop=$sheetTop sheetHeight=$sheetHeight " +
                    "landscape=${resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE}"
        )
        mSheetBehavior.expandedOffset = sheetTop
        // Put the half-expanded state on the same offset as expanded; a
        // distinct half state could leave the sheet floating above the bottom.
        mSheetBehavior.halfExpandedRatio =
            (sheetHeight.toFloat() / contentHeight.toFloat()).coerceIn(0.05f, 0.95f)
        if (mConfigSheet.layoutParams.height != sheetHeight) {
            mConfigSheet.layoutParams.height = sheetHeight
            mConfigSheet.requestLayout()
            // Let the new height be laid out before expanding, otherwise the
            // layout pass would snap the sheet to its expanded offset.
            mConfigSheet.postOnAnimation {
                if (!isFinishing && !isDestroyed &&
                    mSheetBehavior.state != BottomSheetBehavior.STATE_EXPANDED
                ) {
                    mSheetBehavior.state = BottomSheetBehavior.STATE_EXPANDED
                }
            }
        } else if (mSheetBehavior.state != BottomSheetBehavior.STATE_EXPANDED) {
            mSheetBehavior.state = BottomSheetBehavior.STATE_EXPANDED
        } else {
            mHeroContainer.translationY = 0f
        }
    }

    private fun dpToPx(value: Float): Float = value * resources.displayMetrics.density

    /**
     * Puts [view] at the screen rect [rect] (x, y, width, height) before the
     * arrival animation: uniform-position + non-uniform scale around its centre.
     */
    private fun applyStartRect(view: View, rect: IntArray?, target: IntArray) {
        val targetWidth = view.width.toFloat()
        val targetHeight = view.height.toFloat()
        if (rect == null || rect.size != 4 || targetWidth <= 0f || targetHeight <= 0f ||
            rect[2] <= 0 || rect[3] <= 0
        ) {
            view.alpha = 0f
            view.scaleX = 0.9f
            view.scaleY = 0.9f
            return
        }
        view.pivotX = targetWidth / 2f
        view.pivotY = targetHeight / 2f
        view.scaleX = rect[2] / targetWidth
        view.scaleY = rect[3] / targetHeight
        view.translationX = (rect[0] + rect[2] / 2f) - (target[0] + targetWidth / 2f)
        view.translationY = (rect[1] + rect[3] / 2f) - (target[1] + targetHeight / 2f)
        view.alpha = 0.9f
    }

    private fun loadMachineFromIntent() {
        val name = machineName ?: return
        Handler(Looper.getMainLooper()).postDelayed({
            if (isFinishing) {
                return@postDelayed
            }
            if (MachineController.getInstance().getMachine()?.name == name) {
                // Keep the existing Machine instance (e.g. a running VM).
                loadMachine()
            } else {
                notifyAction(MachineAction.LOAD_VM, name)
            }
        }, 1000)
    }

    private fun setupAppEnvironment() {
        LimboApplication.setupEnv(this)
    }

    private fun setupController() {
        setViewListener(LimboApplication.getViewListener())
    }

    fun setViewListener(viewListener: ViewListener?) {
        this.viewListener = viewListener
    }

    private fun setupListeners() {
        MachineController.getInstance().addOnStatusChangeListener(this)
        MachineController.getInstance().addOnEventListener(this)
    }

    private fun checkAndLoadLibs() {
        if (Config.loadNativeLibsEarly) {
            if (Config.loadNativeLibsMainThread) {
                setupNativeLibs()
            } else {
                setupNativeLibsAsync()
            }
        }
    }

    private fun clearNotifications() {
        val notificationManager = applicationContext
            .getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.cancelAll()
    }

    private fun setupDiskMapping() {
        diskMapping.clear()
        addDiskMapping(FileType.HDA, mHDA, null, MachineProperty.HDA)
        addDiskMapping(FileType.HDB, mHDB, null, MachineProperty.HDB)
        addDiskMapping(FileType.HDC, mHDC, null, MachineProperty.HDC)
        addDiskMapping(FileType.HDD, mHDD, null, MachineProperty.HDD)
        addDiskMapping(FileType.SHARED_DIR, mSharedFolder, null, MachineProperty.SHARED_FOLDER)

        addDiskMapping(FileType.CDROM, mCD, mCDenable, MachineProperty.CDROM)
        addDiskMapping(FileType.FDA, mFDA, mFDAenable, MachineProperty.FDA)
        addDiskMapping(FileType.FDB, mFDB, mFDBenable, MachineProperty.FDB)
        addDiskMapping(FileType.SD, mSD, mSDenable, MachineProperty.SD)

        addDiskMapping(FileType.KERNEL, mKernel, null, MachineProperty.KERNEL)
        addDiskMapping(FileType.INITRD, mInitrd, null, MachineProperty.INITRD)
    }

    private fun addDiskMapping(
        fileType: FileType,
        spinner: M3ExposedDropdown,
        enableCheckBox: CheckBox?,
        dbColName: MachineProperty
    ) {
        spinner.tag = fileType
        // Drive values are content:// URIs; show a readable file name in the
        // closed field instead of the raw URI (or its opaque document id).
        spinner.valueFormatter = { FileUtils.getDisplayPath(it) ?: it }

        diskMapping[fileType] = DiskInfo(spinner, enableCheckBox, dbColName)
    }

    private fun setupNativeLibsAsync() {
        val thread = Thread {
            setupNativeLibs()
        }
        thread.priority = Thread.MIN_PRIORITY
        thread.start()
    }

    private fun createListeners() {
        mScrollView.setOnScrollChangeListener { _, _, _, _, _ ->
            savePendingEditText()
        }

        mControlFab.setOnClickListener { toggleControls() }
        mControlScrim.setOnClickListener { collapseControls() }

        mStart.setOnClickListener {
            if (playTransition != null) {
                return@setOnClickListener
            }
            // Read the FAB rect before collapseControls() animates it away.
            val startRect = HeroTransfer.screenRect(mStart) ?: return@setOnClickListener
            val diameter = min(mStart.width, mStart.height)
            if (diameter <= 0) {
                return@setOnClickListener
            }
            collapseControls()
            /* clearFocus() touches the view hierarchy and must run on the UI
             * thread; the actual start happens in startVmPlayTransition(),
             * which runs the validation on a worker thread. */
            currentFocus?.clearFocus()
            val playSize = (diameter * 0.6f).roundToInt().coerceAtLeast(1)
            startVmPlayTransition(startRect, diameter / 2f, playSize)
        }
        mPause.setOnClickListener {
            collapseControls()
            onPauseButton()
        }
        mStop.setOnClickListener {
            collapseControls()
            onStopButton(false)
        }
        mRestart.setOnClickListener {
            collapseControls()
            onRestartButton()
        }
    }

    /** Centers the radial dim on the FAB (both live in the same FrameLayout). */
    private fun positionScrim() {
        val root = findViewById<View>(R.id.config_content) ?: return
        val rootLocation = IntArray(2)
        val fabLocation = IntArray(2)
        root.getLocationInWindow(rootLocation)
        mControlFab.getLocationInWindow(fabLocation)
        mControlScrim.setCenter(
            fabLocation[0] - rootLocation[0] + mControlFab.width / 2f,
            fabLocation[1] - rootLocation[1] + mControlFab.height / 2f
        )
    }

    private fun animateScrim(target: Float, duration: Long, endAction: (() -> Unit)? = null) {
        mScrimAnimator?.cancel()
        val start = mControlScrim.revealProgress
        val animator = ValueAnimator.ofFloat(start, target)
        animator.duration = duration
        animator.interpolator =
            if (target > start) DecelerateInterpolator() else AccelerateInterpolator()
        animator.addUpdateListener {
            mControlScrim.revealProgress = it.animatedValue as Float
        }
        animator.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                endAction?.invoke()
            }
        })
        animator.start()
        mScrimAnimator = animator
    }

    private fun toggleControls() {
        setControlsExpanded(!mControlsExpanded)
    }

    private fun collapseControls() {
        if (mControlsExpanded) {
            setControlsExpanded(false)
        }
    }

    /** Expands/collapses the FAB stack with a staggered scale + fade animation. */
    private fun setControlsExpanded(expanded: Boolean) {
        if (!::mControlActions.isInitialized || !::mControlFab.isInitialized) {
            return
        }
        mControlsExpanded = expanded
        val density = resources.displayMetrics.density
        val offset = 24f * density

        if (expanded) {
            positionScrim()
            mControlScrim.visibility = View.VISIBLE
            animateScrim(1f, 260)
            mControlActions.visibility = View.VISIBLE
            for (i in 0 until mControlActions.childCount) {
                val child = mControlActions.getChildAt(i)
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
            for (i in 0 until mControlActions.childCount) {
                val child = mControlActions.getChildAt(i)
                child.animate()
                    .alpha(0f)
                    .scaleX(0.4f)
                    .scaleY(0.4f)
                    .translationY(offset)
                    .setStartDelay(((mControlActions.childCount - 1 - i) * 30).toLong())
                    .setDuration(150)
                    .start()
            }
            mControlActions.postDelayed({
                if (!mControlsExpanded) {
                    mControlActions.visibility = View.GONE
                }
            }, 320)
            animateScrim(0f, 180) {
                if (!mControlsExpanded) {
                    mControlScrim.visibility = View.GONE
                }
            }
        }

        mControlFab.animate()
            .rotation(if (expanded) 180f else 0f)
            .setDuration(200)
            .start()
    }

    private fun onPauseButton() {
        if (MachineController.getInstance().isRunning()) {
            LimboDisplayActivity.pendingPause = true
            startDisplay()
        }
    }

    private fun savePendingEditText() {
        val currentView = currentFocus
        if (currentView is EditText) {
            currentView.isFocusable = false
        }
    }

    private fun checkLog() {
        val t = Thread {
            if (LimboSettingsManager.getExitCode(this) != Config.EXIT_SUCCESS) {
                if (MachineController.getInstance().isRunning()) {
                    LimboSettingsManager.setExitCode(this, Config.EXIT_UNKNOWN)
                } else {
                    LimboSettingsManager.setExitCode(this, Config.EXIT_SUCCESS)
                }
                runOnUiThread {
                    Logger.promptShowLog(this)
                }
            }
        }
        t.start()
    }

    //XXX: this needs to be called from the main thread otherwise
    //  qemu crashes when it is started later
    fun setupNativeLibs() {
        if (libLoaded) {
            return
        }
        try {
            BootLog.log("setupNativeLibs: begin")
            // LLVM JIT is used by the ARM64 guest backend.
            BootLog.log("setupNativeLibs: LLVM")
            try {
                System.loadLibrary("LLVM")
            } catch (e: UnsatisfiedLinkError) {
                BootLog.log("LLVM preload failed: " + e.message)
            }

            //Compatibility lib
            BootLog.log("setupNativeLibs: compat-limbo")
            System.loadLibrary("compat-limbo")

            //Glib
            BootLog.log("setupNativeLibs: glib-2.0")
            System.loadLibrary("glib-2.0")

            //Pixman for qemu
            BootLog.log("setupNativeLibs: pixman-1")
            System.loadLibrary("pixman-1")
        } catch (t: Throwable) {
            BootLog.logStack("setupNativeLibs failed (early libs)", t)
            throw t
        }

        // The display goes through the QEMU "native" backend (ANativeWindow),
        // see LimboNativeSurface.

        //Limbo needed for vmexecutor
        BootLog.log("setupNativeLibs: limbo")
        System.loadLibrary("limbo")
        // Install the crash handler immediately: it also writes
        // /sdcard/limbo/native-crash.txt for crashes before QEMU's log exists.
        VMExecutor.installCrashHandler()
        BootLog.log("setupNativeLibs: crash handler installed")

        // io_uring for the QEMU block layer (linked as NEEDED by the qemu .so)
        BootLog.log("setupNativeLibs: uring")
        try {
            System.loadLibrary("uring")
        } catch (e: UnsatisfiedLinkError) {
            BootLog.log("liburing not packaged: " + e.message)
            Log.w("Limbo", "liburing not packaged: " + e.message)
        }

        // qemu arch specific lib
        BootLog.log("setupNativeLibs: qemu")
        loadQEMULib()

        Thread({
            try {
                val rc = com.linnext.idea.kt.jni.LlvmWarmup.warmup()
                BootLog.log("llvm warmup rc=" + rc)
            } catch (t: Throwable) {
                BootLog.log("llvm warmup failed: " + t.message)
            }
        }, "llvm-warmup").apply { isDaemon = true }.start()

        libLoaded = true
        BootLog.log("setupNativeLibs: done")

        // A Surface that arrived before the libs were loaded can now be applied.
        VMExecutor.applyPendingSurface()
    }

    protected open fun loadQEMULib() {
    }

    fun setupToolbar() {
        val tb = findViewById<Toolbar>(R.id.toolbar)
        setSupportActionBar(tb)
        val ab: ActionBar? = supportActionBar
        if (ab != null) {
            ab.setDisplayHomeAsUpEnabled(true)
            ab.setDisplayShowHomeEnabled(false)
            ab.setDisplayShowTitleEnabled(true)
            ab.title = machineName
        }
    }

    private fun setupStrictMode() {
        if (Config.debugStrictMode) {
            StrictMode.setThreadPolicy(
                StrictMode.ThreadPolicy.Builder().detectDiskReads().detectDiskWrites()
                    .detectNetwork().penaltyLog().build()
            )
            StrictMode.setVmPolicy(
                StrictMode.VmPolicy.Builder().detectLeakedSqlLiteObjects()
                    .detectLeakedClosableObjects().penaltyLog().build()
            )
        }
    }

    private fun populateAttributesUI() {
        populateMachineType(null)
        populateCPUs(null)
        populateCPUNum()
        populateRAM()
        populateAccel()
        populateThread()
        populateTbCache()
        populateArch()
        populateDisks()
        populateBootDevices()
        populateFirmware()
        populateNet()
        populateNetDevices(null)
        populateVGA()
        populateSoundcardConfig()
        populateKeyboardLayout()
        populateMouse()
    }

    private fun populateDisks() {
        //disks
        populateDiskAdapter(mHDA, FileType.HDA, true)
        populateDiskAdapter(mHDB, FileType.HDB, true)
        populateDiskAdapter(mHDC, FileType.HDC, true)
        populateDiskAdapter(mHDD, FileType.HDD, true)
        populateDiskAdapter(mSharedFolder, FileType.SHARED_DIR, false)

        //removables drives
        populateDiskAdapter(mCD, FileType.CDROM, false)
        populateDiskAdapter(mFDA, FileType.FDA, false)
        populateDiskAdapter(mFDB, FileType.FDB, false)
        populateDiskAdapter(mSD, FileType.SD, false)

        //boot
        populateDiskAdapter(mKernel, FileType.KERNEL, false)
        populateDiskAdapter(mInitrd, FileType.INITRD, false)
    }

    private fun onDeleteMachine() {
        val machine = getMachine()
        if (machine == null) {
            SnackbarUtils.showShort(this, getString(R.string.SelectAMachineFirst))
            return
        }
        val name = machine.name
        Thread {
            MachineController.getInstance().deleteMachine(machine)
            if (MachineController.getInstance().getMachine()?.name == name) {
                MachineController.getInstance().setMachine(null)
            }
            runOnUiThread {
                SnackbarUtils.showShort(
                    this@LimboActivity,
                    getString(R.string.MachineDeleted) + ": " + name
                )
                // The row is gone: there is nothing for the hero to fly back
                // into, so let the normal M3 close run.
                skipHeroReturn = true
                finish()
            }
        }.start()
    }

    fun importMachines(importFilePath: String?) {
        disableListeners()
        disableRemovableDiskListeners()
        notifyAction(MachineAction.IMPORT_VMS, importFilePath)
    }

    fun exit() {
        if (MachineController.getInstance().isRunning()) {
            onStopButton(true)
        } else {
            System.exit(0)
        }
    }

    private fun unlockRemovableDevices(flag: Boolean) {
        mCDenable.isEnabled = flag
        mFDAenable.isEnabled = flag
        mFDBenable.isEnabled = flag
        mSDenable.isEnabled = flag
    }

    private fun enableRemovableDeviceOptions(flag: Boolean) {
        unlockRemovableDevices(flag)
        enableRemovableDiskValues(flag)
    }

    private fun enableRemovableDiskValues(flag: Boolean) {
        mCD.isEnabled = flag && mCDenable.isChecked
        mFDA.isEnabled = flag && mFDAenable.isChecked
        mFDB.isEnabled = flag && mFDBenable.isChecked
        mSD.isEnabled = flag && mSDenable.isChecked
    }

    private fun enableNonRemovableDeviceOptions(flagIn: Boolean) {
        var flag = flagIn
        if (MachineController.getInstance().isRunning()) {
            flag = false
        }

        //ui
        mKeyboard.isEnabled = Config.enableKeyboardLayoutOption && flag
        mMouse.isEnabled = Config.enableMouseOption && flag

        // Enable everything except removable devices
        mMachineType.isEnabled = flag
        mCPU.isEnabled = flag
        mCPUNum.isEnabled = flag
        mRamSize.isEnabled = flag

        //drives
        mHDA.isEnabled = flag
        mHDAOptions.isEnabled = flag
        mHDB.isEnabled = flag
        mHDBOptions.isEnabled = flag
        mHDC.isEnabled = flag
        mHDCOptions.isEnabled = flag
        mHDD.isEnabled = flag
        mHDDOptions.isEnabled = flag
        mSharedFolder.isEnabled = flag

        //boot
        mBootDevices.isEnabled = flag
        mFirmware.isEnabled = flag
        mKernel.isEnabled = flag
        mInitrd.isEnabled = flag
        mAppend.isEnabled = flag

        //graphics
        mVGAConfig.isEnabled = flag

        //audio
        if (Config.enableSound && getMachine() != null &&
            getMachine()!!.paused == 0
        ) {
            mSoundCard.isEnabled = flag
        } else {
            mSoundCard.isEnabled = false
        }

        //net
        mNetConfig.isEnabled = flag
        mNetworkCard.isEnabled = flag && mNetConfig.selectedItemPosition > 0
        mDNS.isEnabled = flag && mNetConfig.selectedItemPosition > 0
        mHOSTFWD.isEnabled = flag && mNetConfig.selectedItemPosition > 0

        //advanced / accelerators
        mAccel.isEnabled = flag
        mArch.isEnabled = flag
        mThread.isEnabled = flag && getMachine()?.accel == "tcg"
        mTbCache.isEnabled = flag && getMachine()?.accel == "tcg"
        mExtraParams.isEnabled = flag
    }

    // Main event function
    // Retrives values from saved preferences
    /**
     * Prepares the machine start: validates the files, creates the machine
     * directory, stores the DNS server and makes sure the BIOS files are
     * installed.  Runs on a worker thread and does *not* start the display;
     * the caller starts it once the play transition is ready.
     *
     * @return true when the display activity may be started.
     */
    private fun onStartButton(): Boolean {
        if (getMachine() == null) {
            SnackbarUtils.showShort(
                this,
                getString(R.string.SelectOrCreateVirtualMachineFirst)
            )
            return false
        }
        /* Edit boxes were already unfocused by the click listener, which runs
         * on the UI thread; this worker must not touch views. */

        if (!validateFiles()) {
            return false
        }

        try {
            createMachineDir(MachineController.getInstance().getMachineSaveDir())
        } catch (ex: Exception) {
            SnackbarUtils.showLong(this, getString(R.string.Error) + ": " + ex)
            return false
        }

        // XXX: save the user defined dns server before we start the vm
        LimboSettingsManager.setDNSServer(this, mDNS.text.toString())

        //XXX: make sure that bios files are installed in case we ran out of space in the last run
        FileInstaller.installFiles(this, false)

        return true
    }

    /**
     * Plays "source rectangle -> full screen -> fast fade" and then enters the
     * display activity (the ANativeWindow).  Used by the hero play key and by
     * the play FAB.
     *
     * The overlay lives in this window only.  The existing start path
     * ([onStartButton]) runs concurrently so the VM preflight is hidden behind
     * the expansion.  The fade is held back until both the rectangle is
     * full-screen and the preflight/native libs are ready; the display activity
     * is started from [PlayTransitionOverlay.Callback.onFadeStart], i.e. while
     * the last 150 ms of the overlay are fading, so the display is ready when
     * the overlay is gone.
     */
    private fun startVmPlayTransition(
        startRect: IntArray,
        cornerRadius: Float,
        playIconSize: Int
    ) {
        if (playTransition != null || isFinishing || isDestroyed) {
            return
        }
        // A return flight that is still running would fight the new expansion.
        frameReturnOverlay?.cancel()
        frameReturnOverlay = null
        playTransitionCovered = false
        playTransitionPreflightDone = false
        playTransitionLibsDone = false
        playTransitionLaunching = false
        // 源矩形跟着 overlay 一起“飞走”，不要留在原地
        if (::mHeroIcon.isInitialized) {
            mHeroIcon.alpha = 0f
        }
        if (::mStart.isInitialized) {
            mStart.alpha = 0f
        }

        val transition = PlayTransitionOverlay(this)
        playTransition = transition
        transition.start(
            startRect,
            cornerRadius,
            playIconSize,
            object : PlayTransitionOverlay.Callback {
                override fun onCovered() {
                    if (playTransition !== transition) {
                        return
                    }
                    playTransitionCovered = true
                    if (!Config.loadNativeLibsEarly && Config.loadNativeLibsMainThread) {
                        // QEMU needs the libraries loaded on the UI thread.  Do
                        // it now, behind the full-screen rectangle, so the
                        // visible expansion never freezes (first start only).
                        window.decorView.postOnAnimation {
                            if (playTransition !== transition) {
                                return@postOnAnimation
                            }
                            setupNativeLibs()
                            playTransitionLibsDone = true
                            maybeFadePlayTransition()
                        }
                    } else {
                        playTransitionLibsDone = true
                    }
                    maybeFadePlayTransition()
                }

                override fun onFadeStart() {
                    if (playTransitionLaunching) {
                        return
                    }
                    playTransitionLaunching = true
                    if (!isFinishing && !isDestroyed) {
                        startDisplay()
                    }
                }

                override fun onDone() {
                    if (playTransition === transition) {
                        resetPlayTransition()
                    }
                }
            })
        if (!transition.isRunning) {
            // The overlay could not be attached (e.g. the content view is
            // already gone): nothing to animate, do not start the VM.
            resetPlayTransition()
            return
        }

        // Existing start path, on a worker thread like before: validation and
        // directory/BIOS preparation run while the rectangle expands.
        val thread = Thread {
            if (!Config.loadNativeLibsEarly && !Config.loadNativeLibsMainThread) {
                setupNativeLibs()
            }
            val ready = onStartButton()
            runOnUiThread {
                if (playTransition !== transition) {
                    return@runOnUiThread
                }
                if (!ready) {
                    // onStartButton already showed the reason: drop the overlay
                    // and stay on the config page.
                    transition.cancel()
                    return@runOnUiThread
                }
                playTransitionPreflightDone = true
                maybeFadePlayTransition()
            }
        }
        thread.priority = Thread.MIN_PRIORITY
        thread.start()
    }

    /** Fades the play overlay once the rectangle is full-screen and the VM is
     *  ready to be shown. */
    private fun maybeFadePlayTransition() {
        if (!playTransitionCovered || !playTransitionPreflightDone ||
            !playTransitionLibsDone
        ) {
            return
        }
        val transition = playTransition ?: return
        if (!transition.isRunning || transition.isFading) {
            return
        }
        transition.fadeOut()
    }

    private fun resetPlayTransition() {
        if (::mHeroIcon.isInitialized) {
            mHeroIcon.alpha = 1f
        }
        if (::mStart.isInitialized) {
            mStart.alpha = 1f
        }
        playTransition = null
        playTransitionCovered = false
        playTransitionPreflightDone = false
        playTransitionLibsDone = false
        playTransitionLaunching = false
    }

    /** Shows `<machineDir>/lastframe.png` in the hero card when it exists. */
    private fun loadLastFrameFromDisk() {
        val name = machineName ?: return
        if (!::mHeroIcon.isInitialized) {
            return
        }
        val file = DisplayFrameStore.fileFor(name)
        if (!file.exists() || file.length() <= 0L) {
            return
        }
        Thread({
            val bitmap = DisplayFrameStore.decode(file) ?: return@Thread
            runOnUiThread {
                if (!isFinishing && !isDestroyed) {
                    setHeroFrame(bitmap)
                }
            }
        }, "limbo-lastframe-load").apply { priority = Thread.MIN_PRIORITY }.start()
    }

    /** Puts a captured frame into the hero card, behind the play key. */
    private fun setHeroFrame(bitmap: Bitmap) {
        if (!::mHeroIcon.isInitialized) {
            return
        }
        val frame = findViewById<ImageView>(R.id.config_hero_frame) ?: return
        frame.setImageBitmap(bitmap)
        frame.visibility = View.VISIBLE
        // The screenshot must reach the card's rounded outline.
        mHeroIcon.setContentPadding(0, 0, 0, 0)
        mHeroIcon.setPreventCornerOverlap(false)
    }

    /**
     * The display activity returned; wait for its M3 close transition to settle
     * (the whole config window is scaled during that transition, which would
     * also scale the return overlay), then fly the last frame back into the
     * hero.
     */
    private fun scheduleDisplayReturn() {
        if (isFinishing || isDestroyed || machineName == null) {
            return
        }
        // A return animation from a previous resume must never be left running.
        if (frameReturnOverlay != null) {
            Log.d(TAG, "scheduleDisplayReturn: dropping old return overlay")
            frameReturnOverlay?.cancel()
            frameReturnOverlay = null
        }
        Log.d(
            TAG,
            "scheduleDisplayReturn: delay=$DISPLAY_RETURN_DELAY_MS " +
                    "landscape=${resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE}"
        )
        window.decorView.postDelayed({
            if (!isFinishing && !isDestroyed && configResumed) {
                startDisplayReturnAnimation()
            } else {
                Log.d(TAG, "scheduleDisplayReturn: skipped (resumed=$configResumed)")
            }
        }, DISPLAY_RETURN_DELAY_MS)
    }

    private fun startDisplayReturnAnimation() {
        val name = machineName ?: return
        if (!configResumed || !::mHeroIcon.isInitialized || playTransition != null) {
            Log.d(
                TAG,
                "startDisplayReturnAnimation: skipped resumed=$configResumed " +
                        "playTransition=${playTransition != null}"
            )
            return
        }
        if (frameReturnOverlay?.isRunning == true) {
            Log.d(TAG, "startDisplayReturnAnimation: overlay already running")
            return
        }
        // The hero is (or was just) flying in: don't fight that animation; just
        // refresh the picture.
        if (mHeroIcon.alpha != 1f || mHeroIcon.scaleX != 1f || mHeroIcon.scaleY != 1f) {
            Log.d(TAG, "startDisplayReturnAnimation: hero not settled, refreshing picture")
            loadLastFrameFromDisk()
            return
        }
        displayReturnAttempts = 0
        waitForDisplayFrame(name)
    }

    /**
     * Waits briefly for the PixelCopy frame that the display activity started
     * in onPause.  Falls back to the previously saved file when the capture is
     * unavailable (API < 24, failed copy, activity killed).
     */
    private fun waitForDisplayFrame(name: String) {
        val frame = DisplayFrameStore.consumeReturn(name)
        if (frame != null) {
            playDisplayReturn(frame.bitmap)
            return
        }
        if (DisplayFrameStore.isReturnArmed(name) && displayReturnAttempts < 20) {
            displayReturnAttempts++
            window.decorView.postDelayed({
                if (configResumed && !isFinishing && !isDestroyed) {
                    waitForDisplayFrame(name)
                }
            }, 50L)
            return
        }
        val file = DisplayFrameStore.fileFor(name)
        if (!file.exists() || file.length() <= 0L) {
            return
        }
        Thread({
            val bitmap = DisplayFrameStore.decode(file) ?: return@Thread
            runOnUiThread {
                if (configResumed && !isFinishing && !isDestroyed) {
                    playDisplayReturn(bitmap)
                }
            }
        }, "limbo-lastframe-return").start()
    }

    /** Reverse flight: full-screen last frame -> current hero rect. */
    private fun playDisplayReturn(bitmap: Bitmap) {
        if (!configResumed || isFinishing || isDestroyed || playTransition != null) {
            Log.d(
                TAG,
                "playDisplayReturn: skipped resumed=$configResumed " +
                        "playTransition=${playTransition != null}"
            )
            return
        }
        if (!::mHeroIcon.isInitialized) {
            return
        }
        // Only one return overlay may exist: drop any previous instance first
        // (e.g. a duplicate onResume/onActivityResult path).
        frameReturnOverlay?.let {
            Log.d(TAG, "playDisplayReturn: cancelling previous overlay")
            it.cancel()
        }
        frameReturnOverlay = null
        if (mHeroIcon.alpha != 1f || mHeroIcon.scaleX != 1f || mHeroIcon.scaleY != 1f) {
            setHeroFrame(bitmap)
            return
        }
        val heroRect = HeroTransfer.screenRect(mHeroIcon) ?: return
        val playView = findViewById<ImageView>(R.id.config_hero_play)
        val playSize = if (playView.width > 0) {
            playView.width
        } else {
            resources.getDimensionPixelSize(R.dimen.vm_hero_play_icon_size)
        }
        Log.d(
            TAG,
            "playDisplayReturn: landscape=${resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE} " +
                    "hero=${heroRect[0]},${heroRect[1]},${heroRect[2]},${heroRect[3]} " +
                    "radius=${mHeroIcon.radius} play=$playSize"
        )
        // The hero picture is set first, so the last frame of the flight and
        // the hero underneath are identical; removing the overlay is invisible.
        setHeroFrame(bitmap)
        val overlay = FrameReturnOverlay(this)
        frameReturnOverlay = overlay
        overlay.start(
            heroRect,
            mHeroIcon.radius,
            playSize,
            bitmap,
            object : FrameReturnOverlay.Callback {
                override fun onDone() {
                    if (frameReturnOverlay === overlay) {
                        frameReturnOverlay = null
                    }
                    // Safety net: the overlay is gone, make sure the page is
                    // actually visible again (a stale alpha/visibility here is
                    // exactly what reads as a "disappeared" configuration page).
                    val content = findViewById<View>(R.id.config_content)
                    content?.alpha = 1f
                    content?.visibility = View.VISIBLE
                    if (::mHeroIcon.isInitialized) {
                        mHeroIcon.alpha = 1f
                    }
                    if (::mStart.isInitialized) {
                        mStart.alpha = 1f
                    }
                }
            })
        if (!overlay.isRunning) {
            frameReturnOverlay = null
        }
    }

    @Throws(Exception::class)
    private fun createMachineDir(dir: String) {
        val destDir = File(dir)
        if (!destDir.exists()) {
            if (!destDir.mkdirs()) {
                throw Exception(getString(R.string.failToCreateMachineDirError))
            }
        }
    }

    /**
     * Starts the display activity, which then starts the VM through the service.
     */
    fun startDisplay() {
        val intent = Intent(this, LimboDisplayActivity::class.java)
        startActivityForResult(intent, Config.DISPLAY_REQUEST_CODE)
    }

    private fun validateFiles(): Boolean {
        val machine = getMachine()!!
        return FileUtils.fileValid(machine.hdaImagePath) &&
                FileUtils.fileValid(machine.hdbImagePath) &&
                FileUtils.fileValid(machine.hdcImagePath) &&
                FileUtils.fileValid(machine.hddImagePath) &&
                FileUtils.fileValid(machine.fdaImagePath) &&
                FileUtils.fileValid(machine.fdbImagePath) &&
                FileUtils.fileValid(machine.sdImagePath) &&
                FileUtils.fileValid(machine.cdImagePath) &&
                FileUtils.fileValid(machine.kernel) &&
                FileUtils.fileValid(machine.initRd)
    }

    private fun onStopButton(exitApp: Boolean) {
        KeyboardUtils.hideKeyboard(this, mScrollView)
        if (MachineController.getInstance().isRunning()) {
            LimboDisplayActivity.pendingStop = true
            startDisplay()
        } else {
            if (getMachine() != null &&
                MachineController.getInstance().isPaused() && !exitApp
            ) {
                promptDiscardVMState()
            } else {
                SnackbarUtils.showShort(this, getString(R.string.vmNotRunning))
            }
        }
    }

    private fun onRestartButton() {
        if (!MachineController.getInstance().isRunning()) {
            if (getMachine() != null && getMachine()!!.paused == 1) {
                promptDiscardVMState()
            } else {
                SnackbarUtils.showShort(this, getString(R.string.VMNotRunning))
            }
        }
        LimboActivityCommon.promptResetVM(this, viewListener!!)
    }

    fun toggleSectionVisibility(view: View) {
        val container = findViewById<ViewGroup>(R.id.sections_container)
        if (container != null) {
            TransitionManager.beginDelayedTransition(
                container, AutoTransition().setDuration(220)
            )
        }
        if (view.visibility == View.VISIBLE) {
            view.visibility = View.GONE
        } else if (view.visibility == View.GONE || view.visibility == View.INVISIBLE) {
            view.visibility = View.VISIBLE
        }
    }

    fun setupWidgets() {
        setupSections()
        mScrollView = findViewById(R.id.scroll_view)
        mStatus = findViewById(R.id.statusVal)
        mStatus.setImageResource(R.drawable.off)

        mStart = findViewById(R.id.startvm)
        mPause = findViewById(R.id.pausevm)
        mStop = findViewById(R.id.stopvm)
        mRestart = findViewById(R.id.restartvm)
        mControlFab = findViewById(R.id.control_fab)
        mControlActions = findViewById(R.id.control_actions)
        applyFabOrientation()
        mControlScrim = findViewById(R.id.control_scrim)

        mKeyboard = findViewById(R.id.keyboardval)
        mMouse = findViewById(R.id.mouseval)

        //cpu/board
        mCPU = findViewById(R.id.cpuval)
        mMachineType = findViewById(R.id.machinetypeval)
        mCPUNum = findViewById(R.id.cpunumval)
        // CPU model is selectable again; vCPU count stays host-auto.
        findViewById<android.view.View>(R.id.cpunuml)?.visibility = android.view.View.GONE
        mRamSize = findViewById(R.id.rammemval)
        mAccel = findViewById(R.id.accelval)
        mThread = findViewById(R.id.threadval)
        mTbCache = findViewById(R.id.tbcacheval)
        mThreadRow = findViewById(R.id.threadrow)
        mTbCacheRow = findViewById(R.id.tbcacherow)
        // TCG-only rows live in the Accel card; animate that container.
        mBoardDetails = findViewById(R.id.accelsectionDetails)
        mArch = findViewById(R.id.archval)

        //disks
        mHDA = findViewById(R.id.hdaimgval)
        mHDAOptions = findViewById(R.id.hdaoptions)
        mHDB = findViewById(R.id.hdbimgval)
        mHDBOptions = findViewById(R.id.hdboptions)
        mHDC = findViewById(R.id.hdcimgval)
        mHDCOptions = findViewById(R.id.hdcoptions)
        mHDD = findViewById(R.id.hddimgval)
        mHDDOptions = findViewById(R.id.hddoptions)

        val sharedFolderLayout = findViewById<LinearLayout>(R.id.sharedfolderl)
        if (!Config.enableSharedFolder) {
            sharedFolderLayout.visibility = View.GONE
        }
        mSharedFolder = findViewById(R.id.sharedfolderval)

        //Removable storage
        mCD = findViewById(R.id.cdromimgval)
        mFDA = findViewById(R.id.floppyimgval)
        mFDB = findViewById(R.id.floppybimgval)
        mCDOptions = findViewById(R.id.cdromoptions)
        if (!Config.enableEmulatedFloppy) {
            val mFDALayout = findViewById<LinearLayout>(R.id.floppyimgl)
            mFDALayout.visibility = View.GONE
            val mFDBLayout = findViewById<LinearLayout>(R.id.floppybimgl)
            mFDBLayout.visibility = View.GONE
        }
        mSD = findViewById(R.id.sdcardimgval)
        if (!Config.enableEmulatedSDCard) {
            val mSDCardLayout = findViewById<LinearLayout>(R.id.sdcardimgl)
            mSDCardLayout.visibility = View.GONE
        }
        mCDenable = findViewById(R.id.cdromimgcheck)
        mFDAenable = findViewById(R.id.floppyimgcheck)
        mFDBenable = findViewById(R.id.floppybimgcheck)
        mSDenable = findViewById(R.id.sdcardimgcheck)

        //boot
        mBootDevices = findViewById(R.id.bootfromval)
        mFirmware = findViewById(R.id.firmwareval)
        mKernel = findViewById(R.id.kernelval)
        mInitrd = findViewById(R.id.initrdval)
        mAppend = findViewById(R.id.appendval)

        //display
        mVGAConfig = findViewById(R.id.vgacfgval)

        //sound
        mSoundCard = findViewById(R.id.soundcfgval)

        //network
        mNetConfig = findViewById(R.id.netcfgval)
        mNetworkCard = findViewById(R.id.netDevicesVal)
        mDNS = findViewById(R.id.dnsval)
        setDefaultDNServer()
        mHOSTFWD = findViewById(R.id.hostfwdval)

        // advanced
        mExtraParams = findViewById(R.id.extraparamsval)

        disableFeatures()
        enableRemovableDeviceOptions(false)
        enableNonRemovableDeviceOptions(false)
    }

    private fun disableFeatures() {
        val mAudioSectionLayout = findViewById<View>(R.id.audiosectionl)
        if (!Config.enableSound) {
            // Hide the whole Material card, not just its inner content.
            (mAudioSectionLayout.parent as? View ?: mAudioSectionLayout).visibility =
                View.GONE
        }
    }

    private fun setDefaultDNServer() {
        val thread = Thread {
            val defaultDNSServer = LimboSettingsManager.getDNSServer(this)
            Handler(Looper.getMainLooper()).post {
                // Code here will run in UI thread
                mDNS.setText(defaultDNSServer)
            }
        }
        thread.priority = Thread.MIN_PRIORITY
        thread.start()
    }

    private fun setupSections() {
        if (Config.collapseSections) {
            mCPUSectionDetails = findViewById(R.id.cpusectionDetails)
            mCPUSectionDetails!!.visibility = View.GONE
            mCPUSectionSummary = findViewById(R.id.cpusectionsummaryStr)
            val mCPUSectionHeader = findViewById<LinearLayout>(R.id.cpusectionheaderl)
            mCPUSectionHeader.setOnClickListener {
                disableListeners()
                disableRemovableDiskListeners()
                toggleSectionVisibility(mCPUSectionDetails!!)
                enableListenersDelayed()
            }

            mStorageSectionDetails = findViewById(R.id.storagesectionDetails)
            mStorageSectionDetails!!.visibility = View.GONE
            mStorageSectionSummary = findViewById(R.id.storagesectionsummaryStr)
            val mStorageSectionHeader = findViewById<LinearLayout>(R.id.storageheaderl)
            mStorageSectionHeader.setOnClickListener {
                disableListeners()
                disableRemovableDiskListeners()
                toggleSectionVisibility(mStorageSectionDetails!!)
                enableListenersDelayed()
            }

            mArchSectionDetails = findViewById(R.id.archsectionDetails)
            mArchSectionDetails!!.visibility = View.GONE
            mArchSectionSummary = findViewById(R.id.archsectionsummaryStr)
            val mArchSectionHeader = findViewById<LinearLayout>(R.id.archheaderl)
            mArchSectionHeader.setOnClickListener {
                disableListeners()
                disableRemovableDiskListeners()
                toggleSectionVisibility(mArchSectionDetails!!)
                enableListenersDelayed()
            }

            mAccelSectionDetails = findViewById(R.id.accelsectionDetails)
            mAccelSectionDetails!!.visibility = View.GONE
            mAccelSectionSummary = findViewById(R.id.accelsectionsummaryStr)
            val mAccelSectionHeader = findViewById<LinearLayout>(R.id.accelsectionheaderl)
            mAccelSectionHeader.setOnClickListener {
                disableListeners()
                disableRemovableDiskListeners()
                toggleSectionVisibility(mAccelSectionDetails!!)
                enableListenersDelayed()
            }

            mUserInterfaceSectionDetails = findViewById(R.id.userInterfaceDetails)
            mUserInterfaceSectionDetails!!.visibility = View.GONE
            mUISectionSummary = findViewById(R.id.uisectionsummaryStr)
            val mUserInterfaceSectionHeader =
                findViewById<LinearLayout>(R.id.userinterfaceheaderl)
            mUserInterfaceSectionHeader.setOnClickListener {
                disableListeners()
                disableRemovableDiskListeners()
                toggleSectionVisibility(mUserInterfaceSectionDetails!!)
                enableListenersDelayed()
            }

            mRemovableStorageSectionDetails = findViewById(R.id.removableStoragesectionDetails)
            mRemovableStorageSectionDetails!!.visibility = View.GONE
            mRemovableStorageSectionSummary = findViewById(R.id.removablesectionsummaryStr)
            val mRemovableStorageSectionHeader =
                findViewById<LinearLayout>(R.id.removablestorageheaderl)
            mRemovableStorageSectionHeader.setOnClickListener {
                disableListeners()
                disableRemovableDiskListeners()
                toggleSectionVisibility(mRemovableStorageSectionDetails!!)
                enableListenersDelayed()
            }

            mGraphicsSectionDetails = findViewById(R.id.graphicssectionDetails)
            mGraphicsSectionDetails!!.visibility = View.GONE
            mGraphicsSectionSummary = findViewById(R.id.graphicssectionsummaryStr)
            val mGraphicsSectionHeader = findViewById<LinearLayout>(R.id.graphicsheaderl)
            mGraphicsSectionHeader.setOnClickListener {
                disableListeners()
                disableRemovableDiskListeners()
                toggleSectionVisibility(mGraphicsSectionDetails!!)
                enableListenersDelayed()
            }
            mAudioSectionDetails = findViewById(R.id.audiosectionDetails)
            mAudioSectionDetails!!.visibility = View.GONE
            mAudioSectionSummary = findViewById(R.id.audiosectionsummaryStr)
            val mAudioSectionHeader = findViewById<LinearLayout>(R.id.audioheaderl)
            mAudioSectionHeader.setOnClickListener {
                disableListeners()
                disableRemovableDiskListeners()
                toggleSectionVisibility(mAudioSectionDetails!!)
                enableListenersDelayed()
            }

            mNetworkSectionDetails = findViewById(R.id.networksectionDetails)
            mNetworkSectionDetails!!.visibility = View.GONE
            mNetworkSectionSummary = findViewById(R.id.networksectionsummaryStr)
            val mNetworkSectionHeader = findViewById<View>(R.id.networkheaderl)
            mNetworkSectionHeader.setOnClickListener {
                disableListeners()
                disableRemovableDiskListeners()
                toggleSectionVisibility(mNetworkSectionDetails!!)
                enableListenersDelayed()
            }

            mBootSectionDetails = findViewById(R.id.bootsectionDetails)
            mBootSectionDetails!!.visibility = View.GONE
            mBootSectionSummary = findViewById(R.id.bootsectionsummaryStr)
            val mBootSectionHeader = findViewById<View>(R.id.bootheaderl)
            mBootSectionHeader.setOnClickListener {
                disableListeners()
                disableRemovableDiskListeners()
                toggleSectionVisibility(mBootSectionDetails!!)
                enableListenersDelayed()
            }

            mAdvancedSectionDetails = findViewById(R.id.advancedSectionDetails)
            mAdvancedSectionDetails!!.visibility = View.GONE
            mAdvancedSectionSummary = findViewById(R.id.advancedsectionsummaryStr)
            val mAdvancedSectionHeader = findViewById<LinearLayout>(R.id.advancedheaderl)
            mAdvancedSectionHeader.setOnClickListener {
                disableListeners()
                disableRemovableDiskListeners()
                toggleSectionVisibility(mAdvancedSectionDetails!!)
                enableListenersDelayed()
            }
        }
    }

    private fun enableListenersDelayed() {
        Handler(Looper.getMainLooper()).postDelayed({
            setupMiscOptions()
            setupNonRemovableDiskListeners()
            enableRemovableDiskListeners()
        }, 500)
    }

    fun updateUISummary(clear: Boolean) {
        if (clear || getMachine() == null) {
            mUISectionSummary.setText("")
        } else {
            var text = getString(R.string.display) + ": Native"
            if (getMachine()!!.keyboard != null) {
                text += ", " + getString(R.string.keyboard) + ": " + getMachine()!!.keyboard
            }
            if (getMachine()!!.mouse != null) {
                text += ", " + getString(R.string.mouse) + ": " + getMachine()!!.mouse
            }
            mUISectionSummary.setText(text)
        }
    }

    private fun getMachine(): Machine? {
        return MachineController.getInstance().getMachine()
    }

    fun updateCPUSummary(clear: Boolean) {
        if (clear || getMachine() == null) {
            mCPUSectionSummary.setText("")
        } else {
            val text: String = "Machine Type: " + getMachine()!!.machineType +
                    ", CPU: " + getMachine()!!.cpu +
                    ", " + getMachine()!!.cpuNum + " CPU" +
                    (if (getMachine()!!.cpuNum > 1) "s" else "") +
                    ", " + getMachine()!!.memory + " MB"
            mCPUSectionSummary.setText(text)
        }
    }

    fun updateArchSummary(clear: Boolean = false) {
        if (!::mArchSectionSummary.isInitialized) {
            return
        }
        if (clear) {
            mArchSectionSummary.setText("")
            return
        }
        mArchSectionSummary.setText(getString(R.string.ArchSummaryArm64))
    }

    fun updateAccelSummary(clear: Boolean) {
        if (!::mAccelSectionSummary.isInitialized) {
            return
        }
        if (clear || getMachine() == null) {
            mAccelSectionSummary.setText("")
            return
        }
        var text = getString(R.string.AccelType) + " " + getMachine()!!.accel
        if (getMachine()!!.accel == "tcg") {
            text += ", " + getString(R.string.AccelThread) + " " + getMachine()!!.thread +
                    ", " + getString(R.string.AccelTbCache) + " " + getMachine()!!.tbCache
        }
        mAccelSectionSummary.setText(text)
    }

    fun updateStorageSummary(clear: Boolean) {
        if (clear || getMachine() == null) {
            mStorageSectionSummary.setText("")
        } else {
            var text: String? = null
            text = appendDriveFilename(getMachine()!!.hdaImagePath, text, "HDA", false)
            text = appendDriveFilename(getMachine()!!.hdbImagePath, text, "HDB", false)
            text = appendDriveFilename(getMachine()!!.hdcImagePath, text, "HDC", false)
            text = appendDriveFilename(getMachine()!!.hddImagePath, text, "HDD", false)

            if (Config.enableSharedFolder) {
                text = appendDriveFilename(
                    getMachine()!!.sharedFolderPath, text,
                    getString(R.string.SharedFolder), false
                )
            }

            if (text == null || text == "'") {
                text = "None"
            }
            mStorageSectionSummary.setText(text)
        }
    }

    fun updateRemovableStorageSummary(clear: Boolean) {
        if (clear || getMachine() == null) {
            mRemovableStorageSectionSummary.setText("")
        } else {
            var text: String? = null

            text = appendDriveFilename(getMachine()!!.cdImagePath, text, "CDROM", true)
            text = appendDriveFilename(getMachine()!!.fdaImagePath, text, "FDA", true)
            text = appendDriveFilename(getMachine()!!.fdbImagePath, text, "FDB", true)
            text = appendDriveFilename(getMachine()!!.sdImagePath, text, "SD", true)

            if (text == null || text == "") {
                text = "None"
            }

            mRemovableStorageSectionSummary.setText(text)
        }
    }

    fun updateBootSummary(clear: Boolean) {
        if (clear || getMachine() == null) {
            mBootSectionSummary.setText("")
        } else {
            var text: String? = "Firmware: " + (getMachine()!!.firmware ?: "SeaBIOS") +
                    ", Boot from: " + getMachine()!!.bootDevice
            text = appendDriveFilename(getMachine()!!.kernel, text, "kernel", false)
            text = appendDriveFilename(getMachine()!!.initRd, text, "initrd", false)
            text = appendDriveFilename(getMachine()!!.append, text, "append", false)
            mBootSectionSummary.setText(text)
        }
    }

    private fun appendDriveFilename(
        driveFile: String?,
        textIn: String?,
        drive: String,
        allowEmptyDrive: Boolean
    ): String? {
        var text = textIn
        var file: String? = null
        if (driveFile != null) {
            if ((driveFile == "" || driveFile == "None") && allowEmptyDrive) {
                file = "$drive: Empty"
            } else if (driveFile != "" && driveFile != "None") {
                file = "$drive: " + (FileUtils.getDisplayName(driveFile)
                    ?: FileUtils.getFilenameFromPath(driveFile))
            }
        }
        if (text == null && file != null) {
            text = file
        } else if (file != null) {
            text += ", $file"
        }
        return text
    }

    fun updateGraphicsSummary(clear: Boolean) {
        if (clear || getMachine() == null) {
            mGraphicsSectionSummary.setText("")
        } else {
            val text = "Video Card: " + getMachine()!!.vga
            mGraphicsSectionSummary.setText(text)
        }
    }

    fun updateAudioSummary(clear: Boolean) {
        if (clear || getMachine() == null) {
            mAudioSectionSummary.setText("")
        } else {
            val soundCard = getMachine()!!.soundCard
            val text = getString(R.string.AudioCard) + ": " +
                    (soundCard ?: "None")
            mAudioSectionSummary.setText(text)
        }
    }

    fun updateNetworkSummary(clear: Boolean) {
        if (clear || getMachine() == null) {
            mNetworkSectionSummary.setText("")
        } else {
            val netCfg = getMachine()!!.network
            var text = getString(R.string.Network) + ": " + (netCfg ?: "None")
            if (netCfg != null && netCfg != "None") {
                val nicCard = getMachine()!!.networkCard
                text += ", " + getString(R.string.NicCard) + ": " + (nicCard ?: "None")
                text += ", " + getString(R.string.DNSServer) + ": " + mDNS.text
                val hostFWD = getMachine()!!.hostFwd
                if (hostFWD != null && hostFWD != "") {
                    text += ", " + getString(R.string.HostForward) + ": " + hostFWD
                }
            }
            mNetworkSectionSummary.setText(text)
        }
    }

    fun updateAdvancedSummary(clear: Boolean) {
        if (clear || getMachine() == null) {
            mAdvancedSectionSummary.setText("")
        } else {
            var text = ""
            if (getMachine()!!.extraParams != null && getMachine()!!.extraParams != "") {
                text = getString(R.string.ExtraParams) + ": " + getMachine()!!.extraParams
            }
            mAdvancedSectionSummary.setText(text)
        }
    }

    private fun triggerUpdateSpinner(spinner: M3ExposedDropdown) {
        val position = spinner.selectedItemId.toInt()
        spinner.setSelection(0)

        Handler(Looper.getMainLooper()).postDelayed({
            spinner.setSelection(position)
        }, 100)
    }

    private fun loadMachine() {
        setUserPressed(false)
        if (getMachine() == null) {
            finish()
            return
        }
        Handler(Looper.getMainLooper()).post {
            loadMachineUI()
            Handler(Looper.getMainLooper()).postDelayed({
                postLoadMachineUI()
            }, 1000)
            getMachine()!!.addObserver(this)
        }
    }

    private fun postLoadMachineUI() {
        mFDAenable.isChecked = getMachine()!!.fdaImagePath != null
        mFDBenable.isChecked = getMachine()!!.fdbImagePath != null
        mCDenable.isChecked = getMachine()!!.cdImagePath != null
        mSDenable.isChecked = getMachine()!!.sdImagePath != null

        changeStatus(MachineController.getInstance().getCurrStatus())
        if (getMachine()!!.paused == 1) {
            enableNonRemovableDeviceOptions(false)
            enableRemovableDeviceOptions(false)
        } else {
            enableNonRemovableDeviceOptions(true)
            enableRemovableDeviceOptions(true)
        }
        setUserPressed(true)
        machineLoaded = false
    }

    private fun loadMachineUI() {
        populateMachineType(getMachine()!!.machineType)
        populateCPUs(getMachine()!!.cpu)
        populateNetDevices(getMachine()!!.networkCard)
        SpinnerAdapter.setDiskAdapterValue(
            mCPUNum,
            if (getMachine()!!.cpuNum <= 0) "Auto" else getMachine()!!.cpuNum.toString()
        )
        SpinnerAdapter.setDiskAdapterValue(mRamSize, getMachine()!!.memory.toString())
        seMachineDriveValue(FileType.KERNEL, getMachine()!!.kernel)
        seMachineDriveValue(FileType.INITRD, getMachine()!!.initRd)
        if (getMachine()!!.append != null) {
            mAppend.setText(getMachine()!!.append)
        } else {
            mAppend.setText("")
        }

        if (getMachine()!!.hostFwd != null) {
            mHOSTFWD.setText(getMachine()!!.hostFwd)
        } else {
            mHOSTFWD.setText("")
        }

        if (getMachine()!!.extraParams != null) {
            mExtraParams.setText(getMachine()!!.extraParams)
        } else {
            mExtraParams.setText("")
        }

        // CDROM
        seMachineDriveValue(FileType.CDROM, getMachine()!!.cdImagePath)

        // Floppy
        seMachineDriveValue(FileType.FDA, getMachine()!!.fdaImagePath)
        seMachineDriveValue(FileType.FDB, getMachine()!!.fdbImagePath)

        // SD Card
        seMachineDriveValue(FileType.SD, getMachine()!!.sdImagePath)

        // HDD
        seMachineDriveValue(FileType.HDA, getMachine()!!.hdaImagePath)
        seMachineDriveValue(FileType.HDB, getMachine()!!.hdbImagePath)
        seMachineDriveValue(FileType.HDC, getMachine()!!.hdcImagePath)
        seMachineDriveValue(FileType.HDD, getMachine()!!.hddImagePath)

        //sharedfolder
        seMachineDriveValue(FileType.SHARED_DIR, getMachine()!!.sharedFolderPath)

        // Advance
        SpinnerAdapter.setDiskAdapterValue(mBootDevices, getMachine()!!.bootDevice)
        mFirmware.setSelection(
            firmwareValues.indexOf(getMachine()!!.firmware ?: "SeaBIOS").coerceAtLeast(0)
        )
        SpinnerAdapter.setDiskAdapterValue(mNetConfig, getMachine()!!.network)
        SpinnerAdapter.setDiskAdapterValue(mVGAConfig, getMachine()!!.vga)
        SpinnerAdapter.setDiskAdapterValue(mSoundCard, getMachine()!!.soundCard)
        SpinnerAdapter.setDiskAdapterValue(mMouse, fixMouseValue(getMachine()!!.mouse))
        SpinnerAdapter.setDiskAdapterValue(mKeyboard, getMachine()!!.keyboard)

        // motherboard / accelerators
        mAccel.setSelection(accelValues.indexOf(getMachine()!!.accel).coerceAtLeast(0))
        mThread.setSelection(threadValues.indexOf(getMachine()!!.thread).coerceAtLeast(0))
        mTbCache.setSelection(tbCacheValues.indexOf(getMachine()!!.tbCache).coerceAtLeast(0))
        setThreadRowVisible(getMachine()!!.accel == "tcg", false)

        enableNonRemovableDeviceOptions(true)
        enableRemovableDeviceOptions(!MachineController.getInstance().isRunning())

        updateArchSummary()
        updateAccelSummary(false)

        if (Config.enableSound) {
            mSoundCard.isEnabled = getMachine()!!.paused == 0
        } else {
            mSoundCard.isEnabled = false
        }

    }

    private fun fixMouseValue(mouseIn: String?): String? {
        var mouse = mouseIn
        if (mouse != null) {
            if (mouse.startsWith("usb-tablet")) {
                mouse += " " + getString(R.string.fixesMouseParen)
            }
        }
        return mouse
    }

    @Synchronized
    private fun updateSummary() {
        updateUISummary(false)
        updateCPUSummary(false)
        updateArchSummary(false)
        updateAccelSummary(false)
        updateStorageSummary(false)
        updateRemovableStorageSummary(false)
        updateGraphicsSummary(false)
        updateAudioSummary(false)
        updateNetworkSummary(false)
        updateBootSummary(false)
        updateAdvancedSummary(false)
    }

    fun promptImageName(activity: Activity, fileType: FileType) {
        val alertDialog = M3Dialogs.builder(activity).create()
        alertDialog.setTitle(getString(R.string.ImageName))

        val mLayout = LinearLayout(this)
        mLayout.setPadding(20, 20, 20, 20)
        mLayout.orientation = LinearLayout.VERTICAL

        val imageNameView = EditText(activity)
        imageNameView.isEnabled = true
        imageNameView.visibility = View.VISIBLE
        imageNameView.setSingleLine()
        val imageNameViewParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        mLayout.addView(imageNameView, imageNameViewParams)

        val size = M3ExposedDropdown(this)
        val spinnerParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )

        val arraySpinner = arrayOf(
            "20 GB (Growable)",
            "60 GB (Growable)",
            "128 GB (Growable)",
            "256 GB (Growable)",
            "512 GB (Growable)"
        )

        val sizeAdapter: ArrayAdapter<*> =
            ArrayAdapter(this, R.layout.custom_spinner_item, arraySpinner)
        sizeAdapter.setDropDownViewResource(R.layout.custom_spinner_dropdown_item)
        size.adapter = sizeAdapter
        mLayout.addView(size, spinnerParams)

        alertDialog.setView(mLayout)

        alertDialog.setButton(
            DialogInterface.BUTTON_POSITIVE,
            getString(R.string.Create),
            null as DialogInterface.OnClickListener?
        )
        alertDialog.setButton(
            DialogInterface.BUTTON_NEGATIVE,
            getString(R.string.ChangeDirectory),
            null as DialogInterface.OnClickListener?
        )

        alertDialog.show()

        val positiveButton = alertDialog.getButton(DialogInterface.BUTTON_POSITIVE)
        positiveButton.setOnClickListener {
            if (LimboSettingsManager.getImagesDir(this) == null) {
                changeImagesDir()
                return@setOnClickListener
            }

            val sizeSel = size.selectedItemPosition
            val templateImage = when (sizeSel) {
                0 -> "hd20g.qcow2"
                1 -> "hd60g.qcow2"
                2 -> "hd128g.qcow2"
                3 -> "hd256g.qcow2"
                else -> "hd512g.qcow2"
            }

            var image = imageNameView.text.toString()
            if (image.trim() == "") {
                SnackbarUtils.showShort(activity, getString(R.string.ImageFilenameCannotBeEmpty))
            } else {
                if (!image.endsWith(".qcow2")) {
                    image += ".qcow2"
                }
                val filePath =
                    FileUtils.createImgFromTemplate(this, templateImage, image, fileType)
                if (filePath != null) {
                    updateDrive(fileType, filePath)
                    alertDialog.dismiss()
                }
            }
        }

        val negativeButton = alertDialog.getButton(DialogInterface.BUTTON_NEGATIVE)
        negativeButton.setOnClickListener {
            changeImagesDir()
        }
    }

    fun changeImagesDir() {
        SnackbarUtils.showLong(this, getString(R.string.chooseDirToCreateImage))
        LimboFileManager.browse(this, FileType.IMAGE_DIR, Config.OPEN_IMAGE_DIR_REQUEST_CODE)
    }

    protected override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode == Config.DISPLAY_REQUEST_CODE &&
            resultCode != Config.DISPLAY_QUIT_RESULT_CODE
        ) {
            // The display page closed normally: onResume() flies the last frame
            // back into the hero once the M3 close transition has settled.
            Log.d(TAG, "onActivityResult: display returned result=$resultCode")
            displayReturnPending = true
        }

        if (requestCode == REQUEST_WRITE_ACCESS) {
            val fileType = pendingWriteDriveFileType
            val path = pendingWriteDrivePath
            pendingWriteDriveFileType = null
            pendingWriteDrivePath = null
            if (resultCode == RESULT_OK && fileType != null && path != null) {
                updateDrive(fileType, path, true)
            } else {
                showReadOnlyDriveDialog()
            }
            return
        }

        if (resultCode == Config.DISPLAY_QUIT_RESULT_CODE) {
            val parentActivity = getParent()
            if (parentActivity != null) {
                parentActivity.finish()
            }
            finish()
            if (MachineController.getInstance().isRunning()) {
                notifyAction(MachineAction.STOP_VM, null)
            }
        } else if (requestCode == Config.OPEN_IMPORT_FILE_REQUEST_CODE ||
            requestCode == Config.OPEN_IMPORT_FILE_ASF_REQUEST_CODE
        ) {
            val file: String?
            if (requestCode == Config.OPEN_IMPORT_FILE_ASF_REQUEST_CODE) {
                file = FileUtils.getFileUriFromIntent(this, data, false)
            } else {
                file = FileUtils.getFilePathFromIntent(this, data)
            }
            if (file != null) {
                importMachines(file)
            }
        } else if (requestCode == Config.OPEN_EXPORT_DIR_REQUEST_CODE ||
            requestCode == Config.OPEN_EXPORT_DIR_ASF_REQUEST_CODE
        ) {
            val exportDir: String?
            if (requestCode == Config.OPEN_EXPORT_DIR_ASF_REQUEST_CODE) {
                exportDir = FileUtils.getFileUriFromIntent(this, data, true)
            } else {
                exportDir = FileUtils.getDirPathFromIntent(this, data)
            }
            if (exportDir != null) {
                LimboSettingsManager.setExportDir(this, exportDir)
            }
        } else if (requestCode == Config.OPEN_IMAGE_FILE_REQUEST_CODE ||
            requestCode == Config.OPEN_IMAGE_FILE_ASF_REQUEST_CODE
        ) {
            val file: String?
            if (requestCode == Config.OPEN_IMAGE_FILE_ASF_REQUEST_CODE) {
                file = FileUtils.getFileUriFromIntent(this, data, true)
            } else {
                browseFileType = FileUtils.getFileTypeFromIntent(this, data)
                file = FileUtils.getFilePathFromIntent(this, data)
            }
            if (file != null) {
                updateDrive(browseFileType, file)
            }
        } else if (requestCode == Config.OPEN_IMAGE_DIR_REQUEST_CODE ||
            requestCode == Config.OPEN_IMAGE_DIR_ASF_REQUEST_CODE
        ) {
            val imageDir: String?
            if (requestCode == Config.OPEN_IMAGE_DIR_ASF_REQUEST_CODE) {
                imageDir = FileUtils.getFileUriFromIntent(this, data, true)
            } else {
                imageDir = FileUtils.getDirPathFromIntent(this, data)
            }
            if (imageDir != null) {
                LimboSettingsManager.setImagesDir(this, imageDir)
            }
        } else if (requestCode == Config.OPEN_SHARED_DIR_REQUEST_CODE ||
            requestCode == Config.OPEN_SHARED_DIR_ASF_REQUEST_CODE
        ) {
            val file: String?
            if (requestCode == Config.OPEN_SHARED_DIR_ASF_REQUEST_CODE) {
                file = FileUtils.getFileUriFromIntent(this, data, true)
            } else {
                browseFileType = FileUtils.getFileTypeFromIntent(this, data)
                file = FileUtils.getDirPathFromIntent(this, data)
            }
            if (file != null) {
                updateDrive(browseFileType, file)
                LimboSettingsManager.setSharedDir(this, file)
            }
        } else if (requestCode == Config.OPEN_LOG_FILE_DIR_REQUEST_CODE ||
            requestCode == Config.OPEN_LOG_FILE_DIR_ASF_REQUEST_CODE ||
            requestCode == Config.SAVE_LOG_DOC_REQUEST_CODE
        ) {
            Logger.handleLogSaveResult(this, requestCode, data)
        } else if (requestCode == Config.OPEN_IMPORT_BIOS_FILE_REQUEST_CODE ||
            requestCode == Config.OPEN_IMPORT_BIOS_FILE_ASF_REQUEST_CODE
        ) {
            val file: String?
            if (requestCode == Config.OPEN_IMPORT_BIOS_FILE_ASF_REQUEST_CODE) {
                file = FileUtils.getFileUriFromIntent(this, data, false)
            } else {
                file = FileUtils.getFilePathFromIntent(this, data)
            }
            if (file != null) {
                BIOSImporter.importBIOSFile(this, file)
            }
        }
    }

    private fun updateDrive(fileType: FileType?, diskValue: String?, writeChecked: Boolean = false) {
        //FIXME: sometimes the array adapters try to set invalid values
        if (fileType == null || diskValue == null) {
            return
        }
        val spinner = getSpinner(fileType) ?: return
        if (diskValue.trim() != "") {
            if (!writeChecked && driveNeedsWrite(fileType) &&
                !FileUtils.canOpenReadWrite(diskValue)
            ) {
                // Files picked from the "Recent"/"Downloads"/media categories
                // are usually owned by another app in MediaStore, so Limbo only
                // gets a read-only grant and QEMU cannot use them as a disk.
                // Ask the system for write access before giving up.
                if (requestWriteAccess(fileType, diskValue)) {
                    return
                }
                showReadOnlyDriveDialog()
                return
            }
            if (SpinnerAdapter.getPositionFromSpinner(spinner, diskValue) < 0) {
                val adapter = spinner.adapter
                if (adapter is ArrayAdapter<*>) {
                    SpinnerAdapter.addItem(spinner, diskValue)
                }
            }
            notifyAction(MachineAction.INSERT_FAV, arrayOf<Any?>(diskValue, fileType))
            seMachineDriveValue(fileType, diskValue)
            // The M3 dropdown only rewrites its text on setSelection(); unlike
            // the framework Spinner it does not fire the item-selected listener.
            // Push the picked file to the machine model explicitly, otherwise the
            // spinner shows it while the model/DB stay null: QEMU starts without
            // the disk and the entry disappears when the screen is reloaded.
            notifyDriveChange(fileType, diskValue)
        }
        val res = spinner.selectedItemPosition
        if (res == 1) {
            spinner.setSelection(0)
        }
    }

    /** Disk images that QEMU has to open read-write. */
    private fun driveNeedsWrite(fileType: FileType): Boolean = when (fileType) {
        FileType.HDA, FileType.HDB, FileType.HDC, FileType.HDD,
        FileType.SD, FileType.FDA, FileType.FDB -> true
        else -> false
    }

    /**
     * Asks MediaStore for write access to a document that was picked read-only.
     * Returns true when the system consent dialog was launched; the result is
     * handled in onActivityResult.
     */
    private fun requestWriteAccess(fileType: FileType, path: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return false
        }
        val mediaUri = try {
            MediaStore.getMediaUri(this, Uri.parse(path))
        } catch (ex: Exception) {
            Log.w(TAG, "No MediaStore uri for $path", ex)
            null
        } ?: return false
        val pendingIntent = try {
            MediaStore.createWriteRequest(contentResolver, listOf(mediaUri))
        } catch (ex: Exception) {
            Log.w(TAG, "Could not create write request for $mediaUri", ex)
            null
        } ?: return false
        return try {
            pendingWriteDriveFileType = fileType
            pendingWriteDrivePath = path
            startIntentSenderForResult(
                pendingIntent.intentSender, REQUEST_WRITE_ACCESS, null, 0, 0, 0
            )
            true
        } catch (ex: Exception) {
            Log.w(TAG, "Could not start write request", ex)
            pendingWriteDriveFileType = null
            pendingWriteDrivePath = null
            false
        }
    }

    private fun showReadOnlyDriveDialog() {
        DialogUtils.UIAlert(
            this,
            getString(R.string.Error),
            getString(R.string.DiskReadOnlyWarning)
        )
    }

    /** Maps a picked file type to the drive property the model expects. */
    private fun notifyDriveChange(fileType: FileType, value: String) {
        val property = when (fileType) {
            FileType.HDA -> MachineProperty.HDA
            FileType.HDB -> MachineProperty.HDB
            FileType.HDC -> MachineProperty.HDC
            FileType.HDD -> MachineProperty.HDD
            FileType.CDROM -> MachineProperty.CDROM
            FileType.FDA -> MachineProperty.FDA
            FileType.FDB -> MachineProperty.FDB
            FileType.SD -> MachineProperty.SD
            else -> return
        }
        val removable = fileType == FileType.CDROM || fileType == FileType.FDA ||
                fileType == FileType.FDB || fileType == FileType.SD
        notifyFieldChange(
            if (removable) MachineProperty.REMOVABLE_DRIVE
            else MachineProperty.NON_REMOVABLE_DRIVE,
            arrayOf<Any?>(property, value)
        )
    }

    private fun getAdapter(fileType: FileType): ArrayAdapter<*>? {
        val spinner = getSpinner(fileType)
        return spinner?.adapter as ArrayAdapter<*>?
    }

    private fun getSpinner(fileType: FileType): M3ExposedDropdown? {
        return if (diskMapping.containsKey(fileType)) {
            diskMapping[fileType]!!.spinner
        } else {
            null
        }
    }

    private fun getProperty(fileType: FileType): MachineProperty? {
        return if (diskMapping.containsKey(fileType)) {
            diskMapping[fileType]!!.colName
        } else {
            null
        }
    }

    public override fun onStop() {
        // Drop the play overlay when the page goes away (back/home) before the
        // display was started.  When the display was already launched the fade
        // is allowed to finish, with a safety net in case the stopped window
        // never delivers the animator's end callback.
        val transition = playTransition
        if (transition != null) {
            if (!playTransitionLaunching) {
                transition.cancel()
            } else {
                window.decorView.postDelayed({
                    if (playTransition === transition) {
                        transition.cancel()
                    }
                }, PlayTransitionOverlay.FADE_DURATION_MS + 80L)
            }
        }
        frameReturnOverlay?.let {
            Log.d(TAG, "onStop: cancelling return overlay")
            it.cancel()
        }
        frameReturnOverlay = null
        super.onStop()
    }

    public override fun onDestroy() {
        Log.d(TAG, "onDestroy: cleaning overlays")
        playTransition?.cancel()
        resetPlayTransition()
        frameReturnOverlay?.cancel()
        frameReturnOverlay = null
        DisplayFrameStore.clear()
        savePendingEditText()
        MachineController.getInstance().removeOnStatusChangeListener(this)
        MachineController.getInstance().removeOnEventListener(this)
        getMachine()?.deleteObserver(this)
        setViewListener(null)
        super.onDestroy()
    }

    private fun populateRAM() {
        // 4 MB .. 12 GB in 8 MB steps (the old list stopped at ~8 GB).
        val maxRamMb = 12 * 1024
        val arraySpinner = arrayOfNulls<String>(maxRamMb / 8 + 1)
        arraySpinner[0] = (4).toString()
        for (i in 1 until arraySpinner.size) {
            arraySpinner[i] = (i * 8).toString()
        }
        val ramAdapter =
            ArrayAdapter(this, R.layout.custom_spinner_item, arraySpinner)
        ramAdapter.setDropDownViewResource(R.layout.custom_spinner_dropdown_item)
        mRamSize.adapter = ramAdapter
        mRamSize.invalidate()
    }

    private fun populateCPUNum() {
        val arraySpinner = arrayOfNulls<String>(Config.MAX_CPU_NUM + 1)
        arraySpinner[0] = "Auto"
        for (i in 1 until arraySpinner.size) {
            arraySpinner[i] = i.toString()
        }
        val cpuNumAdapter =
            ArrayAdapter(this, R.layout.custom_spinner_item, arraySpinner)
        cpuNumAdapter.setDropDownViewResource(R.layout.custom_spinner_dropdown_item)
        mCPUNum.adapter = cpuNumAdapter
        mCPUNum.invalidate()
    }

    private fun populateAccel() {
        val labels = if (LimboApplication.arch == Config.Arch.aarch64) {
            arrayOf("None", "TCG", "KVM (disabled)")
        } else {
            accelLabels
        }
        mAccel.adapter = ArrayAdapter(this, R.layout.custom_spinner_item, labels)
    }

    /**
     * x86 / x64 target. The two values map to the existing "use32BitTarget"
     * setting that LimboEmuHomeActivity/LimboEmuActivity read at startup; the
     * native QEMU library is loaded once, so switching here only persists the
     * choice and takes effect on the next launch (the Snackbar says so).
     */
    private fun populateArch() {
        val values = arrayOf("aarch64")
        val adapter = ArrayAdapter(this, R.layout.custom_spinner_item, values)
        adapter.setDropDownViewResource(R.layout.custom_spinner_dropdown_item)
        mArch.adapter = adapter
        mArch.setSelection(0)
    }

    private fun populateThread() {
        mThread.adapter = ArrayAdapter(this, R.layout.custom_spinner_item, threadLabels)
    }

    private fun populateTbCache() {
        val values = tbCacheValues.map { it.toString() }
        mTbCache.adapter = ArrayAdapter(this, R.layout.custom_spinner_item, values)
    }

    private fun populateBootDevices() {
        val bootDevicesList = ArrayList<String>()
        bootDevicesList.add("Default")
        bootDevicesList.add("CDROM")
        bootDevicesList.add("Hard Disk")
        if (Config.enableEmulatedFloppy) {
            bootDevicesList.add("Floppy")
        }

        val bootDevAdapter =
            ArrayAdapter(this, R.layout.custom_spinner_item, bootDevicesList)
        bootDevAdapter.setDropDownViewResource(R.layout.custom_spinner_dropdown_item)
        mBootDevices.adapter = bootDevAdapter
        mBootDevices.invalidate()
    }

    private fun populateFirmware() {
        val labels = if (LimboApplication.arch == Config.Arch.aarch64) {
            arrayOf("SeaBIOS (not available on ARM64)", "UEFI (AAVMF)")
        } else {
            firmwareLabels
        }
        val firmwareAdapter =
            ArrayAdapter(this, R.layout.custom_spinner_item, labels)
        firmwareAdapter.setDropDownViewResource(R.layout.custom_spinner_dropdown_item)
        mFirmware.adapter = firmwareAdapter
        mFirmware.invalidate()
    }

    private fun populateNet() {
        val arraySpinner = arrayOf("None", "User", "TAP")
        val netAdapter = ArrayAdapter(this, R.layout.custom_spinner_item, arraySpinner)
        netAdapter.setDropDownViewResource(R.layout.custom_spinner_dropdown_item)
        mNetConfig.adapter = netAdapter
        mNetConfig.invalidate()
    }

    private fun populateVGA() {
        val arrList = ArchDefinitions.getVGAValues(this)
        val vgaAdapter = ArrayAdapter(this, R.layout.custom_spinner_item, arrList)
        vgaAdapter.setDropDownViewResource(R.layout.custom_spinner_dropdown_item)
        mVGAConfig.adapter = vgaAdapter
        mVGAConfig.invalidate()
    }

    private fun populateKeyboardLayout() {
        val arrList = ArchDefinitions.getKeyboardValues(this)
        val keyboardAdapter = ArrayAdapter(this, R.layout.custom_spinner_item, arrList)
        keyboardAdapter.setDropDownViewResource(R.layout.custom_spinner_dropdown_item)
        mKeyboard.adapter = keyboardAdapter
        mKeyboard.invalidate()
        //TODO: for now we use only English keyboard, add more layouts
        mKeyboard.setSelection(0)
    }

    private fun populateMouse() {
        val arrList = ArchDefinitions.getMouseValues(this)
        val mouseAdapter = ArrayAdapter(this, R.layout.custom_spinner_item, arrList)
        mouseAdapter.setDropDownViewResource(R.layout.custom_spinner_dropdown_item)
        mMouse.adapter = mouseAdapter
        mMouse.invalidate()
    }

    private fun populateSoundcardConfig() {
        val soundCards = ArrayList<String>()
        soundCards.add("None")
        soundCards.addAll(ArchDefinitions.getSoundcards(this))
        val sndAdapter = ArrayAdapter(this, R.layout.custom_spinner_item, soundCards)
        sndAdapter.setDropDownViewResource(R.layout.custom_spinner_dropdown_item)
        mSoundCard.adapter = sndAdapter
        mSoundCard.invalidate()
    }

    private fun populateNetDevices(nic: String?) {
        val networkCards = ArchDefinitions.getNetworkDevices(this)
        val nicCfgAdapter = ArrayAdapter(this, R.layout.custom_spinner_item, networkCards)
        nicCfgAdapter.setDropDownViewResource(R.layout.custom_spinner_dropdown_item)
        mNetworkCard.adapter = nicCfgAdapter
        mNetworkCard.invalidate()

        val pos = nicCfgAdapter.getPosition(nic)
        if (pos >= 0) {
            mNetworkCard.setSelection(pos)
        }
    }

    private fun seMachineDriveValue(fileType: FileType, diskValue: String?) {
        val spinner = getSpinner(fileType)
        if (spinner != null) {
            SpinnerAdapter.setDiskAdapterValue(spinner, diskValue)
        }
    }

    private fun populateCPUs(cpu: String?) {
        val arrList = ArchDefinitions.getCpuValues(this)
        val cpuAdapter = ArrayAdapter(this, R.layout.custom_spinner_item, arrList)
        cpuAdapter.setDropDownViewResource(R.layout.custom_spinner_dropdown_item)
        mCPU.adapter = cpuAdapter
        mCPU.invalidate()
        val pos = cpuAdapter.getPosition(cpu)
        if (pos >= 0) {
            mCPU.setSelection(pos)
        }
    }

    private fun populateMachineType(machineType: String?) {
        val arrList = ArchDefinitions.getMachineTypeValues(this)

        val machineTypeAdapter =
            ArrayAdapter(this, R.layout.custom_spinner_item, arrList)
        machineTypeAdapter.setDropDownViewResource(R.layout.custom_spinner_dropdown_item)
        mMachineType.adapter = machineTypeAdapter

        mMachineType.invalidate()
        val pos = machineTypeAdapter.getPosition(machineType)
        mMachineType.setSelection(Math.max(pos, 0))
    }

    fun populateDiskAdapter(spinner: M3ExposedDropdown, fileType: FileType, createOption: Boolean) {
        val t = Thread {
            val oldHDs = MachineFilePaths.getRecentFilePaths(fileType)
            val arraySpinner = ArrayList<String>()
            arraySpinner.add("None")
            if (createOption) {
                arraySpinner.add("New")
            }
            arraySpinner.add(getString(R.string.open))
            val index = arraySpinner.size
            if (oldHDs != null) {
                for (file in oldHDs) {
                    if (file != null) {
                        arraySpinner.add(file)
                    }
                }
            }
            Handler(Looper.getMainLooper()).post {
                val adapter = SpinnerAdapter(
                    this,
                    R.layout.custom_spinner_item,
                    arraySpinner,
                    index
                )
                adapter.setDropDownViewResource(R.layout.custom_spinner_dropdown_item)
                spinner.adapter = adapter
                spinner.invalidate()
            }
        }
        t.start()
    }

    public override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        invalidateOptionsMenu()
        applyFabOrientation()
        // A return overlay carrying the old orientation/rects must not survive.
        frameReturnOverlay?.let {
            Log.d(TAG, "onConfigurationChanged: cancelling return overlay")
            it.cancel()
        }
        frameReturnOverlay = null
        if (playTransition == null) {
            if (::mHeroIcon.isInitialized) {
                mHeroIcon.alpha = 1f
            }
            if (::mStart.isInitialized) {
                mStart.alpha = 1f
            }
            if (::mHeroContainer.isInitialized) {
                mHeroContainer.translationY = 0f
            }
        }
        // The BottomSheet height/expandedOffset were computed for the previous
        // orientation.  With the shorter landscape content they can place the
        // whole sheet (and all configuration cards) off-screen, which reads as
        // an empty configuration page.  Recompute after the new layout pass.
        val content = findViewById<View>(R.id.config_content) ?: return
        content.postOnAnimation {
            if (isFinishing || isDestroyed) {
                return@postOnAnimation
            }
            Log.d(
                TAG,
                "onConfigurationChanged: relayout landscape=${resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE} " +
                        "content=${content.width}x${content.height} " +
                        "hero=${if (::mHeroContainer.isInitialized) mHeroContainer.height else -1} " +
                        "sheet=${if (::mConfigSheet.isInitialized) mConfigSheet.height else -1}"
            )
            layoutConfigSheet()
            // Heal a stale hero translation even if the sheet callback did not
            // fire during the configuration change.
            if (::mSheetBehavior.isInitialized && ::mHeroContainer.isInitialized) {
                val expanded = mSheetBehavior.state == BottomSheetBehavior.STATE_EXPANDED ||
                        mSheetBehavior.state == BottomSheetBehavior.STATE_HALF_EXPANDED
                mHeroContainer.translationY = heroSheetOffset(if (expanded) 1f else 0f)
            }
        }
    }

    /** Landscape is too short for a vertical stack of mini FABs. */
    private fun applyFabOrientation() {
        if (!::mControlActions.isInitialized) {
            return
        }
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        (mControlActions as LinearLayout).orientation =
            if (landscape) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        val gap = (12 * resources.displayMetrics.density).toInt()
        for (i in 0 until mControlActions.childCount) {
            val child = mControlActions.getChildAt(i)
            val params = child.layoutParams as LinearLayout.LayoutParams
            params.bottomMargin = if (landscape) 0 else gap
            params.marginEnd = if (landscape) gap else 0
            child.layoutParams = params
        }
    }

    public override fun onPrepareOptionsMenu(menu: Menu): Boolean {
        // The configuration screen only exposes the machine name and the back
        // button in its toolbar; all actions live in the navigation drawer.
        menu.clear()
        return true
    }

    public override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            if (this::configDrawer.isInitialized && configDrawer.isDrawerOpen(configNav)) {
                configDrawer.closeDrawers()
            } else {
                finish()
            }
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    private fun showSettings() {
        val i = Intent(this, LimboSettingsManager::class.java)
        startActivity(i)
    }

    fun promptDeleteMachine() {
        if (getMachine() == null) {
            SnackbarUtils.showShort(this, getString(R.string.NoMachineSelected))
            return
        }
        if (MachineController.getInstance().isRunning()) {
            SnackbarUtils.showShort(this, getString(R.string.VMRunning))
            return
        }
        M3Dialogs.builder(this)
            .setTitle(getString(R.string.DeleteVM) + ": " + getMachine()!!.name)
            .setMessage(R.string.deleteVMWarning)
            .setPositiveButton(getString(android.R.string.yes)) { _, _ ->
                onDeleteMachine()
            }.setNegativeButton(getString(android.R.string.no)) { _, _ ->
            }.show()
    }

    fun promptDiscardVMState() {
        M3Dialogs.builder(this).setTitle(R.string.discardVMState)
            .setMessage(R.string.discardVMInstructions)
            .setPositiveButton(android.R.string.yes) { _, _ ->
                notifyFieldChange(MachineProperty.PAUSED, 0)
                changeStatus(MachineStatus.Ready)
                enableNonRemovableDeviceOptions(true)
                enableRemovableDeviceOptions(true)
            }.setNegativeButton(getString(android.R.string.no)) { _, _ ->
            }.show()
    }

    /**
     * Back closes the configuration drawer first and otherwise finishes this
     * page, returning to the machine list.  Registered through
     * OnBackPressedDispatcher so it runs for both the legacy back key and the
     * predictive back gesture (API 33+).  It no longer calls
     * moveTaskToBack(), which used to push the whole task to the background
     * and looked like the app had quit.
     */
    private fun registerM3BackHandler() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (this@LimboActivity::configDrawer.isInitialized &&
                    configDrawer.isDrawerOpen(configNav)
                ) {
                    configDrawer.closeDrawers()
                } else {
                    finish()
                }
            }
        })
    }

    /**
     * Closes the config page.
     *
     * When a hero return flight is possible (the page is the machine
     * configuration screen opened from the list) the current hero geometry is
     * published for HomeActivity, which plays the reverse flight as soon as it
     * is resumed.  In that case the generic M3 close transition (zoom out +
     * cross-fade, 220ms) is *not* played: it animates the whole window,
     * including a 0.92x scale on the page below, which would draw the returning
     * hero twice and move the row targets the flight is aiming at.  The flight
     * itself is the close transition for this one path; every other finish
     * (settings, display page, delete dialogs, ...) keeps the M3 close.
     */
    override fun finish() {
        val heroReturns = publishHeroReturnSnapshot()
        // Register the close transition for this finish explicitly: the hero
        // flight replaces the M3 close, and without a hero there is nothing to
        // fly, so the M3 close is restored (it may have been replaced in
        // onCreate).
        if (heroReturns) {
            LimboActivityCommon.configureInstantCloseTransition(this)
        } else {
            LimboActivityCommon.configureM3CloseTransition(this)
        }
        super.finish()
        if (heroReturns) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                // API < 34 fallback: no window animation, the flight is the
                // transition.
                @Suppress("DEPRECATION")
                overridePendingTransition(0, 0)
            }
        } else {
            LimboActivityCommon.applyPendingM3CloseTransition(this)
        }
    }

    /**
     * Snapshots the on-screen rect and look of the three hero elements
     * (icon card, machine name, status icon) and publishes them for
     * HomeActivity, which flies overlay copies back to the list row.
     *
     * @return true when a snapshot was published (the caller then skips the
     *         window close transition), false when the hero is not available
     *         and the normal close animation should run.
     */
    private fun publishHeroReturnSnapshot(): Boolean {
        if (heroReturnPublished) {
            return true
        }
        if (skipHeroReturn) {
            return false
        }
        if (!::mHeroIcon.isInitialized || !::mHeroName.isInitialized ||
            !::mHeroStatusIcon.isInitialized
        ) {
            return false
        }
        val name = machineName
        if (name.isNullOrEmpty()) {
            return false
        }
        // Current position, not the layout position: the hero is nudged down
        // while the config sheet is collapsed (see setupConfigSheet()) and the
        // flight has to start exactly where the user sees the elements.
        val iconRect = HeroTransfer.screenRect(mHeroIcon) ?: return false
        val nameRect = HeroTransfer.textScreenRect(mHeroName) ?: return false
        val statusRect = HeroTransfer.screenRect(mHeroStatusIcon)
        val playIconSize = (mHeroIcon.getChildAt(0) as? View)?.width ?: 0
        if (playIconSize <= 0) {
            return false
        }
        HeroTransfer.publish(
            HeroTransfer.Snapshot(
                machineName = name,
                iconRect = iconRect,
                nameRect = nameRect,
                statusRect = statusRect,
                iconRadius = mHeroIcon.radius,
                playIconSize = playIconSize,
                nameTextSize = mHeroName.textSize
            )
        )
        heroReturnPublished = true
        return true
    }

    public override fun onPause() {
        configResumed = false
        // The page is not visible any more: an in-flight return overlay must
        // not be kept around (it could otherwise cover the page on the next
        // resume if its animator was interrupted).
        frameReturnOverlay?.let {
            Log.d(TAG, "onPause: cancelling return overlay")
            it.cancel()
        }
        frameReturnOverlay = null
        val currentView = currentFocus
        if (currentView is EditText) {
            currentView.isFocusable = false
        }
        super.onPause()
    }

    public override fun onResume() {
        super.onResume()
        configResumed = true
        Log.d(
            TAG,
            "onResume: pendingReturn=$displayReturnPending " +
                    "returnOverlay=${frameReturnOverlay != null} " +
                    "playTransition=${playTransition != null} " +
                    "heroAlpha=${if (::mHeroIcon.isInitialized) mHeroIcon.alpha else -1f}"
        )
        // Defensive: no reverse overlay may survive a previous resume cycle.
        if (frameReturnOverlay != null) {
            Log.d(TAG, "onResume: dropping stale return overlay")
            frameReturnOverlay?.cancel()
            frameReturnOverlay = null
        }
        // Heal the source views if a forward flight was interrupted before its
        // onDone (they are hidden at the start of the play transition).
        if (playTransition == null) {
            if (::mHeroIcon.isInitialized) {
                mHeroIcon.alpha = 1f
            }
            if (::mStart.isInitialized) {
                mStart.alpha = 1f
            }
        }
        // Rotation while the display was in front may have changed the
        // configuration without this stopped page recomputing its BottomSheet:
        // with the shorter landscape content the stale height/expandedOffset
        // can push the whole card sheet off-screen.  Detect a size change and
        // recompute once the new layout exists.
        val content = findViewById<View>(R.id.config_content)
        if (content != null &&
            (content.width != sheetLayoutWidth || content.height != sheetLayoutHeight)
        ) {
            Log.d(
                TAG,
                "onResume: content resized ${content.width}x${content.height} " +
                        "(was ${sheetLayoutWidth}x${sheetLayoutHeight}), recomputing sheet"
            )
            content.post {
                if (!isFinishing && !isDestroyed) {
                    layoutConfigSheet()
                    if (::mSheetBehavior.isInitialized && ::mHeroContainer.isInitialized) {
                        val expanded =
                            mSheetBehavior.state == BottomSheetBehavior.STATE_EXPANDED ||
                                    mSheetBehavior.state == BottomSheetBehavior.STATE_HALF_EXPANDED
                        mHeroContainer.translationY =
                            heroSheetOffset(if (expanded) 1f else 0f)
                    }
                }
            }
        }
        if (displayReturnPending) {
            displayReturnPending = false
            scheduleDisplayReturn()
        }
        Handler(Looper.getMainLooper()).postDelayed({
            updateValues()
        }, 1000)
    }

    private fun updateValues() {
        val t = Thread {
            runOnUiThread {
                changeStatus(MachineController.getInstance().getCurrStatus())
                updateRemovableDiskValues()
                updateSummary()
            }
        }
        t.start()
    }

    private fun updateRemovableDiskValues() {
        if (getMachine() != null) {
            disableRemovableDiskListeners()
            updateDrive(FileType.CDROM, getMachine()!!.cdImagePath)
            updateDrive(FileType.FDA, getMachine()!!.fdaImagePath)
            updateDrive(FileType.FDB, getMachine()!!.fdbImagePath)
            updateDrive(FileType.SD, getMachine()!!.sdImagePath)
            enableRemovableDiskListeners()
        }
    }

    fun isLandscapeOrientation(activity: Activity): Boolean {
        val display: Display = activity.windowManager.defaultDisplay
        val screenSize = Point()
        display.getSize(screenSize)
        return screenSize.x >= screenSize.y
    }

    override fun onMachineStatusChanged(machine: Machine?, status: MachineStatus?, o: Any?) {
        when (status) {
            MachineStatus.SaveFailed -> LimboActivityCommon.promptPausedErrorVM(
                this, o as String?, viewListener!!
            )
            MachineStatus.SaveCompleted -> LimboActivityCommon.promptPausedVM(
                this, viewListener!!
            )
            else -> changeStatus(status)
        }
    }

    override fun onEvent(machine: Machine?, event: MachineController.Event?, o: Any?) {
        when (event) {
            MachineController.Event.MachineCreateFailed -> {
                if (o is Int) {
                    SnackbarUtils.showShort(this, getString(o))
                } else if (o is String) {
                    SnackbarUtils.showShort(this, o)
                }
            }
            MachineController.Event.MachineLoaded -> loadMachine()
            MachineController.Event.MachineContinued -> {
                Handler(Looper.getMainLooper()).postDelayed({
                    invalidateOptionsMenu()
                    changeStatus(MachineController.getInstance().getCurrStatus())
                }, 1000)
            }
            MachineController.Event.MachinesImported ->
                onMachinesImported(o as ArrayList<Machine>)
            else -> {
            }
        }
        runOnUiThread {
            updateSummary()
        }
    }

    private fun onMachinesImported(machines: ArrayList<Machine>) {
        populateAttributesUI()
        setupMiscOptions()
        setupNonRemovableDiskListeners()
        enableRemovableDiskListeners()
        updateFavAdapters()
        LimboActivityCommon.promptMachinesImported(this, machines)
    }

    private fun updateFavAdapters() {
        mHDA.adapter.count
        mHDB.adapter.count
        mHDC.adapter.count
        mHDD.adapter.count
        mCD.adapter.count
        mFDA.adapter.count
        mFDB.adapter.count
        mSD.adapter.count
        mKernel.adapter.count
        mInitrd.adapter.count
    }

    override fun update(observable: Observable?, o: Any?) {
        runOnUiThread {
            val params = o as Array<*>
            if (params[0] is MachineProperty) {
                val property = params[0] as MachineProperty
            }
            updateSummary()
        }
    }

    fun notifyFieldChange(property: MachineProperty?, value: Any?) {
        if (viewListener != null) {
            viewListener!!.onFieldChange(property, value)
        }
    }

    fun notifyAction(action: MachineAction?, value: Any?) {
        if (viewListener != null) {
            viewListener!!.onAction(action, value)
        }
    }

    private fun getSpinnerValue(spinner: M3ExposedDropdown, position: Int): String? {
        return (spinner.adapter as ArrayAdapter<*>).getItem(position) as String?
    }

    private fun setupSpinner(spinner: M3ExposedDropdown, onSelected: (position: Int) -> Unit) {
        spinner.setOnItemSelectedListener(onSelected)
    }

    /**
     * Shows/hides the TCG-only rows ("Thread:" and "TB Cache:") and animates the
     * layout change when asked. Both disappear for KVM and "none".
     */
    private fun setThreadRowVisible(visible: Boolean, animate: Boolean) {
        if (!::mThreadRow.isInitialized || !::mTbCacheRow.isInitialized ||
            !::mBoardDetails.isInitialized
        ) {
            return
        }
        val target = if (visible) View.VISIBLE else View.GONE
        if (mThreadRow.visibility == target && mTbCacheRow.visibility == target) {
            return
        }
        if (animate && mBoardDetails is ViewGroup) {
            TransitionManager.beginDelayedTransition(
                mBoardDetails as ViewGroup, AutoTransition().setDuration(180)
            )
        }
        mThreadRow.visibility = target
        mTbCacheRow.visibility = target
    }

    class DiskInfo(
        @JvmField var spinner: M3ExposedDropdown,
        @JvmField var enableCheckBox: CheckBox?,
        @JvmField var colName: MachineProperty
    )

    companion object {
        private const val TAG = "LimboActivity"
        private const val HERO_START_DELAY = 110L
        private const val HERO_MOTION_DURATION = 300L

        /**
         * Delay before the display -> config reverse flight: the display page
         * uses a 220 ms M3 close transition (the config window is scaled during
         * it), so the overlay must start after that to keep its geometry.
         */
        private const val DISPLAY_RETURN_DELAY_MS = 240L

        /**
         * Config bottom sheet: expanded height as a fraction of the content
         * height (0.5 = about half the page; move to a dimen/constant to tune).
         */
        private const val CONFIG_SHEET_HEIGHT_FRACTION = 0.5f
        /**
         * How far the hero follows the sheet, in dp: pushed down by this much
         * while the sheet is collapsed, back to rest when it is expanded.
         */
        private const val CONFIG_HERO_SHEET_SHIFT_DP = 16f
        /** Minimum dp kept between the hero bottom and the expanded sheet top. */
        private const val CONFIG_SHEET_HERO_GAP_DP = 8f
        private const val REQUEST_WRITE_ACCESS = 9101

        private const val HELP = 0
        private const val QUIT = 1
        private const val INSTALL = 2
        private const val DELETE = 3
        private const val EXPORT = 4
        private const val IMPORT = 5
        private const val CHANGELOG = 6
        private const val LICENSE = 7
        private const val VIEWLOG = 8
        private const val CREATE = 9
        private const val DISCARD_VM_STATE = 11
        private const val SETTINGS = 13
        private const val IMPORT_BIOS_FILE = 15

        // disk mapping
        private val diskMapping = Hashtable<FileType, DiskInfo>()

        private var libLoaded = false
    }
}
