/*
Copyright (C) Max Kastanas 2012

 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 2 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program; if not, write to the Free Software
 * Foundation, Inc., 59 Temple Place, Suite 330, Boston, MA  02111-1307  USA
 *
 */
package com.linnext.idea.kt.machine

import android.app.Activity
import android.content.DialogInterface
import android.net.Uri
import android.os.AsyncTask
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import androidx.appcompat.app.AlertDialog
import com.linnext.emu.lib.R
import com.linnext.idea.kt.dialog.M3Dialogs
import com.linnext.idea.kt.files.FileUtils
import com.linnext.idea.kt.machine.Machine.FileType
import com.linnext.idea.kt.main.Config
import com.linnext.idea.kt.main.LimboFileManager
import com.linnext.idea.kt.main.LimboSettingsManager
import com.linnext.idea.kt.snackbar.SnackbarUtils
import java.io.File

class MachineExporter(
    private val activity: Activity,
    filePath: String?
) : AsyncTask<Void, Void, Void>() {

    @JvmField
    var exportFilePath: String? = filePath

    private var displayName: String? = null

    override fun doInBackground(vararg params: Void?): Void? {
        displayName = exportMachinesToFile(exportFilePath)
        return null
    }

    override fun onPostExecute(result: Void?) {
        if (displayName != null) {
            SnackbarUtils.showLong(
                activity,
                activity.getString(R.string.MachinesExported) + ": " + displayName
            )
        }
    }

    fun exportMachinesToFile(exportFileName: String?): String? {
        val exportDir = LimboSettingsManager.getExportDir(activity)!!
        var displayName: String? = null
        if (exportDir.startsWith("content://")) {
            val exportDirUri = Uri.parse(exportDir)
            val machinesToExport = MachineOpenHelper.getInstance()!!.exportMachines()
            val contents = machinesToExport.toByteArray()
            val fileCreatedUri =
                FileUtils.exportFileContents(activity, exportDirUri, exportFileName!!, contents)
            displayName = FileUtils.getFullPathFromDocumentFilePath(fileCreatedUri!!.toString())
        } else {
            val filePath = exportMachinesFile(activity, exportDir, exportFileName)
            displayName = filePath
        }
        return displayName
    }

    companion object {
        private const val TAG = "MachineExporter"

        @JvmStatic
        fun promptExport(activity: Activity) {
            val alertDialog: AlertDialog =
                M3Dialogs.builder(activity).create()
            alertDialog.setTitle(activity.getString(R.string.ExportFilename))

            val mLayout = LinearLayout(activity)
            mLayout.setPadding(20, 20, 20, 20)
            mLayout.orientation = LinearLayout.VERTICAL

            val exportNameView = EditText(activity)
            exportNameView.isEnabled = true
            exportNameView.visibility = View.VISIBLE
            exportNameView.setSingleLine()
            val imageNameViewParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            mLayout.addView(exportNameView, imageNameViewParams)

            alertDialog.setView(mLayout)

            alertDialog.setButton(
                DialogInterface.BUTTON_POSITIVE,
                activity.getString(R.string.Export),
                null as DialogInterface.OnClickListener?
            )
            alertDialog.setButton(
                DialogInterface.BUTTON_NEGATIVE,
                activity.getString(R.string.ChangeDirectory),
                null as DialogInterface.OnClickListener?
            )

            alertDialog.show()

            val positiveButton: Button = alertDialog.getButton(DialogInterface.BUTTON_POSITIVE)
            positiveButton.setOnClickListener { _: View? ->
                if (LimboSettingsManager.getExportDir(activity) == null) {
                    changeExportDir(activity)
                    return@setOnClickListener
                }

                var exportFilename = exportNameView.text.toString()
                if (exportFilename.trim() == "") {
                    SnackbarUtils.showShort(
                        activity,
                        activity.getString(R.string.ExportFilenameCannotBeEmpty)
                    )
                } else {
                    if (!exportFilename.endsWith(".csv")) {
                        exportFilename += ".csv"
                    }

                    exportMachines(activity, exportFilename)
                    alertDialog.dismiss()
                }
            }

            val negativeButton: Button = alertDialog.getButton(DialogInterface.BUTTON_NEGATIVE)
            negativeButton.setOnClickListener { _: View? ->
                changeExportDir(activity)
            }
        }

        @JvmStatic
        fun exportMachines(activity: Activity, filePath: String?) {
            val exporter = MachineExporter(activity, filePath)
            exporter.execute()
        }

        @JvmStatic
        fun changeExportDir(activity: Activity) {
            SnackbarUtils.showLong(activity, activity.getString(R.string.ChooseDirForVMExport))
            LimboFileManager.browse(
                activity,
                FileType.EXPORT_DIR,
                Config.OPEN_EXPORT_DIR_REQUEST_CODE
            )
        }

        @JvmStatic
        fun exportMachinesFile(
            activity: Activity,
            destDir: String?,
            destFile: String?
        ): String? {
            var filePath: String? = null
            val destFileF = File(destDir!!, destFile!!)

            try {
                val machinesToExport = MachineOpenHelper.getInstance()!!.exportMachines()
                FileUtils.saveFileContents(destFileF.absolutePath, machinesToExport)
                filePath = destFileF.absolutePath
            } catch (ex: Exception) {
                SnackbarUtils.showShort(
                    activity,
                    activity.getString(R.string.FailedToExportFile) + ": " +
                            destFileF.absolutePath + ", " +
                            activity.getString(R.string.Error) + ":" + ex.message
                )
            }
            return filePath
        }
    }
}
