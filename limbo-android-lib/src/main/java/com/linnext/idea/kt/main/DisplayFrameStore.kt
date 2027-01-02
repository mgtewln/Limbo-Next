/*
Copyright (C) Max Kastanas 2012

 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 2 of the License, or
 * (at your option) any later version.

 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.

 * You should have received a copy of the GNU General Public License
 * along with this program; if not, write to the Free Software
 * Foundation, Inc., 59 Temple Place, Suite 330, Boston, MA  02111-1307  USA
 *
 */
package com.linnext.idea.kt.main

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.SystemClock
import android.util.Log
import java.io.File
import java.io.FileOutputStream

/**
 * Last VM frame shown by the display activity, plus the hand-off used when the
 * display activity is closed and the configuration page comes back.
 *
 * The frame is captured with PixelCopy from the display's SurfaceView (the
 * ANativeWindow surface QEMU renders into) and written as
 * `<machineDir>/lastframe.png` (the machine dir lives in the app cache, see
 * [LimboApplication.getMachineDir]; nothing outside it is touched).
 *
 * The in-memory [Frame] is published once the copy completes, because the
 * config page may resume before the file has been compressed; the config page
 * consumes it for the return animation and the hero picture.  Both the file
 * and the in-memory frame are always overwritten by the next capture.
 */
object DisplayFrameStore {

    private const val TAG = "DisplayFrameStore"

    /** File name inside the machine directory. */
    const val FRAME_FILE_NAME = "lastframe.png"

    /** How long a published/captured frame stays valid (uptime millis). */
    private const val MAX_AGE_MS = 8000L

    class Frame(
        @JvmField val machineName: String,
        @JvmField val bitmap: Bitmap,
        @JvmField val file: File,
        /** SystemClock.uptimeMillis() at capture time. */
        @JvmField val timestamp: Long
    )

    private var pending: Frame? = null
    private var armedMachine: String? = null
    private var armedAt: Long = 0L

    /** `<machineDir>/<machineName>/lastframe.png` (machine dir is app cache). */
    @JvmStatic
    fun fileFor(machineName: String): File {
        return File(File(LimboApplication.getMachineDir(), machineName), FRAME_FILE_NAME)
    }

    /**
     * Called synchronously from the display activity's onPause (before the
     * asynchronous PixelCopy completes) so the config page knows that a fresh
     * frame is on its way and can wait a few frames for it.
     */
    @Synchronized
    fun armReturn(machineName: String) {
        pending = null
        armedMachine = machineName
        armedAt = SystemClock.uptimeMillis()
    }

    @Synchronized
    fun isReturnArmed(machineName: String): Boolean {
        if (armedMachine != machineName) {
            return false
        }
        val age = SystemClock.uptimeMillis() - armedAt
        return age in 0..MAX_AGE_MS
    }

    /** Returns the captured frame once, or null when there is none/stale. */
    @Synchronized
    fun consumeReturn(machineName: String): Frame? {
        val frame = pending ?: return null
        pending = null
        val age = SystemClock.uptimeMillis() - frame.timestamp
        return if (frame.machineName == machineName && age in 0..MAX_AGE_MS) frame else null
    }

    /** Publishes the captured bitmap and persists it in the background. */
    @JvmStatic
    fun publish(machineName: String, bitmap: Bitmap) {
        val frame = Frame(
            machineName,
            bitmap,
            fileFor(machineName),
            SystemClock.uptimeMillis()
        )
        synchronized(this) {
            pending = frame
            armedMachine = null
        }
        Log.d(TAG, "publish ${frame.file.absolutePath} ${bitmap.width}x${bitmap.height}")
        saveAsync(frame)
    }

    private fun saveAsync(frame: Frame) {
        Thread({
            try {
                frame.file.parentFile?.mkdirs()
                FileOutputStream(frame.file).use { out ->
                    // PNG: one file per machine, overwritten on every capture.
                    frame.bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Could not save last frame: ${t.message}")
            }
        }, "limbo-lastframe").start()
    }

    /**
     * Decodes a saved frame, downsampled to at most [maxDimension] px on the
     * long edge (the hero is much smaller than the screen).
     */
    @JvmStatic
    fun decode(file: File, maxDimension: Int = 1600): Bitmap? {
        if (!file.exists() || file.length() <= 0L) {
            return null
        }
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return null
            }
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxDimension) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeFile(file.path, opts)
        } catch (t: Throwable) {
            Log.w(TAG, "Could not decode last frame: ${t.message}")
            null
        }
    }

    @Synchronized
    fun clear() {
        pending = null
        armedMachine = null
        armedAt = 0L
    }
}
