/*
 * Copyright (C) Max Kastanas 2012
 * SPDX-License-Identifier: GPL-2.0-or-later
 */
package com.linnext.idea.kt.dialog

import android.content.Context
import androidx.appcompat.view.ContextThemeWrapper
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.linnext.emu.lib.R

/**
 * Factory for Material 3 alert dialogs.
 *
 * Most Limbo screens still run on an AppCompat theme, and
 * [MaterialAlertDialogBuilder] requires the Material 3 color and shape
 * attributes. Wrapping the caller context with [Theme.Limbo.Dialog.M3] keeps
 * every dialog visually M3 without restyling the whole activity.
 */
object M3Dialogs {

    @JvmStatic
    fun builder(context: Context): MaterialAlertDialogBuilder =
        MaterialAlertDialogBuilder(
            ContextThemeWrapper(context, R.style.Theme_Limbo_Dialog_M3)
        )
}
