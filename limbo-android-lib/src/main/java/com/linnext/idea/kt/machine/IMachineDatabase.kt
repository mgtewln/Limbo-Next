/*
 * Copyright (C) Max Kastanas 2012
 * SPDX-License-Identifier: GPL-2.0-or-later
 */
package com.linnext.idea.kt.machine

import java.util.ArrayList

/**
 * A DAO interface for saving user defined machines. This could be anything but for Android we
 * prefer an SQLite Helpers
 */
interface IMachineDatabase {
    fun getMachine(value: String?): Machine?
    fun updateMachineFieldAsync(machine: Machine?, property: MachineProperty?, value: String?)
    fun insertMachine(machine: Machine?): Int
    fun getMachineNames(): ArrayList<String>
    fun deleteMachine(machine: Machine?): Boolean
}
