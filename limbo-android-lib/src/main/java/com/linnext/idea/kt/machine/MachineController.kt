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

import android.os.Handler
import android.os.Looper
import android.util.Log
import com.linnext.emu.lib.R
import com.linnext.idea.kt.jni.MachineExecutorFactory
import com.linnext.idea.kt.main.LimboApplication
import java.util.Observer
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Class communicates to the qemu process via the jni bridge MachineExecutor. It is responsible for
 * starting, stopping, and retrieving he status of the virtual machine.
 */
class MachineController private constructor() {
    private val saveVmStatusExecutor: ExecutorService = Executors.newFixedThreadPool(1)
    private val machineExecutor: MachineExecutor
    private val onMachineStatusChangeListeners = HashSet<OnMachineStatusChangeListener>()
    private val onEventListeners = HashSet<OnEventListener>()
    private val serviceClass: Class<MachineService>
    private val machineDatabase: MachineOpenHelper
    private var saveVmStatusTimerQuit = false
    private var promptedPausedVM = false
    private var machine: Machine? = null

    init {
        machineExecutor = MachineExecutorFactory.createMachineExecutor(
            this, MachineExecutorFactory.MachineExecutorType.QEMU
        )
        machineDatabase = MachineOpenHelper.getInstance()!!
        serviceClass = MachineService::class.java
    }

    fun getCurrStatus(): MachineStatus {
        val currentMachine = getMachine()
        return when {
            currentMachine == null -> MachineStatus.Stopped
            currentMachine.paused == 1 -> MachineStatus.Paused
            MachineService.getService() == null -> MachineStatus.Ready
            MachineService.getService()!!.limboThread != null -> MachineStatus.Running
            else -> MachineStatus.Stopped
        }
    }

    fun continueVM(delay: Int) {
        Thread {
            if (delay > 0) {
                try {
                    Thread.sleep(delay.toLong())
                } catch (e: InterruptedException) {
                    e.printStackTrace()
                }
            }
            machineExecutor.continueVM()
            notifyEventListeners(Event.MachineContinued, null)
        }.start()
    }

    fun addOnStatusChangeListener(listener: OnMachineStatusChangeListener) {
        onMachineStatusChangeListeners.add(listener)
    }

    fun removeOnStatusChangeListener(listener: OnMachineStatusChangeListener) {
        onMachineStatusChangeListeners.remove(listener)
    }

    fun removeOnStatusChangeListeners() {
        onMachineStatusChangeListeners.clear()
    }

    fun addOnEventListener(listener: OnEventListener) {
        onEventListeners.add(listener)
    }

    fun removeOnEventListener(listener: OnEventListener) {
        onEventListeners.remove(listener)
    }

    fun removeOnEventListeners() {
        onEventListeners.clear()
    }

    fun stopvm() {
        machineExecutor.stopVm(0)
    }

    private fun notifyMachineStatusChangeListeners(
        machine: Machine?,
        status: MachineStatus?,
        o: Any?
    ) {
        for (listener in onMachineStatusChangeListeners) {
            listener.onMachineStatusChanged(machine, status, o)
        }
    }

    private fun notifyEventListeners(status: Event, o: Any?) {
        for (listener in onEventListeners) {
            listener.onEvent(machine, status, o)
        }
    }

    fun startvm() {
        machineExecutor.startService()
    }

    fun restartvm() {
        Thread {
            Log.d(TAG, "Restarting the VM...")
            machineExecutor.stopVm(1)
        }.start()
    }

    private fun checkSaveVMStatus(): MachineStatus? {
        val saveVmStatus = machineExecutor.getSaveVMStatus()
        if (saveVmStatus == MachineStatus.SaveCompleted) {
            saveStateVMDB()
            if (promptedPausedVM) {
                stopSaveVmStatusTimer()
            }
            getMachineExecutor().getMachine()!!.paused = 1
        }
        Handler(Looper.getMainLooper()).postDelayed({
            if (saveVmStatus == MachineStatus.SaveCompleted) {
                MachineController.getInstance().promptedPausedVM = true
                notifyMachineStatusChangeListeners(machine, saveVmStatus, null)
            } else if (saveVmStatus == MachineStatus.SaveFailed) {
                notifyMachineStatusChangeListeners(machine, saveVmStatus, null)
            }
        }, 1000)
        return saveVmStatus
    }

