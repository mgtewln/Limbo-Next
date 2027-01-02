/*
 * Copyright (C) Max Kastanas 2012
 * SPDX-License-Identifier: GPL-2.0-or-later
 */
package com.linnext.idea.kt.network

import android.app.Activity
import android.content.Intent
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/** Utility Class offers simple network support. */
object NetworkUtils {
    private const val TAG = "NetworkUtils"

    @JvmStatic
    fun openURL(activity: Activity, url: String) {
        try {
            val fileIntent = Intent(Intent.ACTION_VIEW)
            fileIntent.data = Uri.parse(url)
            activity.startActivity(fileIntent)
        } catch (ex: Exception) {
            ex.printStackTrace()
        }
    }

    @JvmStatic
    @Throws(IOException::class)
    fun getContentFromUrl(urlPath: String): ByteArray {
        var conn: HttpURLConnection? = null
        var input: InputStream? = null

        var streamData: ByteArray? = null
        try {
            val url = URL(urlPath)
            val connection = url.openConnection() as HttpURLConnection
            conn = connection
            connection.connect()

            val stream = connection.inputStream
            input = stream
            val bos = ByteArrayOutputStream()
            val buff = ByteArray(1024)
            while (true) {
                val read = stream.read(buff)
                if (read == -1) {
                    break
                }
                bos.write(buff, 0, read)
            }
            streamData = bos.toByteArray()
        } catch (e: IOException) {
            throw e
        } finally {
            input?.let {
                try {
                    it.close()
                } catch (e: IOException) {
                    e.printStackTrace()
                }
            }
            conn?.disconnect()
        }
        return streamData!!
    }
}
