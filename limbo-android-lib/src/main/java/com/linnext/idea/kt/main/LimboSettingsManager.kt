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

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.view.MenuItem
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.preference.PreferenceCategory
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceGroupAdapter
import androidx.preference.PreferenceScreen
import androidx.preference.PreferenceViewHolder
import androidx.recyclerview.widget.RecyclerView
import androidx.preference.PreferenceManager
import com.google.android.material.appbar.MaterialToolbar
import com.linnext.emu.lib.R
import com.linnext.idea.kt.dialog.M3Dialogs
import java.util.HashSet

class LimboSettingsManager : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Same M3 close transition as the other pages (settings -> previous).
        LimboActivityCommon.configureM3CloseTransition(this)
        setContentView(R.layout.activity_settings)
        setUpWindow()

        val toolbar = findViewById<MaterialToolbar>(R.id.settings_toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.title = ""

        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(R.id.settings_container, SettingsFragment())
                .commit()
        }

        val data = Intent()
        setResult(Config.SETTINGS_RETURN_CODE, data)
    }

    override fun finish() {
        super.finish()
        LimboActivityCommon.applyPendingM3CloseTransition(this)
    }

    /**
     * Material 3 top app bar: the toolbar surface continues behind the status
     * bar, while the preference list stays clear of the navigation bar.
     */
    @Suppress("DEPRECATION")
    private fun setUpWindow() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            // No light system bar icons before API 23, keep the brand color.
            window.statusBarColor = ContextCompat.getColor(this, R.color.m3_primary)
            return
        }

        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                Color.TRANSPARENT
            } else {
                ContextCompat.getColor(this, R.color.m3_primary)
            }

        val isNight = (resources.configuration.uiMode and
                Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !isNight
            isAppearanceLightNavigationBars = !isNight
        }

        val appbar = findViewById<View>(R.id.settings_appbar)
        val container = findViewById<View>(R.id.settings_container)
        val root = findViewById<View>(R.id.settings_root)
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val systemBars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            appbar.setPadding(0, systemBars.top, 0, 0)
            container.setPadding(0, 0, 0, systemBars.bottom)
            insets
        }
        ViewCompat.requestApplyInsets(root)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    class SettingsFragment : PreferenceFragmentCompat() {
        override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
            setPreferencesFromResource(R.xml.settings, rootKey)

            val colorModePref = findPreference<Preference>("colorMode")
            val colorLabel: (String) -> String = { mode ->
                when (mode) {
                    "light" -> getString(R.string.ColorLight)
                    "dark" -> getString(R.string.ColorDark)
                    else -> getString(R.string.ColorSystem)
                }
            }
            colorModePref?.summary = colorLabel(
                LimboSettingsManager.getColorMode(requireContext())
            )
            colorModePref?.setOnPreferenceClickListener {
                val ctx = requireContext()
                val values = arrayOf("light", "dark", "system")
                val labels = values.map(colorLabel).toTypedArray()
                val current = values.indexOf(LimboSettingsManager.getColorMode(ctx))
                    .coerceAtLeast(values.lastIndex)
                M3Dialogs.builder(ctx)
                    .setTitle(R.string.ColorMode)
                    .setSingleChoiceItems(labels, current) { dialog, which ->
                        val old = LimboSettingsManager.getColorMode(ctx)
                        val mode = values[which]
                        LimboSettingsManager.setColorMode(ctx, mode)
                        dialog.dismiss()
                        if (old != mode) {
                            AppCompatDelegate.setDefaultNightMode(
                                LimboSettingsManager.nightModeFor(ctx)
                            )
                            requireActivity().recreate()
                        }
                    }
                    .show()
                true
            }

            // Diagnostic switches: mirror them into /sdcard/limbo/jit.cfg so
            // QEMU picks them up on the next VM start.
            val dbg = listOf(
                "dbg_jitlog" to "jitlog",
                "dbg_audiodbg" to "audiodbg",
                "dbg_rglog" to "rglog",
                "dbg_kickstat" to "kickstat",
                "dbg_atomstat" to "atomstat",
                "dbg_exithist" to "exithist",
                "dbg_exitsrc" to "exitsrc",
                "dbg_irqhist" to "irqhist",
                "dbg_tcgdump" to "tcgdump",
                "dbg_callret" to "callret",
                "dbg_bqlstat" to "bqlstat",
                "dbg_pctrace" to "pctrace",
                "dbg_lasttb" to "lasttb",
                "dbg_dumpcode" to "dumpcodelow"
            )
            for ((prefKey, cfgKey) in dbg) {
                val p = findPreference<androidx.preference.Preference>(prefKey) ?: continue
                p.setOnPreferenceChangeListener { _, newValue ->
                    val on = newValue as? Boolean ?: false
                    when (cfgKey) {
                        "lasttb" -> JitCfg.set(cfgKey, if (on) "512" else "0")
                        "dumpcodelow" -> JitCfg.set(cfgKey, if (on) "0xbce" else "0")
                        else -> JitCfg.setBool(cfgKey, on)
                    }
                    true
                }
            }
        }

        override fun onCreateAdapter(preferenceScreen: PreferenceScreen): RecyclerView.Adapter<*> {
            return object : PreferenceGroupAdapter(preferenceScreen) {
                override fun onBindViewHolder(holder: PreferenceViewHolder, position: Int) {
                    super.onBindViewHolder(holder, position)
                    val preference = getItem(position)
                    val lp = holder.itemView.layoutParams
                    if (preference is PreferenceCategory) {
                        holder.itemView.setBackgroundResource(0)
                        if (lp is RecyclerView.LayoutParams) {
                            lp.leftMargin = 0
                            lp.rightMargin = 0
                            holder.itemView.layoutParams = lp
                        }
                        return
                    }

                    val isTop = position == 0 || getItem(position - 1) is PreferenceCategory
                    val isBottom = position == itemCount - 1 ||
                            getItem(position + 1) is PreferenceCategory
                    holder.itemView.setBackgroundResource(cardBackground(isTop, isBottom))
                    if (lp is RecyclerView.LayoutParams) {
                        val margin = (16 * resources.displayMetrics.density).toInt()
                        lp.leftMargin = margin
                        lp.rightMargin = margin
                        holder.itemView.layoutParams = lp
                    }
                }
            }
        }

        private fun cardBackground(isTop: Boolean, isBottom: Boolean): Int = when {
            isTop && isBottom -> R.drawable.m3_card_single
            isTop -> R.drawable.m3_card_top
            isBottom -> R.drawable.m3_card_bottom
            else -> R.drawable.m3_card_middle
        }
    }

    companion object {
        private const val TAG = "LimboSettingsManager"

        // DNS server
        @JvmStatic
        fun getDNSServer(context: Context): String {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            return prefs.getString("dnsServer", Config.defaultDNSServer)
                ?: Config.defaultDNSServer
        }

        @JvmStatic
        fun setDNSServer(context: Context, dnsServer: String?) {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            val edit = prefs.edit()
            edit.putString("dnsServer", dnsServer)
            edit.apply()
        }

        // Screen
        @JvmStatic
        fun getEdgeSwipeSize(context: Context): Int {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            return prefs.getString("edgeSwipeSize", "40")!!.toInt()
        }

        @JvmStatic
        fun getOrientationSetting(context: Context): Int {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            return prefs.getString("orientationPref", "0")!!.toInt()
        }


        @JvmStatic
        fun getFullscreen(activity: Context): Boolean {
            val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
            return prefs.getBoolean("ShowFullscreen", true)
        }

        // advanced
        @JvmStatic
        fun getPrio(activity: Context): Boolean {
            val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
            return prefs.getBoolean("HighPrio", false)
        }

        // display
        @JvmStatic
        fun getEglRenderer(context: Context): Boolean {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            return prefs.getBoolean("eglRenderer", true)
        }

        @JvmStatic
        fun getLdarFolding(context: Context): Boolean {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            return prefs.getBoolean("ldarFolding", true)
        }

        @JvmStatic
        fun getVga2dOnly(context: Context): Boolean {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            return prefs.getBoolean("vga2dOnly", false)
        }

        /** TCG 统计仪表（tb_dead / vtlb_hit / tlb_fill 等）。会产生周期统计停顿。 */
        @JvmStatic
        /** vCPUs exposed to the guest; 0 = auto (host big-core count). */
        fun getHcpu(context: Context): Int {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            return prefs.getString("hcpu", "0")?.toIntOrNull() ?: 0
        }

        fun getTcgPerf(context: Context): Boolean {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            return prefs.getBoolean("tcgPerf", false)
        }

        /** 宿主原生接管少量 Windows 系统调用（实验，默认关）。 */
        @JvmStatic
        fun getSyscallOffload(context: Context): Boolean {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            return prefs.getBoolean("syscallOffload", false)
        }

        /** TB 执行数统计 + 平均链长（trace JIT 选型用）。开销可观，仅诊断用。 */
        @JvmStatic
        fun getTbProf(context: Context): Boolean {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            return prefs.getBoolean("tbProfiler", false)
        }

        /**
         * M2 后端 JIT（HQEMU 路线）：把每个 TB 按 QEMU 11 的 temp 模型翻成 LLVM IR。
         * 当前只编译不执行，用于看 [jitbe] 覆盖率；默认关。
         */
        @JvmStatic
        fun getJitBackend(context: Context): Boolean {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            return prefs.getBoolean("jitBackend", false)
        }

        /**
         * 用 32 位 x86 目标（libqemu-system-i386）跑 32 位 guest：TCG 里 32 位运算不再需要
         * 掩码/零扩展。64 位 guest 开了会起不来。
         */
    @JvmStatic
    fun getUse32BitTarget(context: Context): Boolean {
        return false
    }

        /**
         * Stores the x86/x64 target choice. The native library is picked once
         * when Limbo starts, so the config page only persists the value and
         * asks the user to restart; it never swaps the loaded library at runtime.
         */
    @JvmStatic
    fun setUse32BitTarget(context: Context, use32Bit: Boolean) {
        setGuestArch(context, if (use32Bit) Config.Arch.x86 else Config.Arch.x86_64)
    }

    /**
     * Guest architecture.  The native QEMU library is loaded once at process
     * start, so changing this requires an app restart.
     */
    @JvmStatic
    fun getGuestArch(context: Context): Config.Arch {
        // x86/x86_64 guest targets are no longer shipped.
        return Config.Arch.aarch64
    }

    @JvmStatic
    fun setGuestArch(context: Context, arch: Config.Arch) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        prefs.edit()
            .putString("guestArch", Config.Arch.aarch64.name)
            .putBoolean("use32BitTarget", false)
            .apply()
    }

        /** 是否 dump x86→ARM64 反汇编（QEMU -d in_asm,out_asm）。很吵，仅调试。 */
        @JvmStatic
        fun getDasmDump(context: Context): Boolean {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            return prefs.getBoolean("dasmDump", false)
        }

        /** dump 的 guest 地址过滤（QEMU -dfilter 语法）。 */
        @JvmStatic
        fun getDasmFilter(context: Context): String {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            return prefs.getString("dasmFilter", "0x400000..0x800000") ?: ""
        }

        /** STI 条件链化（无待投递中断时不回主循环）。默认开。 */
        @JvmStatic
        fun getStiChain(context: Context): Boolean {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            return prefs.getBoolean("stiChain", true)
        }

        @JvmStatic
        fun getVgaHz(context: Context): Int {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            return prefs.getString("vgaHz", "60")!!.toInt()
        }

        @JvmStatic
        fun getUseBuiltInFileManager(context: Context): Boolean {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            return prefs.getBoolean("useBuiltInFileManager", false)
        }

        @JvmStatic
        fun getLastDir(context: Context): String? {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            return prefs.getString("lastDir", null)
        }

        @JvmStatic
        fun setLastDir(context: Context, imagesPath: String?) {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            val edit = prefs.edit()
            edit.putString("lastDir", imagesPath)
            edit.apply()
        }

        @JvmStatic
        fun getImagesDir(context: Context): String? {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            return prefs.getString("imagesDir", null)
        }

        @JvmStatic
        fun setImagesDir(context: Context, imagesPath: String?) {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            val edit = prefs.edit()
            edit.putString("imagesDir", imagesPath)
            edit.apply()
        }

        @JvmStatic
        fun getExportDir(context: Context): String? {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            return prefs.getString("exportDir", null)
        }

        @JvmStatic
        fun setExportDir(context: Context, imagesPath: String?) {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            val edit = prefs.edit()
            edit.putString("exportDir", imagesPath)
            edit.apply()
        }

        @JvmStatic
        fun getSharedDir(context: Context): String {
            val lastDir = Environment.getExternalStorageDirectory().path
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            return prefs.getString("sharedDir", lastDir) ?: lastDir
        }

        @JvmStatic
        fun setSharedDir(context: Context, lastDir: String?) {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            val edit = prefs.edit()
            edit.putString("sharedDir", lastDir)
            edit.apply()
        }

        // exit code
        @JvmStatic
        fun getExitCode(context: Context): Int {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            return prefs.getInt("exitCode", Config.EXIT_SUCCESS)
        }

        //XXX: we need to make sure this gets written to preferences right before we call System.exit()
        // so we need to use commit instead of apply
        @SuppressLint("ApplySharedPref")
        @JvmStatic
        fun setExitCode(context: Context, exitCode: Int) {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            val edit = prefs.edit()
            edit.putInt("exitCode", exitCode)
            edit.commit()
        }

        @JvmStatic
        fun isFirstLaunch(context: Context): Boolean {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            return prefs.getBoolean(
                "firstTime" + LimboApplication.getLimboVersionString(), true
            )
        }

        @JvmStatic
        fun setFirstLaunch(context: Context) {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            val edit = prefs.edit()
            edit.putBoolean("firstTime" + LimboApplication.getLimboVersionString(), false)
            edit.apply()
        }

        @JvmStatic
        fun isWelcomeCompleted(context: Context): Boolean {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            return prefs.getBoolean("welcomeCompleted", false)
        }

        @JvmStatic
        fun setWelcomeCompleted(context: Context) {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            prefs.edit().putBoolean("welcomeCompleted", true).apply()
        }

        @JvmStatic
        fun getAutoUpdate(context: Context): Boolean {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            return prefs.getBoolean("AutoUpdate", true)
        }

        @JvmStatic
        fun setAutoUpdate(context: Context, enabled: Boolean) {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            prefs.edit().putBoolean("AutoUpdate", enabled).apply()
        }

        @JvmStatic
        fun getColorMode(context: Context): String {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            return prefs.getString("colorMode", "system") ?: "system"
        }

        @JvmStatic
        fun setColorMode(context: Context, mode: String) {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            prefs.edit().putString("colorMode", mode).apply()
        }

        @JvmStatic
        fun nightModeFor(context: Context): Int = when (getColorMode(context)) {
            "light" -> AppCompatDelegate.MODE_NIGHT_NO
            "dark" -> AppCompatDelegate.MODE_NIGHT_YES
            else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }




        // QMP
        @JvmStatic
        fun getEnableQmp(context: Context): Boolean {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            return prefs.getBoolean("enableQMP", true)
        }

        @JvmStatic
        fun getEnableExternalQMP(context: Context): Boolean {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            return prefs.getBoolean("enableExternalQMP", false)
        }


        @JvmStatic
        fun getKeyPressDelay(context: Context): Int {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            val sizeStr = prefs.getString("keyPressDelay", "100")
            return sizeStr!!.toInt()
        }

        @JvmStatic
        fun getMouseButtonDelay(context: Context): Int {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            val sizeStr = prefs.getString("mousePressDelay", "100")
            return sizeStr!!.toInt()
        }

        @JvmStatic
        fun getDiskCache(context: Context): String? {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            return prefs.getString("diskCachePref", context.getString(R.string.Default))
        }

    }
}
