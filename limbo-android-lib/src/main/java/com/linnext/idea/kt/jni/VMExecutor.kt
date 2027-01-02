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
package com.linnext.idea.kt.jni

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.util.Log
import android.view.Surface
import com.linnext.emu.lib.R
import com.linnext.idea.kt.files.FileUtils
import com.linnext.idea.kt.machine.MachineAction
import com.linnext.idea.kt.machine.MachineController
import com.linnext.idea.kt.machine.MachineExecutor
import com.linnext.idea.kt.machine.MachineProperty
import com.linnext.idea.kt.main.BootLog
import com.linnext.idea.kt.main.Config
import com.linnext.idea.kt.main.LimboApplication
import com.linnext.idea.kt.main.LimboDisplayActivity
import com.linnext.idea.kt.main.LimboSettingsManager
import com.linnext.idea.kt.qmp.QmpClient
import com.linnext.idea.kt.snackbar.SnackbarUtils
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.util.ArrayList

/**
 * Class is used to start and stop the qemu process and communicate file descriptions, mouse,
 * and keyboard events.
 */
class VMExecutor(machineController: MachineController) : MachineExecutor(machineController) {

    init {
        mInstance = this
    }

    //JNI Methods
    private external fun start(
        storage_dir: String?, base_dir: String?, log_path: String?,
        lib_filename: String?, lib_path: String?,
        params: Array<out Any?>
    ): String?

    private external fun stop(restart: Int): String?

    private external fun nativeSetRenderOptions(
        egl: Boolean, vgaHz: Int, ldar: Boolean, tcgPerf: Boolean,
        syscallOffload: Boolean
    )

    private external fun nativeSetDebugOptions(
        tbProf: Boolean, stiChain: Boolean, jitBackend: Boolean
    )
    private external fun nativeAutoCpuNum(): Int







    external fun nativeInputIsAbsolute(): Boolean

    external fun nativeMouseAbs(x: Int, y: Int)

    external fun nativeMouseWheelH(delta: Int)

    external fun nativeKeyEvent(keycode: Int, down: Boolean)

    external fun nativeMouseMove(dx: Int, dy: Int)

    external fun nativeMouseButton(button: Int, down: Boolean)

    external fun nativeMouseWheel(delta: Int)

    external fun nativeMouseEvent(button: Int, action: Int, relative: Int, x: Int, y: Int)

    external fun nativeFullscreen()

    external fun nativeRefreshScreen(value: Int)

    /**
     * Hand the display Surface over to the QEMU "native" display backend.
     * Pixels are rendered into the Surface by QEMU itself; pass null when the
     * Surface is destroyed.
     */
    external fun nativeSetSurface(surface: Surface?)

    /**
     * Prints parameters in qemu format
     *
     * @param params Parameters to be printed
     */
    fun printParams(params: Array<String>) {
        Log.d(TAG, "Params:")
        for (i in params.indices) {
            Log.d(TAG, i.toString() + ": " + params[i])
        }
    }

    // Translate to QEMU format
    private fun getSoundCard(): String? {
        val soundCard = getMachine()!!.soundCard
        if (Config.enableSound && soundCard != null &&
            soundCard.lowercase() != "none"
        ) {
            return soundCard
        }
        return null
    }

    private fun getQemuLibrary(): String {
        return when (LimboApplication.arch) {
            Config.Arch.x86 -> "libqemu-system-i386.so"
            Config.Arch.x86_64 -> "libqemu-system-x86_64.so"
            Config.Arch.aarch64 -> "libqemu-system-aarch64.so"
            else -> throw IllegalStateException("Unexpected value: " + LimboApplication.arch)
        }
    }

    private fun getSaveStateName(): String {
        val machineSaveDirectory = MachineController.getInstance().getMachineSaveDir()
        return machineSaveDirectory + "/" + Config.stateFilename
    }

    private fun prepareParams(context: Context): Array<String> {
        val paramsList = ArrayList<String>()
        paramsList.add(getQemuLibrary())
        addUIOptions(paramsList)
        addCpuBoardOptions(paramsList)
        addUefiFirmwareOptions(paramsList)
        addDrives(paramsList)
        addRemovableDrives(paramsList)
        addBootOptions(paramsList)
        addGraphicsOptions(paramsList)
        addDebugOptions(paramsList)
        addAudioOptions(paramsList)
        addNetworkOptions(paramsList)
        addGenericOptions(context, paramsList)
        addStateOptions(paramsList)
        addAdvancedOptions(paramsList)
        addAccelerationOptions(paramsList)
        return paramsList.toTypedArray()
    }

    private fun isUefiFirmware(): Boolean {
        // ARM virt has no SeaBIOS; AAVMF is its native UEFI firmware.
        return LimboApplication.arch == Config.Arch.aarch64 ||
            getMachine()?.firmware?.equals("UEFI", ignoreCase = true) == true
    }

    private fun getUefiDir(): File {
        return File(LimboApplication.getBasefileDir(), "uefi")
    }

    private fun getUefiSerialLog(): File {
        val dir = File(MachineController.getInstance().getMachineSaveDir())
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return File(dir, "uefi-serial.log")
    }

    private fun getUefiVarsFile(template: File, name: String = template.name): File {
        val dir = File(MachineController.getInstance().getMachineSaveDir())
        if (!dir.exists()) {
            dir.mkdirs()
        }
        val vars = File(dir, name)
        if (!vars.exists()) {
            try {
                template.copyTo(vars)
            } catch (ex: Exception) {
                throw IllegalStateException(
                    "Cannot create writable UEFI NVRAM file: " + vars.absolutePath, ex
                )
            }
            Log.i(TAG, "UEFI: created writable OVMF_VARS: " + vars.absolutePath)
        } else {
            Log.i(TAG, "UEFI: reusing OVMF_VARS: " + vars.absolutePath)
        }
        return vars
    }

