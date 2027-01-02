/*
 * Copyright (C) Max Kastanas 2012
 * SPDX-License-Identifier: GPL-2.0-or-later
 */
package com.linnext.idea.kt.ui

import android.content.Context
import android.content.res.ColorStateList
import android.text.InputType
import android.util.AttributeSet
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.ViewGroup
import android.widget.ArrayAdapter
import androidx.core.content.ContextCompat
import com.google.android.material.shape.MaterialShapeDrawable
import com.google.android.material.shape.ShapeAppearanceModel
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.google.android.material.textfield.TextInputLayout
import com.linnext.emu.lib.R
import java.util.ArrayList

/**
 * Material 3 exposed dropdown as a drop-in replacement for Spinner.
 *
 * The visual is an outlined TextInputLayout + MaterialAutoCompleteTextView using
 * the M3 exposed-dropdown style, while the caller keeps the simple Spinner-like
 * API (adapter / setSelection / selectedItemPosition / setOnItemSelectedListener).
 *
 * Two details make it look like M3 instead of a raw EditText:
 *  - the inner AutoCompleteTextView is built from [getContext], i.e. the context
 *    that carries this TextInputLayout's `materialThemeOverlay`
 *    (ThemeOverlay.Material3.AutoCompleteTextView.OutlinedBox). A child built
 *    from the plain Activity context resolves the AppCompat
 *    Widget.AppCompat.AutoCompleteTextView background, which is exactly the
 *    "bottom underline, square corners" look. The background is also cleared
 *    explicitly as a safety net.
 *  - the box is forced to OUTLINE with an explicit (rounded) corner radius, so it
 *    does not depend on the host theme providing the exposed-dropdown style.
 */
class M3ExposedDropdown @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = com.google.android.material.R.attr.textInputOutlinedExposedDropdownMenuStyle
) : TextInputLayout(context, attrs, defStyleAttr) {

    private val dropdown: MaterialAutoCompleteTextView =
        MaterialAutoCompleteTextView(
            ContextThemeWrapper(
                getContext(),
                R.style.ThemeOverlay_Limbo_AutoCompleteTextView
            )
        ).apply {
            inputType = InputType.TYPE_NULL
            isCursorVisible = false
            isSingleLine = true
            // Not focusable: the field must never grab the initial focus (and pop
            // its menu) when the screen opens. The Material end-icon delegate
            // still opens the menu from a tap on the field or the arrow.
            isFocusable = false
            isFocusableInTouchMode = false
            showSoftInputOnFocus = false

            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            includeFontPadding = false
            minHeight = dp(40)
            background = null
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setPaddingRelative(dp(16), dp(10), dp(16), dp(10))
            // Small gap between the value and the trailing dropdown arrow
            // (TextInputLayout reserves the arrow space with a dummy drawable).
            compoundDrawablePadding = dp(8)
        }

    private var itemsAdapter: ArrayAdapter<*> =
        ArrayAdapter<String>(context, android.R.layout.simple_spinner_item, ArrayList())
    private var selectedPosition = 0
    private var itemSelectedListener: ((Int) -> Unit)? = null

    /**
     * Optional formatter for the text inside the closed field.  File pickers
     * store raw content:// URIs; without this the field would show the whole
     * URI (or, after decoding, a meaningless document id such as "460").
     */
    var valueFormatter: ((String) -> String)? = null

    init {
        addView(
            dropdown,
            LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )

        // The style normally provides these, but forcing them keeps the M3 look
        // even if the screen theme does not resolve the exposed-dropdown style.
        if (boxBackgroundMode != BOX_BACKGROUND_OUTLINE) {
            setBoxBackgroundMode(BOX_BACKGROUND_OUTLINE)
        }
        val radius = resources.getDimension(R.dimen.m3_dropdown_corner_radius)
        setBoxCornerRadii(radius, radius, radius, radius)

        // Softer outline: light grey (outlineVariant) instead of the dark
        // onSurfaceVariant stroke, primary while focused.
        ContextCompat.getColorStateList(getContext(), R.color.m3_dropdown_stroke)?.let {
            setBoxStrokeColorStateList(it)
        }

        // Trailing arrow. The Material end-icon delegate opens/closes the menu
        // when the arrow or the field itself is tapped, and animates the arrow.
        setEndIconMode(END_ICON_DROPDOWN_MENU)
        setEndIconVisible(true)

        // Tapping the field area must always pop the menu (the settings rows
        // rely on it, and the delegate's toggle can swallow a tap after a
        // dismissal). Both the box and its inner text view open the list.
        setOnClickListener { showMenu() }
        dropdown.setOnClickListener { showMenu() }

        // M3 menu container: same rounded corners as the field, surface-container
        // fill and 8dp inner vertical padding (keeps the first/last row clear of
        // the rounded corners). Height stays WRAP_CONTENT, i.e. it follows the
        // number of entries and ListPopupWindow clamps it to the window.
        dropdown.setDropDownBackgroundDrawable(createMenuBackground())
        dropdown.dropDownHeight = ViewGroup.LayoutParams.WRAP_CONTENT

        dropdown.setOnItemClickListener { _, _, position, _ ->
            selectedPosition = position
            notifySelection(position)
        }
    }

    var adapter: ArrayAdapter<*>
        get() = itemsAdapter
        set(value) {
            itemsAdapter = value
            @Suppress("UNCHECKED_CAST")
            dropdown.setAdapter(value as ArrayAdapter<String>)
            if (value.count > 0) {
                selectedPosition = selectedPosition.coerceIn(0, value.count - 1)
                syncText()
            } else {
                dropdown.setText("", false)
            }
        }

    val count: Int
        get() = itemsAdapter.count

    val selectedItemPosition: Int
        get() = selectedPosition

    val selectedItemId: Long
        get() = selectedPosition.toLong()

    fun getItemAtPosition(position: Int): Any? = itemsAdapter.getItem(position)

    fun showMenu() {
        dropdown.showDropDown()
    }

    fun setSelection(position: Int) {
        if (position in 0 until itemsAdapter.count) {
            selectedPosition = position
            syncText()
        }
    }

    fun setOnItemSelectedListener(listener: ((position: Int) -> Unit)?) {
        itemSelectedListener = listener
    }

    private fun syncText() {
        if (selectedPosition in 0 until itemsAdapter.count) {
            val raw = itemsAdapter.getItem(selectedPosition)?.toString() ?: ""
            dropdown.setText(valueFormatter?.invoke(raw) ?: raw, false)
        }
    }

    private fun notifySelection(position: Int) {
        syncText()
        itemSelectedListener?.invoke(position)
    }

    private fun createMenuBackground(): MaterialShapeDrawable {
        val radius = resources.getDimension(R.dimen.m3_dropdown_corner_radius)
        val shape = ShapeAppearanceModel.builder()
            .setAllCornerSizes(radius)
            .build()
        return MaterialShapeDrawable(shape).apply {
            fillColor = ColorStateList.valueOf(
                ContextCompat.getColor(getContext(), R.color.m3_surface_container)
            )
            setPadding(0, dp(8), 0, dp(8))
        }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density + 0.5f).toInt()
}
