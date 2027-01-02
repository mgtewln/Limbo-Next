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

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.core.content.ContextCompat
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import com.linnext.emu.lib.R
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Reverse of the play hand-off: the last VM frame starts full-screen and
 * shrinks back into the configuration page's hero rectangle.
 *
 * It is started by the configuration page when it resumes after the display
 * activity closed.  The flight is symmetric with [PlayTransitionOverlay]:
 *
 *  - same 360 ms FastOutSlowIn motion;
 *  - the destination rect goes from the full content bounds to the current
 *    hero rect (the hero is never moved by this overlay, so BottomSheet/hero
 *    entrance flights are unaffected);
 *  - the corner radius goes 0 -> hero card radius (the forward flight went
 *    hero radius -> 0);
 *  - in landscape the rectangle is turned back from 90 deg to 0 deg while it
 *    shrinks (the forward flight turned 0 -> 90 while it grew).
 *
 * The snapshot itself is always drawn upright and centre-cropped inside the
 * moving rectangle; the rotation is applied to the rectangle's rounded clip
 * window.  That avoids showing the VM frame sideways or stretched during the
 * turn, while the rectangle's turn/shrink reads exactly like the reverse of the
 * entrance.  At the end the rectangle and its rounded corners coincide with
 * the hero card, so removing the overlay reveals the hero picture underneath
 * without a jump.  In landscape the overlay fades in over the first ~80 ms so
 * the rotated window does not pop over the already settled configuration page.
 */
class FrameReturnOverlay(private val activity: Activity) {

    interface Callback {
        /** Overlay detached (completed or cancelled). */
        fun onDone()
    }

    companion object {
        private const val TAG = "FrameReturnOverlay"

        /** Same duration as the forward expansion. */
        const val DURATION_MS = 360L

        /** Landscape: start at the forward flight's 90 degree end angle. */
        private const val LANDSCAPE_ROTATION = 90f

        /** Fade-in of the overlay (fraction of [DURATION_MS], ~80 ms). */
        private const val FADE_IN_FRACTION = 0.22f

        /**
         * The last ~10% of the flight fades the overlay out onto the hero
         * underneath (identical pixels), so even if the view removal were
         * delayed the configuration page can never stay covered.
         */
        private const val FADE_OUT_START_FRACTION = 0.90f

        /** Hard safety net: an overlay can never outlive the flight by much. */
        private const val TIMEOUT_SLACK_MS = 800L

        /** Draw above the toolbar/FAB, like the forward overlay. */
        private const val OVERLAY_ELEVATION_DP = 24f
    }

    private var root: FrameLayout? = null
    private var flight: FrameFlightView? = null
    private var animator: ValueAnimator? = null
    private var callback: Callback? = null
    private var finished = false

    private val timeout = Runnable {
        if (root != null) {
            Log.w(TAG, "flight timeout, force removing overlay")
            cancel()
        }
    }

    val isRunning: Boolean
        get() = root != null && !finished

