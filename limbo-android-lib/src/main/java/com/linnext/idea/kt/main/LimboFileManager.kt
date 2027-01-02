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
package com.linnext.idea.kt.main

import android.Manifest
import android.app.Activity
import android.app.ListActivity
import android.content.Context
import android.content.DialogInterface
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import android.provider.Settings
import android.util.Log
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.webkit.MimeTypeMap
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.ListView
import android.widget.TextView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.linnext.emu.lib.R
import com.linnext.idea.kt.dialog.DialogUtils
import com.linnext.idea.kt.dialog.M3Dialogs
import com.linnext.idea.kt.files.FileUtils
import com.linnext.idea.kt.machine.Machine.FileType
import com.linnext.idea.kt.snackbar.SnackbarUtils
import java.io.File
import java.util.ArrayList
import java.util.Collections
import java.util.Comparator
import java.util.HashMap

/**
 * Legacy File Manager Activity for older devices and devices that don't support
 * Android Storage Framework. This requires android:requestLegacyExternalStorage="true" in
 * AndroidManifest.xml.
 */
class LimboFileManager : ListActivity() {

    @JvmField
    val comparator: Comparator<File> = Comparator { object1, object2 ->
        when {
            object1.name.startsWith("..") -> -1
            object2.name.startsWith("..") -> 1
            object1.name.endsWith("/") && !object2.name.endsWith("/") -> -1
            !object1.name.endsWith("/") && object2.name.endsWith("/") -> 1
            else -> object1.toString().compareTo(object2.toString(), ignoreCase = true)
        }
    }

    private var items: ArrayList<File>? = null
    private var currdir = File(Environment.getExternalStorageDirectory().absolutePath)
    private var file: File? = null
    private lateinit var currentDir: TextView
    private lateinit var select: Button
    private var fileType: FileType? = null
    private var filterExtMap: HashMap<String, String>? = HashMap()
    private var selectionMode = SelectionMode.FILE

    public override fun onCreate(icicle: Bundle?) {
        super.onCreate(icicle)

        setContentView(R.layout.directory_list)
        select = findViewById(R.id.select_button)
        select.setOnClickListener {
            selectDir()
        }
        currentDir = findViewById(R.id.currDir)
        val b = intent.extras!!
        var lastDirectory = b.getString("lastDir")
        fileType = b.getSerializable("fileType") as FileType?
        @Suppress("UNCHECKED_CAST")
        filterExtMap = b.getSerializable("filterExt") as HashMap<String, String>?

        if (isFileTypeDirectory(fileType)) {
            selectionMode = SelectionMode.DIRECTORY
        } else {
            selectionMode = SelectionMode.FILE
            select.visibility = View.GONE
        }

        if (selectionMode == SelectionMode.DIRECTORY) {
            setTitle(getString(R.string.SelectADirectory))
        } else {
            setTitle(getString(R.string.SelectAFile))
        }

        //set starting directory
        if (lastDirectory == null) {
            lastDirectory = Environment.getExternalStorageDirectory().path
        }
        currdir = File(lastDirectory)
        if (!currdir.isDirectory || !currdir.exists()) {
            lastDirectory = Environment.getExternalStorageDirectory().path
            currdir = File(lastDirectory)
        }
        currentDir.text = currdir.path
        Handler(Looper.getMainLooper()).postDelayed({
            checkPermissionsAndBrowse()
        }, 500)
    }

