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
package com.linnext.idea.kt.main

import android.os.SystemClock
import android.view.View
import android.widget.TextView

/**
 * Hand-off for the hero that travels between the machine list and the config
 * page.
 *
 * Entrance (list -> config) uses Intent extras: HomeActivity passes the
 * on-screen rect of the tapped row and LimboActivity.setupHero() starts the
 * hero icon/name/status icon at those bounds.
 *
 * Exit (config -> list) cannot use a result Intent: the config page calls
 * finish() and the list is resumed with no result callback.  So the config
 * page snapshots the *current* on-screen rect and look of its three hero
 * elements right before finish() and publishes it here; HomeActivity.onResume()
 * consumes it and plays the reverse flight with overlay copies
 * (see HomeActivity.startHeroReturn()).
 *
 * The snapshot is only valid for a moment after the config page closed: if
 * nothing consumed it, it is dropped, so a stale rect can never animate later.
 * Everything runs on the main thread.
 */
object HeroTransfer {

    /** How long a published snapshot stays valid. */
    private const val MAX_AGE_MS = 2000L

    /**
     * Screen-state of the config hero at the moment the page was closed.
     *
     * All rects are `[x, y, width, height]` in screen coordinates.  The
     * geometry of the start of the reverse flight is taken from the live hero
     * views, while the visual styles (icon corner radius, play icon size, name
     * text size) are interpolated towards the row views so the last frame of
     * the flight is visually identical to the list row underneath it.
     */
    class Snapshot(
        val machineName: String,
        val iconRect: IntArray,
        val nameRect: IntArray,
        val statusRect: IntArray?,
        /** Corner radius of the hero icon card, in px. */
        val iconRadius: Float,
        /** Size (px) of the play icon inside the hero card. */
        val playIconSize: Int,
        /** Text size (px) of the hero machine name. */
        val nameTextSize: Float
    )

    private var pending: Snapshot? = null
    private var pendingAt: Long = 0L

    @Synchronized
    fun publish(snapshot: Snapshot) {
        pending = snapshot
        pendingAt = SystemClock.uptimeMillis()
    }

    /** Returns the snapshot once, or null when there is none / it is stale. */
    @Synchronized
    fun consume(): Snapshot? {
        val snapshot = pending ?: return null
        pending = null
        val age = SystemClock.uptimeMillis() - pendingAt
        return if (age in 0..MAX_AGE_MS) snapshot else null
    }

    @Synchronized
    fun clear() {
        pending = null
    }

    /** [x, y, width, height] in screen coordinates, or null before layout. */
    fun screenRect(view: View): IntArray? {
        if (view.width <= 0 || view.height <= 0) {
            return null
        }
        val location = IntArray(2)
        view.getLocationOnScreen(location)
        return intArrayOf(location[0], location[1], view.width, view.height)
    }

    /**
     * Like [screenRect] but for the drawn text only, not the whole weight-based
     * TextView slot.  Without this the hero name would start as wide as the
     * list row's layout and scale up oddly.
     */
    fun textScreenRect(view: TextView): IntArray? {
        if (view.width <= 0 || view.height <= 0) {
            return null
        }
        val location = IntArray(2)
        view.getLocationOnScreen(location)
        val layout = view.layout
        var left = location[0] + view.totalPaddingLeft
        var top = location[1] + view.totalPaddingTop
        val textWidth: Float
        val textHeight: Int
        if (layout != null && layout.lineCount > 0) {
            textWidth = layout.getLineWidth(0)
            val lineTop = layout.getLineTop(0)
            textHeight = layout.getLineBottom(0) - lineTop
            left += layout.getLineLeft(0).toInt()
            top += lineTop
        } else {
            textWidth = view.paint.measureText(view.text?.toString().orEmpty())
            textHeight = view.height - view.totalPaddingTop - view.totalPaddingBottom
        }
        if (textWidth <= 0f || textHeight <= 0) {
            return null
        }
        return intArrayOf(left, top, textWidth.toInt().coerceAtLeast(1), textHeight)
    }
}
