/*
 * Copyright (C) Max Kastanas 2012
 * SPDX-License-Identifier: GPL-2.0-or-later
 */
package com.linnext.idea.kt.dialog

import android.app.Activity
import android.content.DialogInterface
import android.widget.ScrollView
import android.widget.TextView

object DialogUtils {
    private const val TAG = "DialogUtils"

    @JvmStatic
    fun UIAlert(activity: Activity, title: String?, body: String?) {
        val alertDialog = M3Dialogs.builder(activity).create()
        alertDialog.setTitle(title)
        val textView = TextView(activity).apply {
            setPadding(20, 20, 20, 20)
            text = body
        }
        val view = ScrollView(activity)
        view.addView(textView)
        alertDialog.setView(view)
        alertDialog.setButton(
            DialogInterface.BUTTON_POSITIVE,
            activity.resources.getString(android.R.string.ok)
        ) { _, _ -> alertDialog.dismiss() }
        alertDialog.show()
    }

    @JvmStatic
    fun UIAlert(
        activity: Activity,
        title: String?,
        body: String?,
        textSize: Int,
        cancelable: Boolean,
        button1title: String?,
        button1Listener: DialogInterface.OnClickListener?,
        button2title: String?,
        button2Listener: DialogInterface.OnClickListener?,
        button3title: String?,
        button3Listener: DialogInterface.OnClickListener?
    ) {
        val alertDialog = M3Dialogs.builder(activity).create()
        alertDialog.setTitle(title)
        alertDialog.setCanceledOnTouchOutside(cancelable)
        val textView = TextView(activity).apply {
            setPadding(20, 20, 20, 20)
            text = body
        }
        if (textSize > 0) {
            textView.textSize = textSize.toFloat()
        }
        val view = ScrollView(activity)
        view.addView(textView)
        alertDialog.setView(view)
        if (button1title != null) {
            alertDialog.setButton(DialogInterface.BUTTON_POSITIVE, button1title, button1Listener)
        }
        if (button2title != null) {
            alertDialog.setButton(DialogInterface.BUTTON_NEGATIVE, button2title, button2Listener)
        }
        if (button3title != null) {
            alertDialog.setButton(DialogInterface.BUTTON_NEUTRAL, button3title, button3Listener)
        }
        alertDialog.show()
    }
}
