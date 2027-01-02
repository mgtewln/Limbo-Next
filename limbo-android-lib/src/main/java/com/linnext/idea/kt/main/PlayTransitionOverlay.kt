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
import android.content.res.Configuration
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.core.content.ContextCompat
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import com.google.android.material.card.MaterialCardView
import com.linnext.emu.lib.R
import kotlin.math.max

/**
 * "Play -> fullscreen -> fade" hand-off played in the configuration window
 * before the display activity (ANativeWindow) is started.
 *
 * A copy of the hero rectangle (or of the little play FAB) is added on top of
 * `android.R.id.content` and animated to cover the whole content area:
 *
 *  - portrait:  scaleX/scaleY + translation, the rectangle ends exactly at the
 *               content bounds;
 *  - landscape: a single animation that rotates the rectangle by 90 degrees
 *               *and* scales it (uniformly, so rotation and scale commute), so
 *               it covers the content even after the turn.
 *
 * The play triangle is counter-scaled with the card, so it keeps its original
 * size and stays in the centre of the rectangle for the whole flight; in
 * landscape it is also counter-rotated so it stays upright.
 *
 * The overlay only expands on its own; the fade is started by the activity via
 * [fadeOut] once the VM preflight is ready, so a slow start path can be hidden
 * behind the already full-screen rectangle instead of showing a half-played
 * animation.  [Callback.onFadeStart] is called just before the 150 ms fade
 * begins (the display activity is started there) and [Callback.onDone] after
 * the overlay has been removed, whatever the outcome.
 *
 * The overlay is deliberately not clickable/focusable: it is a visual copy,
 * not a new control.  [cancel] is idempotent and always removes the view, so
 * an interrupted transition (back, home, onDestroy, failed preflight) cannot
 * leave a view behind.
 */
class PlayTransitionOverlay(private val activity: Activity) {

    interface Callback {
        /** The rectangle has reached full-screen; fade when the VM is ready. */
        fun onCovered()

        /** The fast fade is about to start; launch the display activity here. */
        fun onFadeStart()

        /** The overlay has been detached (completed, aborted or cancelled). */
        fun onDone()
    }

    companion object {
        private const val TAG = "PlayTransitionOverlay"

        /** Rectangle expansion, Material motion. */
        const val EXPAND_DURATION_MS = 360L

        /** Fast fade requested by the transition: 120..180 ms. */
        const val FADE_DURATION_MS = 150L

        /** Landscape: the rectangle turns a quarter turn clockwise. */
        private const val LANDSCAPE_ROTATION = 90f

        /** Draw above the toolbar (8dp) and the FAB cluster (5dp). */
        private const val OVERLAY_ELEVATION_DP = 24f

        /** Extra coverage so rounding in the rotated fit cannot leave a seam. */
        private const val LANDSCAPE_OVERSHOOT = 1.01f
    }

    private var root: FrameLayout? = null
    private var card: MaterialCardView? = null
    private var play: ImageView? = null
    private var expandAnimator: ValueAnimator? = null
    private var fadeAnimator: ValueAnimator? = null
    private var callback: Callback? = null
    private var finished = false
    private var covered = false
    private var fading = false

    private val timeout = Runnable {
        if (root != null) {
            Log.w(TAG, "forward overlay timeout, force removing")
            cancel()
        }
    }

    /** True while the overlay is attached and has not finished/cancelled. */
    val isRunning: Boolean
        get() = root != null && !finished

    /** True once [fadeOut] was accepted. */
    val isFading: Boolean
        get() = fading

