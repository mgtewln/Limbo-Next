/*
 * Copyright (C) Max Kastanas 2012
 * SPDX-License-Identifier: GPL-2.0-or-later
 */
package com.linnext.idea.kt.keyboard

import android.app.Activity
import android.content.Context
import android.view.View
import android.view.inputmethod.InputMethodManager
import com.linnext.idea.kt.machine.MachineController
import com.linnext.idea.kt.main.Config

object KeyboardUtils {
    private const val TAG = "KeyboardUtils"

    @JvmStatic
    fun showKeyboard(activity: Activity, toggle: Boolean, view: View?): Boolean {
        // Prevent crashes from activating mouse when machine is paused
        if (MachineController.getInstance().isPaused()) {
            return !toggle
        }

        val inputMgr = activity.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        if (toggle || !Config.enableToggleKeyboard) {
            view?.let {
                it.requestFocus()
                inputMgr.showSoftInput(it, InputMethodManager.SHOW_FORCED)
            }
        } else {
            view?.let {
                inputMgr.hideSoftInputFromWindow(it.windowToken, 0)
            }
        }
        return !toggle
    }

    @JvmStatic
    fun hideKeyboard(activity: Activity, view: View?) {
        val inputMgr = activity.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        view?.let {
            inputMgr.hideSoftInputFromWindow(it.windowToken, 0)
        }
    }
}
