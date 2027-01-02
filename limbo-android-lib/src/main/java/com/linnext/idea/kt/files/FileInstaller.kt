/*
 * Copyright (C) Max Kastanas 2012
 * SPDX-License-Identifier: GPL-2.0-or-later
 */
package com.linnext.idea.kt.files

import android.app.Activity
import android.content.Context
import android.content.res.AssetManager
import android.net.Uri
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import com.linnext.emu.lib.R
import com.linnext.idea.kt.main.LimboApplication
import com.linnext.idea.kt.snackbar.SnackbarUtils
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.logging.Level

object FileInstaller {
    private const val TAG = "FileInstaller"

    @JvmStatic
    fun installFiles(activity: Activity, force: Boolean) {
        Log.d(TAG, "Installing files")
        val tmpDir = File(LimboApplication.getBasefileDir())
        if (!tmpDir.exists()) {
            if (tmpDir.mkdirs()) {
                SnackbarUtils.showShort(
                    activity,
                    activity.getString(R.string.CouldNotCreateBaseDir) + ": " + tmpDir.path
                )
                return
            }
        }

        val tmpDir1 = File(LimboApplication.getMachineDir())
        if (!tmpDir1.exists()) {
            if (tmpDir.mkdirs()) {
                SnackbarUtils.showShort(
                    activity,
                    activity.getString(R.string.CouldNotCreateMachineDir) + ": " + tmpDir.path
                )
            }
        }

        // Install base dir
        val dir = File(LimboApplication.getBasefileDir())
        if (dir.exists() && dir.isDirectory) {
            // don't create again
        } else if (dir.exists() && !dir.isDirectory) {
            Log.e(TAG, "Could not create Dir, file found: " + LimboApplication.getBasefileDir())
            return
        } else if (!dir.exists()) {
            dir.mkdir()
        }

        val destDir = LimboApplication.getBasefileDir()

        // Get each file in assets under ./roms/ and install in SDCARD
        val am: AssetManager = activity.resources.assets
        val files: Array<String>? = try {
            am.list("roms")
        } catch (ex: IOException) {
            java.util.logging.Logger.getLogger(FileInstaller::class.java.name)
                .log(Level.SEVERE, null, ex)
            Log.e(TAG, "Could not install files: " + ex.message)
            return
        }
        if (files == null) {
            return
        }

        for (i in files.indices) {
            var subfiles: Array<String>? = null
            try {
                subfiles = am.list("roms/" + files[i])
            } catch (ex: IOException) {
                java.util.logging.Logger.getLogger(FileInstaller::class.java.name)
                    .log(Level.SEVERE, null, ex)
            }
            if (subfiles != null && subfiles.isNotEmpty()) {
                // Install base dir
                val dir1 = File(LimboApplication.getBasefileDir() + files[i])
                if (dir1.exists() && dir1.isDirectory) {
                    // don't create again
                } else if (dir1.exists() && !dir1.isDirectory) {
                    Log.e(
                        TAG,
                        "Could not create Dir, file found: " + LimboApplication.getBasefileDir() + files[i]
                    )
                    return
                } else if (!dir1.exists()) {
                    dir1.mkdir()
                }
                for (k in subfiles.indices) {
                    val file = File(destDir, files[i] + "/" + subfiles[k])
                    if (!file.exists() || force) {
                        Log.d(TAG, "Installing file: " + file.path)
                        installAssetFile(
                            activity,
                            files[i] + "/" + subfiles[k],
                            destDir,
                            "roms",
                            null
                        )
                    }
                }
            } else {
                val file = File(destDir, files[i])
                if (!file.exists() || force) {
                    Log.d(TAG, "Installing file: " + file.path)
                    installAssetFile(
                        activity,
                        files[i],
                        LimboApplication.getBasefileDir(),
                        "roms",
                        null
                    )
                }
            }
        }
    }

