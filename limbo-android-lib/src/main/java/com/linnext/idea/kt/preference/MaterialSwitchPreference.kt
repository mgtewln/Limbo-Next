/*
Copyright (C) Max Kastanas 2012

 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 2 of the License, or
 * (at your option) any later version.

 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.

 * You should have received a copy of the GNU General Public License
 * along with this program; if not, write to the Free Software
 * Foundation, Inc., 59 Temple Place, Suite 330, Boston, MA  02111-1307  USA
 *
 */
package com.linnext.idea.kt.preference

import android.content.Context
import android.util.AttributeSet
import androidx.preference.PreferenceViewHolder
import androidx.preference.TwoStatePreference
import com.google.android.material.materialswitch.MaterialSwitch
import com.linnext.emu.lib.R

/**
 * Boolean preference rendered with a Material 3 switch.
 *
 * AndroidX Preference only ships AppCompat widgets, so the framework
 * CheckBoxPreference cannot show an M3 switch. This preference keeps the
 * TwoStatePreference behaviour (persistence, dependency, summary) and only
 * swaps the widget view.
 */
class MaterialSwitchPreference @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = androidx.preference.R.attr.preferenceStyle
) : TwoStatePreference(context, attrs, defStyleAttr) {

    init {
        widgetLayoutResource = R.layout.preference_widget_material_switch
    }

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        val switchView = holder.findViewById(R.id.material_switch) as? MaterialSwitch ?: return
        switchView.isChecked = isChecked
        switchView.isEnabled = isEnabled
        switchView.contentDescription = title
    }
}
