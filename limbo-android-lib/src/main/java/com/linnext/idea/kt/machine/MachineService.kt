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

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import androidx.core.app.ServiceCompat
import android.graphics.BitmapFactory
import android.net.wifi.WifiManager
import android.net.wifi.WifiManager.WifiLock
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.PowerManager.WakeLock
import android.util.Log
import androidx.core.app.NotificationCompat
import com.linnext.emu.lib.R
import com.linnext.idea.kt.files.FileUtils
import com.linnext.idea.kt.main.Config
import com.linnext.idea.kt.main.LimboSettingsManager
import com.linnext.idea.kt.snackbar.SnackbarUtils

/** MachineService is responsible only for owning and starting the thread that executes the jni part
 * This implementation is needed for Android to make sure that the process is started from a
 * foreground service so it will remain alive but with its thread running in the background.
 * All other communications with the native process will happen via MachineController -> MachineExecutor.
 */
class MachineService : Service() {
    private var builder: NotificationCompat.Builder? = null
    private var mNotification: Notification? = null
    private var mWifiLock: WifiLock? = null
    private var mWakeLock: WakeLock? = null

    @JvmField
    var limboThread: Thread? = null

    override fun onCreate() {
        Log.d(TAG, "Creating Service")
        service = this
    }

    override fun onBind(intent: Intent?): IBinder? {
        return null
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action

        if (limboThread != null) {
            return START_NOT_STICKY
        }

        if (action == Config.ACTION_START) {
            if (MachineController.getInstance().getMachine() == null) {
                return START_NOT_STICKY
            }

            val text = MachineController.getInstance().getMachine()!!.name + ": VM Running"
            // we need to start the service in the foreground
            setUpAsForeground(text)

            // start logging
            FileUtils.startLogging()

            // start the thread in the background
            val group = ThreadGroup("threadGroup")
            //FIXME: For now we set an abnormally very high stack size to overcome an issue with the
            // the VM thread needs a large stack when resuming.
            val thread = Thread(group, Runnable { startVM() }, "LimboThread", Config.stackSize)
            if (LimboSettingsManager.getPrio(this)) {
                thread.priority = Thread.MAX_PRIORITY
            }
            limboThread = thread
            thread.start()
        }

        // Don't restart if killed
        return START_NOT_STICKY
    }

    private fun startVM() {
        //XXX: wait till logging starts capturing
        try {
            Thread.sleep(1000)
        } catch (e: InterruptedException) {
            e.printStackTrace()
        }

        Log.d(TAG, "Starting VM: " + MachineController.getInstance().getMachine()!!.name)
        setupLocks()

        // notify we started
        MachineController.getInstance().onServiceStarted()

        //set the exit code before we start
        LimboSettingsManager.setExitCode(this, Config.EXIT_UNKNOWN)

        val res = MachineController.getInstance().start()

        // If the vm exits with a use requested shutdown
        // TODO: create int return codes instead of strings
        if (res != null) {
            if (res != "VM shutdown") {
                SnackbarUtils.showLong(this, res)
                Log.e(TAG, res)
            } else {
                Log.d(TAG, res)
                //set the exit code
                LimboSettingsManager.setExitCode(this, Config.EXIT_SUCCESS)
            }
            try {
                Thread.sleep(2000)
            } catch (e: InterruptedException) {
                e.printStackTrace()
            }
            SnackbarUtils.showLong(this, res)
        }

        cleanUp()
        stopService()

        Log.d(TAG, "Exiting Limbo")
        //XXX: We exit here to force unload the native libs
        System.exit(0)
    }

    fun cleanUp() {
        //XXX flush and close all file descriptors if we haven't already
        FileUtils.close_fds()
    }

    private fun setUpAsForeground(text: String) {
        if (MachineController.getInstance().getMachine() == null) {
            Log.w(TAG, "No Machine selected")
            return
        }
        val targetClass = Config.homeClass ?: Config.clientClass ?: return
        val intent = Intent(applicationContext, targetClass)
        val pi = PendingIntent.getActivity(
            applicationContext, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val chan = NotificationChannel(
                Config.notificationChannelID,
                Config.notificationChannelName,
                NotificationManager.IMPORTANCE_NONE
            )
            val notifService =
                getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notifService.createNotificationChannel(chan)
            builder = NotificationCompat.Builder(this, Config.notificationChannelID)
        } else {
            builder = NotificationCompat.Builder(this, "")
        }
        val notification = builder!!.setContentIntent(pi)
            .setContentTitle(getString(R.string.app_name)).setContentText(text)
            .setSmallIcon(R.drawable.ic_limbo_logo)
            .setLargeIcon(BitmapFactory.decodeResource(resources, R.drawable.ic_limbo_logo)).build()
        notification.tickerText = text
        notification.flags = notification.flags or Notification.FLAG_ONGOING_EVENT
        mNotification = notification
        // Android 14+ requires an explicit foreground service type.
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, notifID, notification, fgsType)
    }

    fun updateServiceNotification(text: String?) {
        if (builder != null) {
            builder!!.setContentText(text)
            val notification = builder!!.build()
            mNotification = notification
            val notificationManager =
                applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.notify(notifID, notification)
        }
    }

    private fun setupLocks() {
        val wm =
            applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        mWifiLock = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, Config.wifiLockTag)
        mWifiLock!!.setReferenceCounted(false)

        val pm =
            applicationContext.getSystemService(Context.POWER_SERVICE) as PowerManager
        mWakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, Config.wakeLockTag)
        mWakeLock!!.setReferenceCounted(false)
    }

    override fun onDestroy() {
        Log.d(TAG, "Service destroyed")
        super.onDestroy()
    }

    private fun releaseLocks() {
        if (mWifiLock != null && mWifiLock!!.isHeld) {
            Log.d(TAG, "Release Wifi lock...")
            mWifiLock!!.release()
        }

        if (mWakeLock != null && mWakeLock!!.isHeld) {
            Log.d(TAG, "Release Wake lock...")
            mWakeLock!!.release()
        }
    }

    private fun stopService() {
        releaseLocks()
        if (service != null) {
            service!!.stopForeground(true)
            service!!.stopSelf()
        }
    }

    override fun onTaskRemoved(intent: Intent?) {
        LimboSettingsManager.setExitCode(this, Config.EXIT_SUCCESS)
    }

    interface OnStatusChangedListener {
        fun onStatusChanged(
            service: MachineService,
            machine: Machine,
            status: MachineController.MachineStatus
        )
    }

    companion object {
        const val notifID = 1000
        private const val TAG = "MachineService"
        private var service: MachineService? = null

        @JvmStatic
        fun getService(): MachineService? {
            return service
        }
    }
}
