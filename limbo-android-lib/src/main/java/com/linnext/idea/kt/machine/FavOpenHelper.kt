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

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.Log
import java.util.ArrayList

/**
 * Storage Implementation for our recent file paths.
 */
class FavOpenHelper private constructor(context: Context) :
    SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    private lateinit var db: SQLiteDatabase

    init {
        getDB()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(TABLE_NAME_FAV_FILES_CREATE)
    }

    @Synchronized
    private fun getDB() {
        if (!::db.isInitialized) {
            db = writableDatabase
        }
    }

    override fun close() {
        if (::db.isInitialized) {
            db.close()
        }
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (newVersion > 2) {
            db.execSQL(TABLE_NAME_FAV_FILES_CREATE)
        }
    }

    fun getFavSeq(favType: String, favPath: String): Int {
        var ret = -1
        val SELECT_FAVS = "select " + FAVSEQ +
                " from " + TABLE_NAME_FAV_FILES +
                " Where " + FAVFILE + "= ? " +
                " and " + FAVFILETYPE + "= ? " +
                ";"

        val cur: Cursor = db.rawQuery(SELECT_FAVS, arrayOf(favPath, favType))
        cur.moveToFirst()
        while (!cur.isAfterLast) {
            ret = cur.getInt(0)
            cur.moveToNext()
        }
        cur.close()
        return ret
    }

    fun insertFav(favtype: String, favpath: String): Boolean {
        var row = 0L
        val stateValues = ContentValues()
        stateValues.put(FAVFILE, favpath)
        stateValues.put(FAVFILETYPE, favtype)
        try {
            row = db.insertOrThrow(TABLE_NAME_FAV_FILES, null, stateValues)
        } catch (e: Exception) {
            Log.w(TAG, "Error while Insert Fav Path: " + e.message)
        }
        return row > 0
    }

    fun getFav(favType: String): ArrayList<String> {
        val qry = "select " + FAVFILE + " " +
                " from " + TABLE_NAME_FAV_FILES +
                " where " + FAVFILETYPE + " = ? " +
                ";"

        val arrStr = ArrayList<String>()
        val cur: Cursor = db.rawQuery(qry, arrayOf(favType))
        cur.moveToFirst()
        while (!cur.isAfterLast) {
            arrStr.add(cur.getString(0))
            cur.moveToNext()
        }
        cur.close()
        return arrStr
    }

    companion object {
        private const val TAG = "FAVS"
        private const val DATABASE_VERSION = 1
        private const val DATABASE_NAME = "FAVS"
        private const val FAVFILE = "FAVFILE"
        private const val FAVFILETYPE = "FAVFILETYPE"
        private const val FAVSEQ = "FAVSEQ"
        private const val TABLE_NAME_FAV_FILES = "favorites"
        private val TABLE_NAME_FAV_FILES_CREATE: String =
            "CREATE TABLE IF NOT EXISTS " + TABLE_NAME_FAV_FILES + " (" +
                    FAVSEQ + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    FAVFILETYPE + " TEXT, " +
                    FAVFILE + " TEXT);"

        private var sInstance: FavOpenHelper? = null

        @JvmStatic
        fun getInstance(): FavOpenHelper? {
            return sInstance
        }

        @JvmStatic
        @Synchronized
        fun initialize(context: Context) {
            if (sInstance == null) {
                sInstance = FavOpenHelper(context.applicationContext)
                sInstance!!.setWriteAheadLoggingEnabled(true)
            }
        }
    }
}
