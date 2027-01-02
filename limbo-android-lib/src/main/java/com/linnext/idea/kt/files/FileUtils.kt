/*
 * Copyright (C) Max Kastanas 2012
 * SPDX-License-Identifier: GPL-2.0-or-later
 */
package com.linnext.idea.kt.files

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Log
import android.webkit.MimeTypeMap
import androidx.documentfile.provider.DocumentFile
import com.linnext.emu.lib.R
import com.linnext.idea.kt.dialog.DialogUtils
import com.linnext.idea.kt.machine.Machine.FileType
import com.linnext.idea.kt.main.Config
import com.linnext.idea.kt.main.LimboApplication
import com.linnext.idea.kt.main.LimboSettingsManager
import com.linnext.idea.kt.snackbar.SnackbarUtils
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.io.UnsupportedEncodingException
import java.net.URLDecoder

object FileUtils {
    private const val TAG = "FileUtils"
    private val fdsLock = Any()
    private val fds = HashMap<Int, FileInfo>()
    // 每个 content:// 路径保留一个底层 ParcelFileDescriptor，后续打开用 dup()
    // 复用，避免每次 get_fd() 都重新走 ContentResolver/provider（FUSE/FUSE 之上再叠一层 IPC）。
    // 注意：dup 共享文件偏移，同一路径若同时被两个 fd 做 lseek+read/write 会互相影响；
    // QEMU 的块层用 pread/pwrite，不受影响。
    private val cachedPfds = HashMap<String, ParcelFileDescriptor>()

    @JvmStatic
    fun getNativeLibDir(context: Context): String {
        return context.applicationInfo.nativeLibraryDir
    }

    @JvmStatic
    fun getFullPathFromDocumentFilePath(filePath: String): String {
        var path = filePath.replace("%3A", "^3A")
        val index = path.lastIndexOf("^3A")
        if (index > 0) {
            path = path.substring(index + 3)
        }
        if (!path.startsWith("/")) {
            path = "/$path"
        }

        // remove any spaces encoded by the ASF
        try {
            path = URLDecoder.decode(path, "UTF-8")
        } catch (e: UnsupportedEncodingException) {
            e.printStackTrace()
        }

        return path
    }

    @JvmStatic
    fun getFilenameFromPath(filePath: String): String {
        var path = filePath.replace("%2F", "/")
        path = path.replace("%3A", "/")
        path = path.replace("^2F", "/")
        path = path.replace("^3A", "/")

        val index = path.lastIndexOf("/")
        if (index > 0) {
            return path.substring(index + 1)
        }
        return path
    }

    @JvmStatic
    fun decodeDocumentFilePath(filePath: String?): String? {
        var path = filePath
        if (path != null && path.startsWith("/content//")) {
            path = path.replace("/content//", "content://")
            path = path.replace("^^^", "%")
        }
        return path
    }

    /**
     * Encode the path % chars to ^
     */
    @JvmStatic
    fun encodeDocumentFilePath(filePath: String?): String? {
        var path = filePath
        if (path != null && path.startsWith("content://")) {
            path = path.replace("content://", "/content//")
            path = path.replace("%", "^^^")
        }
        return path
    }

    @JvmStatic
    fun saveFileContents(filePath: String, contents: String) {
        // TODO: we assume that the contents are of small size so we keep in an array
        byteArrayToFile(contents.toByteArray(), File(filePath))
    }

    @JvmStatic
    fun byteArrayToFile(byteData: ByteArray, filePath: File) {
        try {
            val fos = FileOutputStream(filePath)
            fos.write(byteData)
            fos.close()
        } catch (ex: FileNotFoundException) {
            System.out.println("FileNotFoundException : $ex")
        } catch (ioe: IOException) {
            System.out.println("IOException : $ioe")
        }
    }

    @JvmStatic
    @Throws(FileNotFoundException::class)
    fun getStreamFromFilePath(filePath: String): InputStream {
        if (filePath.startsWith("content://")) {
            val uri = Uri.parse(filePath)
            val mode = "rw"
            val pfd = LimboApplication.getInstance().contentResolver
                .openFileDescriptor(uri, mode)!!
            return FileInputStream(pfd.fileDescriptor)
        } else {
            return FileInputStream(filePath)
        }
    }