    private fun checkSaveStatus() {
        while (!saveVmStatusTimerQuit) {
            val status = checkSaveVMStatus()
            Log.d(TAG, "State Status: $status")
            if (status == MachineStatus.Unknown ||
                status == MachineStatus.SaveCompleted ||
                status == MachineStatus.SaveFailed
            ) {
                Log.d(TAG, "Saving state is done: $status")
                stopSaveVmStatusTimer()
                return
            }
            try {
                Thread.sleep(1000)
            } catch (ex: InterruptedException) {
                ex.printStackTrace()
            }
        }
        Log.d(TAG, "Save state complete")
    }

    private fun stopSaveVmStatusTimer() {
        saveVmStatusTimerQuit = true
    }

    private fun saveVmStatusTimerLoop() {
        while (!saveVmStatusTimerQuit) {
            checkSaveStatus()
            try {
                Thread.sleep(1000)
            } catch (ex: InterruptedException) {
                ex.printStackTrace()
            }
        }
    }

    private fun execSaveVmStatusTimer() {
        saveVmStatusExecutor.submit(Runnable { startSaveVmStatusTimer() })
    }

    private fun startSaveVmStatusTimer() {
        stopSaveVmStatusTimer()
        saveVmStatusTimerQuit = false
        try {
            saveVmStatusTimerLoop()
        } catch (ex: Exception) {
            ex.printStackTrace()
        }
    }

    fun pausevm() {
        Thread {
            val error = machineExecutor.saveVM()
            if (error != null) {
                notifyMachineStatusChangeListeners(machine, MachineStatus.SaveFailed, error)
            }
            execSaveVmStatusTimer()
        }.start()
    }

    private fun getMachineExecutor(): MachineExecutor {
        return machineExecutor
    }

    fun getMachineSaveDir(): String {
        return LimboApplication.getMachineDir() + machineExecutor.getMachine()!!.name
    }

    fun changeRemovableDevice(property: MachineProperty?, value: String?): Boolean {
        var newValue = value
        if (isRunning()) {
            val res = machineExecutor.changeRemovableDevice(property, newValue)
            if (!res) {
                // Keep the model's previous path when QEMU rejected the
                // change; otherwise the dialog would falsely show "None".
                return false
            }
        }
        when (property) {
            MachineProperty.CDROM -> getMachine()!!.cdImagePath = newValue
            MachineProperty.FDA -> getMachine()!!.fdaImagePath = newValue
            MachineProperty.FDB -> getMachine()!!.fdbImagePath = newValue
            MachineProperty.SHARED_FOLDER -> getMachine()!!.sharedFolderPath = newValue
            else -> {
            }
        }
        return true
    }

    fun sendMouseEvent(button: Int, action: Int, relative: Int, x: Float, y: Float) {
        machineExecutor.sendMouseEvent(button, action, relative, x, y)
    }

    fun isRunning(): Boolean {
        return getCurrStatus() == MachineStatus.Running
    }

    fun isPaused(): Boolean {
        return machineExecutor.getMachine()!!.paused == 1
    }



    fun getMachineName(): String? {
        return machineExecutor.getMachine()!!.name
    }

    fun start(): String? {
        //TODO: figure out when the vm starts successfully and notify
        // to unset the paused flag. For now we just wait a reasonable amount
        // of time
        setPaused(0, 5000)
        return machineExecutor.start()
    }

    private fun setPaused(value: Int, delay: Int) {
        Thread {
            try {
                Thread.sleep(delay.toLong())
            } catch (e: InterruptedException) {
                e.printStackTrace()
            }
            machine!!.paused = value
        }.start()
    }

    fun getMachine(): Machine? {
        return machine
    }

    fun setMachine(machine: Machine?) {
        if (this.machine !== machine) {
            this.machine?.deleteObservers()
            this.machine = machine
            if (this.machine != null) {
                this.machine!!.addObserver(machineDatabase as Observer)
            }
            notifyEventListeners(Event.MachineLoaded, machine)
        }
    }

    fun setStoredMachine(value: String?) {
        setMachine(machineDatabase.getMachine(value))
    }

