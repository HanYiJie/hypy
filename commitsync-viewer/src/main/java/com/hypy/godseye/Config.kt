package com.hypy.godseye

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object Config {
    const val HOST = "dav.jianguoyun.com"
    const val BASE_URL = "https://dav.jianguoyun.com/dav/"
    const val REMOTE_DIR = "ime_records/"
    const val FILE_PREFIX = "records_"
    const val FILE_SUFFIX = ".json.enc"
    /**
     * **查看端展示**再合并：把已落盘、间隔极短的 commit 粘成一句，方便扫读。
     * 输入法写盘前合并是 2s（CommitSyncConfig.COALESCE_GAP_MS），勿与此混用。
     */
    const val DISPLAY_COALESCE_GAP_MS = 320L
    /** @deprecated 用 [DISPLAY_COALESCE_GAP_MS]；保留旧名以免漏改调用点。 */
    const val COALESCE_GAP_MS = DISPLAY_COALESCE_GAP_MS
    /** 默认拉取/保留窗口（天）；与输入法端按天文件一致。 */
    const val RETENTION_DAYS = 7
    const val DEFAULT_RANGE_MS = RETENTION_DAYS * 24L * 60 * 60 * 1000

    fun remoteDirUrl(): String = BASE_URL.trimEnd('/') + "/" + REMOTE_DIR.trim('/') + "/"

    fun isAllowedHost(host: String?): Boolean =
        host != null && host.equals(HOST, ignoreCase = true)

    private val dayFmt = ThreadLocal.withInitial {
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getDefault()
        }
    }

    fun dayKey(ts: Long = System.currentTimeMillis()): String =
        dayFmt.get()!!.format(Date(ts))

    fun minRetentionDay(): String =
        dayKey(System.currentTimeMillis() - DEFAULT_RANGE_MS)

    /** 按天文件名里的日期；旧版无日期返回 null（与输入法 CommitSyncConfig 一致）。 */
    fun dayFromFileName(name: String): String? {
        val base = name.removeSuffix(FILE_SUFFIX)
        if (!base.startsWith(FILE_PREFIX)) return null
        val day = base.substringAfterLast('_', "")
        return if (day.matches(Regex("""\d{4}-\d{2}-\d{2}"""))) day else null
    }
}
