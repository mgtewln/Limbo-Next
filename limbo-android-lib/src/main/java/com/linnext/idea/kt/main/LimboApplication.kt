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

import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.util.Log
import androidx.appcompat.app.AppCompatDelegate
import com.linnext.idea.kt.files.FileUtils
import com.linnext.idea.kt.machine.Dispatcher
import com.linnext.idea.kt.machine.FavOpenHelper
import com.linnext.idea.kt.log.Logger
import com.linnext.idea.kt.machine.MachineOpenHelper
import com.linnext.idea.kt.snackbar.SnackbarUtils
import java.io.File

/**
 * We use the application context for the initiliazation of some of the Storage and
 * Controller implementations.
 */
class LimboApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        sInstance = this
        AppCompatDelegate.setDefaultNightMode(
            LimboSettingsManager.nightModeFor(this)
        )
        // Set the log path as early as possible: the config activity used to do
        // this, so a VM restored/started in another entry point had no log
        // file at all.
        Logger.setupLogFile("/limbo/limbo-x86-log.txt")
        BootLog.install()
        CrashLogger.install(this)
        SnackbarUtils.install(this)
        try {
            Class.forName("android.os.AsyncTask")
        } catch (ignore: Throwable) {
            // ignored
        }
        MachineOpenHelper.initialize(this)
        FavOpenHelper.initialize(this)
        setupFolders()
    }

    private fun setupFolders() {
        Config.storagedir = Environment.getExternalStorageDirectory().toString()
        val folder = File(LimboApplication.getTmpFolder())
        if (!folder.exists()) {
            val res = folder.mkdirs()
            if (!res) {
                Log.e(TAG, "Could not create temp folder: " + folder.path)
            }
        }
    }

    companion object {
        private const val TAG = "LimboApplication"

        //Do not update these directly, see inherited project java files
        @JvmField
        var arch: Config.Arch? = null

        private var sInstance: Context? = null
        private var qemuVersionString: String? = null
        private var qemuVersion = 0
        private var limboVersionString: String? = null
        private var limboVersion = 0

        @JvmStatic
        fun getInstance(): Context {
            return sInstance!!
        }

        @JvmStatic
        fun setupEnv(context: Context) {
            try {
                val packageInfo = context.packageManager.getPackageInfo(
                    context.javaClass.getPackage().name,
                    PackageManager.GET_META_DATA
                )
                limboVersion = packageInfo.versionCode
                limboVersionString = packageInfo.versionName
                Log.d(TAG, "Limbo Version: $limboVersion")
                Log.d(TAG, "Limbo Version Code: $limboVersionString")

                qemuVersionString = FileUtils.LoadFile(context, "QEMU_VERSION", false)
                val qemuVersionParts = qemuVersionString!!.trim().split(Regex("\\."))
                qemuVersion = qemuVersionParts[0].toInt() * 10000 +
                        qemuVersionParts[1].toInt() * 100 +
                        qemuVersionParts[2].toInt()
                Log.d(TAG, "Qemu Version: $qemuVersionString")
                Log.d(TAG, "Qemu Version Number: $qemuVersion")
            } catch (e: Exception) {
                e.printStackTrace()
                SnackbarUtils.showShort(context, "Could not load version information: $e")
            }
        }

        @JvmStatic
        fun getUserId(context: Context): String {
            var userid = "None"
            try {
                val appInfo = context.packageManager.getApplicationInfo(
                    context.javaClass.getPackage().name,
                    PackageManager.GET_META_DATA
                )
                userid = appInfo.uid.toString()
            } catch (e: PackageManager.NameNotFoundException) {
                e.printStackTrace()
            }
            return userid
        }

        @JvmStatic
        fun isHost64Bit(): Boolean {
            return Build.SUPPORTED_64_BIT_ABIS != null &&
                    Build.SUPPORTED_64_BIT_ABIS.isNotEmpty()
        }

        // Legacy
        @JvmStatic
        fun isHostX86_64(): Boolean {
            val abis = Build.SUPPORTED_64_BIT_ABIS
            if (abis != null) {
                for (abi in abis) {
                    if (abi == "x86_64") {
                        return true
                    }
                }
            }
            return false
        }

        // Legacy
        @JvmStatic
        fun isHostX86(): Boolean {
            val abis = Build.SUPPORTED_32_BIT_ABIS
            if (abis != null) {
                for (abi in abis) {
                    if (abi == "x86") {
                        return true
                    }
                }
            }
            return false
        }

        @JvmStatic
        fun isHostArm(): Boolean {
            val abis = Build.SUPPORTED_32_BIT_ABIS
            if (abis != null) {
                for (abi in abis) {
                    if (abi == "armeabi-v7a") {
                        return true
                    }
                }
            }
            return false
        }

        @JvmStatic
        fun isHostArmv8(): Boolean {
            val abis = Build.SUPPORTED_64_BIT_ABIS
            if (abis != null) {
                for (abi in abis) {
                    if (abi == "arm64-v8a") {
                        return true
                    }
                }
            }
            return false
        }

        @JvmStatic
        fun getViewListener(): ViewListener {
            return Dispatcher.getInstance()
        }

        @JvmStatic
        fun getBasefileDir(): String {
            return getInstance().cacheDir.toString() + "/limbo/"
        }

        @JvmStatic
        fun getTmpFolder(): String {
            return getBasefileDir() + "var/tmp" // Do not modify
        }

        @JvmStatic
        fun getMachineDir(): String {
            return getBasefileDir() + Config.machineFolder
        }

        @JvmStatic
        fun getLocalQMPSocketPath(): String {
            return getInstance().cacheDir.toString() + "/qmpsocket"
        }

        @JvmStatic
        fun getQemuVersionString(): String? {
            return qemuVersionString
        }

        @JvmStatic
        fun getQemuVersion(): Int {
            return qemuVersion
        }

        @JvmStatic
        fun getLimboVersionString(): String? {
            return limboVersionString
        }

        @JvmStatic
        fun getLimboVersion(): Int {
            return limboVersion
        }
    }
}