    @JvmStatic
    @Throws(IOException::class)
    fun closeFileDescriptor(filePath: String) {
        if (filePath.startsWith("content://")) {
            val uri = Uri.parse(filePath)
            val mode = "rw"
            val pfd = LimboApplication.getInstance().contentResolver
                .openFileDescriptor(uri, mode)!!
            pfd.close()
        }
    }

    @JvmStatic
    fun getFileContents(filePath: String): String {
        val file = File(filePath)
        if (!file.exists()) {
            return ""
        }
        val builder = StringBuilder("")
        try {
            FileInputStream(file).use { stream ->
                val buff = ByteArray(32768)
                var bytesRead = stream.read(buff, 0, buff.size)
                while (bytesRead > 0) {
                    // FIXME: log file can be too large appending might fail with out of memory
                    builder.append(String(buff, 0, bytesRead))
                    bytesRead = stream.read(buff, 0, buff.size)
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        return builder.toString()
    }

    @JvmStatic
    fun fileValid(path: String?): Boolean {
        if (path == null || path == "") {
            return true
        }
        if (path.startsWith("content://") || path.startsWith("/content/")) {
            val fd = get_fd(path)
            if (fd <= 0) {
                return false
            }
        } else {
            val file = File(path)
            file.setWritable(true)
            return file.exists()
        }
        return true
    }

    // TODO: we should pass the modes from the backend and translate them
    // instead of blindly using "rw". ie ISOs should be read only.
    @JvmStatic
    fun get_fd(path: String?): Int {
        synchronized(fdsLock) {
            // -1 on failure: returning 0 here used to hand QEMU a "valid" fd 0
            // (the process stdin), so it silently read an empty image instead
            // of reporting that the file could not be opened.
            var fd = -1
            if (path == null) {
                return -1
            }
            if (path.startsWith("/content//") || path.startsWith("content://")) {
                val npath = decodeDocumentFilePath(path)!!
                try {
                    val cached = cachedPfds[npath]
                    if (cached != null) {
                        try {
                            val dup = cached.dup()
                            fd = dup.fd
                            fds[fd] = FileInfo(path, npath, dup)
                            Log.d(TAG, "Reusing Content Uri: $npath, FD: $fd")
                            return fd
                        } catch (ex: Exception) {
                            Log.w(TAG, "Cached fd unusable, reopening: $npath (${ex.message})")
                            cachedPfds.remove(npath)
                        }
                    }
                    val uri = Uri.parse(npath)
                    var mode = "rw"
                    if (path.lowercase().endsWith(".iso")) {
                        mode = "r"
                    }
                    val resolver = LimboApplication.getInstance().contentResolver
                    val pfd = try {
                        resolver.openFileDescriptor(uri, mode)!!
                    } catch (ex: Exception) {
                        // Providers such as the Downloads/MediaStore ones only
                        // grant read access to files owned by other apps.  Fall
                        // back to read-only so at least ISOs/kernels can be
                        // opened; writable disk images are validated by the UI
                        // before they get here.
                        if (mode == "rw") {
                            Log.w(TAG, "Read-write open failed, retrying read-only: $npath")
                            resolver.openFileDescriptor(uri, "r")!!
                        } else {
                            throw ex
                        }
                    }
                    // 保留原始 pfd 供以后 dup()，交给 QEMU 的是独立 fd
                    cachedPfds[npath] = pfd
                    val dup = pfd.dup()
                    fd = dup.fd
                    fds[fd] = FileInfo(path, npath, dup)
                    Log.d(TAG, "Opening Content Uri: $npath, FD: $fd")
                } catch (e: Exception) {
                    val msg = LimboApplication.getInstance()
                        .getString(R.string.CouldNotOpenDocFile) + " " +
                            getFullPathFromDocumentFilePath(npath) +
                            "\n" + LimboApplication.getInstance()
                        .getString(R.string.PleaseReassingYourDiskFiles)
                    SnackbarUtils.showLong(LimboApplication.getInstance(), msg)
                    e.printStackTrace()
                }
            } else {
                try {
                    var mode = ParcelFileDescriptor.MODE_READ_WRITE
                    if (path.lowercase().endsWith(".iso")) {
                        mode = ParcelFileDescriptor.MODE_READ_ONLY
                    }
                    val file = File(path)
                    if (!file.exists()) {
                        file.createNewFile()
                    }
                    val pfd = ParcelFileDescriptor.open(file, mode)
                    fd = pfd.fd
                    fds[fd] = FileInfo(path, path, pfd)
                    Log.d(TAG, "Opening File: $path, FD: $fd")
                } catch (e: Exception) {
                    Log.e(TAG, "Could not open File: $path, FD: $fd")
                    if (Config.debug) {
                        e.printStackTrace()
                    }
                }
            }
            return fd
        }
    }

    /**
     * Checks that a picked file can really be opened read-write.  Documents
     * coming from the "Recent"/"Downloads"/media categories are often only
     * readable for this app (another app owns the MediaStore row), so QEMU
     * cannot use them as a writable disk.  Plain file paths are assumed to be
     * writable and are validated later by QEMU itself.
     */
    @JvmStatic
    fun canOpenReadWrite(path: String?): Boolean {
        if (path == null) {
            return false
        }
        if (!path.startsWith("content://")) {
            return true
        }
        return try {
            LimboApplication.getInstance().contentResolver
                .openFileDescriptor(Uri.parse(path), "rw")?.use { true } ?: false
        } catch (ex: Exception) {
            Log.w(TAG, "File is not writable: $path (${ex.javaClass.simpleName})")
            false
        }
    }

    @JvmStatic
    fun close_fds() {
        synchronized(fds) {
            val keys = fds.keys.toTypedArray()
            for (key in keys) {
                close_fd(key)
            }
        }
        // VM 停止时释放内容 fd 缓存，下次启动重新打开（provider 可能已变化）
        synchronized(fdsLock) {
            for (p in cachedPfds.values) {
                try {
                    p.close()
                } catch (e: Exception) {
                    // ignore
                }
            }
            cachedPfds.clear()
        }
    }

    /**
     * Closing File Descriptors
     *
     * @param fd File Descriptor to be closed
     * @return Returns 0 if fd is closed successfully otherwise -1
     */
    @JvmStatic
    fun close_fd(fd: Int): Int {
        if (!Config.closeFileDescriptors) {
            return 0
        }
        synchronized(fds) {
            if (fds.containsKey(fd)) {
                val info = fds[fd]
                try {
                    val pfd = info!!.pfd
                    if (Config.syncFilesOnClose) {
                        try {
                            pfd.fileDescriptor.sync()
                        } catch (e: IOException) {
                            if (Config.debug) {
                                Log.w(
                                    TAG,
                                    "Syncing DocumentFile: " + info.path + ": " + fd + " : " + e
                                )
                                e.printStackTrace()
                            }
                        }
                    }
                    pfd.close()
                    fds.remove(fd)
                    return 0
                } catch (e: IOException) {
                    Log.e(
                        TAG,
                        "Error Closing DocumentFile: " + info!!.path + ": " + fd + " : " + e
                    )
                    if (Config.debug) {
                        e.printStackTrace()
                    }
                }
            } else {
                var pfd: ParcelFileDescriptor? = null

                try {
                    var path = ""
                    val info = fds[fd]
                    if (info != null) {
                        pfd = info.pfd
                        path = info.path
                    }
                    val actualPfd = pfd ?: ParcelFileDescriptor.fromFd(fd)
                    if (Config.syncFilesOnClose) {
                        try {
                            actualPfd.fileDescriptor.sync()
                        } catch (e: IOException) {
                            if (Config.debug) {
                                Log.w(
                                    TAG,
                                    "Error Syncing File: " + path + ": " + fd + " : " + e
                                )
                                e.printStackTrace()
                            }
                        }
                    }
                    actualPfd.close()
                    return 0
                } catch (e: Exception) {
                    Log.e(TAG, "Error Closing File FD: " + fd + " : " + e)
                    if (Config.debug) {
                        e.printStackTrace()
                    }
                }
            }
            return -1
        }
    }

    @JvmStatic
    fun startLogging() {
        val path = Config.logFilePath
        if (path == null) {
            Log.w(TAG, "Log file is not ready")
            return
        }

        // Create (and truncate) the file synchronously, *before* the VM thread
        // starts and before the native layer fopen()s the same path for QEMU's
        // stderr.  Doing this from the logcat thread raced with QEMU: the
        // native fd could end up pointing at a file that was deleted a moment
        // later, so the log was sometimes empty ("not saved").
        val logFile = File(path)
        try {
            logFile.parentFile?.mkdirs()
            FileOutputStream(logFile, false).use { }
        } catch (e: Exception) {
            Log.e(TAG, "Could not prepare log file $path", e)
        }

        val t = Thread {
            var os: FileOutputStream? = null
            try {
                // Append: QEMU's redirected stderr writes to the same file.
                os = FileOutputStream(logFile, true)
                Runtime.getRuntime().exec("logcat -c")
                val process = Runtime.getRuntime().exec("logcat v main")
                val bufferedReader = BufferedReader(InputStreamReader(process.inputStream))

                val log = StringBuilder("")
                var line = bufferedReader.readLine()
                while (line != null) {
                    log.setLength(0)
                    log.append(line).append("\n")
                    os!!.write(log.toString().toByteArray(Charsets.UTF_8))
                    os!!.flush()
                    line = bufferedReader.readLine()
                }
            } catch (e: IOException) {
                e.printStackTrace()
            } finally {
                try {
                    os?.flush()
                    os?.close()
                } catch (e: IOException) {
                    e.printStackTrace()
                }
            }
        }
        t.name = "LimboLogger"
        t.start()
    }

    @JvmStatic
    @Throws(IOException::class)
    fun LoadFile(context: Context, fileName: String, loadFromRawFolder: Boolean): String {
        // Create a InputStream to read the file into
        val input: InputStream
        if (loadFromRawFolder) {
            // get the resource id from the file name
            val rID = context.resources.getIdentifier(
                LimboApplication.getInstance().javaClass.packageName + ":raw/" + fileName,
                null,
                null
            )
            // get the file as a stream
            input = context.resources.openRawResource(rID)
        } else {
            // get the file as a stream
            input = context.resources.assets.open(fileName)
        }

        val output = ByteArrayOutputStream()
        val buffer = ByteArray(input.available())
        var bytesRead = input.read(buffer)
        while (bytesRead > 0) {
            output.write(buffer)
            bytesRead = input.read(buffer)
        }
        output.close()
        input.close()

        // return the output stream as a String
        return output.toString()
    }

    @JvmStatic
    fun getExtensionFromFilename(fileName: String?): String {
        if (fileName == null) {
            return ""
        }

        val index = fileName.lastIndexOf(".")
        return if (index >= 0) {
            fileName.substring(index + 1)
        } else {
            ""
        }
    }

    /**
     * Human readable file name for a value coming from the file picker.
     *
     * Storage-provider URIs usually carry the real path after their document
     * id ("primary:Download/disk.vhd"), so the decoded path is good enough.
     * Opaque ids (the Downloads provider uses "msf:460", media providers use
     * "image:123", ...) decode to nothing but a number, so ask the provider
     * for OpenableColumns.DISPLAY_NAME instead.
     */
    @JvmStatic
    fun getDisplayName(pathIn: String?): String? {
        val path = pathIn ?: return null
        if (!path.startsWith("content://")) {
            return getFilenameFromPath(path)
        }
        val tail = getFullPathFromDocumentFilePath(path).substringAfterLast('/')
        if (tail.isNotEmpty() && tail.any { !it.isDigit() }) {
            return tail
        }
        return queryDisplayName(path) ?: tail
    }

    /**
     * Like [getDisplayName] but keeps the folder part for storage-provider
     * URIs ("/Download/disk.vhd"), which is what the drive drop-downs show.
     */
    @JvmStatic
    fun getDisplayPath(pathIn: String?): String? {
        val path = pathIn ?: return null
        if (!path.startsWith("content://")) {
            return path
        }
        val decoded = getFullPathFromDocumentFilePath(path)
        val tail = decoded.substringAfterLast('/')
        if (tail.isNotEmpty() && tail.any { !it.isDigit() }) {
            return decoded
        }
        return queryDisplayName(path) ?: decoded
    }

    private val displayNameCache = HashMap<String, String?>()

    private fun queryDisplayName(path: String): String? {
        synchronized(displayNameCache) {
            if (displayNameCache.containsKey(path)) {
                return displayNameCache[path]
            }
        }
        val name = try {
            val resolver = LimboApplication.getInstance().contentResolver
            resolver.query(
                Uri.parse(path),
                arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null
            )?.use { cursor ->
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
            }
        } catch (ex: Exception) {
            Log.w(TAG, "Could not resolve display name for $path", ex)
            null
        }
        synchronized(displayNameCache) {
            displayNameCache[path] = name
        }
        return name
    }

    @JvmStatic
    fun getIconForFile(file: String): Int {
        val path = file.lowercase()
        val ext = getExtensionFromFilename(path).lowercase()

        return if (ext == "img" || ext == "qcow" ||
            ext == "qcow2" || ext == "vmdk" || ext == "vdi" || ext == "cow" ||
            ext == "dmg" || ext == "bochs" || ext == "vpc" ||
            ext == "vhd" || ext == "fs"
        ) {
            R.drawable.harddisk
        } else if (ext == "iso") {
            R.drawable.cd
        } else if (ext == "ima") {
            R.drawable.floppy
        } else if (ext == "csv") {
            R.drawable.importvms
        } else if (path.contains("kernel") || path.contains("vmlinuz") || path.contains("initrd")) {
            R.drawable.sysfile
        } else {
            R.drawable.close
        }
    }

    @JvmStatic
    fun saveLogFileSDCard(activity: Activity, destDir: Uri): Uri? {
        var destFileF: DocumentFile? = null
        var os: OutputStream? = null
        var uri: Uri? = null

        try {
            val logFileContents = getFileContents(Config.logFilePath!!)
            val dir = DocumentFile.fromTreeUri(activity, destDir)
                ?: throw Exception("Could not get log path directory")

            // Create the file if it doesn't exist yet.
            destFileF = dir.findFile(Config.destLogFilename)
            if (destFileF == null) {
                destFileF = dir.createFile(
                    MimeTypeMap.getSingleton().getMimeTypeFromExtension("txt") ?: "text/plain",
                    Config.destLogFilename
                ) ?: throw IOException("Provider refused to create " + Config.destLogFilename)
            }

            // Truncate and write.  "wt" is the documented mode but a few
            // providers only implement "w"; if even that fails, recreate the
            // document once and retry.
            os = openTruncated(activity, destFileF.uri)
            if (os == null && destFileF.delete()) {
                destFileF = dir.createFile(
                    MimeTypeMap.getSingleton().getMimeTypeFromExtension("txt") ?: "text/plain",
                    Config.destLogFilename
                )
                if (destFileF != null) {
                    os = openTruncated(activity, destFileF!!.uri)
                }
            }
            if (os == null || destFileF == null) {
                throw IOException("Cannot open " + (destFileF?.uri ?: destDir))
            }

            // The previous version read the log but never wrote it, so the
            // exported file was always empty (and looked like "nothing saved").
            os!!.write(logFileContents.toByteArray())
            os!!.flush()

            // success
            uri = destFileF!!.uri
        } catch (ex: Exception) {
            SnackbarUtils.showShort(
                activity,
                activity.getString(R.string.FailedToSaveLogFile) + ex.message
            )
        } finally {
            os?.let {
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
    fun exportFileContents(
        activity: Activity,
        destDir: Uri,
        destFile: String,
        contents: ByteArray
    ): Uri? {
        var destFileF: DocumentFile? = null
        var os: OutputStream? = null
        var uri: Uri? = null

        try {
            val dir = DocumentFile.fromTreeUri(activity, destDir)!!

            // Create the file if doesn't exist
            destFileF = dir.findFile(destFile)
            if (destFileF == null) {
                destFileF = dir.createFile(
                    MimeTypeMap.getSingleton().getMimeTypeFromExtension("csv")!!,
                    destFile
                )
            } else {
                SnackbarUtils.showShort(
                    activity,
                    activity.getString(R.string.FileExistsChooseAnotherFilename)
                )
                return null
            }

            // Write to the dest
            os = activity.contentResolver.openOutputStream(destFileF!!.uri)
            os!!.write(contents)

            // success
            uri = destFileF!!.uri
        } catch (ex: Exception) {
            SnackbarUtils.showShort(
                activity,
                activity.getString(R.string.FailedToExportFile) + ": " + destFile + ", " +
                        activity.getString(R.string.Error) + ":" + ex.message
            )
        } finally {
            os?.let {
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
    fun saveLogFileLegacy(activity: Activity, destLogFilePath: String): String? {
        var filePath: String? = null
        val destDir = File(destLogFilePath)
        val destFileF = File(destDir, Config.destLogFilename)
        var os: OutputStream? = null

        try {
            // byteArrayToFile() below used to swallow the IOException, so the
            // caller always reported success even when the write failed (e.g.
            // no All-files access).  Write here and let the exception surface.
            val logFileContents = getFileContents(Config.logFilePath!!)
            if (!destDir.exists() && !destDir.mkdirs()) {
                throw IOException("Cannot create directory " + destDir.absolutePath)
            }
            os = FileOutputStream(destFileF)
            os.write(logFileContents.toByteArray())
            os.flush()

            // success
            filePath = destFileF.absolutePath
        } catch (ex: Exception) {
            SnackbarUtils.showShort(
                activity,
                activity.getString(R.string.FailedSaveLogFile) + ": " + destFileF.absolutePath +
                        ", " + activity.getString(R.string.Error) + ": " + ex.message
            )
        } finally {
            try {
                os?.close()
            } catch (e: IOException) {
                e.printStackTrace()
            }
        }
        return filePath
    }

    @JvmStatic
    fun getFileUriFromIntent(activity: Activity, data: Intent?, write: Boolean): String? {
        val uri = data?.data ?: return null

        // Do not whitelist one document provider any more.  The URI is opened
        // through ContentResolver (FileUtils.get_fd, and the native compat
        // layer through it), so internal storage, SD cards, the Downloads
        // provider and third-party providers all work the same way.  The old
        // check only accepted "com.android.externalstorage.documents" and
        // rejected perfectly valid files picked from other providers.
        return when (uri.scheme) {
            "content" -> {
                persistUriPermission(activity, uri, data, write)
                uri.toString()
            }
            "file" -> uri.path
            else -> {
                showFileNotSupported(activity)
                null
            }
        }
    }

    /**
     * Best-effort persistable grant.  Some providers only offer a
     * session-scoped permission and throw here; the URI keeps working for the
     * current process, so this must not abort the selection.
     */
    private fun persistUriPermission(activity: Activity, uri: Uri, data: Intent, write: Boolean) {
        var flags = data.flags and (
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        if (!write) {
            flags = flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION.inv()
        }
        if (flags == 0) {
            flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
        }
        try {
            activity.contentResolver.takePersistableUriPermission(uri, flags)
        } catch (ex: SecurityException) {
            Log.w(TAG, "Persistable URI permission unavailable for $uri", ex)
        }
    }

    @JvmStatic
    fun getDirPathFromIntent(activity: Activity, data: Intent?): String? {
        if (data == null) {
            return null
        }
        return data.extras?.getString("currDir")
    }

    @JvmStatic
    fun getFilePathFromIntent(activity: Activity, data: Intent?): String? {
        if (data == null) {
            return null
        }
        return data.extras?.getString("file")
    }

    @JvmStatic
    fun getFileTypeFromIntent(activity: Activity, data: Intent?): FileType? {
        if (data == null) {
            return null
        }
        return data.extras?.getSerializable("fileType") as? FileType
    }

    @JvmStatic
    fun showFileNotSupported(context: Activity) {
        DialogUtils.UIAlert(
            context,
            context.getString(R.string.Error),
            context.getString(R.string.FilePathNotSupportedWarning)
        )
    }

    /** Open a document for writing, truncating it ("wt", then "w"). */
    private fun openTruncated(activity: Activity, uri: Uri): OutputStream? {
        for (mode in arrayOf("wt", "w")) {
            try {
                activity.contentResolver.openOutputStream(uri, mode)?.let { return it }
            } catch (ex: Exception) {
                Log.w("FileUtils", "openOutputStream($mode) failed: " + ex.message)
            }
        }
        return null
    }

    /** Write the current log into a document URI returned by
     *  ACTION_CREATE_DOCUMENT.  No tree permission or findFile() involved. */
    @JvmStatic
    fun saveLogToUri(activity: Activity, uri: Uri) {
        val logPath = Config.logFilePath
        if (logPath.isNullOrEmpty()) {
            SnackbarUtils.showShort(activity, "Log is not available yet")
            return
        }
        Thread {
            var os: OutputStream? = null
            var ok = false
            try {
                val contents = getFileContents(logPath)
                os = openTruncated(activity, uri)
                if (os != null) {
                    os!!.write(contents.toByteArray())
                    os!!.flush()
                    ok = true
                }
            } catch (t: Throwable) {
                Log.e("FileUtils", "saveLogToUri failed: " + t.message)
            } finally {
                try {
                    os?.close()
                } catch (e: IOException) {
                    e.printStackTrace()
                }
            }
            SnackbarUtils.showShort(
                activity,
                if (ok) activity.getString(R.string.LogfileSaved)
                else activity.getString(R.string.FailedSaveLogFile)
            )
        }.start()
    }

    @JvmStatic
    fun saveLogToFile(activity: Activity, logFileDestDir: String) {
        if (Config.logFilePath.isNullOrEmpty()) {
            SnackbarUtils.showShort(activity, "Log is not available yet")
            return
        }

        Thread {
            var saved = false
            try {
                if (logFileDestDir.startsWith("content://")) {
                    saved = saveLogFileSDCard(activity, Uri.parse(logFileDestDir)) != null
                } else {
                    saved = saveLogFileLegacy(activity, logFileDestDir) != null
                }
            } catch (t: Throwable) {
                Log.e("FileUtils", "saveLogToFile failed: " + t.message)
            }

            if (saved) {
                SnackbarUtils.showShort(activity, activity.getString(R.string.LogfileSaved))
                return@Thread
            }

            // The chosen directory was not writable (missing "All files access",
            // a provider that refuses to create files, ...).  Fall back to the
            // public Downloads collection, which works without any permission.
            val fallback = saveLogToDownloads(activity)
            SnackbarUtils.showShort(
                activity,
                if (fallback != null) {
                    "Log saved to Download/Limbo/" + Config.destLogFilename
                } else {
                    activity.getString(R.string.FailedSaveLogFile)
                }
            )
        }.start()
    }

    /** Last-resort export through MediaStore (no storage permission needed). */
    private fun saveLogToDownloads(activity: Activity): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return null
        }
        var uri: Uri? = null
        try {
            val contents = getFileContents(Config.logFilePath ?: return null)
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, Config.destLogFilename)
                put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
                put(
                    MediaStore.MediaColumns.RELATIVE_PATH,
                    Environment.DIRECTORY_DOWNLOADS + "/Limbo"
                )
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            uri = activity.contentResolver.insert(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI, values
            ) ?: return null
            activity.contentResolver.openOutputStream(uri)?.use {
                it.write(contents.toByteArray())
                it.flush()
            } ?: return null
            val done = ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }
            activity.contentResolver.update(uri, done, null, null)
            return uri
        } catch (ex: Exception) {
            Log.e(TAG, "Could not export log to Downloads", ex)
            if (uri != null) {
                try {
                    activity.contentResolver.delete(uri, null, null)
                } catch (ignored: Exception) {
                    // ignore
                }
            }
            return null
        }
    }

    @JvmStatic
    fun convertFilePath(text: String, position: Int): String {
        var path = text
        try {
            path = getFullPathFromDocumentFilePath(path)
        } catch (ex: Exception) {
            if (Config.debug) {
                ex.printStackTrace()
            }
        }
        return path
    }

    class FileInfo(
        @JvmField var path: String,
        @JvmField var npath: String,
        @JvmField var pfd: ParcelFileDescriptor
    )

    @JvmStatic
    fun createImgFromTemplate(
        context: Context,
        templateImage: String,
        destImage: String,
        imgType: FileType
    ): String? {
        val imagesDir = LimboSettingsManager.getImagesDir(context) ?: return null
        var displayName: String? = null
        var filePath: String? = null
        if (imagesDir.startsWith("content://")) {
            val imagesDirUri = Uri.parse(imagesDir)
            val fileCreatedUri = FileInstaller.installImageTemplateToSDCard(
                context,
                templateImage,
                imagesDirUri,
                "hdtemplates",
                destImage
            )
            if (fileCreatedUri != null) {
                displayName = getFullPathFromDocumentFilePath(fileCreatedUri.toString())
                filePath = fileCreatedUri.toString()
            }
        } else {
            filePath = FileInstaller.installImageTemplateToExternalStorage(
                context,
                templateImage,
                imagesDir,
                "hdtemplates",
                destImage
            )
            displayName = filePath
        }
        if (displayName != null) {
            SnackbarUtils.showShort(context, context.getString(R.string.ImageCreated) + ": " + displayName)
            return filePath
        }
        return null
    }
}