    /**
     * Starts the expansion.
     *
     * @param startRect `[x, y, width, height]` of the source rectangle in
     *        screen coordinates (see [HeroTransfer.screenRect]).
     * @param cornerRadius corner radius of the source rectangle in px.
     * @param playIconSize size of the centred play triangle in px.
     */
    fun start(
        startRect: IntArray,
        cornerRadius: Float,
        playIconSize: Int,
        callback: Callback
    ) {
        if (isRunning || activity.isFinishing || activity.isDestroyed) {
            return
        }
        val content = activity.findViewById<ViewGroup>(android.R.id.content) ?: return
        if (startRect.size < 4 || startRect[2] <= 0 || startRect[3] <= 0) {
            return
        }
        this.callback = callback
        finished = false
        covered = false
        fading = false

        val startW = startRect[2]
        val startH = startRect[3]
        val origin = IntArray(2)
        content.getLocationOnScreen(origin)
        val left = startRect[0] - origin[0]
        val top = startRect[1] - origin[1]
        Log.d(
            TAG,
            "create landscape=${activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE} " +
                    "rect=${startRect[0]},${startRect[1]},${startRect[2]},${startRect[3]} " +
                    "radius=$cornerRadius icon=$playIconSize"
        )

        val overlay = FrameLayout(activity)
        // Visual copy only: never intercept touches and never take focus.
        overlay.isClickable = false
        overlay.isFocusable = false
        overlay.importantForAccessibility =
            View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        overlay.clipChildren = false
        overlay.elevation =
            OVERLAY_ELEVATION_DP * activity.resources.displayMetrics.density

        val playCard = MaterialCardView(activity)
        playCard.cardElevation = 0f
        playCard.strokeWidth = 0
        playCard.setCardBackgroundColor(
            ContextCompat.getColor(activity, R.color.vm_icon_rect)
        )
        playCard.radius = cornerRadius.coerceAtLeast(1f)
        playCard.useCompatPadding = false
        playCard.setPreventCornerOverlap(false)
        playCard.setContentPadding(0, 0, 0, 0)
        playCard.pivotX = startW / 2f
        playCard.pivotY = startH / 2f

        val iconSize = playIconSize.coerceAtLeast(1)
        val playView = ImageView(activity)
        playView.setImageDrawable(
            ContextCompat.getDrawable(activity, R.drawable.ic_play_triangle)
        )
        playView.scaleType = ImageView.ScaleType.FIT_CENTER
        playView.isClickable = false
        playView.isFocusable = false
        playView.pivotX = iconSize / 2f
        playView.pivotY = iconSize / 2f
        playCard.addView(
            playView,
            FrameLayout.LayoutParams(iconSize, iconSize, Gravity.CENTER)
        )

        // LEFT (not START): the start rectangle is in absolute screen
        // coordinates and must not be mirrored in RTL layouts.
        val params = FrameLayout.LayoutParams(startW, startH, Gravity.TOP or Gravity.LEFT)
        params.leftMargin = left
        params.topMargin = top
        overlay.addView(playCard, params)
        content.addView(
            overlay,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        root = overlay
        card = playCard
        play = playView

        // Wait for the first layout pass: the target scales depend on the
        // overlay's real (content) size, and the pivot is only meaningful once
        // the card has a size.
        overlay.post { beginExpansion(startW, startH, left, top, 0) }
    }

    private fun beginExpansion(
        startW: Int,
        startH: Int,
        left: Int,
        top: Int,
        attempt: Int
    ) {
        val overlay = root ?: return
        val playCard = card ?: return
        val icon = play ?: return
        if (finished) {
            return
        }
        if (overlay.width <= 0 || overlay.height <= 0) {
            // Not laid out yet (or the activity is going away): retry a couple
            // of frames, then give up without leaving the overlay behind.
            if (attempt < 3) {
                overlay.post { beginExpansion(startW, startH, left, top, attempt + 1) }
            } else {
                cancel()
            }
            return
        }

        val rootW = overlay.width.toFloat()
        val rootH = overlay.height.toFloat()
        val landscape = activity.resources.configuration.orientation ==
                Configuration.ORIENTATION_LANDSCAPE
        Log.d(TAG, "beginExpansion content=${overlay.width}x${overlay.height} landscape=$landscape")

        // Portrait: stretch each axis to the content bounds.  Landscape: use a
        // single uniform scale (so scale and rotation commute) large enough
        // that the quarter-turned rectangle (startH x startW after the turn)
        // still covers the whole content.
        val targetScaleX: Float
        val targetScaleY: Float
        if (landscape) {
            val scale = max(rootW / startH, rootH / startW) * LANDSCAPE_OVERSHOOT
            targetScaleX = scale
            targetScaleY = scale
        } else {
            targetScaleX = rootW / startW
            targetScaleY = rootH / startH
        }

        // Move the (pivot-scaled) centre of the rectangle to the centre of the
        // overlay, so the expanded rectangle covers the content exactly.
        val targetTranslationX = rootW / 2f - (left + startW / 2f)
        val targetTranslationY = rootH / 2f - (top + startH / 2f)

        val startRadius = playCard.radius
        val motion = FastOutSlowInInterpolator()
        val animator = ValueAnimator.ofFloat(0f, 1f)
        animator.duration = EXPAND_DURATION_MS
        animator.interpolator = motion
        animator.addUpdateListener { animation ->
            val f = animation.animatedFraction
            val scaleX = 1f + (targetScaleX - 1f) * f
            val scaleY = 1f + (targetScaleY - 1f) * f
            playCard.scaleX = scaleX
            playCard.scaleY = scaleY
            playCard.translationX = targetTranslationX * f
            playCard.translationY = targetTranslationY * f
            if (landscape) {
                // Rotation and scale are interpolated together in this one
                // animator (no "turn first, then grow" phase).
                playCard.rotation = LANDSCAPE_ROTATION * f
                icon.rotation = -LANDSCAPE_ROTATION * f
            }
            // Counter-scale the triangle: it keeps its original size while the
            // card grows, and stays in the centre.
            icon.scaleX = 1f / scaleX
            icon.scaleY = 1f / scaleY
            // Rounded rectangle -> square as it approaches full screen.
            playCard.radius = startRadius * (1f - f)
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
                covered = true
                callback?.onCovered()
            }
        })
        expandAnimator = animator
        animator.start()
    }

    /**
     * Fast fade requested once the rectangle is full-screen and the VM start
     * path is ready.  Ignored before [start] or after a finish/cancel.
     */
    fun fadeOut() {
        if (finished || fading || !covered) {
            Log.d(TAG, "fadeOut ignored finished=$finished fading=$fading covered=$covered")
            return
        }
        val overlay = root ?: return
        fading = true
        Log.d(TAG, "fadeOut start")
        // Let the activity start the display while the fade runs, so the
        // display activity is ready by the time the overlay is gone.
        callback?.onFadeStart()

        val animator = ValueAnimator.ofFloat(1f, 0f)
        animator.duration = FADE_DURATION_MS
        animator.interpolator = FastOutSlowInInterpolator()
        animator.addUpdateListener { animation ->
            overlay.alpha = animation.animatedValue as Float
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
                finish()
            }
        })
        fadeAnimator = animator
        animator.start()
        // The fade itself must never leave the overlay behind (the expansion
        // may have legitimately waited for a slow VM preflight before this).
        overlay.postDelayed(timeout, FADE_DURATION_MS + 800L)
    }

    /** Stops the flight and removes the overlay; safe to call more than once. */
    fun cancel() {
        if (finished) {
            return
        }
        Log.d(TAG, "cancel")
        finished = true
        expandAnimator?.cancel()
        fadeAnimator?.cancel()
        expandAnimator = null
        fadeAnimator = null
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
        expandAnimator = null
        fadeAnimator = null
        val done = callback
        detach()
        done?.onDone()
    }

    private fun detach() {
        val overlay = root
        overlay?.removeCallbacks(timeout)
        overlay?.animate()?.cancel()
        overlay?.alpha = 0f
        overlay?.visibility = View.GONE
        (overlay?.parent as? ViewGroup)?.removeView(overlay)
        Log.d(TAG, "detach removed=${overlay != null}")
        root = null
        card = null
        play = null
        callback = null
    }
}
