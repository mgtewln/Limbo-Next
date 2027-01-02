/*
 * Copyright (C) Max Kastanas 2012
 * SPDX-License-Identifier: GPL-2.0-or-later
 */
package com.linnext.idea.kt.screen

import android.app.Activity
import android.content.pm.ActivityInfo
import android.graphics.Point
import com.linnext.idea.kt.main.LimboSettingsManager

/** Utility Class for Screen Orientation changes */
object ScreenUtils {
    private const val TAG = "ScreenUtils"

    @JvmStatic
    fun updateOrientation(activity: Activity, lastOrientation: Int) {
        when (LimboSettingsManager.getOrientationSetting(activity)) {
            0 -> {
                if (lastOrientation >= 0) {
                    activity.requestedOrientation = lastOrientation
                }
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
            1 -> activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            2 -> activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
            3 -> activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            4 -> activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT
        }
    }

    @JvmStatic
    fun isLandscapeOrientation(activity: Activity): Boolean {
        val display = activity.windowManager.defaultDisplay
        val screenSize = Point()
        display.getSize(screenSize)
        return screenSize.x >= screenSize.y
    }
}
