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
package com.linnext.idea.kt.machine

import android.app.Activity
import android.content.DialogInterface
import android.util.Log
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.linnext.emu.lib.R
import com.linnext.idea.kt.dialog.M3Dialogs
import com.linnext.idea.kt.files.FileUtils
import com.linnext.idea.kt.machine.Machine.FileType
import com.linnext.idea.kt.main.Config
import com.linnext.idea.kt.main.LimboFileManager
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.util.ArrayList
import java.util.Hashtable

object MachineImporter {
    private const val TAG = "MachineImporter"

    private fun getVMsFromFile(importFilePath: String?): ArrayList<Machine> {
        val machines = ArrayList<Machine>()
        var buffreader: BufferedReader? = null
        var instream: InputStream? = null
        try {
            Log.d(TAG, "Import file: $importFilePath")
            val stream = FileUtils.getStreamFromFilePath(importFilePath!!)
            instream = stream
            val reader = BufferedReader(InputStreamReader(stream))
            buffreader = reader
            val attrs = Hashtable<Int, String>()

            var line: String? = reader.readLine()
            val headers = line!!.split(",")
            for (i in headers.indices) {
                attrs[i] = headers[i].replace("\"", "")
            }

            while (line != null) {
                line = reader.readLine()
                if (line == null) {
                    break
                }
                // Parse
                val machineAttr = line.split(
                    Regex(",(?=(?:[^\"]*\"[^\"]*\")*[^\"]*$)"), -1
                )
                val mach = Machine(machineAttr[0], false)
                for (i in machineAttr.indices) {
                    if (machineAttr[i] == "\"null\"") {
                        continue
                    }
                    when (attrs[i]!!) {
                        "MACHINE_NAME" -> mach.name = machineAttr[i].replace("\"", "")
                        "PAUSED" -> mach.paused =
                            Integer.parseInt(machineAttr[i].replace("\"", ""))
                        // Arch
                        "ARCH" -> mach.arch = machineAttr[i].replace("\"", "")
                        "MACHINETYPE" -> mach.machineType =
                            machineAttr[i].replace("\"", "")
                        "CPU" -> mach.cpu = machineAttr[i].replace("\"", "")
                        "CPUNUM" -> mach.cpuNum =
                            Integer.parseInt(machineAttr[i].replace("\"", ""))
                        "MEMORY" -> mach.memory =
                            Integer.parseInt(machineAttr[i].replace("\"", ""))

                        // Storage
                        "HDA" -> mach.hdaImagePath = machineAttr[i].replace("\"", "")
                        "HDB" -> mach.hdbImagePath = machineAttr[i].replace("\"", "")
                        "HDC" -> mach.hdcImagePath = machineAttr[i].replace("\"", "")
                        "HDD" -> mach.hddImagePath = machineAttr[i].replace("\"", "")
                        "SHARED_FOLDER" -> mach.sharedFolderPath =
                            machineAttr[i].replace("\"", "")
                        "SHARED_FOLDER_MODE" -> mach.shared_folder_mode =
                            Integer.parseInt(machineAttr[i].replace("\"", ""))

                        // Removable Media
                        "CDROM" -> mach.cdImagePath = machineAttr[i].replace("\"", "")
                        "FDA" -> mach.fdaImagePath = machineAttr[i].replace("\"", "")
                        "FDB" -> mach.fdbImagePath = machineAttr[i].replace("\"", "")
                        "SD" -> mach.sdImagePath = machineAttr[i].replace("\"", "")

                        "HDA_INTERFACE" -> mach.hdaInterface =
                            machineAttr[i].replace("\"", "")
                        "HDB_INTERFACE" -> mach.hdbInterface =
                            machineAttr[i].replace("\"", "")
                        "HDC_INTERFACE" -> mach.hdcInterface =
                            machineAttr[i].replace("\"", "")
                        "HDD_INTERFACE" -> mach.hddInterface =
                            machineAttr[i].replace("\"", "")
                        "CDROM_INTERFACE" -> mach.cdInterface =
                            machineAttr[i].replace("\"", "")

                        // Misc
                        "VGA" -> mach.vga = machineAttr[i].replace("\"", "")
                        "FIRMWARE" -> mach.firmware = machineAttr[i].replace("\"", "")
                        "SOUNDCARD" -> mach.soundCard =
                            machineAttr[i].replace("\"", "")
                        "NETCONFIG" -> mach.network =
                            machineAttr[i].replace("\"", "")
                        "NICCONFIG" -> mach.networkCard =
                            machineAttr[i].replace("\"", "")
                        "HOSTFWD" -> mach.hostFwd =
                            machineAttr[i].replace("\"", "")
                        "GUESTFWD" -> mach.guestFwd =
                            machineAttr[i].replace("\"", "")

                        // Other
                        "ACCEL" -> mach.accel =
                            machineAttr[i].replace("\"", "")
                        "THREAD" -> mach.thread =
                            machineAttr[i].replace("\"", "")
                        "TB_CACHE" -> mach.tbCache =
                            Integer.parseInt(machineAttr[i].replace("\"", ""))
                        "DISABLE_FD_BOOT_CHK" -> mach.disableFdBootChk =
                            Integer.parseInt(machineAttr[i].replace("\"", ""))

                        // Boot Settings
                        "BOOT_CONFIG" -> mach.bootDevice =
                            machineAttr[i].replace("\"", "")
                        "KERNEL" -> mach.kernel = machineAttr[i].replace("\"", "")
                        "INITRD" -> mach.initRd = machineAttr[i].replace("\"", "")
                        "APPEND" -> mach.append = machineAttr[i].replace("\"", "")

                        // Extra Params
                        "EXTRA_PARAMS" -> mach.extraParams =
                            machineAttr[i].replace("\"", "")

                        // Peripherals
                        "MOUSE" -> mach.mouse = machineAttr[i].replace("\"", "")
                        "KEYBOARD" -> mach.keyboard =
                            machineAttr[i].replace("\"", "")
                        "ENABLE_MTTCG" -> if (Integer.parseInt(machineAttr[i].replace("\"", "")) == 1) {
                            mach.thread = "multi"
                        }
                        "ENABLE_KVM" -> if (Integer.parseInt(machineAttr[i].replace("\"", "")) == 1) {
                            mach.accel = "kvm"
                        }
                    }
                }
                Log.d(TAG, "Adding Machine: " + mach.name)
                machines.add(mach)
            }
        } catch (ex: Exception) {
            ex.printStackTrace()
        } finally {
            try {
                buffreader?.close()
            } catch (e: IOException) {
                e.printStackTrace()
            }
            try {
                instream?.close()
            } catch (e: IOException) {
                e.printStackTrace()
            }
            try {
                if (importFilePath != null) {
                    FileUtils.closeFileDescriptor(importFilePath)
                }
            } catch (e: IOException) {
                e.printStackTrace()
            }
        }

        return machines
    }

