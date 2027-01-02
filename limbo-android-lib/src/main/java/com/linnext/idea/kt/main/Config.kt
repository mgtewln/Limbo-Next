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
package com.linnext.idea.kt.main

/**
 * Configuration
 */
object Config {

    // Constants
    const val MOUSE_BUTTON_LEFT = 1
    const val MOUSE_BUTTON_MIDDLE = 2
    const val MOUSE_BUTTON_RIGHT = 3
    const val SETTINGS_RETURN_CODE = 1000
    const val FILEMAN_RETURN_CODE = 1002

    const val DISPLAY_REQUEST_CODE = 1007
    const val DISPLAY_QUIT_RESULT_CODE = 1009

    const val OPEN_IMAGE_FILE_REQUEST_CODE = 2001
    const val OPEN_IMAGE_FILE_ASF_REQUEST_CODE = 2002

    const val OPEN_IMAGE_DIR_REQUEST_CODE = 2003
    const val OPEN_IMAGE_DIR_ASF_REQUEST_CODE = 2004

    const val OPEN_SHARED_DIR_REQUEST_CODE = 2005
    const val OPEN_SHARED_DIR_ASF_REQUEST_CODE = 2006

    const val OPEN_EXPORT_DIR_REQUEST_CODE = 2007
    const val OPEN_EXPORT_DIR_ASF_REQUEST_CODE = 2008

    const val OPEN_IMPORT_FILE_REQUEST_CODE = 2009
    const val OPEN_IMPORT_FILE_ASF_REQUEST_CODE = 2010

    const val OPEN_LOG_FILE_DIR_REQUEST_CODE = 2011
    const val OPEN_LOG_FILE_DIR_ASF_REQUEST_CODE = 2012
    // System "create document" picker: more reliable than a tree URI on some
    // vendor file managers (it also handles the overwrite confirmation).
    const val SAVE_LOG_DOC_REQUEST_CODE = 2013

    const val OPEN_IMPORT_BIOS_FILE_REQUEST_CODE = 2013
    const val OPEN_IMPORT_BIOS_FILE_ASF_REQUEST_CODE = 2014

    const val STATUS_NULL = -1
    const val STATUS_CREATED = 1000
    const val STATUS_PAUSED = 1001
    const val ACTION_START = "com.linnext.idea.kt.action.STARTVM"

    // GUI Options
    const val MAX_CPU_NUM = 8

    // delay
    @JvmField
    var keyDelay = 100

    @JvmField
    var mouseButtonDelay = 100

    // App config
    const val APP_NAME = "Limbo Next"

    const val defaultDNSServer = "8.8.8.8"
    const val enableKeyboardLayoutOption = true
    const val enableMouseOption = true

    // Debug
    const val debug = false
    const val debugQmp = false
    const val debugStrictMode = false

    const val EXIT_SUCCESS = 1
    const val EXIT_UNKNOWN = 2

    @JvmField
    var enableSound = true

    // stack size for the VM thread
    @JvmField
    var stackSize: Long = 10L * 1024 * 1024

    //TODO: add in settings
    @JvmField
    var legacyDrives = false

    @JvmField
    var enableDefaultDevices = false

    @JvmField
    var syncFilesOnClose = true

    enum class Arch {
        x86, x86_64, aarch64
    }

    //Enable if you build with KVM support, needes android-21 platform
    @JvmField
    var enableKVM = false

    @JvmField
    var storagedir: String? = null

    //set to true if you need to debug native library loading
    @JvmField
    var loadNativeLibsEarly = false

    //XXX: QEMU 3.1.0 needs the libraries to be loaded from the main thread
    @JvmField
    var loadNativeLibsMainThread = true

    @JvmField
    var wakeLockTag = "limbo:wakelock"

    @JvmField
    var wifiLockTag = "limbo:wifilock"

    // Trackpad tuning for the native (ANativeWindow) display backend.
    @JvmField
    var mouseSensitivity = 1.0f

    @JvmField
    var mouseAcceleration = false

    @JvmField
    var viewLogInternally = true

    //XXX some archs don't support floppy or sd card
    @JvmField
    var enableEmulatedFloppy = true

    @JvmField
    var enableEmulatedSDCard = false

    @JvmField
    var destLogFilename = "limbolog.txt"

    @JvmField
    var notificationChannelID = "limbo"

    @JvmField
    var notificationChannelName = "limbo"

    @JvmField
    var showToast = false

    @JvmField
    var closeFileDescriptors = true

    //XXX: qemu vvfat is buggy so we disable
    @JvmField
    var enableSharedFolder = false

    @JvmField
    var machineFolder = "machines/"

    @JvmField
    var logFilePath: String? = null

    @JvmField
    var stateFilename = "vm.state"

    //QMP
    @JvmField
    var QMPServer = "127.0.0.1"

    @JvmField
    var QMPPort = 4444

    //Keyboard Layout
    @JvmField
    var defaultKeyboardLayout = "en-us"

    //a little nicer ui
    @JvmField
    var collapseSections = true

    @JvmField
    var enableToggleKeyboard = false

    //override this at the app level it dependes on the host arch
    @JvmField
    var enableMTTCG = true

    //enable tracing
    // make sure you have access to the dir/files below
    @JvmField
    var enableTracingLog = false

    const val traceDir = "/sdcard/limbo/tmp/trace"
    const val traceEventsFile = "/sdcard/limbo/tmp/events"
    const val traceLogFile = "/sdcard/limbo/log.txt"

    // Class that starts when user presses notification
    @JvmField
    var clientClass: Class<*>? = null

    // Activity that lists machines and is opened from the running-VM notification.
    var homeClass: Class<*>? = null

    const val EXTRA_MACHINE_NAME = "machineName"

    // Hero entrance on the config page. The list passes the on-screen rect of
    // the tapped row's icon/name; the config page starts the hero at those
    // bounds and animates it to the top while the config list slides down.
    const val EXTRA_HERO_TRANSITION = "heroTransition"
    const val EXTRA_HERO_ICON_RECT = "heroIconRect" // [x, y, width, height]
    const val EXTRA_HERO_TEXT_RECT = "heroTextRect" // [x, y, width, height]
    const val EXTRA_HERO_STATUS_RECT = "heroStatusRect" // [x, y, width, height]
}
