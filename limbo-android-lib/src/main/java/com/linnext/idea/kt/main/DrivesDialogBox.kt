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
import android.app.Dialog
import android.content.DialogInterface
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.view.WindowManager
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import com.linnext.idea.kt.ui.M3ExposedDropdown
import com.linnext.emu.lib.R
import com.linnext.idea.kt.machine.Machine
import com.linnext.idea.kt.machine.Machine.FileType
import com.linnext.idea.kt.machine.MachineAction
import com.linnext.idea.kt.machine.MachineController
import com.linnext.idea.kt.machine.MachineFilePaths
import com.linnext.idea.kt.machine.MachineProperty
import com.linnext.idea.kt.ui.SpinnerAdapter
import java.util.ArrayList
import java.util.Observable
import java.util.Observer

/** A simple custom dialog that serves as a way to change removable drives for Limbo.
 * This class communicates passively with the ViewController which observes for changes on the ui.
 */
class DrivesDialogBox(
    activity: Activity,
    theme: Int,
    private val currMachine: Machine
) : Dialog(activity, theme), Observer {

    private val activity = activity

    private lateinit var mCD: M3ExposedDropdown

    private lateinit var mFDA: M3ExposedDropdown

    private lateinit var mSD: M3ExposedDropdown

    private lateinit var mFDB: M3ExposedDropdown

    private lateinit var mCDLayout: LinearLayout

    private lateinit var mFDALayout: LinearLayout

    private lateinit var mFDBLayout: LinearLayout

    private lateinit var mSDLayout: LinearLayout

    @JvmField
    var fileType: FileType? = null

    private var viewListener: ViewListener? = null

    init {
        window!!.setFlags(
            WindowManager.LayoutParams.FLAG_DIM_BEHIND,
            WindowManager.LayoutParams.FLAG_DIM_BEHIND
        )
        setContentView(R.layout.dev_dialog)
        setTitle(R.string.RemovableDrives)
        getWidgets()
        initUI()
        setupController()
        setOnDismissListener {
            setViewListener(null)
            MachineController.getInstance().getMachine()!!.deleteObserver(this)
        }
        MachineController.getInstance().getMachine()!!.addObserver(this)
    }

    private fun setupController() {
        setViewListener(LimboApplication.getViewListener())
    }

    fun setViewListener(viewListener: ViewListener?) {
        this.viewListener = viewListener
    }

    override fun onBackPressed() {
        dismiss()
    }

    private fun getWidgets() {
        mCD = findViewById(R.id.cdromimgval)
        mCDLayout = findViewById(R.id.cdromimgl)

        mFDA = findViewById(R.id.floppyimgval)
        mFDALayout = findViewById(R.id.floppyimgl)

        mFDB = findViewById(R.id.floppybimgval)
        mFDBLayout = findViewById(R.id.floppybimgl)

        mSD = findViewById(R.id.sdimgval)
        mSDLayout = findViewById(R.id.sdimgl)
    }

    private fun setupListeners() {
        setupListener(mCD, MachineProperty.CDROM, FileType.CDROM)
        setupListener(mFDA, MachineProperty.FDA, FileType.FDA)
        setupListener(mFDB, MachineProperty.FDB, FileType.FDB)
        setupListener(mSD, MachineProperty.SD, FileType.SD)
    }

    private fun setupListener(
        spinner: M3ExposedDropdown,
        machineDrive: MachineProperty,
        fileType: FileType
    ) {
        spinner.setOnItemSelectedListener { position ->
            setDriveValue(spinner, position, machineDrive, fileType)
        }
    }

    private fun setDriveValue(
        spinner: M3ExposedDropdown,
        position: Int,
        driveLabel: MachineProperty,
        filetype: FileType
    ) {
        val diskValue = (spinner.adapter as ArrayAdapter<*>).getItem(position) as String?
        if (position == 0) {
            notifyFieldChange(
                MachineProperty.REMOVABLE_DRIVE,
                arrayOf<Any?>(driveLabel, "")
            )
        } else if (position == 1) {
            this.fileType = filetype
            LimboFileManager.browse(activity, filetype, Config.OPEN_IMAGE_FILE_REQUEST_CODE)
            spinner.setSelection(0)
        } else if (position > 1) {
            notifyFieldChange(
                MachineProperty.REMOVABLE_DRIVE,
                arrayOf<Any?>(driveLabel, diskValue)
            )
        }
    }

    fun populateDiskAdapter(
        spinner: M3ExposedDropdown,
        fileType: FileType,
        createOption: Boolean,
        value: String?
    ) {
        val t = Thread {
            val oldHDs = MachineFilePaths.getRecentFilePaths(fileType)
            val arraySpinner = ArrayList<String>()
            arraySpinner.add("None")
            if (createOption) {
                arraySpinner.add("New")
            }
            arraySpinner.add(activity.getString(R.string.open))
            val index = arraySpinner.size
            for (file in oldHDs) {
                if (file != null) {
                    arraySpinner.add(file)
                }
            }
            Handler(Looper.getMainLooper()).post {
                val adapter = SpinnerAdapter(
                    activity,
                    R.layout.custom_spinner_item,
                    arraySpinner,
                    index
                )
                adapter.setDropDownViewResource(R.layout.custom_spinner_dropdown_item)
                spinner.adapter = adapter
                spinner.invalidate()
                setDiskValue(spinner, value)
            }
        }
        t.start()
    }

    private fun initUI() {
        val thread = Thread {
            if (currMachine.isEnableCDROM) {
                populateDiskAdapter(mCD, FileType.CDROM, false, currMachine.cdImagePath)
            } else {
                mCDLayout.visibility = View.GONE
            }
            if (currMachine.isEnableFDA) {
                populateDiskAdapter(mFDA, FileType.FDA, false, currMachine.fdaImagePath)
            } else {
                mFDALayout.visibility = View.GONE
            }
            if (currMachine.isEnableFDB) {
                populateDiskAdapter(mFDB, FileType.FDB, false, currMachine.fdbImagePath)
            } else {
                mFDBLayout.visibility = View.GONE
            }
            if (currMachine.isEnableSD) {
                populateDiskAdapter(mSD, FileType.SD, false, currMachine.cdImagePath)
            } else {
                mSDLayout.visibility = View.GONE
            }
            Handler(Looper.getMainLooper()).postDelayed({
                setupListeners()
            }, 500)
        }
        thread.priority = Thread.MIN_PRIORITY
        thread.start()
    }

    fun setDriveAttr(fileType: FileType?, file: String?) {
        notifyAction(MachineAction.INSERT_FAV, arrayOf<Any?>(file, fileType))
        if (fileType == FileType.CDROM && file != null && file.trim() != "") {
            notifyFieldChange(MachineProperty.CDROM, file)
            setSpinnerValue(mCD, file)
        } else if (fileType == FileType.SD && file != null && file.trim() != "") {
            notifyFieldChange(MachineProperty.SD, file)
            setSpinnerValue(mSD, file)
        } else if (file != null && file.trim() != "" && fileType == FileType.FDA) {
            notifyFieldChange(MachineProperty.FDA, file)
            setSpinnerValue(mFDA, file)
        } else if (file != null && file.trim() != "" && fileType == FileType.FDB) {
            notifyFieldChange(MachineProperty.FDB, file)
            setSpinnerValue(mFDB, file)
        }
    }

    private fun setSpinnerValue(spinner: M3ExposedDropdown, value: String?) {
        Handler(Looper.getMainLooper()).post {
            val position = SpinnerAdapter.getItemPosition(spinner, value)
            if (position < 0 && value != null) {
                SpinnerAdapter.addItem(spinner, value)
            }
            setDiskValue(spinner, value)
            val res = spinner.selectedItemPosition
            if (res == 1) {
                spinner.setSelection(0)
            }
        }
    }

    private fun setDiskValue(spinner: M3ExposedDropdown?, value: String?) {
        activity.runOnUiThread {
            if (spinner != null) {
                val pos = SpinnerAdapter.getItemPosition(spinner, value)
                if (pos > 1) {
                    spinner.setSelection(pos)
                } else {
                    spinner.setSelection(0)
                }
            }
        }
    }

    fun notifyFieldChange(property: MachineProperty?, value: Any?) {
        viewListener?.onFieldChange(property, value)
    }

    fun notifyAction(action: MachineAction?, value: Any?) {
        viewListener?.onAction(action, value)
    }

    override fun update(observable: Observable?, o: Any?) {
        val params = o as Array<*>
        val property = params[0] as MachineProperty
        val value = params[1]
        //XXX: if the executor is not able to change the drive then we reset the spinner
        when (property) {
            MachineProperty.CDROM -> if (value == null) {
                setDiskValue(mCD, "")
            }
            MachineProperty.FDA -> if (value == null) {
                setDiskValue(mFDA, "")
            }
            MachineProperty.FDB -> if (value == null) {
                setDiskValue(mFDB, "")
            }
            MachineProperty.SD -> if (value == null) {
                setDiskValue(mSD, "")
            }
            else -> {
            }
        }
    }
}
