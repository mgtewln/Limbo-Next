/*
 * Copyright (C) Max Kastanas 2012
 * SPDX-License-Identifier: GPL-2.0-or-later
 */
package com.linnext.idea.kt.qmp

import android.net.LocalSocket
import android.net.LocalSocketAddress
import android.util.Log
import com.linnext.idea.kt.main.Config
import com.linnext.idea.kt.main.LimboApplication
import com.linnext.idea.kt.main.LimboSettingsManager
import org.json.JSONObject
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.Socket

/**
 * A simple QMP CLient that is needed for communicating with QEMU. You can use it for
 * checking the status when saving the vm, and change removable drives.
 */
object QmpClient {
    private const val TAG = "QmpClient"
    private const val requestCommandMode = "{ \"execute\": \"qmp_capabilities\" }"
    private var external = false

    @JvmStatic
    fun setExternal(value: Boolean) {
        external = value
    }

    /** True only when QMP is enabled and the local/remote server answers. */
    @JvmStatic
    fun isServerAvailable(): Boolean {
        if (!LimboSettingsManager.getEnableQmp(LimboApplication.getInstance())) {
            return false
        }
        val response = sendCommand(getStateCommand()) ?: return false
        return response.contains("\"return\"")
    }

    @JvmStatic
    @Synchronized
    fun sendCommand(command: String): String? {
        var response: String? = null
        var pingSocket: Socket? = null
        var out: PrintWriter? = null
        var input: BufferedReader? = null

        try {
            if (external) {
                val socket = Socket(Config.QMPServer, Config.QMPPort)
                pingSocket = socket
                socket.soTimeout = 5000
                out = PrintWriter(socket.getOutputStream(), true)
                input = BufferedReader(InputStreamReader(socket.getInputStream()))
            } else {
                val localSocket = LocalSocket()
                val localQMPSocketPath = LimboApplication.getLocalQMPSocketPath()
                val localSocketAddr = LocalSocketAddress(
                    localQMPSocketPath,
                    LocalSocketAddress.Namespace.FILESYSTEM
                )
                localSocket.connect(localSocketAddr)
                localSocket.soTimeout = 5000
                out = PrintWriter(localSocket.getOutputStream(), true)
                input = BufferedReader(InputStreamReader(localSocket.getInputStream()))
            }
            sendRequest(out!!, requestCommandMode)
            response = tryGetResponse(input!!)
            sendRequest(out!!, command)
            response = tryGetResponse(input!!)
        } catch (e: Exception) {
            e.printStackTrace()
        } finally {
            out?.close()
            try {
                input?.close()
                pingSocket?.close()
            } catch (e: IOException) {
                e.printStackTrace()
            }
        }
        if (Config.debugQmp) {
            Log.d(TAG, "Response: $response")
        }
        return response
    }

    private fun tryGetResponse(input: BufferedReader): String {
        var response = getResponse(input)
        var trial = 0
        while (response.isEmpty() && trial < 3) {
            Thread.sleep(1000)
            response = getResponse(input)
            trial++
        }
        return response
    }

    private fun sendRequest(out: PrintWriter, request: String) {
        if (Config.debugQmp) {
            Log.d(TAG, "QMP request$request")
        }
        out.println(request)
    }

    private fun getResponse(input: BufferedReader): String {
        var line: String?
        val stringBuilder = StringBuilder("")
        try {
            do {
                line = input.readLine()
                if (line != null) {
                    if (Config.debugQmp) {
                        Log.d(TAG, "QMP response: $line")
                    }
                    val jsonObject = JSONObject(line)
                    var returnStr: String? = null
                    var errStr: String? = null

                    try {
                        if (line.contains("return")) {
                            returnStr = jsonObject.getString("return")
                        }
                    } catch (ex: Exception) {
                        if (Config.debugQmp) {
                            ex.printStackTrace()
                        }
                    }

                    if (returnStr != null) {
                        stringBuilder.append(line)
                        stringBuilder.append("\n")
                        break
                    }

                    try {
                        if (line.contains("error")) {
                            errStr = jsonObject.getString("error")
                        }
                    } catch (ex: Exception) {
                        if (Config.debugQmp) {
                            ex.printStackTrace()
                        }
                    }
                    stringBuilder.append(line)
                    stringBuilder.append("\n")
                    if (errStr != null) {
                        break
                    }
                } else {
                    break
                }
            } while (true)
        } catch (ex: Exception) {
            Log.e(TAG, "Could not get Response: " + ex.message)
            if (Config.debugQmp) {
                ex.printStackTrace()
            }
        }
        return stringBuilder.toString()
    }

