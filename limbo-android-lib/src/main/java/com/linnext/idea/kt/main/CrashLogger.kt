/*
 * Copyright (C) Max Kastanas 2012
 * SPDX-License-Identifier: GPL-2.0-or-later
 */
package com.linnext.idea.kt.main

import android.content.Context
import android.os.Build
import android.os.Environment
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Writes uncaught exception stack traces under /limbo so a crash can be
 * diagnosed without a logcat connection. Tries the shared internal storage
 * first, then the app-specific external files dir, then internal cache.
 */
object CrashLogger {
    private const val TAG = "CrashLogger"
    private var installed = false

    @JvmStatic
    fun install(context: Context) {
        if (installed) {
            return
        }
        installed = true
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                writeCrash(appContext, thread, throwable)
            } catch (ignored: Throwable) {
                Log.e(TAG, "Could not write crash log", ignored)
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    private fun writeCrash(context: Context, thread: Thread, throwable: Throwable) {
        val body = buildString {
            appendLine("Limbo crash report")
            appendLine("time: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())}")
            appendLine("app: ${Config.APP_NAME}")
            appendLine("version: ${LimboApplication.getLimboVersionString()}")
            appendLine("arch: ${LimboApplication.arch}")
            appendLine("device: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("thread: ${thread.name}")
            appendLine()
            appendLine(Log.getStackTraceString(throwable))
            appendLine()
            appendLine("---- last app log ----")
            appendLine(readLogTail())
        }

        val fileName = "crash.txt"
        val dirs = listOfNotNull(
            File(Environment.getExternalStorageDirectory(), "limbo"),
            context.getExternalFilesDir(null)?.let { File(it, "limbo") },
            File(context.cacheDir, "limbo")
        )
        var written = false
        for (dir in dirs) {
            try {
                if (!dir.exists() && !dir.mkdirs()) {
                    continue
                }
                val file = File(dir, fileName)
                if (file.exists()) {
                    file.appendText(
                        "\n\n==================== new crash ====================\n" + body
                    )
                } else {
                    file.writeText(body)
                }
                written = true
                Log.e(TAG, "Crash log written to ${file.absolutePath}")
            } catch (e: Throwable) {
                Log.e(TAG, "Could not write crash log to ${dir.absolutePath}", e)
            }
        }
        if (!written) {
            Log.e(TAG, "Crash log could not be written to any location")
        }
    }

    private fun readLogTail(): String {
        return try {
            val path = Config.logFilePath ?: return "(no app log path)"
            val file = File(path)
            if (!file.exists()) {
                return "(no app log file: $path)"
            }
            val lines = file.readLines()
            lines.takeLast(200).joinToString("\n")
        } catch (e: Throwable) {
            "(could not read app log: ${e.message})"
        }
    }
}
