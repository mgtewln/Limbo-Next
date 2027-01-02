/*
 * Copyright (C) Max Kastanas 2012
 * SPDX-License-Identifier: GPL-2.0-or-later
 */
package com.linnext.idea.kt.machine

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.Log
import com.linnext.idea.kt.main.Config
import com.linnext.idea.kt.main.LimboApplication
import java.io.File
import java.text.SimpleDateFormat
import java.util.ArrayList
import java.util.Date
import java.util.Observable
import java.util.Observer

/**
 * DAO implementation for storing our machines into an SQLite database
 */
class MachineOpenHelper private constructor(context: Context) :
    SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION), IMachineDatabase, Observer {

    private lateinit var db: SQLiteDatabase

    init {
        getDB()
    }

    companion object {
        private const val TAG = "MachineOpenHelper"

        private const val DATABASE_VERSION = 18
        private const val DATABASE_NAME = "LIMBO"
        private const val MACHINE_TABLE_NAME = "machines"

        private val MACHINE_TABLE_CREATE: String =
            "CREATE TABLE IF NOT EXISTS " + MACHINE_TABLE_NAME + " (" +
                    MachineProperty.MACHINE_NAME.name + " TEXT , " +
                    MachineProperty.SNAPSHOT_NAME.name + " TEXT , " +
                    MachineProperty.CPU.name + " TEXT, " +
                    MachineProperty.ARCH.name + " TEXT, " +
                    MachineProperty.MEMORY.name + " TEXT, " +
                    MachineProperty.FDA.name + " TEXT, " +
                    MachineProperty.FDB.name + " TEXT, " +
                    MachineProperty.CDROM.name + " TEXT, " +
                    MachineProperty.HDA.name + " TEXT, " +
                    MachineProperty.HDB.name + " TEXT, " +
                    MachineProperty.HDC.name + " TEXT, " +
                    MachineProperty.HDD.name + " TEXT, " +
                    MachineProperty.BOOT_CONFIG.name + " TEXT, " +
                    MachineProperty.NETCONFIG.name + " TEXT, " +
                    MachineProperty.NICCONFIG.name + " TEXT, " +
                    MachineProperty.VGA.name + " TEXT, " +
                    MachineProperty.SOUNDCARD.name + " TEXT, " +
                    MachineProperty.HDCONFIG.name + " TEXT, " +
                    MachineProperty.DISABLE_ACPI.name + " INTEGER, " +
                    MachineProperty.DISABLE_HPET.name + " INTEGER, " +
                    MachineProperty.ENABLE_USBMOUSE.name + " INTEGER, " +
                    MachineProperty.STATUS.name + " TEXT, " +
                    MachineProperty.LAST_UPDATED.name + " DATE, " +
                    MachineProperty.KERNEL.name + " INTEGER, " +
                    MachineProperty.INITRD.name + " TEXT, " +
                    MachineProperty.APPEND.name + " TEXT, " +
                    MachineProperty.CPUNUM.name + " INTEGER, " +
                    MachineProperty.MACHINETYPE.name + " TEXT, " +
                    MachineProperty.DISABLE_FD_BOOT_CHK.name + " INTEGER, " +
                    MachineProperty.SD.name + " TEXT, " +
                    MachineProperty.PAUSED.name + " INTEGER, " +
                    MachineProperty.SHARED_FOLDER.name + " TEXT, " +
                    MachineProperty.SHARED_FOLDER_MODE.name + " INTEGER, " +
                    MachineProperty.EXTRA_PARAMS.name + " TEXT, " +
                    MachineProperty.HOSTFWD.name + " TEXT, " +
                    MachineProperty.GUESTFWD.name + " TEXT, " +
                    MachineProperty.UI.name + " TEXT, " +
                    MachineProperty.DISABLE_TSC.name + " INTEGER, " +
                    MachineProperty.MOUSE.name + " TEXT, " +
                    MachineProperty.KEYBOARD.name + " TEXT, " +
                    MachineProperty.ENABLE_MTTCG.name + " INTEGER, " +
                    MachineProperty.ENABLE_KVM.name + " INTEGER , " +
                    MachineProperty.HDA_INTERFACE.name + " TEXT, " +
                    MachineProperty.HDB_INTERFACE.name + " TEXT, " +
                    MachineProperty.HDC_INTERFACE.name + " TEXT, " +
                    MachineProperty.HDD_INTERFACE.name + " TEXT , " +
                    MachineProperty.CDROM_INTERFACE.name + " TEXT, " +
                    MachineProperty.ACCEL.name + " TEXT, " +
                    MachineProperty.THREAD.name + " TEXT, " +
                    MachineProperty.DISABLE.name + " TEXT, " +
                    MachineProperty.TB_CACHE.name + " INTEGER, " +
                    MachineProperty.FIRMWARE.name + " TEXT " +
                    ");"

        private var sInstance: MachineOpenHelper? = null

        @JvmStatic
        fun getInstance(): MachineOpenHelper? {
            return sInstance
        }

        @JvmStatic
        @Synchronized
        fun initialize(context: Context) {
            if (sInstance == null) {
                sInstance = MachineOpenHelper(context.applicationContext)
                sInstance!!.setWriteAheadLoggingEnabled(true)
            }
        }
    }

    @Synchronized
    private fun getDB() {
        if (!::db.isInitialized) {
            db = writableDatabase
        }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(MACHINE_TABLE_CREATE)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        Log.w(
            "machineOpenHelper",
            "Upgrading database from version $oldVersion to $newVersion"
        )
        if (newVersion >= 3 && oldVersion <= 2) {
            db.execSQL("ALTER TABLE " + MACHINE_TABLE_NAME + " ADD COLUMN " + MachineProperty.KERNEL.name + " TEXT;")
            db.execSQL("ALTER TABLE " + MACHINE_TABLE_NAME + " ADD COLUMN " + MachineProperty.INITRD.name + " TEXT;")
        }

        if (newVersion >= 4 && oldVersion <= 3) {
            db.execSQL("ALTER TABLE " + MACHINE_TABLE_NAME + " ADD COLUMN " + MachineProperty.CPUNUM.name + " TEXT;")
            db.execSQL("ALTER TABLE " + MACHINE_TABLE_NAME + " ADD COLUMN " + MachineProperty.MACHINETYPE.name + " TEXT;")
        }

        if (newVersion >= 5 && oldVersion <= 4) {
            db.execSQL("ALTER TABLE " + MACHINE_TABLE_NAME + " ADD COLUMN " + MachineProperty.HDC.name + " TEXT;")
            db.execSQL("ALTER TABLE " + MACHINE_TABLE_NAME + " ADD COLUMN " + MachineProperty.HDD.name + " TEXT;")
        }

        if (newVersion >= 6 && oldVersion <= 5) {
            db.execSQL("ALTER TABLE " + MACHINE_TABLE_NAME + " ADD COLUMN " + MachineProperty.APPEND.name + " TEXT;")
        }

        if (newVersion >= 7 && oldVersion <= 6) {
            db.execSQL("ALTER TABLE " + MACHINE_TABLE_NAME + " ADD COLUMN " + MachineProperty.DISABLE_FD_BOOT_CHK.name + " INTEGER;")
        }

        if (newVersion >= 8 && oldVersion <= 7) {
            db.execSQL("ALTER TABLE " + MACHINE_TABLE_NAME + " ADD COLUMN " + MachineProperty.ARCH.name + " TEXT;")
        }

        if (newVersion >= 9 && oldVersion <= 8) {
            db.execSQL("ALTER TABLE " + MACHINE_TABLE_NAME + " ADD COLUMN " + MachineProperty.SD.name + " TEXT;")
        }

        if (newVersion >= 10 && oldVersion <= 9) {
            db.execSQL("ALTER TABLE " + MACHINE_TABLE_NAME + " ADD COLUMN " + MachineProperty.PAUSED.name + " INTEGER;")
        }

        if (newVersion >= 11 && oldVersion <= 10) {
            db.execSQL("ALTER TABLE " + MACHINE_TABLE_NAME + " ADD COLUMN " + MachineProperty.SHARED_FOLDER.name + " TEXT;")
            db.execSQL("ALTER TABLE " + MACHINE_TABLE_NAME + " ADD COLUMN " + MachineProperty.SHARED_FOLDER_MODE.name + " INTEGER;")
        }

        if (newVersion >= 12 && oldVersion <= 11) {
            db.execSQL("ALTER TABLE " + MACHINE_TABLE_NAME + " ADD COLUMN " + MachineProperty.EXTRA_PARAMS.name + " TEXT;")
        }

        if (newVersion >= 13 && oldVersion <= 12) {
            db.execSQL("ALTER TABLE " + MACHINE_TABLE_NAME + " ADD COLUMN " + MachineProperty.HOSTFWD.name + " TEXT;")
            db.execSQL("ALTER TABLE " + MACHINE_TABLE_NAME + " ADD COLUMN " + MachineProperty.GUESTFWD.name + " TEXT;")
        }

        if (newVersion >= 14 && oldVersion <= 13) {
            db.execSQL("ALTER TABLE " + MACHINE_TABLE_NAME + " ADD COLUMN " + MachineProperty.UI.name + " TEXT;")
        }

        if (newVersion >= 15 && oldVersion <= 14) {
            db.execSQL("ALTER TABLE " + MACHINE_TABLE_NAME + " ADD COLUMN " + MachineProperty.DISABLE_TSC.name + " INTEGER;")
            db.execSQL("ALTER TABLE " + MACHINE_TABLE_NAME + " ADD COLUMN " + MachineProperty.MOUSE.name + " TEXT;")
            db.execSQL("ALTER TABLE " + MACHINE_TABLE_NAME + " ADD COLUMN " + MachineProperty.KEYBOARD.name + " TEXT;")
            db.execSQL("ALTER TABLE " + MACHINE_TABLE_NAME + " ADD COLUMN " + MachineProperty.ENABLE_MTTCG.name + " INTEGER;")
            db.execSQL("ALTER TABLE " + MACHINE_TABLE_NAME + " ADD COLUMN " + MachineProperty.ENABLE_KVM.name + " INTEGER;")
        }

        if (newVersion >= 16 && oldVersion <= 15) {
            db.execSQL("ALTER TABLE " + MACHINE_TABLE_NAME + " ADD COLUMN " + MachineProperty.HDA_INTERFACE.name + " TEXT;")
            db.execSQL("ALTER TABLE " + MACHINE_TABLE_NAME + " ADD COLUMN " + MachineProperty.HDB_INTERFACE.name + " TEXT;")
            db.execSQL("ALTER TABLE " + MACHINE_TABLE_NAME + " ADD COLUMN " + MachineProperty.HDC_INTERFACE.name + " TEXT;")
            db.execSQL("ALTER TABLE " + MACHINE_TABLE_NAME + " ADD COLUMN " + MachineProperty.HDD_INTERFACE.name + " TEXT;")
            db.execSQL("ALTER TABLE " + MACHINE_TABLE_NAME + " ADD COLUMN " + MachineProperty.CDROM_INTERFACE.name + " TEXT;")
        }

        if (newVersion >= 17 && oldVersion <= 16) {
            // Accelerator / timers / TCG cache replace the old boolean columns.
            db.execSQL("ALTER TABLE " + MACHINE_TABLE_NAME + " ADD COLUMN " + MachineProperty.ACCEL.name + " TEXT;")
            db.execSQL("ALTER TABLE " + MACHINE_TABLE_NAME + " ADD COLUMN " + MachineProperty.THREAD.name + " TEXT;")
            db.execSQL("ALTER TABLE " + MACHINE_TABLE_NAME + " ADD COLUMN " + MachineProperty.DISABLE.name + " TEXT;")
            db.execSQL("ALTER TABLE " + MACHINE_TABLE_NAME + " ADD COLUMN " + MachineProperty.TB_CACHE.name + " INTEGER;")
            db.execSQL("UPDATE " + MACHINE_TABLE_NAME + " SET " + MachineProperty.ACCEL.name +
                    " = CASE WHEN " + MachineProperty.ENABLE_KVM.name + "=1 THEN 'kvm' ELSE 'tcg' END;")
            db.execSQL("UPDATE " + MACHINE_TABLE_NAME + " SET " + MachineProperty.THREAD.name +
                    " = CASE WHEN " + MachineProperty.ENABLE_MTTCG.name + "=1 THEN 'multi' ELSE 'single' END;")
            db.execSQL("UPDATE " + MACHINE_TABLE_NAME + " SET " + MachineProperty.DISABLE.name +
                    " = CASE WHEN " + MachineProperty.DISABLE_ACPI.name + "=1 AND " + MachineProperty.DISABLE_HPET.name + "=1 THEN 'acpi_hpet'" +
                    " WHEN " + MachineProperty.DISABLE_ACPI.name + "=1 THEN 'acpi'" +
                    " WHEN " + MachineProperty.DISABLE_HPET.name + "=1 THEN 'hpet' ELSE 'none' END;")
            db.execSQL("UPDATE " + MACHINE_TABLE_NAME + " SET " + MachineProperty.TB_CACHE.name + " = 512;")
        }

        if (newVersion >= 18 && oldVersion <= 17) {
            // Per-machine firmware selection; old machines keep the legacy SeaBIOS default.
            db.execSQL("ALTER TABLE " + MACHINE_TABLE_NAME + " ADD COLUMN " + MachineProperty.FIRMWARE.name + " TEXT;")
            db.execSQL("UPDATE " + MACHINE_TABLE_NAME + " SET " + MachineProperty.FIRMWARE.name +
                    " = 'SeaBIOS' WHERE " + MachineProperty.FIRMWARE.name + " IS NULL;")
        }
    }

    @SuppressLint("SimpleDateFormat")
    override fun insertMachine(machine: Machine?): Int {
        if (machine == null) {
            return -1
        }
        var seqnum = -1
        val database = writableDatabase

        Log.d(TAG, "inserting machine: " + machine.name)
        val stateValues = ContentValues()
        stateValues.put(MachineProperty.MACHINE_NAME.name, machine.name) // Legacy
        stateValues.put(MachineProperty.CPU.name, machine.cpu)
        stateValues.put(MachineProperty.CPUNUM.name, machine.cpuNum)
        stateValues.put(MachineProperty.MEMORY.name, machine.memory)
        stateValues.put(MachineProperty.HDA.name, machine.hdaImagePath)
        stateValues.put(MachineProperty.HDA_INTERFACE.name, machine.hdaInterface)
        stateValues.put(MachineProperty.HDB.name, machine.hdbImagePath)
        stateValues.put(MachineProperty.HDB_INTERFACE.name, machine.hdbInterface)
        stateValues.put(MachineProperty.HDC.name, machine.hdcImagePath)
        stateValues.put(MachineProperty.HDC_INTERFACE.name, machine.hdcInterface)
        stateValues.put(MachineProperty.HDD.name, machine.hddImagePath)
        stateValues.put(MachineProperty.HDD_INTERFACE.name, machine.hddInterface)
        stateValues.put(MachineProperty.CDROM.name, machine.cdImagePath)
        stateValues.put(MachineProperty.CDROM_INTERFACE.name, machine.getCDInterface())
        stateValues.put(MachineProperty.FDA.name, machine.fdaImagePath)
        stateValues.put(MachineProperty.FDB.name, machine.fdbImagePath)
        stateValues.put(MachineProperty.SHARED_FOLDER.name, machine.sharedFolderPath)
        stateValues.put(MachineProperty.SHARED_FOLDER_MODE.name, machine.shared_folder_mode)
        stateValues.put(MachineProperty.BOOT_CONFIG.name, machine.bootDevice)
        stateValues.put(MachineProperty.FIRMWARE.name, machine.firmware ?: "SeaBIOS")
        stateValues.put(MachineProperty.NETCONFIG.name, machine.network)
        stateValues.put(MachineProperty.NICCONFIG.name, machine.networkCard)
        stateValues.put(MachineProperty.VGA.name, machine.vga)
        stateValues.put(MachineProperty.ACCEL.name, machine.accel)
        stateValues.put(MachineProperty.THREAD.name, machine.thread)
        stateValues.put(MachineProperty.TB_CACHE.name, machine.tbCache)
        stateValues.put(MachineProperty.DISABLE_FD_BOOT_CHK.name, machine.disableFdBootChk)
        stateValues.put(MachineProperty.SOUNDCARD.name, machine.soundCard)
        stateValues.put(MachineProperty.KERNEL.name, machine.kernel)
        stateValues.put(MachineProperty.INITRD.name, machine.initRd)
        stateValues.put(MachineProperty.APPEND.name, machine.append)
        stateValues.put(MachineProperty.MACHINETYPE.name, machine.machineType)
        stateValues.put(MachineProperty.ARCH.name, machine.arch)
        stateValues.put(MachineProperty.EXTRA_PARAMS.name, machine.extraParams)
        stateValues.put(MachineProperty.HOSTFWD.name, machine.hostFwd)
        stateValues.put(MachineProperty.GUESTFWD.name, machine.guestFwd)
        // UI column is kept for database compatibility; new machines store "Native".
        stateValues.put(MachineProperty.UI.name, "Native")
        stateValues.put(MachineProperty.MOUSE.name, machine.mouse)
        stateValues.put(MachineProperty.KEYBOARD.name, machine.keyboard)

        val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss")

        val date = Date()
        stateValues.put(MachineProperty.LAST_UPDATED.name, dateFormat.format(date))
        stateValues.put(MachineProperty.STATUS.name, Config.STATUS_CREATED)

        try {
            seqnum = database.insertOrThrow(MACHINE_TABLE_NAME, null, stateValues).toInt()
        } catch (e: Exception) {
            Log.w(TAG, "Error while Insert machine: " + e.message)
            e.printStackTrace()
        }
        return seqnum
    }

    override fun updateMachineFieldAsync(
        machine: Machine?,
        property: MachineProperty?,
        value: String?
    ) {
        if (machine == null || property == null) {
            return
        }
        val t = Thread {
            updateMachineField(machine, property, value)
        }
        t.start()
    }

    fun updateMachineField(machine: Machine?, property: MachineProperty?, value: String?) {
        if (machine == null || property == null) {
            return
        }
        val stateValues = ContentValues()
        stateValues.put(property.name, value)
        try {
            db.beginTransaction()
            db.update(
                MACHINE_TABLE_NAME,
                stateValues,
                MachineProperty.MACHINE_NAME.name + "=\"" + machine.name + "\" ",
                null
            )
            db.setTransactionSuccessful()
        } catch (e: Exception) {
            Log.w(TAG, "Error while Updating value: " + e.message)
            if (Config.debug) {
                e.printStackTrace()
            }
        } finally {
            db.endTransaction()
        }
    }

    override fun getMachine(machine: String?): Machine? {
        val qry = "select " +
                MachineProperty.MACHINE_NAME + " , " + MachineProperty.CPU + " , " +
                MachineProperty.MEMORY + " , " + MachineProperty.CDROM + " , " +
                MachineProperty.FDA + " , " + MachineProperty.FDB + " , " +
                MachineProperty.HDA + " , " + MachineProperty.HDB + " , " +
                MachineProperty.HDC + " , " + MachineProperty.HDD + " , " +
                MachineProperty.NETCONFIG + " , " + MachineProperty.NICCONFIG + " , " +
                MachineProperty.VGA + " , " + MachineProperty.SOUNDCARD + " , " +
                MachineProperty.HDCONFIG + " , " + MachineProperty.DISABLE_ACPI + " , " +
                MachineProperty.DISABLE_HPET + " , " +
                MachineProperty.ENABLE_USBMOUSE + " , " + MachineProperty.SNAPSHOT_NAME + " , " +
                MachineProperty.BOOT_CONFIG + " , " + MachineProperty.KERNEL +
                " , " + MachineProperty.INITRD + " , " + MachineProperty.APPEND + " , " +
                MachineProperty.CPUNUM + " , " + MachineProperty.MACHINETYPE + " , " +
                MachineProperty.DISABLE_FD_BOOT_CHK + " , " + MachineProperty.ARCH + " , " +
                MachineProperty.PAUSED + " , " + MachineProperty.SD + " , " +
                MachineProperty.SHARED_FOLDER + " , " + MachineProperty.SHARED_FOLDER_MODE + " , " +
                MachineProperty.EXTRA_PARAMS + " , " +
                MachineProperty.HOSTFWD + " , " + MachineProperty.GUESTFWD + " , " +
                MachineProperty.UI + ", " + MachineProperty.DISABLE_TSC + ", " +
                MachineProperty.MOUSE + ", " + MachineProperty.KEYBOARD + ", " +
                MachineProperty.ENABLE_MTTCG + ", " + MachineProperty.ENABLE_KVM + ", " +
                MachineProperty.HDA_INTERFACE + ", " + MachineProperty.HDB_INTERFACE + ", " +
                MachineProperty.HDC_INTERFACE + ", " + MachineProperty.HDD_INTERFACE + ", " +
                MachineProperty.CDROM_INTERFACE + ", " +
                MachineProperty.ACCEL + ", " + MachineProperty.THREAD + ", " +
                MachineProperty.DISABLE + ", " + MachineProperty.TB_CACHE + ", " +
                MachineProperty.FIRMWARE + " " +
                " from " + MACHINE_TABLE_NAME +
                " where " + MachineProperty.STATUS + " in ( " + Config.STATUS_CREATED + " , " +
                Config.STATUS_PAUSED + " " +
                " ) " + " and " + MachineProperty.MACHINE_NAME + "=\"" + machine + "\"" + ";"

        var myMachine: Machine? = null

        val cur = db.rawQuery(qry, null)

        cur.moveToFirst()
        if (!cur.isAfterLast) {
            val machinename = cur.getString(0)
            val machineObj = Machine(machinename, false)

            machineObj.cpu = cur.getString(1)
            machineObj.memory = cur.getInt(2)
            machineObj.cdImagePath = cur.getString(3)
            if (machineObj.cdImagePath != null) {
                machineObj.isEnableCDROM = true
            }

            machineObj.fdaImagePath = cur.getString(4)
            if (machineObj.fdaImagePath != null) {
                machineObj.isEnableFDA = true
            }
            machineObj.fdbImagePath = cur.getString(5)
            if (machineObj.fdbImagePath != null) {
                machineObj.isEnableFDB = true
            }

            machineObj.hdaImagePath = cur.getString(6)
            machineObj.hdbImagePath = cur.getString(7)
            machineObj.hdcImagePath = cur.getString(8)
            machineObj.hddImagePath = cur.getString(9)

            machineObj.network = cur.getString(10)
            machineObj.networkCard = cur.getString(11)
            machineObj.vga = cur.getString(12)
            machineObj.soundCard = cur.getString(13)
            machineObj.bootDevice = cur.getString(19)
            machineObj.kernel = cur.getString(20)
            machineObj.initRd = cur.getString(21)
            machineObj.append = cur.getString(22)
            machineObj.cpuNum = cur.getInt(23)
            machineObj.machineType = cur.getString(24)
            machineObj.disableFdBootChk = cur.getInt(25)
            machineObj.arch = cur.getString(26)
            machineObj.paused = cur.getInt(27)

            machineObj.sdImagePath = cur.getString(28)
            if (machineObj.sdImagePath != null) {
                machineObj.isEnableSD = true
            }

            machineObj.sharedFolderPath = cur.getString(29)
            machineObj.shared_folder_mode = 1 // hard drives are always Read/Write
            machineObj.extraParams = cur.getString(31)
            machineObj.hostFwd = cur.getString(32)
            machineObj.guestFwd = cur.getString(33)
            machineObj.mouse = cur.getString(36)
            machineObj.keyboard = cur.getString(37)
            machineObj.hdaInterface = cur.getString(40)
            machineObj.hdbInterface = cur.getString(41)
            machineObj.hdcInterface = cur.getString(42)
            machineObj.hddInterface = cur.getString(43)
            machineObj.cdInterface = cur.getString(44)
            machineObj.accel = cur.getString(45) ?: "tcg"
            machineObj.thread = cur.getString(46) ?: "single"
            machineObj.tbCache = cur.getInt(48).let { if (it <= 0) 512 else it }
            machineObj.firmware = cur.getString(49) ?: "SeaBIOS"

            myMachine = machineObj
        }
        cur.close()

        return myMachine
    }

    override fun getMachineNames(): ArrayList<String> {
        val qry = "select " + MachineProperty.MACHINE_NAME + " " + " from " + MACHINE_TABLE_NAME +
                " where " + MachineProperty.STATUS + " in ( " + Config.STATUS_CREATED + " , " +
                Config.STATUS_PAUSED + " " + " ) order by 1; "

        val arrStr = ArrayList<String>()
        val cur = db.rawQuery(qry, null)
        cur.moveToFirst()
        while (!cur.isAfterLast) {
            val machinename = cur.getString(0)
            cur.moveToNext()
            arrStr.add(machinename ?: "")
        }
        cur.close()

        return arrStr
    }

    override fun deleteMachine(machine: Machine?): Boolean {
        if (machine == null) {
            return false
        }
        var rowsAffected = 0
        try {
            rowsAffected = db.delete(
                MACHINE_TABLE_NAME,
                MachineProperty.MACHINE_NAME.name + "=\"" + machine.name + "\"",
                null
            )
        } catch (e: Exception) {
            Log.w(TAG, "Error while deleting VM: " + e.message)
            if (Config.debug) {
                e.printStackTrace()
            }
        }
        return rowsAffected > 0
    }

    fun renameMachine(oldName: String, newName: String): Boolean {
        if (oldName == newName) {
            return true
        }
        if (getMachine(newName) != null) {
            return false
        }
        var rows = 0
        try {
            val values = ContentValues()
            values.put(MachineProperty.MACHINE_NAME.name, newName)
            rows = db.update(
                MACHINE_TABLE_NAME,
                values,
                MachineProperty.MACHINE_NAME.name + "=?",
                arrayOf(oldName)
            )
            if (rows > 0) {
                val oldDir = File(LimboApplication.getMachineDir() + oldName)
                val newDir = File(LimboApplication.getMachineDir() + newName)
                if (oldDir.exists() && !newDir.exists()) {
                    oldDir.renameTo(newDir)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error while renaming VM: " + e.message)
            if (Config.debug) {
                e.printStackTrace()
            }
        }
        return rows > 0
    }

    fun exportMachines(): String {
        val qry = "select " +
                MachineProperty.MACHINE_NAME + " , " + MachineProperty.CPU + " , " +
                MachineProperty.MEMORY + " , " + MachineProperty.CDROM + " , " +
                MachineProperty.FDA + " , " + MachineProperty.FDB + " , " +
                MachineProperty.HDA + " , " + MachineProperty.HDB + " , " +
                MachineProperty.HDC + " , " + MachineProperty.HDD + " , " +
                MachineProperty.NETCONFIG + " , " + MachineProperty.NICCONFIG + " , " +
                MachineProperty.VGA + " , " + MachineProperty.SOUNDCARD + " , " +
                MachineProperty.HDCONFIG + " , " + MachineProperty.DISABLE_ACPI + " , " +
                MachineProperty.DISABLE_HPET + " , " +
                MachineProperty.ENABLE_USBMOUSE + " , " + MachineProperty.SNAPSHOT_NAME + " , " +
                MachineProperty.BOOT_CONFIG + " , " + MachineProperty.KERNEL +
                " , " + MachineProperty.INITRD + " , " + MachineProperty.APPEND + " , " +
                MachineProperty.CPUNUM + " , " + MachineProperty.MACHINETYPE + " , " +
                MachineProperty.DISABLE_FD_BOOT_CHK + " , " + MachineProperty.ARCH + " , " +
                MachineProperty.PAUSED + " , " + MachineProperty.SD + " , " +
                MachineProperty.SHARED_FOLDER + " , " + MachineProperty.SHARED_FOLDER_MODE + " , " +
                MachineProperty.EXTRA_PARAMS + " , " +
                MachineProperty.HOSTFWD + " , " + MachineProperty.GUESTFWD + " , " +
                MachineProperty.UI + ", " + MachineProperty.DISABLE_TSC + ", " +
                MachineProperty.MOUSE + ", " + MachineProperty.KEYBOARD + ", " +
                MachineProperty.ENABLE_MTTCG + ", " + MachineProperty.ENABLE_KVM + ", " +
                MachineProperty.HDA_INTERFACE + ", " + MachineProperty.HDB_INTERFACE + ", " +
                MachineProperty.HDC_INTERFACE + ", " + MachineProperty.HDD_INTERFACE + ", " +
                MachineProperty.CDROM_INTERFACE + ", " +
                MachineProperty.ACCEL + ", " + MachineProperty.THREAD + ", " +
                MachineProperty.DISABLE + ", " + MachineProperty.TB_CACHE + ", " +
                MachineProperty.FIRMWARE + " " +
                // Table
                " from " + MACHINE_TABLE_NAME + " order by 1; "

        val arrStr = StringBuilder()
        val cur: Cursor = db.rawQuery(qry, null)

        cur.moveToFirst()
        val headerline = StringBuilder()
        for (i in 0 until cur.columnCount) {
            headerline.append("\"").append(cur.getColumnName(i)).append("\"")
            if (i < cur.columnCount - 1) {
                headerline.append(",")
            }
        }
        arrStr.append(headerline).append("\n")
        while (!cur.isAfterLast) {
            val line = StringBuilder()
            for (i in 0 until cur.columnCount) {
                line.append("\"").append(cur.getString(i)).append("\"")
                if (i < cur.columnCount - 1) {
                    line.append(",")
                }
            }
            arrStr.append(line).append("\n")
            cur.moveToNext()
        }
        cur.close()

        return arrStr.toString()
    }

    override fun update(observable: Observable?, o: Any?) {
        val params = o as Array<*>
        val property = params[0] as MachineProperty
        val value = params[1]
        when (property) {
            MachineProperty.OTHER -> return
            else -> {}
        }
        if (value is Int) {
            updateMachineField(observable as Machine, property, value.toString())
        } else {
            updateMachineField(observable as Machine, property, value as? String)
        }
    }
}