    @Suppress("unused")
    private fun getQueryMigrateResponse(input: BufferedReader): String {
        var line: String?
        val stringBuilder = StringBuilder("")

        try {
            do {
                line = input.readLine()
                if (line != null) {
                    if (Config.debugQmp) {
                        Log.d(TAG, "QMP query-migrate response: $line")
                    }
                    val jsonObject = JSONObject(line)
                    var returnStr: String? = null
                    var errStr: String? = null

                    try {
                        returnStr = jsonObject.getString("return")
                    } catch (ex: Exception) {
                    }

                    if (returnStr != null) {
                        break
                    }

                    try {
                        errStr = jsonObject.getString("error")
                    } catch (ex: Exception) {
                    }
                    stringBuilder.append(line)
                    stringBuilder.append("\n")

                    if (errStr != null) {
                        break
                    }
                } else {
                    break
                }
            } while (true)
        } catch (ex: Exception) {
        }
        return stringBuilder.toString()
    }

    @JvmStatic
    fun getMigrateCommand(block: Boolean, inc: Boolean, uri: String): String {
        // its better not to use block (full disk copy) cause its slow (though safer)
        // see qmp-commands.hx for more info
        return "{\"execute\":\"migrate\",\"arguments\":{\"blk\":" + block +
                ",\"inc\":" + inc + ",\"uri\":\"" + uri +
                "\"},\"id\":\"limbo\"}"
    }

    @JvmStatic
    fun getEjectDeviceCommand(dev: String): String {
        return "{ \"execute\": \"eject\", \"arguments\": { \"device\": \"" + dev + "\" } }"
    }

    @JvmStatic
    fun getChangeDeviceCommand(dev: String, value: String): String {
        // QMP has no "change" command in modern QEMU (it is HMP-only).  Use
        // the real QMP command, which also ejects and inserts in one step.
        val args = JSONObject()
            .put("device", dev)
            .put("filename", value)
            .put("force", true)
        return JSONObject()
            .put("execute", "blockdev-change-medium")
            .put("arguments", args)
            .toString()
    }

    /**
     * Ask QEMU which block backend is the removable CD-ROM.  The historic
     * "ide1-cd0" name is only correct for the default IDE setup; SCSI or other
     * interfaces use a different name, which made "change" target the wrong
     * device (or no device at all).
     */
    @JvmStatic
    fun findCdromDevice(): String? {
        val response = sendCommand("{ \"execute\": \"query-block\" }") ?: return null
        if (response.contains("\"error\"")) {
            return null
        }
        return try {
            val devices = JSONObject(response).optJSONArray("return") ?: return null
            var fallback: String? = null
            for (i in 0 until devices.length()) {
                val item = devices.optJSONObject(i) ?: continue
                if (!item.optBoolean("removable")) {
                    continue
                }
                val device = item.optString("device")
                if (device.contains("cd", ignoreCase = true)) {
                    return device
                }
                if (fallback == null &&
                    !device.contains("floppy", ignoreCase = true) &&
                    !device.contains("sd", ignoreCase = true)
                ) {
                    fallback = device
                }
            }
            fallback
        } catch (e: Exception) {
            Log.w(TAG, "Could not parse query-block response", e)
            null
        }
    }

    @JvmStatic
    fun getQueryMigrationCommand(): String {
        return "{ \"execute\": \"query-migrate\" }"
    }

    @JvmStatic
    fun getStopVMCommand(): String {
        return "{ \"execute\": \"stop\" }"
    }

    @JvmStatic
    fun getContinueVMCommand(): String {
        return "{ \"execute\": \"cont\" }"
    }

    @JvmStatic
    fun getPowerDownCommand(): String {
        return "{ \"execute\": \"system_powerdown\" }"
    }

    @JvmStatic
    fun getResetCommand(): String {
        return "{ \"execute\": \"system_reset\" }"
    }

    @JvmStatic
    fun getStateCommand(): String {
        return "{ \"execute\": \"query-status\" }"
    }
}
