package com.linnext.emu

import android.os.Bundle
import com.linnext.idea.kt.log.Logger
import com.linnext.idea.kt.main.Config
import com.linnext.idea.kt.main.LimboActivity
import com.linnext.idea.kt.main.LimboApplication
import com.linnext.idea.kt.main.LimboSettingsManager

class LimboEmuActivity : LimboActivity() {

    public override fun onCreate(bundle: Bundle?) {
        LimboApplication.arch = LimboSettingsManager.getGuestArch(this)
        Config.clientClass = this.javaClass
        Config.enableKVM = LimboApplication.arch != Config.Arch.aarch64
        //XXX; only for 64bit hosts, also make sure you have qemu 3.1.0 x86_64-softmmu and above compiled
        if (LimboApplication.isHost64Bit() && Config.enableMTTCG) {
            Config.enableMTTCG = true
        } else {
            Config.enableMTTCG = false
        }
        super.onCreate(bundle)
        //TODO: change location to something that the user will have access outside of limbo
        //  like internal storage
        Logger.setupLogFile("/limbo/limbo-x86-log.txt")
    }

    protected override fun loadQEMULib() {
        // One x86 binary handles both 32-bit and 64-bit x86 guests.
        if (LimboApplication.arch == Config.Arch.aarch64) {
            System.loadLibrary("qemu-system-aarch64")
        } else {
            System.loadLibrary("qemu-system-x86_64")
        }
    }
}