    /**
     * UEFI (OVMF + CSMWrap) mode: add the pflash firmware and the CSMWrap ESP.
     * The ESP is on virtio-blk with bootindex=0 so OVMF finds BOOTX64.EFI.
     * SeaBIOS CSM has no virtio-blk driver, so it ignores this ESP and then
     * boots the legacy Windows disk. The UEFI NVRAM is a per-machine copy of
     * the pristine OVMF_VARS.fd and is never overwritten after creation.
     */
    private fun addUefiFirmwareOptions(paramsList: ArrayList<String>) {
        if (!isUefiFirmware()) {
            return
        }
        if (LimboApplication.arch == Config.Arch.aarch64) {
            val uefiDir = getUefiDir()
            val code = File(uefiDir, "AAVMF_CODE.fd")
            val varsTemplate = File(uefiDir, "AAVMF_VARS.fd")
            for (asset in listOf(code, varsTemplate)) {
                if (!asset.isFile) {
                    throw IllegalStateException(
                        "AAVMF firmware asset missing: " + asset.absolutePath +
                            ". Restart Limbo so it can reinstall the base files."
                    )
                }
            }
            val vars = getUefiVarsFile(varsTemplate)
            paramsList.add("-drive")
            paramsList.add("if=pflash,format=raw,unit=0,readonly=on,file=" + code.absolutePath)
            paramsList.add("-drive")
            paramsList.add("if=pflash,format=raw,unit=1,format=raw,file=" + vars.absolutePath)
            if (getMachineType() !in listOf("virt", "sbsa-ref")) {
                Log.w(TAG, "AAVMF UEFI on non-virt machine: " + getMachineType())
            }
            return
        }
        if (LimboApplication.arch != Config.Arch.x86_64) {
            throw IllegalStateException(
                "UEFI mode requires the 64-bit x86 target. Switch the target to x64 and restart Limbo."
            )
        }
        val machine = getMachine()!!
        val machineType = machine.machineType
        if (!machineType.isNullOrBlank() && machineType != "Default" &&
            !machineType.startsWith("pc") && machineType != "q35"
        ) {
            throw IllegalStateException(
                "UEFI mode requires a pc or q35 machine (current: $machineType)."
            )
        }
        if (!Config.legacyDrives) {
            val unsupported = ArrayList<String>()
            fun check(name: String, path: String?, iface: String?) {
                if (!path.isNullOrBlank() && path != "None" &&
                    (iface.equals("virtio-blk", ignoreCase = true) ||
                        iface.equals("virtio", ignoreCase = true) ||
                        iface.equals("scsi", ignoreCase = true))
                ) {
                    unsupported.add("$name=$iface")
                }
            }
            check("HDA", machine.hdaImagePath, machine.hdaInterface)
            check("HDB", machine.hdbImagePath, machine.hdbInterface)
            check("HDC", machine.hdcImagePath, machine.hdcInterface)
            check("HDD", machine.hddImagePath, machine.hddInterface)
            if (unsupported.isNotEmpty()) {
                throw IllegalStateException(
                    "UEFI mode: SeaBIOS CSM has no support for " +
                        unsupported.joinToString(", ") +
                        ". Change the hard disk interface to IDE/AHCI/NVMe."
                )
            }
        }
        val uefiDir = getUefiDir()
        val code = File(uefiDir, "OVMF_CODE.fd")
        val varsTemplate = File(uefiDir, "OVMF_VARS.fd")
        val esp = File(uefiDir, "csmwrap.esp")
        for (asset in listOf(code, varsTemplate, esp)) {
            if (!asset.isFile) {
                throw IllegalStateException(
                    "UEFI firmware asset missing: " + asset.absolutePath +
                        ". Restart Limbo so it can reinstall the base files."
                )
            }
        }
        val vars = getUefiVarsFile(varsTemplate)
        paramsList.add("-drive")
        paramsList.add("if=pflash,format=raw,unit=0,readonly=on,file=" + code.absolutePath)
        paramsList.add("-drive")
        paramsList.add("if=pflash,format=raw,unit=1,format=raw,file=" + vars.absolutePath)
        paramsList.add("-drive")
        paramsList.add("if=none,id=uefi_esp,format=raw,readonly=on,file=" + esp.absolutePath)
        paramsList.add("-device")
        paramsList.add("virtio-blk-pci,drive=uefi_esp,bootindex=0")
        Log.i(
            TAG,
            "UEFI: pflash=" + code.absolutePath + ", vars=" + vars.absolutePath +
                ", esp=" + esp.absolutePath
        )
    }

    /**
     * Adds the vm state file description to the qemu parameters for resuming the vm
     *
     * @param paramsList Existing parameter list to be passed to qemu
     */
    private fun addStateOptions(paramsList: ArrayList<String>) {
        if (MachineController.getInstance().isPaused() && getSaveStateName() != "") {
            val fd_tmp = FileUtils.get_fd(getSaveStateName())
            if (fd_tmp < 0) {
                Log.e(TAG, "Error while getting fd for: " + getSaveStateName())
            } else {
                Log.d(TAG, "Retrieved fd: $fd_tmp for: " + getSaveStateName())
                paramsList.add("-incoming")
                paramsList.add("fd:$fd_tmp")
            }
        }
    }

    private fun addUIOptions(paramsList: ArrayList<String>) {
        // The native display backend renders a single console, so monitor/serial/
        // parallel windows are not created.
        paramsList.add("-monitor")
        paramsList.add("none")

        paramsList.add("-serial")
        if (isUefiFirmware()) {
            val serialLog = getUefiSerialLog()
            paramsList.add("file:" + serialLog.absolutePath)
            Log.i(TAG, "UEFI: serial log " + serialLog.absolutePath)
        } else {
            paramsList.add("none")
        }

        paramsList.add("-parallel")
        paramsList.add("none")

        val keyboard = getMachine()!!.keyboard
        if (keyboard != null) {
            paramsList.add("-k")
            paramsList.add(keyboard)
        }

        var mouse = getMachine()!!.mouse
        if (LimboApplication.arch == Config.Arch.aarch64 &&
            (mouse == null || mouse == "ps2")
        ) {
            mouse = "usb-tablet"
        }
        if (mouse != null && mouse != "ps2") {
            if (LimboApplication.arch == Config.Arch.aarch64) {
                // ARM virt has no PS/2 or default USB controller.
                paramsList.add("-device")
                paramsList.add("qemu-xhci,id=xhci")
                paramsList.add("-device")
                paramsList.add("usb-kbd")
                paramsList.add("-device")
                paramsList.add(mouse)
            } else {
                paramsList.add("-usb")
                paramsList.add("-device")
                paramsList.add(mouse)
            }
        }
    }

