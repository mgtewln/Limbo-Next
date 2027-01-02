/*
 * Copyright (C) Max Kastanas 2012
 * SPDX-License-Identifier: GPL-2.0-or-later
 */
package com.linnext.idea.kt.machine

import android.app.Activity
import android.content.DialogInterface
import android.view.View
import android.widget.LinearLayout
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
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream

object BIOSImporter {
    private const val TAG = "BIOSImporter"

    @JvmStatic
    fun promptImportBIOSFile(activity: Activity) {
        val alertDialog = M3Dialogs.builder(activity).create()
        alertDialog.setTitle(activity.getString(R.string.ImportBIOSFile))

        val mLayout = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 20, 20, 20)
        }

        val imageNameView = TextView(activity).apply {
            visibility = View.VISIBLE
            setText(activity.resources.getString(R.string.importBIOSInstructions))
        }

        val searchViewParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        mLayout.addView(imageNameView, searchViewParams)
        alertDialog.setView(mLayout)

        alertDialog.setButton(
            DialogInterface.BUTTON_POSITIVE,
            activity.getString(R.string.Ok)
        ) { _, _ -> promptForImportBIOSFile(activity) }
        alertDialog.setButton(
            DialogInterface.BUTTON_NEGATIVE,
            activity.getString(R.string.Cancel)
        ) { _, _ -> alertDialog.dismiss() }
        alertDialog.setOnCancelListener { alertDialog.dismiss() }
        alertDialog.show()
    }

    private fun promptForImportBIOSFile(activity: Activity) {
        Thread {
            LimboFileManager.browse(
                activity,
                FileType.IMPORT_BIOS_FILE,
                Config.OPEN_IMPORT_BIOS_FILE_REQUEST_CODE
            )
        }.start()
    }

    @JvmStatic
    fun importBIOSFile(activity: Activity, importFilePath: String) {
        var stream: InputStream? = null
        var targetStream: FileOutputStream? = null
        try {
            val input = FileUtils.getStreamFromFilePath(importFilePath)
            stream = input
            val target = File(
                LimboApplication.getBasefileDir(),
                FileUtils.getFilenameFromPath(importFilePath)
            )
            val output = FileOutputStream(target)
            targetStream = output
            val buffer = ByteArray(32768)
            var bytesRead = input.read(buffer, 0, buffer.size)
            var totalBytes = 0
            while (bytesRead > 0) {
                output.write(buffer, 0, bytesRead)
                totalBytes += bytesRead
                if (totalBytes > 100 * 1024 * 1024) {
                    throw Exception("File too large")
                }
                bytesRead = input.read(buffer, 0, buffer.size)
            }
            output.flush()
        } catch (ex: Exception) {
            SnackbarUtils.showShort(activity, ex.message)
            ex.printStackTrace()
        } finally {
            stream?.let {
                try {
                    it.close()
                } catch (e: IOException) {
                    e.printStackTrace()
                }
            }
            targetStream?.let {
                try {
                    it.close()
                } catch (e: IOException) {
                    e.printStackTrace()
                }
            }
        }
    }
}
