/*
 * Copyright (C) Max Kastanas 2012
 * SPDX-License-Identifier: GPL-2.0-or-later
 */
package com.linnext.idea.kt.install

import android.app.Activity
import android.content.Context
import android.os.AsyncTask
import android.view.LayoutInflater
import androidx.appcompat.app.AlertDialog
import com.linnext.emu.lib.R
import com.linnext.idea.kt.dialog.M3Dialogs
import com.linnext.idea.kt.files.FileInstaller
import com.linnext.idea.kt.snackbar.SnackbarUtils
import java.io.InputStream

class Installer private constructor(
    private val activity: Activity,
    private val force: Boolean
) : AsyncTask<Void, Void, Void>() {

    private var progDialog: AlertDialog? = null

    companion object {
        private const val TAG = "Installer"

        @JvmStatic
        fun getAttrs(context: Context, res: Int): Array<String> {
            val stringBuilder = StringBuilder()
            try {
                val stream: InputStream = context.resources.openRawResource(res)
                val buff = ByteArray(32768)
                var bytesRead = stream.read(buff, 0, buff.size)
                while (bytesRead > 0) {
                    stringBuilder.append(String(buff, 0, bytesRead))
                    bytesRead = stream.read(buff, 0, buff.size)
                }
            } catch (ex: Exception) {
                SnackbarUtils.showShort(
                    context,
                    context.getString(R.string.CouldNotOpenRawFile) + ": " + ex
                )
            }
            val fileContents = stringBuilder.toString()
            return fileContents.split(Regex("\\r\\n|\\n")).toTypedArray()
        }

        @JvmStatic
        fun installFiles(activity: Activity, force: Boolean) {
            Installer(activity, force).execute()
        }
    }

    override fun onPreExecute() {
        val view = LayoutInflater.from(activity)
            .inflate(R.layout.dialog_install_progress, null)
        progDialog = M3Dialogs.builder(activity)
            .setTitle(R.string.PleaseWait)
            .setView(view)
            .setCancelable(false)
            .show()
    }

    override fun doInBackground(vararg params: Void?): Void? {
        FileInstaller.installFiles(activity, force)
        return null
    }

    override fun onPostExecute(result: Void?) {
        progDialog?.let { if (it.isShowing) it.dismiss() }
        progDialog = null
        SnackbarUtils.showShort(activity, "BIOS and Keymap files installed")
    }

    override fun onCancelled(result: Void?) {
        progDialog?.let { if (it.isShowing) it.dismiss() }
        progDialog = null
    }
}
