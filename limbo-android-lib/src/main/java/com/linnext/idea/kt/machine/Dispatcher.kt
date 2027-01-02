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

import com.linnext.idea.kt.main.ViewListener
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Dispatcher is responsible for routing user actions and field changes to the backend machine
 * controller preventing direct write access to the model. The Activities can be notified directly by
 * the model and update their views directly.
 */
class Dispatcher private constructor() : ViewListener {
    private val dispatcher: ExecutorService = Executors.newFixedThreadPool(1)

    private fun setDriveValue(diskFileType: MachineProperty?, drivePath: String?) {
        when (diskFileType) {
            MachineProperty.HDA -> {
                getMachine()!!.hdaImagePath = drivePath
                MachineFilePaths.insertRecentFilePath(Machine.FileType.HDA, drivePath)
            }
            MachineProperty.HDB -> {
                getMachine()!!.hdbImagePath = drivePath
                MachineFilePaths.insertRecentFilePath(Machine.FileType.HDB, drivePath)
            }
            MachineProperty.HDC -> {
                getMachine()!!.hdcImagePath = drivePath
                MachineFilePaths.insertRecentFilePath(Machine.FileType.HDC, drivePath)
            }
            MachineProperty.HDD -> {
                getMachine()!!.hddImagePath = drivePath
                MachineFilePaths.insertRecentFilePath(Machine.FileType.HDD, drivePath)
            }
            MachineProperty.SHARED_FOLDER -> {
                getMachine()!!.sharedFolderPath = drivePath
                MachineFilePaths.insertRecentFilePath(
                    Machine.FileType.SHARED_DIR, drivePath
                )
            }
            else -> {
            }
        }
        when (diskFileType) {
            MachineProperty.CDROM -> {
                MachineController.getInstance().changeRemovableDevice(diskFileType, drivePath)
                MachineFilePaths.insertRecentFilePath(Machine.FileType.CDROM, drivePath)
            }
            MachineProperty.FDA -> {
                MachineFilePaths.insertRecentFilePath(Machine.FileType.FDA, drivePath)
                MachineController.getInstance().changeRemovableDevice(diskFileType, drivePath)
            }
            MachineProperty.FDB -> {
                MachineController.getInstance().changeRemovableDevice(diskFileType, drivePath)
                MachineFilePaths.insertRecentFilePath(Machine.FileType.FDB, drivePath)
            }
            MachineProperty.SD -> {
                MachineController.getInstance().changeRemovableDevice(diskFileType, drivePath)
                MachineFilePaths.insertRecentFilePath(Machine.FileType.SD, drivePath)
            }
            else -> {
            }
        }
    }

    private fun changeMouse(mouseCfg: String) {
        val mouseDB = mouseCfg.split(" ")[0]
        getMachine()!!.mouse = mouseDB
    }

    private fun setMachineEnableDevice(machineProperty: MachineProperty?, isChecked: Boolean) {
        when (machineProperty) {
            MachineProperty.CDROM -> getMachine()!!.isEnableCDROM = isChecked
            MachineProperty.FDA -> getMachine()!!.isEnableFDA = isChecked
            MachineProperty.FDB -> getMachine()!!.isEnableFDB = isChecked
            MachineProperty.SD -> getMachine()!!.isEnableSD = isChecked
            else -> {
            }
        }
    }

    private fun setCpuNum(cpuNum: Int) {
        getMachine()!!.cpuNum = cpuNum
    }

    override fun onFieldChange(property: MachineProperty?, value: Any?) {
        dispatcher.submit(Runnable { requestFieldChange(property, value) })
    }

