package com.kingzcheung.xime.model

import android.content.Context
import com.kingzcheung.xime.keyboard.ToolbarButton
import com.kingzcheung.xime.runtime.adaptation.DeviceCapabilities
import com.kingzcheung.xime.runtime.adaptation.DeviceCapabilityProbe
import com.kingzcheung.xime.runtime.adaptation.DeviceKeyEffectDefaults
import com.kingzcheung.xime.settings.KeyEffectPreferences
import com.kingzcheung.xime.settings.SettingsPreferences

/** A conservative first-run recommendation, not a benchmark or an ongoing override. */
object DeviceDefaults {
    internal const val VERSION = "device_model_defaults_version"
    internal const val TIER = "device_model_defaults_tier"

    fun initialize(context: Context) = initialize(context) { DeviceCapabilityProbe.read(context) }

    /** Must run before other first-run preference writers. One atomic defaults snapshot. */
    @Synchronized internal fun initialize(context: Context, probe: () -> DeviceCapabilities) {
        val prefs = SettingsPreferences.getPrefsPublic(context)
        if (prefs.contains(VERSION)) {
            com.kingzcheung.xime.settings.PerformanceProfile.fitPressBubbleOnUpgrade(prefs)
            com.kingzcheung.xime.settings.PerformanceProfile.fitVoiceIdleOnUpgrade(prefs)
            migrateLeanEdition(context)
            return
        }
        val fresh = prefs.all.isEmpty() && listOf("asr_model", "default_models", "bundled_models").all {
            context.getSharedPreferences(it, Context.MODE_PRIVATE).all.isEmpty()
        }
        val editor = prefs.edit()
        if (fresh) {
            val hardware = probe()
            val profile = DeviceModelProfiles.choose(hardware,
                if (com.kingzcheung.xime.BuildConfig.BUNDLED_MODELS) BundledModelInstaller.bundledIds(context) else emptySet())
            val effects = DeviceKeyEffectDefaults.choose(hardware)
            editor.putString(TIER, profile.tier.name)
                .putBoolean(SettingsPreferences.KEY_ASSOCIATION_SINGLE_MODE, false)
                .putBoolean(KeyEffectPreferences.HIGHLIGHT, effects.highlight)
                .putBoolean(KeyEffectPreferences.GLOW, effects.glow)
                .putBoolean(KeyEffectPreferences.ANIMATION, effects.animation)
                .also { com.kingzcheung.xime.settings.PerformanceProfile.writeFirstRunAuto(it,
                    com.kingzcheung.xime.runtime.adaptation.PerformanceTiers.classify(hardware)) }
                .putLong("device_initial_memory_bytes", hardware.totalMemoryBytes ?: -1)
                .putInt("device_initial_cores", hardware.processors ?: -1)
                .putLong("device_initial_max_cpu_khz", hardware.maxCpuKHz ?: -1)
                .putString("device_initial_low_ram", hardware.lowRam?.toString() ?: "unknown")
                .putInt("device_initial_sdk", hardware.sdk)
                .putString("device_initial_abis", hardware.abis.joinToString(","))
        } else {
            editor.putString(TIER, "PRESERVED")
        }
        check(editor.putInt(VERSION, 1).commit()) { "无法保存设备模型默认配置" }
        if (fresh && com.kingzcheung.xime.BuildConfig.ELDER) applyElderDefaults(context)
        if (fresh) applyLeanDefaults(context) else migrateLeanEdition(context)
    }

    private fun applyElderDefaults(context: Context) {
        SettingsPreferences.setToolbarButtons(context,
            listOf(ToolbarButton.HANDWRITING_LOOKUP, ToolbarButton.EMOJI, ToolbarButton.CLIPBOARD, ToolbarButton.SCHEMA)
                .map { it.id })
        SettingsPreferences.setCurrentSchema(context, "t9_pinyin")
        SettingsPreferences.setCandidateTextSize(context, ELDER_CANDIDATE_SP)
        val config = context.resources.configuration
        SettingsPreferences.setKeyboardHeightDp(context, maxOf(config.screenWidthDp, config.screenHeightDp) * ELDER_HEIGHT_PERCENT / 100)
        SettingsPreferences.setKeyboardTheme(context, com.kingzcheung.xime.ui.theme.PureBlackTheme.ID)
    }

