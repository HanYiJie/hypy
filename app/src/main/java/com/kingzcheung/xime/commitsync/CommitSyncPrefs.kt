package com.kingzcheung.xime.commitsync

import android.content.Context
import java.util.UUID

/** deviceId / nickname / 调度退避状态。无同步开关——始终同步。 */
object CommitSyncPrefs {
    private const val PREFS = "commitsync"
    private const val KEY_DEVICE_ID = "device_id"
    private const val KEY_PENDING = "pending_since_upload"
    private const val KEY_DIRTY_DAYS = "dirty_days"
    private const val KEY_LAST_UPLOAD = "last_upload_ms"
    private const val KEY_LAST_OK = "last_ok"
    private const val KEY_LAST_DETAIL = "last_detail"
    private const val KEY_BACKOFF_UNTIL = "backoff_until_ms"
    private const val KEY_BACKOFF_MS = "backoff_ms"
    private const val KEY_DIR_READY = "remote_dir_ready"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun deviceId(context: Context): String {
        val p = prefs(context)
        val existing = p.getString(KEY_DEVICE_ID, null)
        if (!existing.isNullOrBlank()) return existing
        val id = UUID.randomUUID().toString().replace("-", "").take(8)
        p.edit().putString(KEY_DEVICE_ID, id).apply()
        return id
    }

    /** 品牌（MANUFACTURER，空白则 BRAND）。 */
    fun deviceBrand(): String {
        val mfr = android.os.Build.MANUFACTURER?.trim().orEmpty()
        val brand = android.os.Build.BRAND?.trim().orEmpty()
        val raw = when {
            mfr.isNotEmpty() -> mfr
            brand.isNotEmpty() -> brand
            else -> "device"
        }
        // 首字母大写其余小写：XIAOMI → Xiaomi（常见厂商字段全大写）
        return raw.lowercase().replaceFirstChar { it.titlecase() }
    }

    /** 系统设备型号（可能重复）。 */
    fun deviceModel(): String =
        android.os.Build.MODEL?.takeIf { it.isNotBlank() } ?: "device"

    /**
     * 展示名 / 密文 nickname：品牌-型号-短id，同型号两台机也能区分。
     * 例：`Xiaomi-24129PN74C-a1b2c3d4`
     */
    fun displayName(context: Context): String =
        deviceBrand() + "-" + deviceModel() + "-" + deviceId(context)

    /** 远端文件名用的型号段：品牌_型号（再经 sanitize）。 */
    fun fileModelLabel(): String = deviceBrand() + "_" + deviceModel()

    fun pendingCount(context: Context): Int = prefs(context).getInt(KEY_PENDING, 0)

    fun addPending(context: Context, n: Int = 1) {
        val p = prefs(context)
        p.edit().putInt(KEY_PENDING, (p.getInt(KEY_PENDING, 0) + n).coerceAtLeast(0)).apply()
    }

    fun clearPending(context: Context) {
        prefs(context).edit().putInt(KEY_PENDING, 0).apply()
    }

    fun dirtyDays(context: Context): Set<String> {
        val raw = prefs(context).getString(KEY_DIRTY_DAYS, "").orEmpty()
        if (raw.isBlank()) return emptySet()
        return raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    }

    fun markDirtyDay(context: Context, day: String) {
        if (day.isBlank()) return
        val cur = dirtyDays(context).toMutableSet()
        if (!cur.add(day)) return
        prefs(context).edit().putString(KEY_DIRTY_DAYS, cur.sorted().joinToString(",")).apply()
    }

    fun clearDirtyDay(context: Context, day: String) {
        val cur = dirtyDays(context).toMutableSet()
        if (!cur.remove(day)) return
        prefs(context).edit().putString(KEY_DIRTY_DAYS, cur.sorted().joinToString(",")).apply()
    }

    fun clearDirtyDays(context: Context, days: Collection<String>) {
        if (days.isEmpty()) return
        val cur = dirtyDays(context).toMutableSet()
        cur.removeAll(days.toSet())
        prefs(context).edit().putString(KEY_DIRTY_DAYS, cur.sorted().joinToString(",")).apply()
    }

    fun lastUploadMs(context: Context): Long = prefs(context).getLong(KEY_LAST_UPLOAD, 0L)
    fun setLastUploadMs(context: Context, ms: Long) {
        prefs(context).edit().putLong(KEY_LAST_UPLOAD, ms).apply()
    }

    /** 最近一次上传是否成功；从未传过为 null。 */
    fun lastOk(context: Context): Boolean? {
        val p = prefs(context)
        if (!p.contains(KEY_LAST_OK)) return null
        return p.getBoolean(KEY_LAST_OK, false)
    }

    fun lastDetail(context: Context): String =
        prefs(context).getString(KEY_LAST_DETAIL, "").orEmpty()

    fun backoffUntilMs(context: Context): Long = prefs(context).getLong(KEY_BACKOFF_UNTIL, 0L)
    fun backoffMs(context: Context): Long =
        prefs(context).getLong(KEY_BACKOFF_MS, CommitSyncConfig.BACKOFF_INITIAL_MS)

    fun noteSuccess(context: Context, detail: String = "") {
        prefs(context).edit()
            .putLong(KEY_BACKOFF_UNTIL, 0L)
            .putLong(KEY_BACKOFF_MS, CommitSyncConfig.BACKOFF_INITIAL_MS)
            .putBoolean(KEY_LAST_OK, true)
            .putString(KEY_LAST_DETAIL, detail)
            .apply()
    }

    fun noteFailure(context: Context, now: Long = System.currentTimeMillis(), detail: String = "") {
        val next = (backoffMs(context) * 2).coerceAtMost(CommitSyncConfig.BACKOFF_MAX_MS)
            .coerceAtLeast(CommitSyncConfig.BACKOFF_INITIAL_MS)
        prefs(context).edit()
            .putLong(KEY_BACKOFF_MS, next)
            .putLong(KEY_BACKOFF_UNTIL, now + next)
            .putBoolean(KEY_LAST_OK, false)
            .putString(KEY_LAST_DETAIL, detail.ifBlank { "上传失败" })
            .apply()
    }

    fun inBackoff(context: Context, now: Long = System.currentTimeMillis()): Boolean =
        now < backoffUntilMs(context)

    fun remoteDirReady(context: Context): Boolean = prefs(context).getBoolean(KEY_DIR_READY, false)
    fun setRemoteDirReady(context: Context, ready: Boolean) {
        prefs(context).edit().putBoolean(KEY_DIR_READY, ready).apply()
    }
}
