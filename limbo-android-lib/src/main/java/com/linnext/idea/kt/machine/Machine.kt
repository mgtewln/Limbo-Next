/*
 * Copyright (C) Max Kastanas 2012
 * SPDX-License-Identifier: GPL-2.0-or-later
 */
package com.linnext.idea.kt.machine

import com.linnext.idea.kt.main.Config
import com.linnext.idea.kt.main.LimboApplication
import java.util.Observable

/**
 * Class holds the machine properties. This class can notify any Observer for changes.
 */
class Machine(
    var name: String?,
    loadDefaults: Boolean
) : Observable() {

    var keyboard: String? = Config.defaultKeyboardLayout
        set(value) {
            if (field == null || field != value) {
                field = value
                setChanged()
                notifyChanged(MachineProperty.MOUSE, mouse)
            }
        }

    var mouse: String? = "ps2"
        set(value) {
            if (keyboard == null || field !== value) {
                field = value
                setChanged()
                notifyChanged(MachineProperty.MOUSE, value)
            }
        }

    var arch: String? = null
        set(value) {
            if (field == null || field != value) {
                field = value
                setChanged()
                notifyChanged(MachineProperty.ARCH, value)
            }
        }

    var machineType: String? = null
        set(value) {
            if (field == null || field != value) {
                field = value
                setChanged()
                notifyChanged(MachineProperty.MACHINETYPE, value)
            }
        }

    var cpu: String? = "Default"
        set(value) {
            if (field != value) {
                field = value
                setChanged()
                notifyChanged(MachineProperty.CPU, value)
            }
        }

    var cpuNum: Int = 1
        set(value) {
            if (field != value) {
                field = value
                setChanged()
                notifyChanged(MachineProperty.CPUNUM, value)
            }
        }

    var memory: Int = 128
        set(value) {
            if (field != value) {
                field = value
                setChanged()
                notifyChanged(MachineProperty.MEMORY, value)
            }
        }

    // Accelerator: "none" (no -accel at all), "tcg" or "kvm".
    var accel: String = "tcg"
        set(value) {
            if (field != value) {
                field = value
                setChanged()
                notifyChanged(MachineProperty.ACCEL, value)
            }
        }

    // TCG threading: "single" or "multi" (only used when accel == "tcg").
    var thread: String = "single"
        set(value) {
            if (field != value) {
                field = value
                setChanged()
                notifyChanged(MachineProperty.THREAD, value)
            }
        }

    // TCG translation block cache size in MB (512..6144).
    var tbCache: Int = 512
        set(value) {
            if (field != value) {
                field = value
                setChanged()
                notifyChanged(MachineProperty.TB_CACHE, value)
            }
        }

    var disableFdBootChk: Int = 0
        set(value) {
            if (field != value) {
                field = value
                setChanged()
                notifyChanged(MachineProperty.DISABLE_FD_BOOT_CHK, value)
            }
        }

    // Storage
    var hdaImagePath: String? = null
        set(value) {
            if (field == null || field != value) {
                field = value
                setChanged()
                notifyChanged(MachineProperty.HDA, value)
            }
        }

    var hdbImagePath: String? = null
        set(value) {
            if (field == null || field != value) {
                field = value
                setChanged()
                notifyChanged(MachineProperty.HDB, value)
            }
        }

    var hdcImagePath: String? = null
        set(value) {
            if (field == null || field != value) {
                field = value
                setChanged()
                notifyChanged(MachineProperty.HDC, value)
            }
        }

    var hddImagePath: String? = null
        set(value) {
            if (field == null || field != value) {
                field = value
                setChanged()
                notifyChanged(MachineProperty.HDD, value)
            }
        }

    // HDD interface
    var hdaInterface: String? = "ide"
        set(value) {
            if (field == null || field != value) {
                field = value
                setChanged()
                notifyChanged(MachineProperty.HDA_INTERFACE, value)
            }
        }

    var hdbInterface: String? = "ide"
        set(value) {
            if (field == null || field != value) {
                field = value
                setChanged()
                notifyChanged(MachineProperty.HDB_INTERFACE, value)
            }
        }

    var hdcInterface: String? = "ide"
        set(value) {
            if (field == null || field != value) {
                field = value
                setChanged()
                notifyChanged(MachineProperty.HDC_INTERFACE, value)
            }
        }

    var hddInterface: String? = "ide"
        set(value) {
            if (field == null || field != value) {
                field = value
                setChanged()
                notifyChanged(MachineProperty.HDD_INTERFACE, value)
            }
        }

    var sharedFolderPath: String? = null
        set(value) {
            if (field == null || field != value) {
                field = value
                setChanged()
                notifyChanged(MachineProperty.SHARED_FOLDER, value)
            }
        }

    // Removable devices
    var isEnableCDROM: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                setChanged()
                notifyChanged(MachineProperty.OTHER, value)
            }
        }

    var isEnableFDA: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                setChanged()
                notifyChanged(MachineProperty.OTHER, value)
            }
        }

    var isEnableFDB: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                setChanged()
                notifyChanged(MachineProperty.OTHER, value)
            }
        }

    var isEnableSD: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                setChanged()
                notifyChanged(MachineProperty.OTHER, value)
            }
        }

    var cdImagePath: String? = null
        set(value) {
            if (field == null || field != value) {
                field = value
                setChanged()
                notifyChanged(MachineProperty.CDROM, value)
            }
        }

    var fdaImagePath: String? = null
        set(value) {
            if (field == null || field != value) {
                field = value
                setChanged()
                notifyChanged(MachineProperty.FDA, value)
            }
        }

    var fdbImagePath: String? = null
        set(value) {
            if (field == null || field != value) {
                field = value
                setChanged()
                notifyChanged(MachineProperty.FDB, value)
            }
        }

    var sdImagePath: String? = null
        set(value) {
            if (field == null || field != value) {
                field = value
                setChanged()
                notifyChanged(MachineProperty.SD, value)
            }
        }

    var cdInterface: String? = "ide"
        set(value) {
            if (field == null || field != value) {
                field = value
                setChanged()
                notifyChanged(MachineProperty.CDROM_INTERFACE, value)
            }
        }

    // Default Settings
    var bootDevice: String? = "Default"
        set(value) {
            if (field == null || field != value) {
                field = value
                setChanged()
                notifyChanged(MachineProperty.BOOT_CONFIG, value)
            }
        }

    // Firmware: "SeaBIOS" (default) or "UEFI" (OVMF + CSMWrap legacy boot).
    var firmware: String? = "SeaBIOS"
        set(value) {
            if (field == null || field != value) {
                field = value
                setChanged()
                notifyChanged(MachineProperty.FIRMWARE, value)
            }
        }

    var kernel: String? = null
        set(value) {
            if (field == null || field != value) {
                field = value
                setChanged()
                notifyChanged(MachineProperty.KERNEL, value)
            }
        }

    var initRd: String? = null
        set(value) {
            if (field == null || field != value) {
                field = value
                setChanged()
                notifyChanged(MachineProperty.INITRD, value)
            }
        }

    var append: String? = null
        set(value) {
            if (field == null || field != value) {
                field = value
                setChanged()
                notifyChanged(MachineProperty.APPEND, value)
            }
        }

    // net
    var network: String? = null
        set(value) {
            if (field == null || field != value) {
                field = value
                setChanged()
                notifyChanged(MachineProperty.NETCONFIG, value)
            }
        }

    var networkCard: String? = "ne2k_pci"
        set(value) {
            if (field == null || field != value) {
                field = value
                setChanged()
                notifyChanged(MachineProperty.NICCONFIG, value)
            }
        }

    var guestFwd: String? = null
        set(value) {
            if (field == null || field != value) {
                field = value
                setChanged()
                notifyChanged(MachineProperty.GUESTFWD, value)
            }
        }

    var hostFwd: String? = null
        set(value) {
            if (field == null || field != value) {
                field = value
                setChanged()
                notifyChanged(MachineProperty.HOSTFWD, value)
            }
        }

    // display
    var vga: String? = "std"
        set(value) {
            if (field == null || field != value) {
                field = value
                setChanged()
                notifyChanged(MachineProperty.VGA, value)
            }
        }

    // sound
    var soundCard: String? = null
        set(value) {
            if (field == null || field != value) {
                field = value
                setChanged()
                notifyChanged(MachineProperty.SOUNDCARD, value)
            }
        }

    // extra qemu params
    var extraParams: String? = null
        set(value) {
            if (field == null || field != value) {
                field = value
                setChanged()
                notifyChanged(MachineProperty.EXTRA_PARAMS, value)
            }
        }

    var paused: Int = 0
        set(value) {
            if (field != value) {
                field = value
                setChanged()
                notifyChanged(MachineProperty.PAUSED, value)
            }
        }

    var shared_folder_mode: Int = 0
        set(value) {
            if (field != value) {
                field = value
                setChanged()
                notifyChanged(MachineProperty.SHARED_FOLDER_MODE, value)
            }
        }

    init {
        if (loadDefaults) {
            setDefaults()
        }
    }

    fun hasRemovableDevices(): Boolean {
        return isEnableCDROM || isEnableFDA || isEnableFDB || isEnableSD
    }

    fun setDefaults() {
        if (LimboApplication.arch == Config.Arch.aarch64) {
            arch = "aarch64"
            cpu = "cortex-a72"
            machineType = "virt"
            memory = 1024
            hdaInterface = "virtio-blk"
            hdbInterface = "virtio-blk"
            hdcInterface = "virtio-blk"
            hddInterface = "virtio-blk"
            cdInterface = "virtio-blk"
            vga = "virtio-gpu-pci"
            mouse = "usb-tablet"
            networkCard = "virtio-net-pci"
            soundCard = "None"
            firmware = "UEFI"
        } else {
            arch = "x86"
            cpu = "n270"
            machineType = "pc"
            networkCard = "Default"
        }
        accel = "tcg"
        thread = "single"
        tbCache = 512
    }

    // Legacy spelling used by MachineOpenHelper
    fun getCDInterface(): String? {
        return cdInterface
    }

    private fun notifyChanged(property: MachineProperty, value: Any?) {
        notifyObservers(arrayOf<Any?>(property, value))
    }

    enum class FileType {
        CDROM, FDA, FDB, SD,
        HDA, HDB, HDC, HDD, SHARED_DIR,
        KERNEL, INITRD,
        EXPORT_DIR, IMAGE_DIR, LOG_DIR, IMPORT_FILE, IMPORT_BIOS_FILE
    }
}
