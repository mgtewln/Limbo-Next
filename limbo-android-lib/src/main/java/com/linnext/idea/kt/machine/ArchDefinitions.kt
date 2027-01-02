/*
 * Copyright (C) Max Kastanas 2012
 * SPDX-License-Identifier: GPL-2.0-or-later
 */
package com.linnext.idea.kt.machine

import android.content.Context
import com.linnext.emu.lib.R
import com.linnext.idea.kt.install.Installer
import java.util.ArrayList

/**
 * A simple utility class to retrieved often long architecture attribute lists
 */
object ArchDefinitions {
    private const val TAG = "ArchDefinitions"

    @JvmStatic
    fun getSoundcards(context: Context): ArrayList<String> {
        val commonSoundcards = ArrayList<String>()
        return commonSoundcards
    }

    @JvmStatic
    fun getNetworkDevices(context: Context): ArrayList<String> {
        val commonNetworkCards = ArrayList<String>()
        commonNetworkCards.addAll(Installer.getAttrs(context, R.raw.aarch64_nic_cards).toList())

        val networkCards = ArrayList<String>()
        networkCards.add("Default")
        networkCards.addAll(commonNetworkCards)
        return networkCards
    }

    @JvmStatic
    fun getVGAValues(context: Context): ArrayList<String> {
        val vgaValues = ArrayList<String>()
        vgaValues.add("virtio-gpu-pci")
        vgaValues.add("ramfb")
        vgaValues.add("nographic")
        return vgaValues
    }

    @JvmStatic
    fun getKeyboardValues(context: Context): ArrayList<String> {
        val arrList = ArrayList<String>()
        arrList.add("en-us")
        return arrList
    }

    @JvmStatic
    fun getMouseValues(context: Context): ArrayList<String> {
        val arrList = ArrayList<String>()
        arrList.add("usb-tablet")
        arrList.add("usb-mouse")
        return arrList
    }

    @JvmStatic
    fun getMachineValues(context: Context): ArrayList<String> {
        val machinesList = ArrayList<String>()
        machinesList.add("None")
        machinesList.add("New")
        return machinesList
    }

    @JvmStatic
    fun getCpuValues(context: Context): ArrayList<String> {
        val arrList = ArrayList<String>()
        arrList.add("Default")
        arrList.addAll(Installer.getAttrs(context, R.raw.aarch64_cpu).toList())
        return arrList
    }

    @JvmStatic
    fun getMachineTypeValues(context: Context): ArrayList<String> {
        val arrList = ArrayList<String>()
        arrList.add("Default")
        arrList.addAll(Installer.getAttrs(context, R.raw.aarch64_machine_types).toList())
        return arrList
    }
}