    private fun addAdvancedOptions(paramsList: ArrayList<String>) {
        val extraParams = getMachine()!!.extraParams
        if (extraParams != null && extraParams.trim() != "") {
            val paramsTmp = extraParams.split(" ")
            paramsList.addAll(paramsTmp)
        }
    }

    private fun addAudioOptions(paramsList: ArrayList<String>) {
        if (!Config.enableSound) {
            return
        }
        // QEMU 11 replaced -soundhw with "-audio <driver>,model=<name>", which
        // both creates the audiodev and instantiates the sound card.  The
        // model names are lowercase (e.g. "ac97", not "-device AC97").
        val model = getSoundCard()?.lowercase() ?: return
        if (model !in AUDIO_MODELS) {
            return
        }
        paramsList.add("-audio")
        paramsList.add("aaudio,id=limbo,model=$model")
    }

    private fun addGenericOptions(context: Context, paramsList: ArrayList<String>) {
        paramsList.add("-L")
        paramsList.add(LimboApplication.getBasefileDir())
        if (LimboSettingsManager.getEnableQmp(context)) {
            paramsList.add("-qmp")
            if (getQMPAllowExternal()) {
                var qmpParams = "tcp:"
                qmpParams += ":" + Config.QMPPort
                qmpParams += ",server,nowait"
                paramsList.add(qmpParams)
            } else {
                //Specify a unix local domain as localhost to limit to local connections only
                var qmpParams = "unix:"
                qmpParams += LimboApplication.getLocalQMPSocketPath()
                qmpParams += ",server,nowait"
                paramsList.add(qmpParams)
            }
        }

        //Enable Tracing log
        if (Config.enableTracingLog) {
            paramsList.add("-D")
            paramsList.add(Config.traceLogFile)
            paramsList.add("--trace")
            paramsList.add("events=" + Config.traceEventsFile)
            paramsList.add("--trace")
            paramsList.add("file=" + Config.traceDir)
        }

        if (LimboApplication.getQemuVersion() == 20901) {
            paramsList.add("-realtime")
            paramsList.add("mlock=off")
        } else {
            paramsList.add("-overcommit")
            paramsList.add("mem-lock=off")
        }

        paramsList.add("-rtc")
        paramsList.add("base=localtime")

        if (!Config.enableDefaultDevices) {
            paramsList.add("-nodefaults")
        }
    }

    private fun addCpuBoardOptions(paramsList: ArrayList<String>) {
        //XXX: SMP is not working correctly for some guest OSes
        //so we enable multi core only under KVM
        // anyway regular emulation is not gaining any benefit unless mttcg is enabled but that
        // doesn't work for x86 guests yet
        val machine = getMachine()!!
        // Global setting "HCPU": 0 = auto (host big-core count).
        val hcpu = LimboSettingsManager.getHcpu(LimboApplication.getInstance())
        var cpuNum = if (hcpu > 0) hcpu else nativeAutoCpuNum()
        if (isUefiFirmware() && cpuNum < 2) {
            Log.i(TAG, "UEFI: forcing -smp 2 (was $cpuNum); CSMWrap reserves one AP")
            cpuNum = 2
        }
        if (cpuNum > 1) {
            paramsList.add("-smp")
            paramsList.add(cpuNum.toString())
        }
        val machineType = getMachineType()
        if (machineType != "Default") {
            paramsList.add("-M")
            // SMM is not needed by regular guests and some BIOS images end up
            // in an SMI storm (endless SMM enter/RSM) that stalls the boot.
            if (LimboApplication.arch == Config.Arch.aarch64) {
                paramsList.add(machineType)
            } else {
                paramsList.add(machineType + ",smm=off")
            }
        }

        // CPU model is masked: always let QEMU pick its default for the target.
        var cpu: String? = "Default"
        val machineCpu = machine.cpu
        if (LimboApplication.arch == Config.Arch.aarch64) {
            // ARM has no legacy CPU masking; honor the selected model.
            cpu = machineCpu
        } else if (machineCpu != null && machineCpu.contains(" ")) {
            cpu = "'" + machineCpu + "'"
        }
        if (LimboApplication.arch == Config.Arch.aarch64 && cpu == "Default") {
            // QEMU virt's TCG default is cortex-a15, which is 32-bit ARM.
            cpu = "cortex-a72"
        }

        if (cpu != null && cpu != "Default") {
            if (LimboApplication.arch == Config.Arch.aarch64) {
                val armCpus = setOf(
                    "cortex-a53", "cortex-a57", "cortex-a72", "cortex-a76",
                    "neoverse-n1", "max"
                )
                if (cpu == null || cpu !in armCpus) {
                    cpu = "cortex-a72"
                }
            }
            // 32 位目标里不存在 64 位 CPU 型号；遇到就退回 qemu32，否则 QEMU 直接启动失败。
            if (LimboApplication.arch == Config.Arch.x86 && cpu!!.contains("64")) {
                cpu = "qemu32"
            }
            paramsList.add("-cpu")
            paramsList.add(cpu!!)
        }

        paramsList.add("-m")
        paramsList.add(machine.memory.toString())
    }

