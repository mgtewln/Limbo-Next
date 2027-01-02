package com.linnext.idea.kt.ui

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.core.view.NestedScrollingParent2
import androidx.core.view.ViewParentCompat

/**
 * Fragment container that forwards the Preference RecyclerView's nested
 * scrolling to the outer CoordinatorLayout.  A plain FrameLayout would stop
 * the nested-scroll chain, so the AppBarLayout could not receive the list
 * scroll and the collapsing title would not move.
 */
class NestedScrollingFrameLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr), NestedScrollingParent2 {

    override fun onStartNestedScroll(child: View, target: View, axes: Int, type: Int): Boolean {
        val parent = parent ?: return false
        return ViewParentCompat.onStartNestedScroll(parent, child, target, axes, type)
    }

    override fun onNestedScrollAccepted(child: View, target: View, axes: Int, type: Int) {
        parent?.let {
            ViewParentCompat.onNestedScrollAccepted(it, child, target, axes, type)
        }
    }

    override fun onStopNestedScroll(target: View, type: Int) {
        parent?.let { ViewParentCompat.onStopNestedScroll(it, target, type) }
    }

    override fun onNestedScroll(
        target: View,
        dxConsumed: Int,
        dyConsumed: Int,
        dxUnconsumed: Int,
        dyUnconsumed: Int,
        type: Int
    ) {
        parent?.let {
            ViewParentCompat.onNestedScroll(
                it, target, dxConsumed, dyConsumed, dxUnconsumed, dyUnconsumed, type
            )
        }
    }

    override fun onNestedPreScroll(
        target: View,
        dx: Int,
        dy: Int,
        consumed: IntArray,
        type: Int
    ) {
        parent?.let {
            ViewParentCompat.onNestedPreScroll(it, target, dx, dy, consumed, type)
        }
    }

    override fun onStartNestedScroll(child: View, target: View, axes: Int): Boolean =
        onStartNestedScroll(child, target, axes, ViewCompatType)

    override fun onNestedScrollAccepted(child: View, target: View, axes: Int) {
        onNestedScrollAccepted(child, target, axes, ViewCompatType)
    }

    override fun onStopNestedScroll(target: View) {
        onStopNestedScroll(target, ViewCompatType)
    }

    override fun onNestedScroll(
        target: View,
        dxConsumed: Int,
        dyConsumed: Int,
        dxUnconsumed: Int,
        dyUnconsumed: Int
    ) {
        onNestedScroll(target, dxConsumed, dyConsumed, dxUnconsumed, dyUnconsumed, ViewCompatType)
    }

    override fun onNestedPreScroll(target: View, dx: Int, dy: Int, consumed: IntArray) {
        onNestedPreScroll(target, dx, dy, consumed, ViewCompatType)
    }

    override fun onNestedFling(
        target: View,
        velocityX: Float,
        velocityY: Float,
        consumed: Boolean
    ): Boolean = parent?.let {
        ViewParentCompat.onNestedFling(it, target, velocityX, velocityY, consumed)
    } ?: false

    override fun onNestedPreFling(
        target: View,
        velocityX: Float,
        velocityY: Float
    ): Boolean = parent?.let {
        ViewParentCompat.onNestedPreFling(it, target, velocityX, velocityY)
    } ?: false

    override fun getNestedScrollAxes(): Int =
        (parent as? ViewGroup)?.nestedScrollAxes ?: 0

    private companion object {
        const val ViewCompatType = 0 // ViewCompat.TYPE_TOUCH
    }
}
