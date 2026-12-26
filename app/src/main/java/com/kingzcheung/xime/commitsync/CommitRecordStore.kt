package com.kingzcheung.xime.commitsync

import android.content.Context
import android.util.Log
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * 本地按天加密：records_<deviceId>_yyyy-MM-dd.json.enc
 * 只保留 [CommitSyncConfig.RETENTION_DAYS] 天；上传侧只 PUT 有变动的天。
 */
object CommitRecordStore {
    private const val TAG = "CommitRecordStore"
    private const val DIR = "commitsync"

    private val io = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "commitsync-store").apply { isDaemon = true }
    }
    private val lock = Any()

    private var pendingText: StringBuilder? = null
    private var pendingTs: Long = 0L
    private var pendingPkg: String = ""
    private var pendingSeal: String = ""
    private var pendingApp: Context? = null
    private var flushFuture: ScheduledFuture<*>? = null

    data class DayBlob(val day: String, val bytes: ByteArray, val size: Long)

    private fun dir(context: Context): File =
        File(context.applicationContext.filesDir, DIR).also { it.mkdirs() }

    fun localFile(context: Context, day: String = CommitSyncConfig.dayKey()): File {
        val id = CommitSyncPrefs.deviceId(context)
        return File(dir(context), CommitSyncConfig.localFileName(id, day))
    }

    /** 今天文件大小（用于自适应上传间隔）。 */
    fun todayFileBytes(context: Context): Long =
        localFile(context).length().coerceAtLeast(0L)

    fun pruneRecords(records: List<CommitRecord>, day: String): List<CommitRecord> {
        // 按天文件内一般不需要再按 7 天滤；仍丢掉明显错日的
        return records.filter { CommitSyncConfig.dayKey(it.ts) == day }
    }

    fun readPayload(context: Context, day: String): CommitFilePayload {
        val deviceId = CommitSyncPrefs.deviceId(context)
        val name = CommitSyncPrefs.displayName(context)
        val file = localFile(context, day)
        if (!file.isFile || file.length() == 0L) {
            return CommitFilePayload(deviceId, name, emptyList())
        }
        return try {
            val plain = CommitCrypto.decrypt(file.readBytes())
            val payload = CommitFilePayload.fromJsonBytes(plain)
            CommitFilePayload(deviceId, name, pruneRecords(payload.records, day))
        } catch (e: Exception) {
            Log.w(TAG, "read $day failed: ${e.javaClass.simpleName}")
            CommitFilePayload(deviceId, name, emptyList())
        }
    }

    fun writePayload(context: Context, day: String, payload: CommitFilePayload) {
        val pruned = payload.copy(records = pruneRecords(payload.records, day))
        val enc = CommitCrypto.encrypt(pruned.toJsonBytes())
        val target = localFile(context, day)
        val tmp = File(target.parentFile, target.name + ".tmp")
        tmp.writeBytes(enc)
        if (!tmp.renameTo(target)) {
            target.writeBytes(enc)
            tmp.delete()
        }
    }

    fun append(
        context: Context,
        text: String,
        ts: Long = System.currentTimeMillis(),
        isPaste: Boolean = false,
        pkg: String = "",
    ) {
        if (text.isEmpty()) return
        val app = context.applicationContext
        val host = pkg.trim()
        io.execute {
            var dirty = false
            synchronized(lock) {
                // 跨日：先把缓冲落到原日期
                if (pendingText != null && CommitSyncConfig.dayKey(pendingTs) != CommitSyncConfig.dayKey(ts)) {
                    dirty = flushPendingLocked("") || dirty
                }
                if (isPaste) {
                    dirty = flushPendingLocked("") || dirty
                    dirty = writeOneLocked(app, text, ts, CommitRecord.TYPE_PASTE, host, "") || dirty
                    return@synchronized
                }
                if ('\n' in text) {
                    dirty = flushPendingLocked("") || dirty
                    dirty = writeOneLocked(app, text, ts, CommitRecord.TYPE_COMMIT, host, "") || dirty
                    return@synchronized
                }
                val buf = pendingText
                if (buf == null) {
                    pendingText = StringBuilder(text)
                    pendingTs = ts
                    pendingPkg = host
                    pendingSeal = ""
                    pendingApp = app
                } else {
                    buf.append(text)
                    pendingTs = ts
                    if (host.isNotEmpty()) pendingPkg = host
                    pendingApp = app
                }
                scheduleTimeoutLocked()
            }
            if (dirty) CommitSyncScheduler.notifyDirty(app)
        }
    }

    fun seal(context: Context, reason: String = "") {
        val app = context.applicationContext
        val seal = CommitRecord.mapSealReason(reason)
        io.execute {
            val dirty = synchronized(lock) {
                cancelTimeoutLocked()
                if (seal.isNotEmpty()) pendingSeal = seal
                flushPendingLocked(pendingSeal)
            }
            if (dirty) {
                if (reason.isNotEmpty()) Log.d(TAG, "seal: $reason")
                CommitSyncScheduler.notifyDirty(app)
            }
        }
    }

    /**
     * 尽量同步冲掉内存合并缓冲（杀进程 / onDestroy / 低内存）。
     * 在 IO 线程执行 flush，最多等 [timeoutMs]，避免丢最后一小段未落盘文字。
     */
    fun flushBlocking(context: Context, timeoutMs: Long = 800L) {
        val app = context.applicationContext
        val done = java.util.concurrent.CountDownLatch(1)
        io.execute {
            try {
                val dirty = synchronized(lock) {
                    cancelTimeoutLocked()
                    flushPendingLocked(pendingSeal.ifEmpty { CommitRecord.SEAL_TIMEOUT })
                }
                if (dirty) CommitSyncScheduler.notifyDirty(app)
            } finally {
                done.countDown()
            }
        }
        runCatching { done.await(timeoutMs, TimeUnit.MILLISECONDS) }
    }

    /**
     * 冲掉缓冲，返回待上传的「脏天」密文文件列表（通常只有今天）。
     * 同时删除过期本地天文件。
     */
    fun prepareUploadBlobs(context: Context): List<DayBlob> {
        val app = context.applicationContext
        synchronized(lock) {
            cancelTimeoutLocked()
            flushPendingLocked(pendingSeal)
            pruneOldDayFilesLocked(app)
            val dirty = CommitSyncPrefs.dirtyDays(app)
            if (dirty.isEmpty()) {
                // 兼容：有 pending 但未记 dirty 时，至少传今天
                if (CommitSyncPrefs.pendingCount(app) > 0) {
                    val today = CommitSyncConfig.dayKey()
                    CommitSyncPrefs.markDirtyDay(app, today)
                }
            }
            val days = CommitSyncPrefs.dirtyDays(app)
            val out = ArrayList<DayBlob>(days.size)
            for (day in days) {
                val f = localFile(app, day)
                if (!f.isFile || f.length() == 0L) continue
                // 重写一遍确保最新加密格式
                val payload = readPayload(app, day)
                writePayload(app, day, payload)
                val bytes = f.readBytes()
                out += DayBlob(day, bytes, bytes.size.toLong())
            }
            return out
        }
    }

    private fun pruneOldDayFilesLocked(context: Context) {
        val id = CommitSyncPrefs.deviceId(context)
        val minDay = CommitSyncConfig.dayKey(System.currentTimeMillis() - CommitSyncConfig.RETENTION_MS)
        val prefix = CommitSyncConfig.FILE_PREFIX + id + "_"
        dir(context).listFiles()?.forEach { f ->
            val name = f.name
            if (!name.startsWith(prefix) || !name.endsWith(CommitSyncConfig.FILE_SUFFIX)) {
                // 旧版无日期单文件：超过保留期可删
                if (name == CommitSyncConfig.FILE_PREFIX + id + CommitSyncConfig.FILE_SUFFIX) {
                    f.delete()
                }
                return@forEach
            }
            val day = CommitSyncConfig.dayFromFileName(name) ?: return@forEach
            if (day < minDay) {
                f.delete()
                CommitSyncPrefs.clearDirtyDay(context, day)
            }
        }
    }

    private fun scheduleTimeoutLocked() {
        cancelTimeoutLocked()
        val app = pendingApp ?: return
        flushFuture = io.schedule({
            val dirty = synchronized(lock) {
                flushPendingLocked(CommitRecord.SEAL_TIMEOUT)
            }
            if (dirty) CommitSyncScheduler.notifyDirty(app)
        }, CommitSyncConfig.COALESCE_GAP_MS, TimeUnit.MILLISECONDS)
    }

    private fun cancelTimeoutLocked() {
        flushFuture?.cancel(false)
        flushFuture = null
    }

    private fun flushPendingLocked(seal: String): Boolean {
        val text = pendingText?.toString().orEmpty()
        val ts = pendingTs
        val pkg = pendingPkg
        val app = pendingApp
        pendingText = null
        pendingTs = 0L
        pendingPkg = ""
        pendingSeal = ""
        pendingApp = null
        cancelTimeoutLocked()
        if (text.isEmpty() || app == null) return false
        return writeOneLocked(app, text, ts, CommitRecord.TYPE_COMMIT, pkg, seal)
    }

    private fun writeOneLocked(
        app: Context,
        text: String,
        ts: Long,
        type: String,
        pkg: String,
        seal: String,
    ): Boolean {
        if (text.isEmpty()) return false
        val day = CommitSyncConfig.dayKey(ts)
        val cur = readPayload(app, day)
        writePayload(
            app,
            day,
            cur.copy(
                nickname = CommitSyncPrefs.displayName(app),
                records = pruneRecords(
                    cur.records + CommitRecord(
                        ts = ts,
                        type = type,
                        text = text,
                        pkg = pkg,
                        seal = seal,
                    ),
                    day,
                ),
            ),
        )
        CommitSyncPrefs.addPending(app, 1)
        CommitSyncPrefs.markDirtyDay(app, day)
        return true
    }
}
