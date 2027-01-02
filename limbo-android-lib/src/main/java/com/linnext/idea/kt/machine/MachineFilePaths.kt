/*
 * Copyright (C) Max Kastanas 2012
 * SPDX-License-Identifier: GPL-2.0-or-later
 */
package com.linnext.idea.kt.machine

import java.util.ArrayList

object MachineFilePaths {

    @JvmStatic
    fun insertRecentFilePath(fileType: Machine.FileType?, filePath: String?) {
        if (fileType == null || filePath == null || filePath == "") {
            return
        }
        if (!isRecentFilePathStored(fileType, filePath)) {
            FavOpenHelper.getInstance()!!.insertFav(fileType.name.lowercase(), filePath)
        }
    }

    @JvmStatic
    fun isRecentFilePathStored(type: Machine.FileType?, filePath: String?): Boolean {
        if (filePath == null) {
            return false
        }
        return FavOpenHelper.getInstance()!!.getFavSeq(type.toString().lowercase(), filePath) >= 0
    }

    @JvmStatic
    @Synchronized
    fun getRecentFilePaths(fileType: Machine.FileType?): ArrayList<String> {
        return FavOpenHelper.getInstance()!!.getFav(fileType.toString().lowercase())
    }
}
