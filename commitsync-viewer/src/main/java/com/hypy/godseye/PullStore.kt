package com.hypy.godseye

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 上帝之眼拉取摘要（与输入法 [CommitSyncStatus] 字段对齐：时间 / 成败 / 数量）。
 */
object PullStore {
    private const val PREFS = "godseye_pull"
    private const val KEY_MS = "last_ms"
    private const val KEY_OK = "last_ok"
    private const val KEY_DETAIL = "last_detail"
    private const val KEY_DEVICES = "last_devices"
    private const val KEY_ITEMS = "last_items"
    private const val KEY_FILES = "last_files"
    private const val KEY_SKIPPED = "last_skipped"

    private val stampFmt = ThreadLocal.withInitial {
        SimpleDateFormat("MM-dd HH:mm", Locale.CHINA)
    }

    data class Snapshot(
        val lastMs: Long,
        val lastOk: Boolean?,
        val detail: String,
        val devices: Int,
        val items: Int,
        val files: Int,
        val skipped: Int,
    )

    fun snapshot(context: Context): Snapshot {
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val ok = if (p.contains(KEY_OK)) p.getBoolean(KEY_OK, false) else null
        return Snapshot(
            lastMs = p.getLong(KEY_MS, 0L),
            lastOk = ok,
            detail = p.getString(KEY_DETAIL, "").orEmpty(),
            devices = p.getInt(KEY_DEVICES, 0),
            items = p.getInt(KEY_ITEMS, 0),
            files = p.getInt(KEY_FILES, 0),
            skipped = p.getInt(KEY_SKIPPED, 0),
        )
    }

    fun noteSuccess(
        context: Context,
        devices: Int,
        items: Int,
        files: Int,
        skipped: Int,
        detail: String,
    ) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong(KEY_MS, System.currentTimeMillis())
            .putBoolean(KEY_OK, true)
            .putString(KEY_DETAIL, detail)
            .putInt(KEY_DEVICES, devices)
            .putInt(KEY_ITEMS, items)
            .putInt(KEY_FILES, files)
            .putInt(KEY_SKIPPED, skipped)
            .apply()
    }

    fun noteFailure(context: Context, detail: String) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong(KEY_MS, System.currentTimeMillis())
            .putBoolean(KEY_OK, false)
            .putString(KEY_DETAIL, detail)
            .apply()
    }

    /** 冷启动 / 空状态一行。 */
    fun shortLine(context: Context): String {
        val s = snapshot(context)
        if (s.lastMs <= 0L) return "点「拉取」从坚果云载入记录"
        val when_ = "上次 ${stampFmt.get()!!.format(Date(s.lastMs))}"
        return when (s.lastOk) {
            true -> {
                val skip = if (s.skipped > 0) "，跳过 ${s.skipped}" else ""
                "$when_ · 成功 · ${s.devices} 台 · ${s.items} 条$skip"
            }
            false -> "$when_ · 失败 · ${s.detail.ifBlank { "拉取失败" }}"
            null -> when_
        }
    }
}
