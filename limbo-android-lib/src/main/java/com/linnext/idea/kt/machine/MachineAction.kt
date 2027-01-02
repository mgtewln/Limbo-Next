/*
 * Copyright (C) Max Kastanas 2012
 * SPDX-License-Identifier: GPL-2.0-or-later
 */
package com.linnext.idea.kt.machine

enum class MachineAction {
    STOP_VM, IMPORT_VMS, LOAD_VM, CONTINUE_VM, RESET_VM, START_VM,
    SEND_MOUSE_EVENT, PAUSE_VM, DELETE_VM, INSERT_FAV, UPDATE_NOTIFICATION,
    FULLSCREEN, CREATE_VM
}