    //TODO: this should be accessible via a notifier and not directly
    fun saveStateVMDB() {
        machineDatabase.updateMachineFieldAsync(getMachine(), MachineProperty.PAUSED, "1")
    }

    fun createVM(machineName: String?): Boolean {
        if (machineDatabase.getMachine(machineName) != null) {
            notifyEventListeners(
                Event.MachineCreateFailed,
                R.string.VMNameExistsChooseAnother
            )
            return false
        }
        val machine = Machine(machineName, true)
        notifyEventListeners(Event.MachineCreated, machineName)
        setMachine(machine)
        machineDatabase.insertMachine(getMachine())
        notifyMachineStatusChangeListeners(machine, MachineStatus.Ready, null)
        return true
    }

    fun importMachines(importFilePath: String?) {
        setMachine(null)
        val machines = MachineImporter.importMachines(importFilePath)
        for (machine in machines) {
            MachineFilePaths.insertRecentFilePath(Machine.FileType.CDROM, machine.cdImagePath)
            MachineFilePaths.insertRecentFilePath(Machine.FileType.HDA, machine.hdaImagePath)
            MachineFilePaths.insertRecentFilePath(Machine.FileType.HDB, machine.hdbImagePath)
            MachineFilePaths.insertRecentFilePath(Machine.FileType.HDC, machine.hdcImagePath)
            MachineFilePaths.insertRecentFilePath(Machine.FileType.HDD, machine.hddImagePath)
            MachineFilePaths.insertRecentFilePath(
                Machine.FileType.SHARED_DIR, machine.sharedFolderPath
            )
            MachineFilePaths.insertRecentFilePath(Machine.FileType.FDA, machine.fdaImagePath)
            MachineFilePaths.insertRecentFilePath(Machine.FileType.FDB, machine.fdbImagePath)
            MachineFilePaths.insertRecentFilePath(Machine.FileType.SD, machine.sdImagePath)
            MachineFilePaths.insertRecentFilePath(Machine.FileType.KERNEL, machine.kernel)
            MachineFilePaths.insertRecentFilePath(Machine.FileType.INITRD, machine.initRd)
        }
        notifyEventListeners(Event.MachinesImported, machines)
    }

    fun getStoredMachines(): ArrayList<String> {
        return machineDatabase.getMachineNames()
    }

    fun deleteMachine(machine: Machine?): Boolean {
        return machineDatabase.deleteMachine(machine)
    }

    fun renameMachine(oldName: String, newName: String): Boolean {
        val renamed = machineDatabase.renameMachine(oldName, newName)
        if (renamed && machine?.name == oldName) {
            machine?.name = newName
        }
        return renamed
    }

    fun getServiceClass(): Class<*> {
        return serviceClass
    }

    fun onServiceStarted() {
        notifyMachineStatusChangeListeners(machine, getCurrStatus(), null)
    }


    fun onVMResolutionChanged(machineExecutor: MachineExecutor, vm_width: Int, vm_height: Int) {
        if (machineExecutor === this.machineExecutor) {
            notifyEventListeners(
                Event.MachineResolutionChanged,
                arrayOf<Any?>(vm_width, vm_height)
            )
        }
    }

    fun setFullscreen() {
        machineExecutor.setFullscreen()
        notifyEventListeners(Event.MachineFullscreen, null)
    }

    enum class MachineStatus {
        Ready, Stopped, Saving, Paused, SaveCompleted, SaveFailed, Unknown, Running
    }

    enum class Event {
        MachineCreated, MachineCreateFailed, MachineLoaded, MachineResolutionChanged,
        MachineContinued, MachineFullscreen, MachinesImported
    }

    interface OnMachineStatusChangeListener {
        fun onMachineStatusChanged(machine: Machine?, status: MachineStatus?, o: Any?)
    }

    interface OnEventListener {
        fun onEvent(machine: Machine?, event: Event?, o: Any?)
    }

    companion object {
        private const val TAG = "MachineController"
        private var mSingleton: MachineController? = null

        @JvmStatic
        fun getInstance(): MachineController {
            if (mSingleton == null) {
                mSingleton = MachineController()
            }
            return mSingleton!!
        }
    }
}
