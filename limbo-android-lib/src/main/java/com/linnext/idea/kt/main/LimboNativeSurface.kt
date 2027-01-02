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

import android.content.Context
import android.graphics.PixelFormat
import android.os.SystemClock
import android.util.AttributeSet
import android.view.InputDevice
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.ViewConfiguration
import kotlin.math.max
import com.linnext.idea.kt.jni.VMExecutor
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Displays the guest framebuffer through ANativeWindow.
 *
 * The Surface is handed to the QEMU "native" display backend
 * (ui/native.c) through [VMExecutor.setDisplaySurface]; QEMU renders straight
 * into this window with ANativeWindow, so no pixels pass through Java.
 *
 * Touch is a virtual trackpad:
 *  - one finger drag       -> relative mouse movement
 *  - one finger tap        -> left click
 *  - one finger long press -> hold left button, drag with the same finger
 *  - two fingers together  -> right click (tap)
 *  - double tap + drag     -> mouse wheel (scroll)
 */
class LimboNativeSurface @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : SurfaceView(context, attrs), SurfaceHolder.Callback {

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    // A two-finger tap is much slower than a single-finger tap; the 100 ms
    // ViewConfiguration tap timeout made right clicks practically impossible.
    private val twoFingerTapTimeout = 300L
    private val doubleTapTimeout = ViewConfiguration.getDoubleTapTimeout().toLong()
    private val longPressTimeout = ViewConfiguration.getLongPressTimeout().toLong()

    private var lastX = 0f
    private var lastY = 0f
    private var downX = 0f
    private var downY = 0f
    private var lastTapTime = 0L
    private var lastTapX = 0f
    private var lastTapY = 0f
    private var scrollMode = false
    private var scrollActive = false
    private var scrollAccum = 0f
    private var twoFingerActive = false
    private var twoFingerMoved = false
    private var twoFingerStart = 0L
    private var twoFingerStartDistance = 0f
    private var twoFingerStartX = 0f
    private var twoFingerStartY = 0f
    private var movedSinceDown = false
    private var suppressTap = false
    private var dragging = false
    private var absoluteDown = false
    private var gestureAbsolute = false
    private var lastHoverX = 0f
    private var lastHoverY = 0f
    private var lastMouseX = 0f
    private var lastMouseY = 0f
    private var hoverAbsolute: Boolean? = null
    private var mouseButton = BUTTON_LEFT
    private var residualX = 0f
    private var residualY = 0f

    /** Edge swipes open the action menu instead of the Back key. */
    enum class Edge { LEFT, RIGHT, TOP, BOTTOM }

    var onEdgeSwipe: ((Edge) -> Unit)? = null
    private var edgeCandidate: Edge? = null
    private var edgeConsumed = false
    private var edgeStartX = 0f
    private var edgeStartY = 0f

    private val longPressRunnable = Runnable { startDrag() }

    init {
        holder.addCallback(this)
        holder.setFormat(PixelFormat.RGBA_8888)
        keepScreenOn = true
        isFocusable = true
        isFocusableInTouchMode = true
        isClickable = true
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        hoverAbsolute = null
        residualX = 0f
        residualY = 0f
        // A recreated activity gets a new Surface; the old instance must not
        // detach the new window when its surfaceDestroyed arrives later.
        activeInstance = this
        VMExecutor.setDisplaySurface(holder.surface)
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        // Surface size changed (rotation / resize): hand it over again, QEMU
        // calls ANativeWindow_setBuffersGeometry and repaints the full frame.
        activeInstance = this
        VMExecutor.setDisplaySurface(holder.surface)
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        // Only the current surface may detach the window; a stale instance
        // (activity recreated while the VM kept running) must not.
        if (activeInstance === this) {
            activeInstance = null
            VMExecutor.setDisplaySurface(null)
        }
    }