    private fun requestFieldChange(property: MachineProperty?, value: Any?) {
        if (getMachine() == null) {
            return
        }

        when (property) {
            MachineProperty.DRIVE_ENABLED -> setDriveEnabled(value)
            MachineProperty.NON_REMOVABLE_DRIVE -> setDrive(value)
            MachineProperty.REMOVABLE_DRIVE -> setDrive(value)
            MachineProperty.MEDIA_INTERFACE -> {
                setDriveMediaInterface(value)
                // Original Java code was missing a break here and fell through to SOUNDCARD.
                // Keep the same behavior (convertString() throws for the Object[] value).
                getMachine()!!.soundCard = convertString(property, value)
            }
            MachineProperty.SOUNDCARD -> getMachine()!!.soundCard = convertString(property, value)
            MachineProperty.CPU -> getMachine()!!.cpu = value as String
            MachineProperty.MEMORY -> getMachine()!!.memory = convertInt(property, value)
            MachineProperty.CPUNUM -> setCpuNum(convertInt(property, value))
            MachineProperty.KERNEL -> getMachine()!!.kernel = convertString(property, value)
            MachineProperty.INITRD -> getMachine()!!.initRd = convertString(property, value)
            MachineProperty.APPEND -> getMachine()!!.append = convertString(property, value)
            MachineProperty.BOOT_CONFIG -> getMachine()!!.bootDevice =
                convertString(property, value)
            MachineProperty.NETCONFIG -> getMachine()!!.network = convertString(property, value)
            MachineProperty.NICCONFIG -> getMachine()!!.networkCard =
                convertString(property, value)
            MachineProperty.ACCEL -> getMachine()!!.accel = convertString(property, value)
            MachineProperty.THREAD -> getMachine()!!.thread = convertString(property, value)
            MachineProperty.TB_CACHE -> getMachine()!!.tbCache = convertInt(property, value)
            MachineProperty.VGA -> getMachine()!!.vga = convertString(property, value)
            MachineProperty.FIRMWARE -> getMachine()!!.firmware =
                convertString(property, value)
            MachineProperty.DISABLE_FD_BOOT_CHK -> getMachine()!!.disableFdBootChk =
                if (convertBoolean(property, value)) 1 else 0
            MachineProperty.HOSTFWD -> getMachine()!!.hostFwd = convertString(property, value)
            MachineProperty.MOUSE -> changeMouse(convertString(property, value))
            MachineProperty.KEYBOARD -> getMachine()!!.keyboard =
                convertString(property, value)
            MachineProperty.MACHINETYPE -> getMachine()!!.machineType =
                convertString(property, value)
            MachineProperty.PAUSED -> getMachine()!!.paused = convertInt(property, value)
            MachineProperty.EXTRA_PARAMS -> {
                getMachine()!!.extraParams = convertString(property, value)
                // Original Java code was missing a break here and fell through to default.
                throw RuntimeException("Umapped UI field: $property")
            }
            else -> throw RuntimeException("Umapped UI field: $property")
        }
    }

    private fun setDriveMediaInterface(value: Any?) {
        val params = value as Array<*>
        val driveName = params[0] as MachineProperty
        val driveInterface = params[1] as String
        when (driveName) {
            MachineProperty.HDA -> getMachine()!!.hdaInterface = driveInterface
            MachineProperty.HDB -> getMachine()!!.hdbInterface = driveInterface
            MachineProperty.HDC -> getMachine()!!.hdcInterface = driveInterface
            MachineProperty.HDD -> getMachine()!!.hddInterface = driveInterface
            MachineProperty.CDROM -> getMachine()!!.cdInterface = driveInterface
            else -> {
            }
        }
    }

    private fun setDriveEnabled(value: Any?) {
        val params = value as Array<*>
        val machineDriveName = params[0] as MachineProperty
        val checked = params[1] as Boolean
        setMachineEnableDevice(machineDriveName, checked)
        if (checked) {
            setDriveValue(machineDriveName, "")
        } else {
            setDriveValue(machineDriveName, null)
        }
    }

    private fun setDrive(value: Any?) {
        val params = value as Array<*>
        val machineDriveName = params[0] as MachineProperty
        val diskFileValue = params[1] as String
        if (diskFileValue == "None" && isDriveEnabled(machineDriveName)) {
            setDriveValue(machineDriveName, "")
        } else if (diskFileValue == "None" || !isDriveEnabled(machineDriveName)) {
            setDriveValue(machineDriveName, null)
        } else if (isDriveEnabled(machineDriveName)) {
            setDriveValue(machineDriveName, diskFileValue)
        }
    }