    private fun checkPermissionsAndBrowse() {
        // Android 11+: the legacy WRITE_EXTERNAL_STORAGE permission is ignored,
        // raw file access needs the "All files access" special permission.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (Environment.isExternalStorageManager()) {
                fill(currdir.listFiles())
            } else {
                promptAllFilesAccess()
            }
            return
        }
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            if (ActivityCompat.shouldShowRequestPermissionRationale(
                    this,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
                )
            ) {
                DialogUtils.UIAlert(
                    this, getString(R.string.WriteAccess),
                    getString(R.string.FullAccessWarning), 16, false,
                    getString(R.string.OkIUnderstand),
                    DialogInterface.OnClickListener { _, _ ->
                        ActivityCompat.requestPermissions(
                            this,
                            arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE),
                            REQUEST_WRITE_PERMISSION
                        )
                    }, null, null, null, null
                )
            } else {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE),
                    REQUEST_WRITE_PERMISSION
                )
            }
        } else {
            fill(currdir.listFiles())
        }
    }

    private fun promptAllFilesAccess() {
        DialogUtils.UIAlert(
            this,
            getString(R.string.StorageAccess),
            getString(R.string.AllFilesAccessWarning),
            16, false,
            getString(R.string.OkIUnderstand),
            DialogInterface.OnClickListener { _, _ -> openAllFilesAccessSettings() },
            null, null, null, null
        )
    }

    private fun openAllFilesAccessSettings() {
        try {
            val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
            intent.data = Uri.parse("package:$packageName")
            startActivityForResult(intent, REQUEST_ALL_FILES_ACCESS)
        } catch (ex: Exception) {
            try {
                startActivityForResult(
                    Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
                    REQUEST_ALL_FILES_ACCESS
                )
            } catch (ex2: Exception) {
                SnackbarUtils.showShort(this, getString(R.string.FeaturDisabled))
                finish()
            }
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_ALL_FILES_ACCESS) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                Environment.isExternalStorageManager()
            ) {
                fill(currdir.listFiles())
            } else {
                SnackbarUtils.showShort(this, getString(R.string.FeaturDisabled))
                finish()
            }
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray
    ) {
        when (requestCode) {
            REQUEST_WRITE_PERMISSION -> {
                if (grantResults.size > 0 &&
                    grantResults[0] == PackageManager.PERMISSION_GRANTED
                ) {
                    fill(currdir.listFiles())
                } else {
                    SnackbarUtils.showShort(this, getString(R.string.FeaturDisabled))
                    finish()
                }
                return
            }
        }
    }

    private fun fill(files: Array<File>?) {
        items = ArrayList()
        items!!.add(File(".. (Parent Directory)"))

        if (files != null) {
            for (file1 in files) {
                if (file1 != null) {
                    if (file1.isFile && filter(file1)) {
                        items!!.add(file1)
                    } else if (file1.isDirectory) {
                        items!!.add(file1)
                    }
                }
            }
        }
        Collections.sort(items!!, comparator)
        val fileList = FileAdapter(this, R.layout.dir_row, items!!)
        setListAdapter(fileList)

        LimboSettingsManager.setLastDir(this, currdir.absolutePath)
    }

    override fun onListItemClick(l: ListView?, v: View?, position: Int, id: Long) {
        super.onListItemClick(l, v, position, id)
        // int selectionRowID = (int) l.getSelectedItemId();
        val selectionRowID = id.toInt()
        if (selectionRowID == 0) {
            fillWithParent()
        } else {
            file = items!![selectionRowID]
            val currentFile = file
            if (currentFile == null) {
                SnackbarUtils.showShort(
                    this,
                    getString(R.string.AccessDeniedCannotRetrieveDirectory)
                )
            } else if (!currentFile.isDirectory && selectionMode == SelectionMode.DIRECTORY) {
                SnackbarUtils.showShort(this, getString(R.string.NotADirectory))
            } else if (currentFile.isDirectory) {
                currdir = currentFile
                val files = currentFile.listFiles()
                if (files != null) {
                    currentDir.text = currentFile.path
                    fill(files)
                } else {
                    M3Dialogs.builder(this).setTitle(R.string.AccessDenied)
                        .setMessage(R.string.CannotListDirectory).show()
                }
            } else {
                selectFile()
            }
        }
    }

    private fun fillWithParent() {
        if (currdir.path.equals("/", ignoreCase = true)) {
            currentDir.text = currdir.path
            fill(currdir.listFiles())
        } else {
            currdir = currdir.parentFile!!
            currentDir.text = currdir.path
            fill(currdir.listFiles())
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menu.add(0, SELECT_DIR, 0, "Select Directory")
        menu.add(0, CREATE_DIR, 0, "Create Directory")
        menu.add(0, CANCEL, 0, "Cancel")

        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            SELECT_DIR -> {
                selectDir()
                return true
            }
            CREATE_DIR -> {
                promptCreateDir(this)
                return true
            }
            CANCEL -> {
                cancel()
                return true
            }
        }
        return false
    }

    fun promptCreateDir(activity: Activity) {
        val alertDialog = M3Dialogs.builder(activity).create()
        alertDialog.setTitle(getString(R.string.NewDirectory))
        val dirNameTextview = EditText(activity)
        dirNameTextview.setPadding(20, 20, 20, 20)
        dirNameTextview.isEnabled = true
        dirNameTextview.visibility = View.VISIBLE
        dirNameTextview.setSingleLine()
        alertDialog.setView(dirNameTextview)
        alertDialog.setCanceledOnTouchOutside(false)
        alertDialog.setButton(
            DialogInterface.BUTTON_POSITIVE,
            getString(R.string.Create),
            null as DialogInterface.OnClickListener?
        )

        alertDialog.show()

        val button: Button = alertDialog.getButton(DialogInterface.BUTTON_POSITIVE)
        button.setOnClickListener {
            if (dirNameTextview.text.toString().trim() == "") {
                SnackbarUtils.showShort(activity, getString(R.string.DirNameCannotBeEmpty))
            } else {
                createDirectory(dirNameTextview.text.toString())
                fill(currdir.listFiles())
                alertDialog.dismiss()
            }
        }
    }

    private fun createDirectory(dirName: String) {
        val dir = File(currdir, dirName)
        if (!dir.exists()) {
            dir.mkdirs()
        } else {
            SnackbarUtils.showShort(this, getString(R.string.DirectoryAlreadyExists))
        }
    }

    fun selectDir() {
        val data = Intent()
        val bundle = Bundle()
        bundle.putString("currDir", currdir.path)
        bundle.putSerializable("fileType", fileType)
        data.putExtras(bundle)
        setResult(Config.FILEMAN_RETURN_CODE, data)
        finish()
    }

    fun selectFile() {
        val data = Intent()
        val bundle = Bundle()
        bundle.putString("currDir", currdir.path)
        bundle.putString("file", file!!.path)
        bundle.putSerializable("fileType", fileType)
        data.putExtras(bundle)
        setResult(Config.FILEMAN_RETURN_CODE, data)
        finish()
    }

    private fun cancel() {
        val data = Intent()
        data.putExtra("currDir", "")
        setResult(Config.FILEMAN_RETURN_CODE, data)
        finish()
    }

    //XXX: for now we dont use filters since file extensions on images is something not so standard
    // and we don't want to hide files from the user
    private fun filter(filePath: File): Boolean {
        val ext = FileUtils.getExtensionFromFilename(filePath.name)
        return filterExtMap == null || filterExtMap!!.isEmpty() ||
                filterExtMap!!.containsKey(ext.lowercase())
    }

    enum class SelectionMode {
        DIRECTORY,
        FILE
    }

    class FileAdapter(
        private val context: Context,
        layout: Int,
        private val files: ArrayList<File>
    ) : ArrayAdapter<File>(context, layout, files) {

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val inflater = context.getSystemService(Context.LAYOUT_INFLATER_SERVICE)
                    as LayoutInflater

            val rowView = inflater.inflate(R.layout.dir_row, parent, false)
            val textView = rowView.findViewById<TextView>(R.id.FILE_NAME)
            val imageView = rowView.findViewById<ImageView>(R.id.FILE_ICON)
            textView.text = files[position].name

            if (files[position].name.startsWith("..") || files[position].isDirectory) {
                imageView.setImageResource(R.drawable.folder)
            } else {
                val iconRes = FileUtils.getIconForFile(files[position].name)
                imageView.setImageResource(iconRes)
            }
            return rowView
        }
    }

    companion object {
        private const val REQUEST_WRITE_PERMISSION = 1001
        private const val REQUEST_ALL_FILES_ACCESS = 1002
        private const val TAG = "FileManager"
        private const val SELECT_DIR = 1
        private const val CREATE_DIR = 2
        private const val CANCEL = 3

        @JvmStatic
        fun browse(activity: Activity, fileType: FileType?, requestCode: Int) {
            val lastDir = getLastDir(activity, fileType)

            val state = Environment.getExternalStorageState()
            if (Environment.MEDIA_MOUNTED != state) {
                SnackbarUtils.showShort(
                    activity,
                    activity.resources.getString(R.string.sdcardNotMounted)
                )
                return
            }

            if (LimboSettingsManager.getUseBuiltInFileManager(activity)) {
                // The ROM may have replaced DocumentsUI with a picker/provided
                // that returns URIs we cannot open.  Use our own browser then.
                promptLegacyStorageAccess(activity, fileType, requestCode, lastDir)
            } else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP ||
                fileType == FileType.SHARED_DIR
            ) {
                promptLegacyStorageAccess(activity, fileType, requestCode, lastDir)
            } else { // we use Android ASF to open the file (sd card supported)
                try {
                    promptOpenFileASF(
                        activity,
                        fileType,
                        getASFFileManagerRequestCode(requestCode),
                        lastDir
                    )
                } catch (ex: Exception) {
                    Log.e(TAG, "Using Legacy File Manager due to exception :" + ex.message)
                    //XXX; some device vendors don't have proper Android Storage Framework so we fallback to legacy file manager (sd card not supported)
                    promptLegacyStorageAccess(activity, fileType, requestCode, lastDir)
                }
            }
        }

        private fun getLastDir(context: Context, fileType: FileType?): String? {
            if (fileType == FileType.SHARED_DIR) {
                return LimboSettingsManager.getSharedDir(context)
            } else if (fileType == FileType.EXPORT_DIR || fileType == FileType.IMPORT_FILE) {
                return LimboSettingsManager.getExportDir(context)
            } else if (fileType == FileType.IMAGE_DIR) {
                return LimboSettingsManager.getImagesDir(context)
            }
            return LimboSettingsManager.getLastDir(context)
        }

        private fun getASFFileManagerRequestCode(requestCode: Int): Int {
            return when (requestCode) {
                Config.OPEN_IMAGE_FILE_REQUEST_CODE -> Config.OPEN_IMAGE_FILE_ASF_REQUEST_CODE
                Config.OPEN_IMAGE_DIR_REQUEST_CODE -> Config.OPEN_IMAGE_DIR_ASF_REQUEST_CODE
                Config.OPEN_SHARED_DIR_REQUEST_CODE -> Config.OPEN_SHARED_DIR_ASF_REQUEST_CODE
                Config.OPEN_EXPORT_DIR_REQUEST_CODE -> Config.OPEN_EXPORT_DIR_ASF_REQUEST_CODE
                Config.OPEN_IMPORT_FILE_REQUEST_CODE -> Config.OPEN_IMPORT_FILE_ASF_REQUEST_CODE
                Config.OPEN_IMPORT_BIOS_FILE_REQUEST_CODE ->
                    Config.OPEN_IMPORT_BIOS_FILE_ASF_REQUEST_CODE
                Config.OPEN_LOG_FILE_DIR_REQUEST_CODE ->
                    Config.OPEN_LOG_FILE_DIR_ASF_REQUEST_CODE
                else -> requestCode
            }
        }

        @JvmStatic
        fun promptLegacyStorageAccess(
            activity: Activity,
            fileType: FileType?,
            requestCode: Int,
            lastDir: String?
        ) {
            try {
                val filterExt = getFileExt(fileType)

                val i = getFileManIntent(activity)
                val b = Bundle()
                if (lastDir != null && !lastDir.startsWith("content://")) {
                    b.putString("lastDir", lastDir)
                }
                b.putSerializable("fileType", fileType)
                b.putSerializable("filterExt", filterExt)
                i.putExtras(b)
                activity.startActivityForResult(i, requestCode)
            } catch (e: Exception) {
                Log.e(TAG, "Error while starting Filemanager: " + e.message)
            }
        }

        @JvmStatic
        fun getFileManIntent(activity: Activity): Intent {
            return Intent(activity, LimboFileManager::class.java)
        }

        @JvmStatic
        protected fun promptOpenFileASF(
            context: Activity,
            fileType: FileType?,
            requestCode: Int,
            lastDir: String?
        ) {
            val intent: Intent
            if (isFileTypeDirectory(fileType)) {
                intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
            } else {
                intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
            }

            intent.addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            intent.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)

            intent.putExtra("android.content.extra.SHOW_ADVANCED", true)

            intent.putExtra(Intent.EXTRA_LOCAL_ONLY, true)

            if (!isFileTypeDirectory(fileType)) {
                val fileMimeTypes = getFileMimeTypes(fileType)
                if (fileMimeTypes != null) {
                    for (fileMimeType in fileMimeTypes) {
                        intent.setType(fileMimeType)
                    }
                }
            }

            if (lastDir != null && lastDir.startsWith("content://")) {
                val uri = Uri.parse(lastDir)
                intent.putExtra(DocumentsContract.EXTRA_INITIAL_URI, uri)
            }

            context.startActivityForResult(intent, requestCode)
        }

        private fun isFileTypeDirectory(fileType: FileType?): Boolean {
            return fileType == FileType.SHARED_DIR || fileType == FileType.EXPORT_DIR ||
                    fileType == FileType.IMAGE_DIR || fileType == FileType.LOG_DIR
        }

        private fun getFileMimeTypes(fileType: FileType?): Array<String> {
            return if (fileType == FileType.IMPORT_FILE) {
                arrayOf(
                    MimeTypeMap.getSingleton().getMimeTypeFromExtension("csv") ?: "*/*"
                )
            } else {
                arrayOf("*/*")
            }
        }

        private fun getFileExt(fileType: FileType?): HashMap<String, String> {
            val filterExt = HashMap<String, String>()

            if (fileType == FileType.IMPORT_FILE) {
                filterExt["csv"] = "csv"
            }

            return filterExt
        }

        @JvmStatic
        fun getMimeType(url: String): String? {
            var type: String? = null
            val extension = MimeTypeMap.getFileExtensionFromUrl(url)
            if (extension != null) {
                type = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
            }
            return type
        }
    }
}