    /**
     * @param heroRect `[x, y, width, height]` of the current hero card in
     *        screen coordinates.
     * @param heroRadius corner radius of the hero card in px.
     * @param playIconSize size of the hero play triangle in px.
     * @param bitmap last captured VM frame (already owned by the caller).
     */
    fun start(
        heroRect: IntArray,
        heroRadius: Float,
        playIconSize: Int,
        bitmap: Bitmap,
        callback: Callback
    ) {
        if (isRunning || activity.isFinishing || activity.isDestroyed ||
            bitmap.isRecycled || heroRect.size < 4 ||
            heroRect[2] <= 0 || heroRect[3] <= 0
        ) {
            return
        }
        val content = activity.findViewById<ViewGroup>(android.R.id.content) ?: return
        val origin = IntArray(2)
        content.getLocationOnScreen(origin)
        val left = (heroRect[0] - origin[0]).toFloat()
        val top = (heroRect[1] - origin[1]).toFloat()
        val right = left + heroRect[2]
        val bottom = top + heroRect[3]
        val landscape = activity.resources.configuration.orientation ==
                Configuration.ORIENTATION_LANDSCAPE
        Log.d(
            TAG,
            "create landscape=$landscape hero=[${heroRect[0]},${heroRect[1]}," +
                    "${heroRect[2]},${heroRect[3]}] local=[$left,$top,$right,$bottom] " +
                    "bitmap=${bitmap.width}x${bitmap.height} radius=$heroRadius"
        )

        val overlay = FrameLayout(activity)
        // Swallow touches for the short flight so the BottomSheet/hero cannot
        // be dragged while the landing rect is being computed; there is no
        // click action.
        overlay.isClickable = true
        overlay.isFocusable = false
        overlay.importantForAccessibility =
            View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        overlay.clipChildren = false
        overlay.elevation =
            OVERLAY_ELEVATION_DP * activity.resources.displayMetrics.density

        val flightView = FrameFlightView(activity)
        flightView.bitmap = bitmap
        flightView.heroRect.set(left, top, right, bottom)
        flightView.heroRadius = heroRadius.coerceAtLeast(0f)
        flightView.rotationStart =
            if (landscape) {
                LANDSCAPE_ROTATION
            } else {
                0f
            }
        flightView.playDrawable =
            ContextCompat.getDrawable(activity, R.drawable.ic_play_triangle)
        flightView.playSize = playIconSize.coerceAtLeast(1).toFloat()

        overlay.addView(
            flightView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        content.addView(
            overlay,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        root = overlay
        flight = flightView
        this.callback = callback
        overlay.post { begin(overlay, flightView, 0) }
        // Never let a stuck/never-ending animator keep an overlay on top of
        // the configuration page.
        overlay.postDelayed(timeout, DURATION_MS + TIMEOUT_SLACK_MS)
    }

    private fun begin(overlay: FrameLayout, flightView: FrameFlightView, attempt: Int) {
        if (finished) {
            return
        }
        if (overlay.width <= 0 || overlay.height <= 0) {
            if (attempt < 3) {
                overlay.post { begin(overlay, flightView, attempt + 1) }
            } else {
                Log.w(TAG, "content not laid out, cancelling flight")
                cancel()
            }
            return
        }
        flightView.startRect.set(
            0f,
            0f,
            overlay.width.toFloat(),
            overlay.height.toFloat()
        )
        overlay.alpha = 0f
        Log.d(
            TAG,
            "begin content=${overlay.width}x${overlay.height} " +
                    "rotationStart=${flightView.rotationStart} " +
                    "hero=${flightView.heroRect}"
        )

        val animator = ValueAnimator.ofFloat(0f, 1f)
        animator.duration = DURATION_MS
        animator.interpolator = FastOutSlowInInterpolator()
        animator.addUpdateListener { animation ->
            val f = animation.animatedFraction
            var alpha = (f / FADE_IN_FRACTION).coerceIn(0f, 1f)
            if (f > FADE_OUT_START_FRACTION) {
                // Fade the last few frames onto the identical hero picture.
                alpha *= (1f - (f - FADE_OUT_START_FRACTION) /
                        (1f - FADE_OUT_START_FRACTION)).coerceIn(0f, 1f)
            }
            overlay.alpha = alpha
            flightView.progress = f
            flightView.invalidate()
        }
        animator.addListener(object : AnimatorListenerAdapter() {
            private var cancelled = false

            override fun onAnimationCancel(animation: Animator) {
                cancelled = true
            }

            override fun onAnimationEnd(animation: Animator) {
                if (cancelled || finished) {
                    return
                }
                Log.d(TAG, "animation end")
                finish()
            }
        })
        this.animator = animator
        animator.start()
    }

    /** Stops the flight and removes the overlay; safe to call more than once. */
    fun cancel() {
        if (finished) {
            return
        }
        Log.d(TAG, "cancel")
        finished = true
        animator?.cancel()
        animator = null
        val done = callback
        detach()
        done?.onDone()
    }

    private fun finish() {
        if (finished) {
            return
        }
        Log.d(TAG, "finish")
        finished = true
        animator = null
        val done = callback
        detach()
        done?.onDone()
    }

    private fun detach() {
        val overlay = root
        overlay?.removeCallbacks(timeout)
        overlay?.alpha = 0f
        overlay?.visibility = View.GONE
        (overlay?.parent as? ViewGroup)?.removeView(overlay)
        Log.d(TAG, "detach removed=${overlay != null}")
        root = null
        flight = null
        callback = null
    }
}

/**
 * Draws the last VM frame (upright, centre-cropped) inside a rectangle that
 * moves from [startRect] to [heroRect] while its rounded clip window turns from
 * [rotationStart] to 0 and its corner radius grows to [heroRadius].
 */
private class FrameFlightView(context: Context) : View(context) {

    var bitmap: Bitmap? = null
    val startRect = RectF()
    val heroRect = RectF()
    var heroRadius = 0f
    var rotationStart = 0f
    var playDrawable: Drawable? = null
    var playSize = 0f

    var progress = 0f
        set(value) {
            field = value.coerceIn(0f, 1f)
        }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val path = Path()
    private val matrix = Matrix()
    private val bounds = RectF()
    private val drawRect = RectF()
    private val srcRect = Rect()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val bmp = bitmap ?: return
        if (bmp.isRecycled) {
            return
        }
        val f = progress
        drawRect.set(
            startRect.left + (heroRect.left - startRect.left) * f,
            startRect.top + (heroRect.top - startRect.top) * f,
            startRect.right + (heroRect.right - startRect.right) * f,
            startRect.bottom + (heroRect.bottom - startRect.bottom) * f
        )
        val width = drawRect.width()
        val height = drawRect.height()
        if (width <= 0f || height <= 0f) {
            return
        }
        val angle = rotationStart * (1f - f)
        val radius = heroRadius * f

        // Rounded window in local coordinates, centred on (0,0), then turned
        // and scaled so its bounding box is exactly `drawRect`.
        path.reset()
        path.addRoundRect(
            -width / 2f, -height / 2f, width / 2f, height / 2f,
            radius, radius, Path.Direction.CW
        )
        if (angle != 0f) {
            matrix.reset()
            matrix.setRotate(angle)
            path.transform(matrix)
            path.computeBounds(bounds, true)
            if (bounds.width() > 0f && bounds.height() > 0f) {
                matrix.reset()
                matrix.setScale(width / bounds.width(), height / bounds.height())
                path.transform(matrix)
            }
        }
        path.offset(drawRect.centerX(), drawRect.centerY())

        // Upright centre-crop of the frame into the rectangle.  The rotated
        // window clips it, so the picture itself never turns sideways or is
        // stretched by the non-square hero shape.
        val scale = max(width / bmp.width, height / bmp.height)
        val srcW = (width / scale).roundToInt().coerceAtLeast(1)
        val srcH = (height / scale).roundToInt().coerceAtLeast(1)
        val srcLeft = ((bmp.width - srcW) / 2).coerceAtLeast(0)
        val srcTop = ((bmp.height - srcH) / 2).coerceAtLeast(0)
        srcRect.set(srcLeft, srcTop, srcLeft + srcW, srcTop + srcH)

        canvas.save()
        canvas.clipPath(path)
        canvas.drawBitmap(bmp, srcRect, drawRect, paint)

        // The play triangle reappears while the rectangle lands on the hero,
        // ending exactly on the hero's own play key.
        val play = playDrawable
        val size = playSize
        if (play != null && size > 0f) {
            val alpha = ((f - 0.55f) / 0.45f).coerceIn(0f, 1f)
            if (alpha > 0f) {
                val half = size / 2f
                play.setBounds(
                    (drawRect.centerX() - half).roundToInt(),
                    (drawRect.centerY() - half).roundToInt(),
                    (drawRect.centerX() + half).roundToInt(),
                    (drawRect.centerY() + half).roundToInt()
                )
                play.alpha = (alpha * 255).roundToInt()
                play.draw(canvas)
            }
        }
        canvas.restore()
    }
}