    private fun addAccelerationOptions(paramsList: ArrayList<String>) {
        // XXX: we add the acceleration options after the extra params
        // this is due to QEMU applying the first instance of this option
        // so the extra params cannot override it.
        val machine = getMachine()!!
        val accel = if (LimboApplication.arch == Config.Arch.aarch64) {
            "tcg"
        } else {
            machine.accel
        }
        when (accel) {
            "kvm" -> {
                // No TCG-only sub options for KVM.
                paramsList.add("-accel")
                paramsList.add("kvm")
            }
            "tcg" -> {
                // QEMU 5.x style: tb-size is a property of the tcg accelerator.
                var tcgParams = "tcg,thread=" + machine.thread
                if (machine.tbCache > 0) {
                    tcgParams += ",tb-size=" + machine.tbCache
                }
                paramsList.add("-accel")
                paramsList.add(tcgParams)
            }
            else -> {
                // "none": leave the accelerator completely unset.
            }
        }
    }

    private fun getMachineType(): String {
        val selected = getMachine()!!.machineType
        if (LimboApplication.arch == Config.Arch.aarch64) {
            return if (selected.isNullOrBlank() || selected == "Default" ||
                selected == "pc" || selected.startsWith("q35") ||
                selected.startsWith("pc-")
            ) "virt" else selected
        }
        return selected ?: "pc"
    }

    @Throws(Exception::class)
    private fun addNetworkOptions(paramsList: ArrayList<String>) {
        if (LimboApplication.arch == Config.Arch.aarch64) {
            // efi-virtio.rom is an x64 UEFI option ROM.  AArch64 UEFI must
            // not load it; keep virtio-net-pci but clear its romfile.
            paramsList.add("-global")
            paramsList.add("virtio-net-pci.romfile=")
        }
        val network = getNetCfg()
        if (network != null) {
            paramsList.add("-net")
            when (network) {
                "user" -> {
                    var netParams = network
                    val hostFwd = getHostFwd()
                    if (hostFwd != null) {
                        //hostfwd=[tcp|udp]:[hostaddr]:hostport-[guestaddr]:guestport{,hostfwd=...}
                        // example forward ssh from guest port 2222 to guest port 22:
                        // hostfwd=tcp::2222-:22
                        if (hostFwd.startsWith("hostfwd")) {
                            throw Exception(
                                "Invalid format for Host Forward, should be: " +
                                        "tcp:hostport1:guestport1,udp:hostport2:questport2,..."
                            )
                        }
                        val hostFwdParams = hostFwd.split(",")
                        for (hostFwdParam in hostFwdParams) {
                            netParams += ","
                            val hostfwdparam = hostFwdParam.split(":")
                            netParams += ("hostfwd=" + hostfwdparam[0] + "::" +
                                    hostfwdparam[1] + "-:" + hostfwdparam[2])
                        }
                    }
                    paramsList.add(netParams)
                }
                "tap" -> paramsList.add("tap,vlan=0,ifname=tap0,script=no")
                "none" -> paramsList.add("none")
                else -> {
                    //Unknown interface
                    paramsList.add("none")
                }
            }
        }

        var networkCard = getNicCard()
        if (LimboApplication.arch == Config.Arch.aarch64 &&
            (networkCard == null || networkCard == "Default" ||
                networkCard == "ne2k_pci" || networkCard == "rtl8139" ||
                networkCard == "e1000" || networkCard == "pcnet")
        ) {
            networkCard = "virtio-net-pci"
        }
        if (networkCard != null) {
            paramsList.add("-net")
            var nicParams = "nic"
            if (network == "tap") {
                nicParams += ",vlan=0"
            }
            if (networkCard != "Default") {
                nicParams += ",model=$networkCard"
            }
            paramsList.add(nicParams)
        }
    }

    private fun getHostFwd(): String? {
        if (getMachine()!!.network == "User") {
            val hostFwd = getMachine()!!.hostFwd
            if (hostFwd != null && hostFwd != "") {
                return hostFwd
            }
        }
        return null
    }

    private fun getNicCard(): String? {
        val network = getMachine()!!.network
        return if (network == null || network == "None") {
            null
        } else if (network == "User") {
            getMachine()!!.networkCard
        } else if (network == "TAP") {
            getMachine()!!.networkCard
        } else {
            null
        }
    }

    private fun getNetCfg(): String? {
        val network = getMachine()!!.network
        return if (network == null || network == "None") {
            "none"
        } else if (network == "User") {
            "user"
        } else if (network == "TAP") {
            "tap"
        } else {
            null
        }
    }

    private fun addDebugOptions(paramsList: ArrayList<String>) {
        val app = LimboApplication.getInstance()
        if (LimboSettingsManager.getDasmDump(app)) {
            paramsList.add("-d")
            paramsList.add("in_asm,out_asm")
            // QEMU 的 -dfilter 里 '-' 表示“起始地址往下”的区间，用户习惯写的
            // a-b 会被判为 Invalid range（然后 error_fatal 退出 → App 崩溃），
            // 这里统一把 a-b 改成 a..b。
            var filter = LimboSettingsManager.getDasmFilter(app).trim()
            if (filter.contains("-") && !filter.contains("..")) {
                filter = filter.replace("-", "..")
            }
            if (filter.isNotEmpty()) {
                paramsList.add("-dfilter")
                paramsList.add(filter)
            }
        }
    }

