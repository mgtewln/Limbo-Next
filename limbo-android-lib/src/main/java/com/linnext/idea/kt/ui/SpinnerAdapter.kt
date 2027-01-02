/*
 * Copyright (C) Max Kastanas 2012
 * SPDX-License-Identifier: GPL-2.0-or-later
 */
package com.linnext.idea.kt.ui

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import com.linnext.idea.kt.ui.M3ExposedDropdown
import android.widget.TextView
import com.linnext.emu.lib.R
import com.linnext.idea.kt.files.FileUtils
import java.util.ArrayList

/**
 * Custom SpinnerAdapter that shows alternative display values than the ones it was originally
 * initialized with. The alternative values that are displayed are a compact version of the file
 * uris that are retrieved by the Android Storage Framework.
 */
class SpinnerAdapter(
    context: Context,
    layout: Int,
    items: ArrayList<String>,
    private val index: Int
) : ArrayAdapter<String>(context, layout, items) {

    companion object {
        private const val TAG = "SpinnerAdapter"

        @JvmStatic
        fun getItemPosition(spinner: M3ExposedDropdown, value: String?): Int {
            for (i in 0 until spinner.count) {
                val item = spinner.getItemAtPosition(i) as String
                if (item == value) {
                    return i
                }
            }
            return -1
        }

        @JvmStatic
        fun addItem(spinner: M3ExposedDropdown, value: String) {
            (spinner.adapter as ArrayAdapter<String>).add(value)
        }

        @JvmStatic
        fun getPositionFromSpinner(spinner: M3ExposedDropdown, value: String?): Int {
            for (i in 0 until spinner.count) {
                if (spinner.getItemAtPosition(i) == value) {
                    return i
                }
            }
            return -1
        }

        @JvmStatic
        fun setDiskAdapterValue(spinner: M3ExposedDropdown, value: String?) {
            spinner.post {
                if (value != null) {
                    val pos = getPositionFromSpinner(spinner, value)
                    spinner.setSelection(maxOf(pos, 0))
                } else {
                    spinner.setSelection(0)
                }
            }
        }
    }

    override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup): View {
        val view = super.getDropDownView(position, convertView, parent)
        if (position >= index) {
            val textView = view.findViewById<TextView>(R.id.customSpinnerDropDownItem)
            textView.text = FileUtils.getDisplayPath(textView.text.toString())
        }
        return view
    }

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val view = super.getView(position, convertView, parent)
        if (position >= index) {
            val textView = view.findViewById<TextView>(R.id.customSpinnerItem)
            textView.text = FileUtils.getDisplayPath(textView.text.toString())
        }
        return view
    }
}
