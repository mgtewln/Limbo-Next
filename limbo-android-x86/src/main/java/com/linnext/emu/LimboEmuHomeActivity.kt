package com.linnext.emu

import android.content.Intent
import android.os.Bundle
import com.linnext.idea.kt.log.Logger
import com.linnext.idea.kt.main.Config
import com.linnext.idea.kt.main.HomeActivity
import com.linnext.idea.kt.main.LimboApplication
import com.linnext.idea.kt.main.LimboSettingsManager

/**
 * x86/x86_64 entry point. Sets the guest architecture and opens the machine list.
 */
class LimboEmuHomeActivity : HomeActivity() {

    public override fun onCreate(bundle: Bundle?) {
        if (!LimboSettingsManager.isWelcomeCompleted(this)) {
            super.onCreate(bundle)
            startActivity(Intent(this, LimboEmuWelcomeActivity::class.java))
            finish()
            return
        }
        LimboApplication.arch = LimboSettingsManager.getGuestArch(this)
        Config.clientClass = LimboEmuActivity::class.java
        Config.homeClass = this.javaClass
        Config.enableKVM = LimboApplication.arch != Config.Arch.aarch64
        if (LimboApplication.isHost64Bit() && Config.enableMTTCG) {
            Config.enableMTTCG = true
        } else {
            Config.enableMTTCG = false
        }
        Logger.setupLogFile("/limbo/limbo-x86-log.txt")
        super.onCreate(bundle)
    }
}