    private fun addGraphicsOptions(paramsList: ArrayList<String>) {
        var vga = getMachine()!!.vga
        if (LimboApplication.arch == Config.Arch.aarch64 &&
            (vga == null || vga == "Default" || vga == "std" ||
                vga == "cirrus" || vga == "vmware" || vga == "vmvga" ||
                vga == "virtio-vga")
        ) {
            vga = "virtio-gpu-pci"
        }
        var nographic = false
        if (vga != null) {
            if (vga == "Default") {
                //do nothing
            } else if (vga == "virtio-gpu-pci" || vga == "virtio-vga" ||
                       vga == "vmvga") {
                // Disable the machine's default VGA, otherwise the PC creates
                // a std VGA in addition to the virtio GPU and the native
                // display backend would attach to the wrong console.
                paramsList.add("-vga")
                paramsList.add("none")
                paramsList.add("-device")
                // Diagnostic: enable VMVGA devcap/3D trace for driver init.
                paramsList.add(if (vga == "vmvga") "vmvga,vgpu=10" else vga)
                // 3D is unusable on many Mali devices; the setting exposes the
                // legacy-only capability set, whose present path is the stable
                // 2D one. The hardware cursor stays available either way.
                if (vga == "vmvga" &&
                    LimboSettingsManager.getVga2dOnly(LimboApplication.getInstance())
                ) {
                    paramsList.add("-global")
                    paramsList.add("vmvga.2donly=on")
                }
            } else if (vga == "ramfb") {
                // Windows/ARM64 installer typically has no virtio-gpu driver
                // but can use the UEFI ramfb framebuffer.
                paramsList.add("-vga")
                paramsList.add("none")
                paramsList.add("-device")
                paramsList.add("ramfb")
            } else if (vga == "nographic") {
                nographic = true
                paramsList.add("-nographic")
            } else {
                paramsList.add("-vga")
                paramsList.add(vga)
            }
        }
        // Limbo renders through its own ANativeWindow backend (ui/native.c).
        if (!nographic) {
            paramsList.add("-display")
            paramsList.add("native")
        }
    }

    private fun addBootOptions(paramsList: ArrayList<String>) {
        val bootDevice = getBootDevice()
        if (bootDevice != null) {
            paramsList.add("-boot")
            paramsList.add(bootDevice)
        }

        val kernel = getKernel()
        if (kernel != null && kernel != "") {
            paramsList.add("-kernel")
            paramsList.add(kernel)
        }

        val initrd = getInitRd()
        if (initrd != null && initrd != "") {
            paramsList.add("-initrd")
            paramsList.add(initrd)
        }

        val append = getMachine()!!.append
        if (append != null && append != "") {
            paramsList.add("-append")
            paramsList.add(append)
        }
    }

    private fun getBootDevice(): String? {
        val bootDevice = getMachine()!!.bootDevice!!
        return if (bootDevice == "Default") {
            null
        } else if (bootDevice == "CDROM") {
            "d"
        } else if (bootDevice == "Floppy") {
            "a"
        } else if (bootDevice == "Hard Disk") {
            "c"
        } else {
            null
        }
    }

    private fun getInitRd(): String? {
        return FileUtils.encodeDocumentFilePath(getMachine()!!.initRd)
    }

    private fun getKernel(): String? {
        return FileUtils.encodeDocumentFilePath(getMachine()!!.kernel)
    }

    fun getDriveFilePath(driveFilePath: String?): String? {
        var imgPath: String? = driveFilePath
        if (imgPath == null || imgPath == "None") {
            return null
        }
        imgPath = FileUtils.encodeDocumentFilePath(imgPath)
        return imgPath
    }

    fun addDrives(paramsList: ArrayList<String>) {
        val machine = getMachine()!!
        addHardDisk(
            paramsList, getDriveFilePath(machine.hdaImagePath),
            0, machine.hdaInterface
        )
        addHardDisk(
            paramsList, getDriveFilePath(machine.hdbImagePath),
            1, machine.hdbInterface
        )
        addHardDisk(
            paramsList, getDriveFilePath(machine.hdcImagePath),
            2, machine.hdcInterface
        )
        addHardDisk(
            paramsList, getDriveFilePath(machine.hddImagePath),
            3, machine.hddInterface
        )
        addSharedFolder(paramsList, getDriveFilePath(machine.sharedFolderPath))
    }

    fun addHardDisk(
        paramsList: ArrayList<String>,
        imagePath: String?,
        index: Int,
        hdInterface: String?
    ) {
        if (imagePath != null && imagePath.trim() != "") {
            var interfaceType = hdInterface
            if (LimboApplication.arch == Config.Arch.aarch64 &&
                (interfaceType == null || interfaceType == "ide")
            ) {
                interfaceType = "virtio-blk"
            }
            if (Config.legacyDrives) {
                when (index) {
                    0 -> paramsList.add("-hda")
                    1 -> paramsList.add("-hdb")
                    2 -> paramsList.add("-hdc")
                    3 -> paramsList.add("-hdd")
                }
                paramsList.add(imagePath)
            } else if (interfaceType == "nvme" || interfaceType == "virtio-blk") {
                // NVMe and virtio-blk are -device based: the drive is a
                // backend with if=none and the controller consumes it.
                var param = "if=none,id=hd$index,media=disk"
                if (imagePath != "") {
                    param += ",file=$imagePath"
                }
                val cache = LimboSettingsManager.getDiskCache(LimboApplication.getInstance())
                if (cache != null && cache != "default") {
                    param += ",cache=$cache"
                }
                paramsList.add("-drive")
                paramsList.add(param)
                paramsList.add("-device")
                if (interfaceType == "nvme") {
                    paramsList.add("nvme,drive=hd$index,serial=limbo$index")
                } else {
                    paramsList.add("virtio-blk-pci,drive=hd$index")
                }
            } else {
                paramsList.add("-drive")
                var param = "index=$index"
                param += ",if="
                param += interfaceType
                param += ",media=disk"
                if (imagePath != "") {
                    param += ",file=$imagePath"
                }
                val cache = LimboSettingsManager.getDiskCache(LimboApplication.getInstance())
                if (cache != null && cache != "default") {
                    param += ",cache=$cache"
                }
                paramsList.add(param)
            }
        }
    }