    private fun applyLeanDefaults(context: Context) {
        SettingsPreferences.setToolbarButtons(context,
            listOf(ToolbarButton.HANDWRITING_LOOKUP, ToolbarButton.EMOJI, ToolbarButton.CLIPBOARD, ToolbarButton.SCHEMA)
                .map { it.id })
        SettingsPreferences.setCurrentSchema(context, "t9_pinyin")
        SettingsPreferences.setDarkMode(context, 2) // 跟随系统
        SetupGuide.markShown(context)
        stripLeanCapabilities(context)
        SettingsPreferences.getPrefsPublic(context).edit()
            .putBoolean(LEAN_MIGRATED, true)
            .apply()
    }

    private fun migrateLeanEdition(context: Context) {
        val prefs = SettingsPreferences.getPrefsPublic(context)
        if (prefs.getBoolean(LEAN_MIGRATED, false)) {
            migrateLeanDisplayFollowSystem(prefs, context)
            return
        }
        stripLeanCapabilities(context)
        for (key in listOf("toolbar_buttons", "menu_buttons", "keyboard_bottom_row_buttons")) {
            val raw = prefs.getString(key, null) ?: continue
            val ids = ToolbarButton.normalizeIds(raw.split(",").filter { it.isNotEmpty() })
            val kept = ids.filter {
                it !in setOf("voice", "ocr", "caption", "transcribe", "typo_report", "feedback_log")
            }
            if (kept != ids) prefs.edit().putString(key, kept.joinToString(",")).apply()
        }
        clearStoredKeyboardHeight(prefs)
        SettingsPreferences.setDarkMode(context, 2)
        SetupGuide.markShown(context)
        prefs.edit().putBoolean(LEAN_MIGRATED, true).apply()
        migrateLeanDisplayFollowSystem(prefs, context)
    }

    /** 已装用户：旧默认是深色，一次改成跟随系统（之后用户自己改的不覆盖）。 */
    private fun migrateLeanDisplayFollowSystem(prefs: android.content.SharedPreferences, context: Context) {
        if (prefs.getBoolean(LEAN_FOLLOW_SYSTEM_DISPLAY, false)) return
        if (prefs.getInt("dark_mode", 2) == 1) SettingsPreferences.setDarkMode(context, 2)
        SetupGuide.markShown(context)
        prefs.edit().putBoolean(LEAN_FOLLOW_SYSTEM_DISPLAY, true).apply()
    }

    private fun clearStoredKeyboardHeight(prefs: android.content.SharedPreferences) {
        val editor = prefs.edit()
        prefs.all.keys.filter {
            it == "keyboard_height_dp" || it == "keyboard_height_dp_landscape" ||
                it.startsWith("keyboard_height_dp_sw") || it.startsWith("keyboard_height_dp_landscape_sw") ||
                it == "keyboard_height_screen" || it == "keyboard_height_screen_landscape"
        }.forEach { editor.remove(it) }
        editor.apply()
    }

    private fun stripLeanCapabilities(context: Context) {
        // 能力已永久删除；工具栏旧 id 在 migrateLeanEdition 里剥掉。
        ModelAutoUpdater.setEnabled(context, false)
    }

    private const val LEAN_MIGRATED = "lean_edition_migrated_v3"
    private const val LEAN_FOLLOW_SYSTEM_DISPLAY = "lean_follow_system_display_v1"
    private const val ELDER_CANDIDATE_SP = 24
    private const val ELDER_HEIGHT_PERCENT = 40

    /** 语音已删除；保留空串以免安装器旧分支崩溃。 */
    fun voiceModel(@Suppress("UNUSED_PARAMETER") context: Context): String = ""

    fun supportsRefinement(lowRam: Boolean, memoryBytes: Long, cores: Int): Boolean =
        !lowRam && memoryBytes >= 6L * 1024 * 1024 * 1024 && cores >= 4

    fun supportsRefinement(context: Context): Boolean {
        return DeviceModelProfiles.choose(DeviceCapabilityProbe.read(context)).tier == DeviceModelTier.ENHANCED
    }
}
