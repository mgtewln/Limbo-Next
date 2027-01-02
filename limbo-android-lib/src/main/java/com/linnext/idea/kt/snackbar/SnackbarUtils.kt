/*
 * Copyright (C) Max Kastanas 2012
 * SPDX-License-Identifier: GPL-2.0-or-later
 */
package com.linnext.idea.kt.snackbar

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.view.ViewGroup
import com.google.android.material.snackbar.Snackbar

/**
 * Global replacement for Toast, based on Material Snackbar.
 *
 * It keeps track of the currently resumed Activity so callers that only have a
 * Context (Service/Application) can still show a Snackbar on the active screen.
 * If no Activity is available the last message is queued and shown when the next
 * Activity resumes.
 */
object SnackbarUtils {
    private const val TAG = "SnackbarUtils"

    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var currentActivity: Activity? = null

    @Volatile
    private var installed = false

    // Only the latest message is kept while no Activity is visible.
    private var pendingMessage: CharSequence? = null
    private var pendingLong = false

    @JvmStatic
    fun install(application: Application) {
        if (installed) {
            return
        }
        installed = true
        application.registerActivityLifecycleCallbacks(
            object : Application.ActivityLifecycleCallbacks {
                override fun onActivityResumed(activity: Activity) {
                    currentActivity = activity
                    flush(activity)
                }

                override fun onActivityPaused(activity: Activity) {
                    if (currentActivity === activity) {
                        currentActivity = null
                    }
                }

                override fun onActivityDestroyed(activity: Activity) {
                    if (currentActivity === activity) {
                        currentActivity = null
                    }
                }

                override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                }

                override fun onActivityStarted(activity: Activity) {
                }

                override fun onActivityStopped(activity: Activity) {
                }

                override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {
                }
            }
        )
    }

    @JvmStatic
    fun showShort(context: Context, msg: CharSequence?) {
        show(context, msg, false)
    }

    @JvmStatic
    fun showLong(context: Context, msg: CharSequence?) {
        show(context, msg, true)
    }

    @JvmStatic
    fun show(context: Context, msg: CharSequence?, isLong: Boolean) {
        val text = msg?.takeIf { it.isNotEmpty() } ?: return
        mainHandler.post {
            val activity = resolveActivity(context)
            if (activity == null || activity.isFinishing || activity.isDestroyed) {
                queue(text, isLong)
                return@post
            }
            val view = findView(activity)
            if (view == null) {
                queue(text, isLong)
                return@post
            }
            try {
                Snackbar.make(
                    view,
                    text,
                    if (isLong) Snackbar.LENGTH_LONG else Snackbar.LENGTH_SHORT
                ).show()
            } catch (e: Exception) {
                Log.w(TAG, "Could not show Snackbar: ${e.message}")
            }
        }
    }

    private fun resolveActivity(context: Context): Activity? {
        if (context is Activity) {
            return context
        }
        return currentActivity
    }

    private fun findView(activity: Activity): View? {
        return activity.findViewById<ViewGroup>(android.R.id.content)
            ?: activity.window?.decorView
    }

    private fun queue(msg: CharSequence, isLong: Boolean) {
        pendingMessage = msg
        pendingLong = isLong
    }

    private fun flush(activity: Activity) {
        val msg = pendingMessage ?: return
        val isLong = pendingLong
        pendingMessage = null
        mainHandler.post {
            if (currentActivity !== activity || activity.isFinishing || activity.isDestroyed) {
                return@post
            }
            val view = findView(activity) ?: return@post
            try {
                Snackbar.make(
                    view,
                    msg,
                    if (isLong) Snackbar.LENGTH_LONG else Snackbar.LENGTH_SHORT
                ).show()
            } catch (e: Exception) {
                Log.w(TAG, "Could not show pending Snackbar: ${e.message}")
            }
        }
    }
}