    fun addSharedFolder(paramsList: ArrayList<String>, sharedFolderPath: String?) {
        if (Config.enableSharedFolder && sharedFolderPath != null) {
            if (LimboApplication.arch == Config.Arch.aarch64) {
                Log.w(TAG, "Shared folder drive is not available on ARM64")
                return
            }
            //XXX; We use hdd to mount any virtual fat drives
            paramsList.add("-drive") //empty
            var driveParams = "index=3"
            driveParams += ",media=disk"
            driveParams += ",if=ide"
            driveParams += ",format=raw"
            driveParams += ",file=fat:"
            driveParams += "rw:" //Always Read/Write
            driveParams += sharedFolderPath
            paramsList.add(driveParams)
        }
    }

    fun addRemovableDrives(paramsList: ArrayList<String>) {
        val cdImagePath = getDriveFilePath(getMachine()!!.cdImagePath)
        if (cdImagePath != null) {
            if (Config.legacyDrives) {
                paramsList.add("-cdrom")
                paramsList.add(cdImagePath)
            } else if (LimboApplication.arch == Config.Arch.aarch64) {
                paramsList.add("-drive")
                paramsList.add("if=none,id=cd0,media=cdrom,file=$cdImagePath")
                paramsList.add("-device")
                paramsList.add("virtio-scsi-pci,id=scsi0")
                paramsList.add("-device")
                paramsList.add("scsi-cd,drive=cd0,bus=scsi0.0")
            } else {
                paramsList.add("-drive") //empty
                var param = "index=2"
                param += ",if="
                param += getMachine()!!.cdInterface
                param += ",media=cdrom"
                if (cdImagePath != "") {
                    param += ",file=$cdImagePath"
                }
                paramsList.add(param)
            }
        }

        val fdaImagePath = getDriveFilePath(getMachine()!!.fdaImagePath)
        if (Config.enableEmulatedFloppy && fdaImagePath != null) {
            if (Config.legacyDrives) {
                paramsList.add("-fda")
                paramsList.add(fdaImagePath)
            } else {
                paramsList.add("-drive") //empty
                var param = "index=0,if=floppy"
                if (fdaImagePath != "") {
                    param += ",file=$fdaImagePath"
                }
                paramsList.add(param)
            }
        }

        val fdbImagePath = getDriveFilePath(getMachine()!!.fdbImagePath)
        if (Config.enableEmulatedFloppy && fdbImagePath != null) {
            if (Config.legacyDrives) {
                paramsList.add("-fdb")
                paramsList.add(fdbImagePath)
            } else {
                paramsList.add("-drive") //empty
                var param = "index=1,if=floppy"
                if (fdbImagePath != "") {
                    param += ",file=$fdbImagePath"
                }
                paramsList.add(param)
            }
        }

        val sdImagePath = getDriveFilePath(getMachine()!!.sdImagePath)
        if (Config.enableEmulatedSDCard && sdImagePath != null) {
            if (Config.legacyDrives) {
                paramsList.add("-sd")
                paramsList.add(sdImagePath)
            } else {
                paramsList.add("-device")
                paramsList.add("sd-card,drive=sd0,bus=sd-bus")
                paramsList.add("-drive")
                var param = "if=none,id=sd0"
                if (sdImagePath != "") {
                    param += ",file=$sdImagePath"
                }
                paramsList.add(param)
            }
        }
    }

    protected fun changedev(dev: String, value: String): String? {
        val response = QmpClient.sendCommand(QmpClient.getChangeDeviceCommand(dev, value))
        val displayDevValue = FileUtils.getFullPathFromDocumentFilePath(value)
        if (Config.debug) {
            SnackbarUtils.showLong(
                LimboApplication.getInstance(),
                LimboApplication.getInstance().getString(R.string.ChangedDevice) + ": " +
                        dev + ": " + displayDevValue
            )
        }
        return response
    }

    protected fun ejectdev(dev: String): String? {
        val response = QmpClient.sendCommand(QmpClient.getEjectDeviceCommand(dev))
        if (Config.debug) {
            SnackbarUtils.showLong(
                LimboApplication.getInstance(),
                LimboApplication.getInstance().getString(R.string.EjectedDevice) + ": " + dev
            )
        }
        return response
    }

    /**
     * Starts the service that will later start the qemu process
     */
    override fun startService() {
        val i = Intent(
            Config.ACTION_START, null, LimboApplication.getInstance(),
            MachineController.getInstance().getServiceClass()
        )
        val b = Bundle()
        i.putExtras(b)
        Log.d(TAG, "Starting VM service")
        LimboApplication.getInstance().startService(i)
    }

    /**
     * Starts the native process. This should be called from a background thread from a
     * foreground service in order to prevent the process from being killed
     *
     * @return String from the native code vm-executor-jni.cpp
     */
    override fun start(): String? {
        var res: String? = null
        try {
            /*
             * io_uring is unusable inside an Android app: seccomp kills the
             * process with SIGSYS (syscall 425) even when the kernel has it.
             * Never probe or enable it; see WORK-0277.
             */
            val app = LimboApplication.getInstance()
            val params = prepareParams(app)
            BootLog.log("VMExecutor.start: params ready")
            printParams(params)
            QmpClient.setExternal(
                LimboSettingsManager.getEnableExternalQMP(LimboApplication.getInstance())
            )

            nativeSetRenderOptions(
                LimboSettingsManager.getEglRenderer(app),
                LimboSettingsManager.getVgaHz(app),
                LimboSettingsManager.getLdarFolding(app),
                LimboSettingsManager.getTcgPerf(app),
                LimboSettingsManager.getSyscallOffload(app)
            )
            nativeSetDebugOptions(
                LimboSettingsManager.getTbProf(app),
                LimboSettingsManager.getStiChain(app),
                LimboSettingsManager.getJitBackend(app)
            )

            val libFilename = getQemuLibrary()
            BootLog.log("VMExecutor.start: native start " + libFilename)
            res = start(
                Config.storagedir, LimboApplication.getBasefileDir(), Config.logFilePath,
                libFilename,
                FileUtils.getNativeLibDir(LimboApplication.getInstance()) + "/" + libFilename,
                params
            )
        } catch (ex: Exception) {
            BootLog.logStack("VMExecutor.start failed", ex)
            SnackbarUtils.showLong(LimboApplication.getInstance(), ex.message)
            return res
        }
        return res
    }

