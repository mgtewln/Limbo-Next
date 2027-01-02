/*
 * Copyright (C) Max Kastanas 2012
 * SPDX-License-Identifier: GPL-2.0-or-later
 */
package com.linnext.idea.kt.machine

/**
 * Our emulation abstract bridge. It can be extended to implement bridges with other native
 * emulators that provide a display backend.
 */
abstract class MachineExecutor(
    private val machineController: MachineController
) {
    // Public so MachineController (same package, not a subclass) can read the model.
    fun getMachine(): Machine? {
        return machineController.getMachine()
    }

    // Public bridge to the protected stopvm() used by MachineController.
    fun stopVm(restart: Int) {
        stopvm(restart)
    }

    // Public so subclasses' companion objects can report resolution changes.
    fun onResolutionChanged(vm_width: Int, vm_height: Int) {
        machineController.onVMResolutionChanged(this, vm_width, vm_height)
    }

    abstract fun startService()

    // TODO: create int success code instead of string
    abstract fun start(): String?

    protected abstract fun stopvm(restart: Int)



    abstract fun sendMouseEvent(button: Int, action: Int, relative: Int, x: Float, y: Float)

    abstract fun saveVM(): String?

    abstract fun continueVM()

    abstract fun getSaveVMStatus(): MachineController.MachineStatus?

    abstract fun changeRemovableDevice(drive: MachineProperty?, diskValue: String?): Boolean

    abstract fun getDeviceName(driveProperty: MachineProperty?): String?


    abstract fun setFullscreen()
}
