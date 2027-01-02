/*
 * Copyright (C) Max Kastanas 2012
 * SPDX-License-Identifier: GPL-2.0-or-later
 */
package com.linnext.idea.kt.machine

enum class MachineProperty {
    MACHINE_NAME, SNAPSHOT_NAME,
    STATUS, PAUSED, LAST_UPDATED,
    UI, // legacy DB column (UI toolkit name)
    MOUSE, ENABLE_USBMOUSE, KEYBOARD,
    ARCH, MACHINETYPE, CPU, CPUNUM, MEMORY,
    ACCEL, THREAD,
    DISABLE, // legacy DB column only, the feature was removed
    TB_CACHE,
    // Legacy columns kept so old DB migrations still compile/run; unused by the app.
    ENABLE_MTTCG, ENABLE_KVM, DISABLE_ACPI, DISABLE_HPET, DISABLE_TSC,
    DISABLE_FD_BOOT_CHK,
    HDA, HDB, HDC, HDD, SHARED_FOLDER, SHARED_FOLDER_MODE, HDCONFIG,
    CDROM, FDA, FDB, SD,
    MEDIA_INTERFACE, HDA_INTERFACE, HDB_INTERFACE, HDC_INTERFACE, HDD_INTERFACE, CDROM_INTERFACE,
    BOOT_CONFIG, KERNEL, INITRD, APPEND,
    VGA, SOUNDCARD, NETCONFIG, HOSTFWD, GUESTFWD, NICCONFIG,
    NON_REMOVABLE_DRIVE, REMOVABLE_DRIVE, DRIVE_ENABLED,
    EXTRA_PARAMS, OTHER,
    // Per-machine firmware: "SeaBIOS" (default) or "UEFI" (OVMF + CSMWrap legacy).
    FIRMWARE
}