    public override fun stopvm(restart: Int) {
        Thread {
            if (restart != 0) {
                QmpClient.sendCommand(QmpClient.getResetCommand())
            } else {
                //XXX: Qmp command only halts the VM but doesn't exit so we use force close
                //            QmpClient.sendCommand(QmpClient.powerDown());
                stop(restart)
            }
        }.start()
    }



    override fun getDeviceName(driveProperty: MachineProperty?): String? {
        return when (driveProperty) {
            MachineProperty.CDROM -> QmpClient.findCdromDevice() ?: cdDeviceName
            MachineProperty.FDA -> fdaDeviceName
            MachineProperty.FDB -> fdbDeviceName
            MachineProperty.SD -> sdDeviceName
            else -> null
        }
    }


    override fun setFullscreen() {
        nativeFullscreen()
        nativeRefreshScreen(1)
    }

    //TODO: re-enable getting status from the vm
    fun getVmState(): String {
        val res = QmpClient.sendCommand(QmpClient.getStateCommand())
        var state = ""
        if (res != null && res != "") {
            try {
                val resObj = JSONObject(res)
                val resInfo = resObj.getString("return")
                val resInfoObj = JSONObject(resInfo)
                state = resInfoObj.getString("status")
            } catch (e: JSONException) {
                e.printStackTrace()
            }
        }
        return state
    }

    /**
     * Function sends a command via qmp to change or eject the removable device
     *
     * @param drive     The device to be changed
     * @param imagePath If its null it ejects the drive otherwise it uses the disk file at that path
     */
    override fun changeRemovableDevice(drive: MachineProperty?, imagePath: String?): Boolean {
        if (!LimboSettingsManager.getEnableQmp(LimboApplication.getInstance())) {
            SnackbarUtils.showShort(
                LimboApplication.getInstance(),
                LimboApplication.getInstance().getString(R.string.EnableQMPForChangingDrives)
            )
            return false
        }
        val dev = getDeviceName(drive)!!

        // blockdev-change-medium performs eject + insert atomically.  Avoid a
        // separate eject here: a locked guest tray would abort it and leave the
        // old ISO in place.
        if (imagePath == null || imagePath.trim() == "") {
            val response = ejectdev(dev)
            return response != null && !response.contains("\"error\"")
        }

        //XXX: we encode some characters from the document file path so it's processed
        // correctly by qemu
        val imagePathConverted = FileUtils.encodeDocumentFilePath(imagePath)!!

        if (!FileUtils.fileValid(imagePathConverted)) {
            val msg = LimboApplication.getInstance().getString(R.string.CouldNotOpenDocFile) + " " +
                    FileUtils.getFullPathFromDocumentFilePath(imagePathConverted) +
                    "\n" + LimboApplication.getInstance()
                .getString(R.string.PleaseReassingYourDiskFiles)
            SnackbarUtils.showLong(LimboApplication.getInstance(), msg)
            return false
        }
        val response = changedev(dev, imagePathConverted)
        if (response == null || response.contains("\"error\"")) {
            return false
        }

        return true
    }

    /**
     * Fuction is a pass thru from the c get_fd() function called from native code
     * This is bridged to the java code because it's the only way to open a file descriptor
     * from the native code
     *
     * @param path File path
     * @return Return value of FileUtils.get_fd()
     */
    fun get_fd(path: String): Int {
        return FileUtils.get_fd(path)
    }

    /**
     * Fuction is a pass thru from the c close_fd() function called from native code
     * This is similar to the above get_fd but perhaps not needed.
     *
     * @param fd File Descriptor to be closed
     * @return Return value of FileUtils.close_fd()
     */
    fun close_fd(fd: Int): Int {
        return FileUtils.close_fd(fd)
    }

    override fun saveVM(): String? {
        // Delete any previous state file
        val file = File(getSaveStateName())
        if (file.exists()) {
            if (!file.delete()) {
                return LimboApplication.getInstance()
                    .getString(R.string.CannotDeletePreviousStateFile)
            }
        }

        if (Config.showToast) {
            SnackbarUtils.showShort(
                LimboApplication.getInstance(),
                LimboApplication.getInstance().getString(R.string.PleaseWaitSavingVMState)
            )
        }

        val currentFd = get_fd(getSaveStateName())
        val uri = "fd:$currentFd"
        var command = QmpClient.getStopVMCommand()
        var msg = QmpClient.sendCommand(command)
        command = QmpClient.getMigrateCommand(false, false, uri)
        msg = QmpClient.sendCommand(command)
        if (msg != null) {
            return processMigrationResponse(msg)
        }
        return null
    }

    override fun continueVM() {
        val command = QmpClient.getContinueVMCommand()
        QmpClient.sendCommand(command)
    }

    override fun getSaveVMStatus(): MachineController.MachineStatus {
        var pauseState = ""
        val command = QmpClient.getQueryMigrationCommand()
        val res = QmpClient.sendCommand(command)

        if (res != null && res != "") {
            try {
                val resObj = JSONObject(res)
                val resInfo = resObj.getString("return")
                val resInfoObj = JSONObject(resInfo)
                pauseState = resInfoObj.getString("status")
            } catch (e: JSONException) {
                if (Config.debug) {
                    Log.e(TAG, "Error while checking saving vm: " + e.message)
                }
            }
            if (pauseState.uppercase() == "FAILED") {
                Log.e(TAG, "Error: $res")
            }
        }
        if (pauseState.uppercase() == "ACTIVE") {
            return MachineController.MachineStatus.Saving
        } else if (pauseState.uppercase() == "COMPLETED") {
            return MachineController.MachineStatus.SaveCompleted
        } else if (pauseState.uppercase() == "FAILED") {
            return MachineController.MachineStatus.SaveFailed
        }
        //TODO: proper error handling with user messages
        return MachineController.MachineStatus.Unknown
    }

