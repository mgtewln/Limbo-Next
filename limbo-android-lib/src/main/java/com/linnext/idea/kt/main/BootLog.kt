package com.linnext.idea.kt.main

import android.os.Environment
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Emergency boot/crash log.
 *
 * QEMU redirects its stdio to the normal app log only after the native
 * library has been dlopen()ed and start() has been called.  A crash while
 * loading native libraries (or before start) used to leave the app log
 * completely empty, which is why the "click Run -> force close" failures
 * were invisible.  This helper appends one line per step synchronously to
 * /sdcard/limbo/limbo-boot.txt, so the last line always names the step that
 * killed the process.
 */
object BootLog {
    private val dir = File(Environment.getExternalStorageDirectory(), "limbo")
    private val file = File(dir, "limbo-boot.txt")
    private val fmt = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)

    @Synchronized
    fun log(msg: String) {
        try {
            if (!dir.exists()) {
                dir.mkdirs()
            }
            file.appendText(fmt.format(Date()) + " " + msg + "\n")
        } catch (_: Throwable) {
            /* never let diagnostics crash the app */
        }
    }

    @Synchronized
    fun logStack(tag: String, t: Throwable) {
        log("$tag: ${t.javaClass.name}: ${t.message}")
        try {
            for (el in t.stackTrace.take(40)) {
                log("    at $el")
            }
        } catch (_: Throwable) {
        }
    }

    /** Starts the boot log and chains the uncaught-exception handler. */
    @JvmStatic
    fun install() {
        log("Application.onCreate")
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            logStack("UNCAUGHT in ${thread.name}", error)
            prev?.uncaughtException(thread, error)
        }
    }
}
