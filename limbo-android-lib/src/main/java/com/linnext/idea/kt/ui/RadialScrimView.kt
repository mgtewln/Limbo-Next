/*
 * Copyright (C) Max Kastanas 2012
 * SPDX-License-Identifier: GPL-2.0-or-later
 */
package com.linnext.idea.kt.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import kotlin.math.hypot

/**
 * Click-catcher + dim layer used behind the expanding machine-control FABs.
 *
 * It draws a circle that grows from the FAB: dark near the anchor and fading to
 * fully transparent towards its edge, so the further from the FAB the lighter.
 */
class RadialScrimView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var centerX = 0f
    private var centerY = 0f
    private var progress = 0f

    init {
        isClickable = true
        isFocusable = false
    }

    fun setCenter(x: Float, y: Float) {
        centerX = x
        centerY = y
        invalidate()
    }

    var revealProgress: Float
        get() = progress
        set(value) {
            progress = value.coerceIn(0f, 1f)
            invalidate()
        }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (progress <= 0f || width == 0 || height == 0) {
            return
        }
        val maxRadius = hypot(width.toFloat(), height.toFloat())
        val radius = maxRadius * progress
        if (radius < 1f) {
            return
        }
        paint.shader = RadialGradient(
            centerX, centerY, radius,
            intArrayOf(
                Color.argb(150, 0, 0, 0),
                Color.argb(96, 0, 0, 0),
                Color.argb(0, 0, 0, 0)
            ),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(centerX, centerY, radius, paint)
    }
}
