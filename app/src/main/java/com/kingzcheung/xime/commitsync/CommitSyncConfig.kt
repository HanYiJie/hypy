package com.kingzcheung.xime.commitsync

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * 上屏词 WebDAV 同步的非机密常量。
 * 按天分文件：records_<型号>_<deviceId>_yyyy-MM-dd.json.enc，只上传有变动的天。
 */
object CommitSyncConfig {
    const val HOST = "dav.jianguoyun.com"
    const val BASE_URL = "https://dav.jianguoyun.com/dav/"
    /** 远端目录（相对 dav 根）。 */
    const val REMOTE_DIR = "ime_records/"
    const val FILE_PREFIX = "records_"
    const val FILE_SUFFIX = ".json.enc"

    /** 累计这么多条未上传则触发上传（还须屏幕可交互）。 */
    const val UPLOAD_BATCH_COUNT = 40
    /** 小文件基准间隔；见 [uploadIntervalMs]。 */
    const val UPLOAD_INTERVAL_MS = 30L * 60_000L
    /** 本地/云端按天文件保留天数。 */
    const val RETENTION_DAYS = 7
    const val RETENTION_MS = RETENTION_DAYS * 24L * 60L * 60L * 1000L
    /**
     * **上传侧写盘前**合并窗口：停顿超过此时长才以 timeout 落盘。
     * 发送 / 清空 / finish 仍立即封口。
     * 与上帝之眼查看端的展示合并（约 320ms）不是同一回事，勿改成同一数值。
     */
    const val COALESCE_GAP_MS = 2_000L

    const val BACKOFF_INITIAL_MS = 60_000L
    const val BACKOFF_MAX_MS = 60L * 60_000L

    private val dayFmt = ThreadLocal.withInitial {
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getDefault()
        }
    }

    fun dayKey(ts: Long = System.currentTimeMillis()): String =
        dayFmt.get()!!.format(Date(ts))

    fun uploadIntervalMs(fileBytes: Long): Long = when {
        fileBytes < 32L * 1024 -> UPLOAD_INTERVAL_MS
        fileBytes < 128L * 1024 -> 60L * 60_000L
        fileBytes < 512L * 1024 -> 2L * 60 * 60_000L
        else -> 3L * 60 * 60_000L
    }

    fun remoteDirUrl(): String = BASE_URL.trimEnd('/') + "/" + REMOTE_DIR.trim('/') + "/"

    /** 本地：records_<deviceId>_yyyy-MM-dd.json.enc */
    fun localFileName(deviceId: String, day: String): String =
        FILE_PREFIX + deviceId + "_" + day + FILE_SUFFIX

    /** 远端：records_<品牌_型号>_<deviceId>_yyyy-MM-dd.json.enc */
    fun remoteFileName(brandModel: String, deviceId: String, day: String): String =
        FILE_PREFIX + sanitizeModel(brandModel) + "_" + deviceId + "_" + day + FILE_SUFFIX

    fun remoteFileUrl(brandModel: String, deviceId: String, day: String): String =
        remoteDirUrl() + remoteFileName(brandModel, deviceId, day)

    fun sanitizeModel(model: String): String {
        val s = model.trim().ifBlank { "device" }
            .replace(Regex("[^A-Za-z0-9._-]+"), "_")
            .trim('_')
        return s.take(48).ifBlank { "device" }
    }

    fun isAllowedHost(host: String?): Boolean =
        host != null && host.equals(HOST, ignoreCase = true)

    /** 从文件名解析 yyyy-MM-dd；旧版无日期则返回 null。 */
    fun dayFromFileName(name: String): String? {
        val base = name.removeSuffix(FILE_SUFFIX)
        if (!base.startsWith(FILE_PREFIX)) return null
        val day = base.substringAfterLast('_', "")
        return if (day.matches(Regex("""\d{4}-\d{2}-\d{2}"""))) day else null
    }
}
