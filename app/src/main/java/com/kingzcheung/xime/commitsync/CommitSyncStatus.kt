package com.kingzcheung.xime.commitsync

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 输入法端上屏同步状态文案（与上帝之眼拉取状态字段对齐：时间 / 成败 / 条数或待传）。
 * 无开关——只读诊断。
 */
object CommitSyncStatus {
    private val stampFmt = ThreadLocal.withInitial {
        SimpleDateFormat("MM-dd HH:mm", Locale.CHINA)
    }

    data class Snapshot(
        val deviceLabel: String,
        val pending: Int,
        val dirtyDays: Int,
        val lastUploadMs: Long,
        val lastOk: Boolean?,
        val lastDetail: String,
        val inBackoff: Boolean,
        val backoffUntilMs: Long,
        val localBytesToday: Long,
    )

    fun snapshot(context: Context): Snapshot {
        val app = context.applicationContext
        return Snapshot(
            deviceLabel = CommitSyncPrefs.displayName(app),
            pending = CommitSyncPrefs.pendingCount(app),
            dirtyDays = CommitSyncPrefs.dirtyDays(app).size,
            lastUploadMs = CommitSyncPrefs.lastUploadMs(app),
            lastOk = CommitSyncPrefs.lastOk(app),
            lastDetail = CommitSyncPrefs.lastDetail(app),
            inBackoff = CommitSyncPrefs.inBackoff(app),
            backoffUntilMs = CommitSyncPrefs.backoffUntilMs(app),
            localBytesToday = CommitRecordStore.todayFileBytes(app),
        )
    }

    /** 关于页副标题一行。 */
    fun shortLine(context: Context): String {
        val s = snapshot(context)
        val when_ = if (s.lastUploadMs <= 0L) "尚未上传" else "上次 ${stampFmt.get()!!.format(Date(s.lastUploadMs))}"
        val result = when (s.lastOk) {
            true -> "成功"
            false -> "失败"
            null -> ""
        }
        val pending = if (s.pending > 0 || s.dirtyDays > 0) {
            " · 待传 ${s.pending} 条 / ${s.dirtyDays} 天"
        } else {
            " · 无待传"
        }
        return listOf(when_, result).filter { it.isNotEmpty() }.joinToString(" · ") + pending
    }

    fun formatStamp(ms: Long): String =
        if (ms <= 0L) "—" else stampFmt.get()!!.format(Date(ms))

    fun formatBytes(n: Long): String = when {
        n < 1024 -> "$n B"
        n < 1024 * 1024 -> "%.1f KB".format(n / 1024.0)
        else -> "%.1f MB".format(n / (1024.0 * 1024.0))
    }
}