    private fun processMigrationResponse(response: String): String? {
        var errorStr: String? = null
        try {
            val obj = JSONObject(response)
            errorStr = obj.getString("error")
        } catch (ex: Exception) {
            if (Config.debug) {
                ex.printStackTrace()
            }
        }
        if (errorStr != null) {
            var descStr: String? = null

            try {
                val descObj = JSONObject(errorStr)
                descStr = descObj.getString("desc")
            } catch (ex: Exception) {
                if (Config.debug) {
                    ex.printStackTrace()
                }
            }
            return descStr
        }
        return null
    }

    override fun sendMouseEvent(button: Int, action: Int, relative: Int, x: Float, y: Float) {
        // Avoid mouse motion while the display is being resized
        if (LimboDisplayActivity.isResizing) {
            return
        }

        nativeMouseEvent(button, action, relative, x.toInt(), y.toInt())
    }

    fun getQMPAllowExternal(): Boolean {
        return LimboSettingsManager.getEnableExternalQMP(LimboApplication.getInstance())
    }

    companion object {
        private const val TAG = "VMExecutor"

        /** Sound card models registered by QEMU 11 (hw/audio/model.c). */
        private val AUDIO_MODELS = setOf(
            "sb16", "ac97", "es1370", "cs4231a", "adlib", "hda", "gus"
        )

        private const val cdDeviceName = "ide1-cd0"
        private const val fdaDeviceName = "floppy0"
        private const val fdbDeviceName = "floppy1"
        private const val sdDeviceName = "sd0"
        private var vm_width = 0
        private var vm_height = 0

        //TODO: make this a proper singleton but the views should not be able to access it
        private var mInstance: VMExecutor? = null

        /**
         * Called when the machine resolution changes (from the display backend).
         *
         * @param width  Width
         * @param height Height
         */
        /**
         * Hands the display Surface to the QEMU "native" display backend.
         * Called from [com.linnext.idea.kt.main.LimboNativeSurface];
         * passing null detaches the window (surfaceDestroyed).
         */
        /** Installs the native crash handler (writes /sdcard/limbo/native-crash.txt). */
        @JvmStatic
        fun installCrashHandler() {
            try {
                nativeInstallCrashHandler()
            } catch (_: Throwable) {
            }
        }

        @JvmStatic
        private external fun nativeInstallCrashHandler()


        /** Last Surface handed in; re-applied once the native libs are loaded. */
        private var pendingSurface: Surface? = null

        @JvmStatic
        fun setDisplaySurface(surface: Surface?) {
            pendingSurface = surface
            val inst = mInstance ?: return
            try {
                inst.nativeSetSurface(surface)
            } catch (e: UnsatisfiedLinkError) {
                /* surfaceCreated can fire before System.loadLibrary("limbo")
                 * (cold start opens the VM activity first).  Keep the Surface
                 * and hand it over again after the libs are loaded. */
                BootLog.log("nativeSetSurface deferred: " + e.message)
                Log.w(TAG, "nativeSetSurface before native libs loaded; deferred")
            }
        }

        /** Re-applies the Surface that arrived before the native libs were ready. */
        @JvmStatic
        fun applyPendingSurface() {
            val surface = pendingSurface ?: return
            val inst = mInstance ?: return
            try {
                inst.nativeSetSurface(surface)
            } catch (e: UnsatisfiedLinkError) {
                BootLog.log("applyPendingSurface failed: " + e.message)
                Log.w(TAG, "applyPendingSurface: native libs still missing")
            }
        }

        /** True when the guest pointer is absolute (usb-tablet). */
        @JvmStatic
        fun inputIsAbsolute(): Boolean {
            return mInstance?.nativeInputIsAbsolute() ?: false
        }

        /** Horizontal wheel: positive scrolls right. */
        @JvmStatic
        fun mouseWheelH(delta: Int) {
            mInstance?.nativeMouseWheelH(delta)
        }

        /** Absolute pointer position, 0..0x7fff on both axes. */
        @JvmStatic
        fun mouseAbs(x: Int, y: Int) {
            mInstance?.nativeMouseAbs(x, y)
        }

        /** Android KeyEvent keycode (mapped to evdev inside QEMU). */
        @JvmStatic
        private val pressedKeys: MutableSet<Int> =
            java.util.Collections.synchronizedSet(mutableSetOf())

        fun keyEvent(keycode: Int, down: Boolean) {
            if (down) {
                pressedKeys.add(keycode)
            } else {
                pressedKeys.remove(keycode)
            }
            mInstance?.nativeKeyEvent(keycode, down)
        }

        /**
         * Tells the native display backend the panel's refresh rate so QEMU's
         * display timer matches it instead of a fixed ~60 Hz.
         */
        @JvmStatic
        external fun nativeSetDisplayRefreshRate(hz: Float)

        /** Releases every key the app thinks is still held (safety net). */
        @JvmStatic
        fun releaseAllKeys() {
            val keys = synchronized(pressedKeys) { pressedKeys.toIntArray() }
            for (key in keys) {
                keyEvent(key, false)
            }
        }

        /** Relative mouse movement in surface pixels. */
        @JvmStatic
        fun mouseMove(dx: Int, dy: Int) {
            mInstance?.nativeMouseMove(dx, dy)
        }

        /** button: 0 left, 1 middle, 2 right. */
        @JvmStatic
        fun mouseButton(button: Int, down: Boolean) {
            mInstance?.nativeMouseButton(button, down)
        }

        /** delta: positive scrolls up, negative scrolls down. */
        @JvmStatic
        fun mouseWheel(delta: Int) {
            mInstance?.nativeMouseWheel(delta)
        }

        @JvmStatic
        fun onVMResolutionChanged(width: Int, height: Int) {
            vm_width = width
            vm_height = height
            mInstance!!.onResolutionChanged(vm_width, vm_height)
        }
    }
}