    private fun isDriveEnabled(property: MachineProperty?): Boolean {
        return when (property) {
            MachineProperty.CDROM -> getMachine()!!.isEnableCDROM
            MachineProperty.FDA -> getMachine()!!.isEnableFDA
            MachineProperty.FDB -> getMachine()!!.isEnableFDB
            MachineProperty.SD -> getMachine()!!.isEnableSD
            else -> true
        }
    }

    override fun onAction(action: MachineAction?, value: Any?) {
        dispatcher.submit(Runnable { requestAction(action, value) })
    }

    private fun requestAction(action: MachineAction?, value: Any?) {
        when (action) {
            MachineAction.DELETE_VM -> deleteVM(value as Machine)
            MachineAction.CREATE_VM -> createVM(convertString(action, value))
            MachineAction.STOP_VM -> MachineController.getInstance().stopvm()
            MachineAction.START_VM -> MachineController.getInstance().startvm()
            MachineAction.PAUSE_VM -> MachineController.getInstance().pausevm()
            MachineAction.CONTINUE_VM ->
                MachineController.getInstance().continueVM(convertInt(action, value))
            MachineAction.RESET_VM -> MachineController.getInstance().restartvm()
            MachineAction.LOAD_VM ->
                MachineController.getInstance().setStoredMachine(value as String)
            MachineAction.IMPORT_VMS ->
                MachineController.getInstance().importMachines(convertString(action, value))
            MachineAction.SEND_MOUSE_EVENT -> sendMouseEvent(value)
            MachineAction.INSERT_FAV -> addDriveToList(value)
            MachineAction.UPDATE_NOTIFICATION -> {
                MachineService.getService()!!.updateServiceNotification(
                    MachineController.getInstance().getMachine()!!.name + ": " + (value as String)
                )
            }
            MachineAction.FULLSCREEN -> MachineController.getInstance().setFullscreen()
            else -> {
            }
        }
    }



    private fun addDriveToList(value: Any?) {
        val params = value as Array<*>
        val fileType = params[0] as Machine.FileType
        val filePath = params[1] as String
        MachineFilePaths.insertRecentFilePath(fileType, filePath)
    }

    private fun deleteVM(machine: Machine): Boolean {
        return MachineController.getInstance().deleteMachine(machine)
    }

    private fun createVM(machineName: String?): Boolean {
        return MachineController.getInstance().createVM(machineName)
    }

    private fun sendMouseEvent(value: Any?) {
        val params = value as Array<*>
        MachineController.getInstance().sendMouseEvent(
            params[0] as Int, params[1] as Int, params[2] as Int,
            params[3] as Float, params[4] as Float
        )
    }

    private fun getMachine(): Machine? {
        return MachineController.getInstance().getMachine()
    }

    private fun convertString(property: MachineProperty?, value: Any?): String {
        return if (value is String) {
            value
        } else {
            throw RuntimeException("Unknown property value: $value for: $property")
        }
    }

    private fun convertString(action: MachineAction?, value: Any?): String? {
        return if (value is String) {
            value
        } else if (value != null) {
            throw RuntimeException("Unknown action value: $value for: $action")
        } else {
            null
        }
    }

    private fun convertInt(property: MachineProperty?, value: Any?): Int {
        return when (value) {
            is String -> Integer.parseInt(value)
            is Int -> value
            else -> throw RuntimeException("Unknown property value: $value for: $property")
        }
    }

    private fun convertInt(action: MachineAction?, value: Any?): Int {
        return when (value) {
            is String -> Integer.parseInt(value)
            is Int -> value
            else -> throw RuntimeException("Unknown action value: $value for: $action")
        }
    }

    private fun convertBoolean(property: MachineProperty?, value: Any?): Boolean {
        return if (value is Boolean) {
            value
        } else {
            throw RuntimeException("Unknown property value: $value for: $property")
        }
    }

    private fun convertBoolean(action: MachineAction?, value: Any?): Boolean {
        return if (value is Boolean) {
            value
        } else {
            throw RuntimeException("Unknown action value: $value for: $action")
        }
    }

    companion object {
        private const val TAG = "Dispatcher"
        private var sInstance: Dispatcher? = null

        @JvmStatic
        @Synchronized
        fun getInstance(): Dispatcher {
            if (sInstance == null) {
                sInstance = Dispatcher()
            }
            return sInstance!!
        }
    }
}
