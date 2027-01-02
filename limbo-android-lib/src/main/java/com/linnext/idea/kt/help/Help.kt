/*
 * Copyright (C) Max Kastanas 2012
 * SPDX-License-Identifier: GPL-2.0-or-later
 */
package com.linnext.idea.kt.help

import android.app.Activity
import android.content.DialogInterface
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.linnext.emu.lib.R
import com.linnext.idea.kt.dialog.M3Dialogs
import com.linnext.idea.kt.main.Config
import com.linnext.idea.kt.main.LimboApplication

object Help {
    private const val TAG = "Help"

    @JvmStatic
    fun showHelp(activity: Activity) {
        val alertDialog = M3Dialogs.builder(activity).create()
        alertDialog.setTitle(
            Config.APP_NAME + " " + LimboApplication.getLimboVersionString()
                    + " " + "QEMU" + " " + LimboApplication.getQemuVersionString()
        )

        val mLayout = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
        }
        val textView = TextView(activity).apply {
            textSize = 15f
            setText(activity.resources.getString(R.string.welcomeText))
            setPadding(20, 20, 20, 20)
        }
        val scrollView = ScrollView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 300
            )
            addView(textView)
        }
        mLayout.addView(scrollView)

        alertDialog.setView(mLayout)
        alertDialog.setButton(
            DialogInterface.BUTTON_POSITIVE,
            activity.getString(android.R.string.ok)
        ) { _, _ -> }
        alertDialog.show()
    }
}
