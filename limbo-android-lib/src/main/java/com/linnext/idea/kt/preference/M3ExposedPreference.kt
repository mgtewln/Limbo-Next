/*
 * Copyright (C) Max Kastanas 2012
 * SPDX-License-Identifier: GPL-2.0-or-later
 */
package com.linnext.idea.kt.preference

import android.content.Context
import android.util.AttributeSet
import android.widget.ArrayAdapter
import androidx.preference.ListPreference
import androidx.preference.PreferenceViewHolder
import com.linnext.emu.lib.R
import com.linnext.idea.kt.ui.M3ExposedDropdown

/**
 * Settings row with the same Material 3 exposed dropdown used by the Spinner
 * replacements: title/summary on the left, compact exposed field on the right.
 */
class M3ExposedPreference @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = androidx.preference.R.attr.dropdownPreferenceStyle
) : ListPreference(context, attrs, defStyleAttr) {

    override fun onClick() {
        // The embedded exposed dropdown handles clicks; do not open the
        // ListPreference dialog.
    }

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        val dropdown = holder.findViewById(R.id.exposed_dropdown) as? M3ExposedDropdown ?: return
        val entries = entries ?: return
        val values = entryValues ?: return

        dropdown.adapter = ArrayAdapter(context, R.layout.m3_popup_item, entries)
        val index = values.indexOf(value).coerceAtLeast(0)
        dropdown.setSelection(index)
        dropdown.setOnItemSelectedListener { position ->
            val newValue = values.getOrNull(position)?.toString() ?: return@setOnItemSelectedListener
            if (callChangeListener(newValue)) {
                this.value = newValue
            }
        }
        // Only the dropdown field itself opens the list; tapping the rest of
        // the row stays inert so the row does not behave like a big button.
        holder.itemView.setOnClickListener(null)
        holder.itemView.isClickable = false
    }
}
