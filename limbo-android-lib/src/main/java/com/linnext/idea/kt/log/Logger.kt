/*
 * Copyright (C) Max Kastanas 2012
 * SPDX-License-Identifier: GPL-2.0-or-later
 */
package com.linnext.idea.kt.log

import android.app.Activity
import android.content.DialogInterface
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Environment
import android.text.InputType
import android.text.Spannable
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.util.Log
import android.widget.ScrollView
import android.widget.TextView
import com.linnext.emu.lib.R
import com.linnext.idea.kt.dialog.M3Dialogs
import com.linnext.idea.kt.files.FileUtils
import com.linnext.idea.kt.machine.Machine.FileType
import com.linnext.idea.kt.main.Config
import com.linnext.idea.kt.main.LimboApplication
import com.linnext.idea.kt.main.LimboFileManager
import com.linnext.idea.kt.snackbar.SnackbarUtils
import java.io.File
import java.util.Scanner

/** Custom logger for android so users can view the log if something went wrong */
object Logger {
    const val TAG = "Logger"

    @JvmStatic
    fun formatAndroidLog(contents: String): Spannable {
        val formattedString = SpannableString(contents)
        if (contents.isEmpty()) {
            return formattedString
        }

        var scanner: Scanner? = null
        try {
            val sc = Scanner(contents)
            scanner = sc
            var counter = 0
            while (sc.hasNextLine()) {
                val line = sc.nextLine()
                val colorSpan: ForegroundColorSpan? = when {
                    line.startsWith("E/") || line.contains(" E ") ->
                        ForegroundColorSpan(Color.parseColor("#F78181"))
                    line.startsWith("W/") || line.contains(" W ") ->
                        ForegroundColorSpan(Color.parseColor("#81A3F7"))
                    line.startsWith("D/") || line.contains(" D ") ->
                        ForegroundColorSpan(Color.parseColor("#B1FFD7"))
                    else -> null
                }
                if (colorSpan != null) {
                    formattedString.setSpan(
                        colorSpan,
                        counter,
                        counter + line.length,
                        Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                }
                counter += line.length + 1
            }
        } catch (ex: Exception) {
            Log.w(TAG, "Could not format limbo log: " + ex.message)
        } finally {
            scanner?.let {
                try {
                    it.close()
                } catch (ex: Exception) {
                    if (Config.debug) {
                        ex.printStackTrace()
                    }
                }
            }
        }
        return formattedString
    }

    @JvmStatic
    fun promptShowLog(activity: Activity) {
        val alertDialog = M3Dialogs.builder(activity).create()
        alertDialog.setTitle(activity.getString(R.string.ShowLog))
        val stateView = TextView(activity)
        stateView.setText(R.string.LogWarning)
        stateView.setPadding(20, 20, 20, 20)
        alertDialog.setView(stateView)

        alertDialog.setButton(
            DialogInterface.BUTTON_POSITIVE,
            activity.getString(R.string.Yes)
        ) { _, _ -> viewLimboLog(activity) }
        alertDialog.setButton(
            DialogInterface.BUTTON_NEGATIVE,
            activity.getString(R.string.Cancel)
        ) { _, _ -> }
        alertDialog.show()
    }

    @JvmStatic
    fun UIAlertLog(activity: Activity, title: String?, body: Spannable) {
        val alertDialog = M3Dialogs.builder(activity).create()
        alertDialog.setTitle(title)
        val textView = TextView(activity)
        textView.setPadding(20, 20, 20, 20)
        textView.setText(body)
        textView.setBackgroundColor(Color.BLACK)
        textView.setTextSize(12f)
        textView.setInputType(InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)
        textView.setSingleLine(false)
        val view = ScrollView(activity)
        view.addView(textView)
        alertDialog.setView(view)
        alertDialog.setCanceledOnTouchOutside(false)
        alertDialog.setButton(
            DialogInterface.BUTTON_POSITIVE,
            activity.getString(R.string.Ok)
        ) { _, _ -> alertDialog.dismiss() }
        alertDialog.setButton(
            DialogInterface.BUTTON_NEUTRAL,
            activity.getString(R.string.CopyTo)
        ) { _, _ ->
            alertDialog.dismiss()
            // Ask the system for a target document.  This works with every
            // DocumentsUI/provider and lets the system confirm overwrites,
            // which the old "pick a folder" flow silently failed to do on
            // some devices.
            try {
                val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TITLE, Config.destLogFilename)
                }
                activity.startActivityForResult(intent, Config.SAVE_LOG_DOC_REQUEST_CODE)
            } catch (ex: Exception) {
                Log.w(TAG, "CREATE_DOCUMENT failed, falling back to folder picker: " + ex.message)
                SnackbarUtils.showShort(activity, activity.getString(R.string.ChooseDirToSaveLogFile))
                LimboFileManager.browse(activity, FileType.LOG_DIR, Config.OPEN_LOG_FILE_DIR_REQUEST_CODE)
            }
        }
        alertDialog.show()
    }

    /**
     * Handles the "Copy To" directory picker result.  Every activity that can
     * show the log must call this: previously only LimboActivity did, so
     * saving from Home or the VM screen silently did nothing.
     */
    @JvmStatic
    fun handleLogSaveResult(activity: Activity, requestCode: Int, data: Intent?) {
        if (requestCode == Config.SAVE_LOG_DOC_REQUEST_CODE) {
            val uri = data?.data
            if (uri == null) {
                SnackbarUtils.showShort(activity, activity.getString(R.string.NoFolderSelected))
            } else {
                FileUtils.saveLogToUri(activity, uri)
            }
            return
        }
        if (requestCode != Config.OPEN_LOG_FILE_DIR_REQUEST_CODE &&
            requestCode != Config.OPEN_LOG_FILE_DIR_ASF_REQUEST_CODE
        ) {
            return
        }
        val file = if (requestCode == Config.OPEN_LOG_FILE_DIR_ASF_REQUEST_CODE) {
            FileUtils.getFileUriFromIntent(activity, data, true)
        } else {
            FileUtils.getDirPathFromIntent(activity, data)
        }
        if (file == null) {
            SnackbarUtils.showShort(
                activity,
                activity.getString(R.string.NoFolderSelected)
            )
            return
        }
        FileUtils.saveLogToFile(activity, file)
    }

    @JvmStatic
    fun viewLimboLog(activity: Activity) {
        val logPath = Config.logFilePath
        if (logPath == null) {
            SnackbarUtils.showShort(activity, "Log is not available yet")
            return
        }
        var contents = FileUtils.getFileContents(logPath)

        if (contents.length > 50 * 1024) {
            contents = contents.substring(0, 25 * 1024) +
                    "\n.....\n" +
                    contents.substring(contents.length - 25 * 1024)
        }

        val contentsFormatted = formatAndroidLog(contents)

        activity.runOnUiThread {
            if (Config.viewLogInternally) {
                UIAlertLog(activity, activity.getString(R.string.LimboLog), contentsFormatted)
            } else {
                try {
                    val intent = Intent(Intent.ACTION_EDIT)
                    val file = File(logPath)
                    val uri = Uri.fromFile(file)
                    intent.setDataAndType(uri, "text/plain")
                    activity.startActivity(intent)
                } catch (ex: Exception) {
                    ex.printStackTrace()
                    // fallback
                    UIAlertLog(activity, activity.getString(R.string.LimboLog), contentsFormatted)
                }
            }
        }
    }

    @JvmStatic
    fun setupLogFile(filePath: String) {
        /* Prefer shared storage so the log survives crashes and can be read
         * without the app's Save Log action (which keeps producing empty
         * files).  Fall back to the private cache when it is not writable. */
        val app = LimboApplication.getInstance()
        val external = File(Environment.getExternalStorageDirectory().toString() + filePath)
        val dir = external.parentFile
        if (dir != null && (dir.exists() || dir.mkdirs()) && dir.canWrite()) {
            /* Rotate per VM run: the JNI opens the log in append mode, so
             * without this the file mixes every previous session (Vulkan
             * probes, old debug builds, ...) and is useless for diagnosis.
             * Keep exactly one previous run as limbo-x86-log.prev.txt. */
            if (external.exists() && external.length() > 0) {
                val prev = File(external.parentFile, external.name + ".prev.txt")
                prev.delete()
                external.renameTo(prev)
            }
            Config.logFilePath = external.absolutePath
        } else {
            Config.logFilePath = app.cacheDir.toString() + filePath
        }
        Log.i(TAG, "log file: ${Config.logFilePath}")
    }
}