    /** Force a redraw request (used after resolution changes). */
    fun refreshSurfaceView() {
        invalidate()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (isMouseEvent(event)) {
            handleMouseEvent(event)
        } else {
            handleTouchEvent(event)
        }
        return true
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.source and InputDevice.SOURCE_CLASS_POINTER == 0) {
            return super.onGenericMotionEvent(event)
        }
        when (event.actionMasked) {
            MotionEvent.ACTION_HOVER_MOVE -> {
                hoverMove(event)
                return true
            }
            MotionEvent.ACTION_SCROLL -> {
                wheelScroll(event)
                return true
            }
        }
        return super.onGenericMotionEvent(event)
    }

    private fun isMouseEvent(event: MotionEvent): Boolean =
        event.source and InputDevice.SOURCE_MOUSE == InputDevice.SOURCE_MOUSE

    private fun handleMouseEvent(event: MotionEvent) {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                // The SDK stub used here lacks MotionEvent#getButton(), so use
                // the button state and remember it for the matching up event.
                mouseButton = buttonCode(event.getButtonState())
                moveMouseTo(event)
                VMExecutor.mouseButton(mouseButton, true)
            }
            MotionEvent.ACTION_UP -> VMExecutor.mouseButton(mouseButton, false)
            MotionEvent.ACTION_MOVE -> moveMouseTo(event)
        }
    }

    private fun buttonCode(buttonState: Int): Int = when {
        buttonState and MotionEvent.BUTTON_SECONDARY != 0 -> BUTTON_RIGHT
        buttonState and MotionEvent.BUTTON_TERTIARY != 0 -> BUTTON_MIDDLE
        else -> BUTTON_LEFT
    }

    private fun moveMouseTo(event: MotionEvent) {
        if (isHoverAbsolute()) {
            sendAbs(event.x, event.y)
            return
        }
        sendRelative(event.x - lastMouseX, event.y - lastMouseY)
        lastMouseX = event.x
        lastMouseY = event.y
    }

    private fun hoverMove(event: MotionEvent) {
        if (isHoverAbsolute()) {
            sendAbs(event.x, event.y)
        } else {
            val rx = event.getAxisValue(MotionEvent.AXIS_RELATIVE_X)
            val ry = event.getAxisValue(MotionEvent.AXIS_RELATIVE_Y)
            if (rx != 0f || ry != 0f) {
                sendRelative(rx, ry)
            } else {
                sendRelative(event.x - lastHoverX, event.y - lastHoverY)
            }
        }
        lastHoverX = event.x
        lastHoverY = event.y
    }

    private fun wheelScroll(event: MotionEvent) {
        val v = event.getAxisValue(MotionEvent.AXIS_VSCROLL)
        if (v != 0f) {
            VMExecutor.mouseWheel(-v.roundToInt())
        }
        val h = event.getAxisValue(MotionEvent.AXIS_HSCROLL)
        if (h != 0f) {
            VMExecutor.mouseWheelH(h.roundToInt())
        }
    }

    private fun isHoverAbsolute(): Boolean {
        hoverAbsolute?.let { return it }
        val absolute = VMExecutor.inputIsAbsolute()
        hoverAbsolute = absolute
        return absolute
    }

    fun handleTouchEvent(event: MotionEvent) {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> onDown(event)
            MotionEvent.ACTION_POINTER_DOWN -> onPointerDown(event)
            MotionEvent.ACTION_MOVE -> onMove(event)
            MotionEvent.ACTION_POINTER_UP -> onPointerUp(event)
            MotionEvent.ACTION_UP -> onUp(event)
            MotionEvent.ACTION_CANCEL -> cancelGesture()
        }
    }

    private fun onDown(event: MotionEvent) {
        val density = resources.displayMetrics.density
        val edgePx = LimboSettingsManager.getEdgeSwipeSize(context) * density
        edgeCandidate = when {
            event.x <= edgePx -> Edge.LEFT
            event.x >= width - edgePx -> Edge.RIGHT
            event.y <= edgePx -> Edge.TOP
            event.y >= height - edgePx -> Edge.BOTTOM
            else -> null
        }
        edgeConsumed = false
        edgeStartX = event.x
        edgeStartY = event.y

        lastX = event.x
        lastY = event.y
        downX = event.x
        downY = event.y
        movedSinceDown = false
        suppressTap = false
        scrollAccum = 0f
        scrollActive = false
        // Second tap of a double tap starts scroll mode instead of moving.
        scrollMode = lastTapTime > 0 &&
                SystemClock.uptimeMillis() - lastTapTime <= doubleTapTimeout &&
                abs(event.x - lastTapX) <= touchSlop * 2 &&
                abs(event.y - lastTapY) <= touchSlop * 2
        lastTapTime = 0L
        // Query per gesture: QEMU may not have a pointer device at surface creation.
        gestureAbsolute = VMExecutor.inputIsAbsolute()
        if (scrollMode) {
            return
        }
        if (gestureAbsolute) {
            // Touch screen semantics: finger down = left button down at that point.
            absoluteDown = true
            sendAbs(event.x, event.y)
            VMExecutor.mouseButton(BUTTON_LEFT, true)
            return
        }
        // Holding still turns the finger into a held left button (drag).
        postDelayed(longPressRunnable, longPressTimeout)
    }

    private fun onPointerDown(event: MotionEvent) {
        edgeCandidate = null
        removeCallbacks(longPressRunnable)
        if (absoluteDown) {
            // Two fingers mean a right click, not a left drag.
            absoluteDown = false
            VMExecutor.mouseButton(BUTTON_LEFT, false)
        }
        if (event.pointerCount == 2) {
            twoFingerActive = true
            twoFingerMoved = false
            twoFingerStart = SystemClock.uptimeMillis()
            twoFingerStartDistance = fingerDistance(event)
            twoFingerStartX = event.getX(0)
            twoFingerStartY = event.getY(0)
            scrollMode = false
        }
    }

    private fun onMove(event: MotionEvent) {
        if (!consumeEdgeSwipe(event)) {
            return
        }
        if (event.pointerCount >= 2) {
            if (twoFingerActive) {
                // The fingers may be far apart when they land; what matters
                // is whether they moved since the second finger went down.
                val moved = hypot(
                    event.getX(0) - twoFingerStartX,
                    event.getY(0) - twoFingerStartY
                ) > touchSlop
                val distanceChanged =
                    abs(fingerDistance(event) - twoFingerStartDistance) > touchSlop * 2
                if (moved || distanceChanged) {
                    twoFingerMoved = true
                }
            }
            return
        }
        if (scrollMode) {
            scrollAccum += event.y - lastY
            // Only turn the second tap into a scroll once the finger really
            // drags, otherwise a fast second tap would be swallowed instead
            // of becoming the second click of a double click.
            if (!scrollActive && abs(scrollAccum) > touchSlop) {
                scrollActive = true
            }
            if (scrollActive) {
                val steps = (scrollAccum / SCROLL_STEP).toInt()
                if (steps != 0) {
                    // Drag down -> wheel down.
                    VMExecutor.mouseWheel(-steps)
                    scrollAccum -= steps * SCROLL_STEP
                }
            }
            lastX = event.x
            lastY = event.y
            return
        }
        if (gestureAbsolute) {
            if (hypot(event.x - downX, event.y - downY) > touchSlop) {
                movedSinceDown = true
            }
            sendAbs(event.x, event.y)
            return
        }
        if (!movedSinceDown &&
            hypot(event.x - downX, event.y - downY) > touchSlop
        ) {
            movedSinceDown = true
            if (!dragging) {
                removeCallbacks(longPressRunnable)
            }
        }
        sendRelative(event.x - lastX, event.y - lastY)
        lastX = event.x
        lastY = event.y
    }

    private fun onPointerUp(event: MotionEvent) {
        removeCallbacks(longPressRunnable)
        // Two fingers held together and lifted quickly: right click.
        if (event.pointerCount == 2 && twoFingerActive && !twoFingerMoved &&
            SystemClock.uptimeMillis() - twoFingerStart <= twoFingerTapTimeout
        ) {
            VMExecutor.mouseButton(BUTTON_RIGHT, true)
            VMExecutor.mouseButton(BUTTON_RIGHT, false)
            suppressTap = true
        }
        twoFingerActive = false
    }

    private fun onUp(event: MotionEvent) {
        edgeCandidate = null
        edgeConsumed = false
        removeCallbacks(longPressRunnable)
        val wasAbsolute = absoluteDown
        if (wasAbsolute) {
            absoluteDown = false
            VMExecutor.mouseButton(BUTTON_LEFT, false)
        }
        if (dragging) {
            // End of a long-press drag.
            VMExecutor.mouseButton(BUTTON_LEFT, false)
            dragging = false
            lastTapTime = 0L
        } else if (scrollMode) {
            val wasScrolling = scrollActive
            scrollMode = false
            scrollActive = false
            scrollAccum = 0f
            if (wasScrolling) {
                lastTapTime = 0L
            } else {
                // Second tap without a drag: keep it as a real click so a
                // double click in the guest is not seen as a single one.
                if (gestureAbsolute) {
                    sendAbs(event.x, event.y)
                }
                VMExecutor.mouseButton(BUTTON_LEFT, true)
                VMExecutor.mouseButton(BUTTON_LEFT, false)
                lastTapTime = SystemClock.uptimeMillis()
                lastTapX = event.x
                lastTapY = event.y
            }
        } else if (!suppressTap && !movedSinceDown && !twoFingerActive) {
            // Plain tap: left click (already pressed on down in absolute mode)
            // and remember it for double-tap scrolling.
            if (!wasAbsolute) {
                VMExecutor.mouseButton(BUTTON_LEFT, true)
                VMExecutor.mouseButton(BUTTON_LEFT, false)
            }
            lastTapTime = SystemClock.uptimeMillis()
            lastTapX = event.x
            lastTapY = event.y
        } else if (!suppressTap) {
            lastTapTime = 0L
        }
        twoFingerActive = false
        twoFingerMoved = false
        suppressTap = false
    }

    /**
     * Relative movement with sensitivity/acceleration and a sub-pixel residual
     * so rounding never accumulates into visible drift.
     */
    private fun sendRelative(dx: Float, dy: Float) {
        if (dx == 0f && dy == 0f) {
            return
        }
        var scale = Config.mouseSensitivity
        if (Config.mouseAcceleration) {
            scale *= 1f + (hypot(dx, dy) / 32f).coerceAtMost(1.5f)
        }
        residualX += dx * scale
        residualY += dy * scale
        val ix = residualX.toInt()
        val iy = residualY.toInt()
        if (ix != 0 || iy != 0) {
            VMExecutor.mouseMove(ix, iy)
            residualX -= ix
            residualY -= iy
        }
    }

    private fun sendAbs(x: Float, y: Float) {
        val w = width.coerceAtLeast(1)
        val h = height.coerceAtLeast(1)
        val nx = (x / w * ABS_RANGE).toInt().coerceIn(0, ABS_RANGE)
        val ny = (y / h * ABS_RANGE).toInt().coerceIn(0, ABS_RANGE)
        VMExecutor.mouseAbs(nx, ny)
    }

    private fun startDrag() {
        if (scrollMode || twoFingerActive || movedSinceDown) {
            return
        }
        dragging = true
        VMExecutor.mouseButton(BUTTON_LEFT, true)
    }

    private fun cancelGesture() {
        removeCallbacks(longPressRunnable)
        if (absoluteDown) {
            absoluteDown = false
            VMExecutor.mouseButton(BUTTON_LEFT, false)
        }
        if (dragging) {
            VMExecutor.mouseButton(BUTTON_LEFT, false)
            dragging = false
        }
        scrollMode = false
        scrollActive = false
        scrollAccum = 0f
        twoFingerActive = false
        twoFingerMoved = false
        suppressTap = false
        lastTapTime = 0L
    }

    /**
     * Returns false while the gesture is still a possible edge swipe (movement
     * is swallowed so the pointer does not jump), true when it should be
     * handled as a normal pointer drag.
     */
    private fun consumeEdgeSwipe(event: MotionEvent): Boolean {
        if (edgeConsumed) {
            // The gesture belongs to the menu now; swallow the remaining
            // moves as well, otherwise the distance accumulated while the
            // swipe was still a candidate is applied to the guest pointer in
            // one jump when the menu opens.
            lastX = event.x
            lastY = event.y
            return false
        }
        val edge = edgeCandidate ?: return true
        val dx = event.x - edgeStartX
        val dy = event.y - edgeStartY
        val threshold = max(touchSlop, 48f * resources.displayMetrics.density)
        val alongEdge = when (edge) {
            Edge.LEFT -> dx > 0f
            Edge.RIGHT -> dx < 0f
            Edge.TOP -> dy > 0f
            Edge.BOTTOM -> dy < 0f
        }
        if (!alongEdge && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
            // Dragging back into the screen: ordinary pointer movement.
            edgeCandidate = null
            return true
        }
        if (!alongEdge) {
            return false
        }
        val triggered = when (edge) {
            Edge.LEFT -> dx >= threshold && abs(dx) > abs(dy)
            Edge.RIGHT -> -dx >= threshold && abs(dx) > abs(dy)
            Edge.TOP -> dy >= threshold && abs(dy) > abs(dx)
            Edge.BOTTOM -> -dy >= threshold && abs(dy) > abs(dx)
        }
        if (triggered) {
            edgeConsumed = true
            edgeCandidate = null
            removeCallbacks(longPressRunnable)
            // Do not let the tail of this gesture become a tap / drag.
            movedSinceDown = true
            suppressTap = true
            if (absoluteDown) {
                absoluteDown = false
                VMExecutor.mouseButton(BUTTON_LEFT, false)
            }
            if (dragging) {
                dragging = false
                VMExecutor.mouseButton(BUTTON_LEFT, false)
            }
            post { onEdgeSwipe?.invoke(edge) }
        }
        return false
    }

    private fun fingerDistance(event: MotionEvent): Float {
        val dx = event.getX(0) - event.getX(1)
        val dy = event.getY(0) - event.getY(1)
        return hypot(dx, dy)
    }

    companion object {
        @Volatile
        private var activeInstance: LimboNativeSurface? = null

        private const val BUTTON_LEFT = 0
        private const val BUTTON_MIDDLE = 1
        private const val BUTTON_RIGHT = 2
        private const val SCROLL_STEP = 48f
        private const val ABS_RANGE = 0x7fff
    }
}
