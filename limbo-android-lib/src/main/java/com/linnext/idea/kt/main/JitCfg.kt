package com.linnext.idea.kt.main

import java.io.File

/**
 * Writes diagnostic switches to /sdcard/limbo/jit.cfg. QEMU reads the file
 * once per VM start, so changes apply from the next boot.
 */
object JitCfg {
    private const val PATH = "/sdcard/limbo/jit.cfg"

    @Synchronized
    fun set(key: String, value: String) {
        try {
            val f = File(PATH)
            val lines = if (f.exists()) f.readLines().toMutableList() else mutableListOf()
            var found = false
            for (i in lines.indices) {
                if (lines[i].startsWith("$key=")) {
                    lines[i] = "$key=$value"
                    found = true
                }
            }
            if (!found) {
                lines.add("$key=$value")
            }
            f.parentFile?.mkdirs()
            f.writeText(lines.joinToString("\n") + "\n")
        } catch (_: Exception) {
        }
    }

    fun setBool(key: String, on: Boolean) = set(key, if (on) "1" else "0")
}