    @JvmStatic
    fun promptImportMachines(activity: Activity) {
        val alertDialog: AlertDialog = M3Dialogs.builder(activity).create()
        alertDialog.setTitle(activity.getString(R.string.ImportMachines))

        val mLayout = LinearLayout(activity)
        mLayout.orientation = LinearLayout.VERTICAL
        mLayout.setPadding(20, 20, 20, 20)

        val imageNameView = TextView(activity)
        imageNameView.visibility = View.VISIBLE
        imageNameView.text = activity.resources.getString(R.string.importInstructions)

        val searchViewParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        mLayout.addView(imageNameView, searchViewParams)
        alertDialog.setView(mLayout)

        alertDialog.setButton(
            DialogInterface.BUTTON_POSITIVE,
            activity.getString(R.string.Ok)
        ) { _, _ -> promptForImportDir(activity) }
        alertDialog.setButton(
            DialogInterface.BUTTON_NEGATIVE,
            activity.getString(R.string.Cancel)
        ) { _, _ -> alertDialog.dismiss() }
        alertDialog.setOnCancelListener { alertDialog.dismiss() }
        alertDialog.show()
    }

    private fun promptForImportDir(activity: Activity) {
        Thread {
            LimboFileManager.browse(
                activity,
                FileType.IMPORT_FILE,
                Config.OPEN_IMPORT_FILE_REQUEST_CODE
            )
        }.start()
    }

    @JvmStatic
    fun importMachines(importFilePath: String?): ArrayList<Machine> {
        val machines = getVMsFromFile(importFilePath)
        for (machine in machines) {
            val openHelper = MachineOpenHelper.getInstance()!!
            if (openHelper.getMachine(machine.name) != null) {
                openHelper.deleteMachine(machine)
            }
            openHelper.insertMachine(machine)
        }
        return machines
    }
}
