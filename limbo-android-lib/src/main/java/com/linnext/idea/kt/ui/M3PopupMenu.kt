/*
 * Copyright (C) Max Kastanas 2012
 * SPDX-License-Identifier: GPL-2.0-or-later
 */
package com.linnext.idea.kt.ui

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.ArrayAdapter
import androidx.appcompat.widget.ListPopupWindow
import androidx.core.content.ContextCompat
import com.linnext.emu.lib.R

/**
 * Compact rounded popup used for row actions and other small selections.
 * Unlike a dialog or a full activity it opens directly under the anchor view.
 */
object M3PopupMenu {

    @JvmStatic
    fun show(
        context: Context,
        anchor: View,
        items: List<String>,
        onSelected: (Int) -> Unit
    ) {
        val popup = ListPopupWindow(context)
        popup.anchorView = anchor
        popup.setBackgroundDrawable(
            ContextCompat.getDrawable(context, R.drawable.m3_dropdown_popup)
        )
        popup.setModal(true)
        popup.setContentWidth(dp(context, 220))
        popup.setDropDownGravity(Gravity.END)
        popup.setVerticalOffset(dp(context, 4))
        popup.setAdapter(ArrayAdapter(context, R.layout.m3_popup_item, items))
        popup.setOnItemClickListener { _, _, position, _ ->
            onSelected(position)
            popup.dismiss()
        }
        popup.show()
    }

    private fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()
}