    @JvmStatic
    fun installAssetFile(
        activity: Activity,
        srcFile: String,
        destDir: String,
        assetsDir: String,
        destFile: String?
    ): Boolean {
        try {
            val am = activity.resources.assets // get the local asset manager
            val input = am.open(assetsDir + "/" + srcFile) // open the input stream for reading
            val destDirF = File(destDir)
            if (!destDirF.exists()) {
                val res = destDirF.mkdirs()
                if (!res) {
                    SnackbarUtils.showShort(
                        activity,
                        activity.getString(R.string.CouldNotCreateDirForImage)
                    )
                }
            }

            val actualDestFile = destFile ?: srcFile
            val os = FileOutputStream(destDir + "/" + actualDestFile)
            val buf = ByteArray(8092)
            var n = input.read(buf)
            while (n > 0) {
                os.write(buf, 0, n)
                n = input.read(buf)
            }
            os.close()
            input.close()
            return true
        } catch (ex: Exception) {
            Log.e(TAG, "failed to install file: " + destFile + ", Error:" + ex.message)
            return false
        }
    }

    @JvmStatic
    fun installImageTemplateToSDCard(
        context: Context,
        srcFile: String,
        destDir: Uri,
        assetsDir: String,
        destFile: String?
    ): Uri? {
        var destFileF: DocumentFile? = null
        var os: OutputStream? = null
        var input: InputStream? = null
        var uri: Uri? = null

        try {
            val dir = DocumentFile.fromTreeUri(context, destDir) ?: return null
            val am = context.resources.assets // get the local asset manager
            input = am.open(assetsDir + "/" + srcFile) // open the input stream for reading

            val actualDestFile = destFile ?: srcFile

            // Create the file if doesn't exist
            destFileF = dir.findFile(actualDestFile)
            if (destFileF == null) {
                destFileF = dir.createFile("application/octet-stream", actualDestFile)
            } else {
                SnackbarUtils.showShort(
                    context,
                    context.getString(R.string.FileExistsChooseAnotherFilename)
                )
                return null
            }

            // Write to the dest
            os = context.contentResolver.openOutputStream(destFileF!!.uri)
            val buf = ByteArray(8092)
            var n = input.read(buf)
            while (n > 0) {
                os!!.write(buf, 0, n)
                n = input.read(buf)
            }

            // success
            uri = destFileF!!.uri
        } catch (ex: Exception) {
            Log.e(TAG, "failed to install file: " + destFile + ", Error:" + ex.message)
        } finally {
            os?.let {
                try {
                    it.close()
                } catch (e: IOException) {
                    e.printStackTrace()
                }
            }
            input?.let {
                try {
                    it.close()
                } catch (e: IOException) {
                    e.printStackTrace()
                }
            }
        }
        return uri
    }

    @JvmStatic
    fun installImageTemplateToExternalStorage(
        context: Context,
        srcFile: String,
        destDir: String,
        assetsDir: String,
        destFile: String?
    ): String? {
        val actualDestFile = destFile ?: srcFile
        val file = File(destDir, actualDestFile)
        var filePath: String? = null
        var os: OutputStream? = null
        var input: InputStream? = null
        try {
            val am = context.resources.assets // get the local asset manager
            input = am.open(assetsDir + "/" + srcFile) // open the input stream for reading

            // Create the file if doesn't exist
            if (!file.exists()) {
                file.createNewFile()
            } else {
                SnackbarUtils.showShort(
                    context,
                    context.getString(R.string.FileExistsChooseAnotherFilename)
                )
                return null
            }

            // Write to the dest
            os = FileOutputStream(file)

            val buf = ByteArray(8092)
            var n = input.read(buf)
            while (n > 0) {
                os!!.write(buf, 0, n)
                n = input.read(buf)
            }

            // success
            filePath = file.absolutePath
        } catch (ex: Exception) {
            Log.e(TAG, "failed to install file: " + destFile + ", Error:" + ex.message)
        } finally {
            os?.let {
                try {
                    it.close()
                } catch (e: IOException) {
                    e.printStackTrace()
                }
            }
            input?.let {
                try {
                    it.close()
                } catch (e: IOException) {
                    e.printStackTrace()
                }
            }
        }
        return filePath
    }
}
