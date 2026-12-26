package com.kingzcheung.xime.commitsync

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.PowerManager
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 只上传有变动的「按天」文件；间隔随当天文件大小拉长。
 * 灭屏不传；亮屏后再试；不拉取、不合并。
 *
 * ## 调度逻辑
 *
 * 1. **何时入队**：本地写出新记录后 [notifyDirty]；进程启动 [start]；屏幕亮起 [onScreenOn]。
 * 2. **灭屏不传**：`PowerManager.isInteractive == false` 时不发起 PUT，省流量/避免后台无谓失败。
 * 3. **亮屏续传**：灭屏期间积压的 dirty 不会丢（仍在 prefs / 本地文件）。收到 `ACTION_SCREEN_ON`
 *    后若仍有 pending/dirty，再跑一次与 [notifyDirty] 相同的延迟上传，不必等用户再打字。
 * 4. **何时真正 PUT**：未在退避；有 pending 或 dirty；且「满 40 条」或「距上次成功已超过自适应间隔」。
 * 5. **失败**：指数退避；成功清 pending、清已传 dirty 天、重置退避。
 */
object CommitSyncScheduler {
    private const val TAG = "CommitSyncScheduler"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    @Volatile private var started = false
    private var uploadJob: Job? = null
    private var screenReceiver: BroadcastReceiver? = null

    fun start(context: Context) {
        val app = context.applicationContext
        started = true
        registerScreenOn(app)
        if (isInteractive(app)) scope.launch { maybeUpload(app) }
    }

    fun notifyDirty(context: Context) {
        val app = context.applicationContext
        if (!started) {
            started = true
            registerScreenOn(app)
        }
        scheduleUpload(app)
    }

    /** 亮屏：有待传内容则按间隔再试（不必等下一次上屏）。 */
    private fun onScreenOn(context: Context) {
        val app = context.applicationContext
        if (!started) return
        val pending = CommitSyncPrefs.pendingCount(app)
        val dirty = CommitSyncPrefs.dirtyDays(app).isNotEmpty()
        if (pending == 0 && !dirty) return
        Log.d(TAG, "screen on → retry upload (pending=$pending dirty=$dirty)")
        scheduleUpload(app)
    }

    private fun scheduleUpload(app: Context) {
        if (!isInteractive(app)) return
        uploadJob?.cancel()
        uploadJob = scope.launch {
            val pending = CommitSyncPrefs.pendingCount(app)
            val interval = uploadInterval(app)
            val last = CommitSyncPrefs.lastUploadMs(app)
            val waitBatch = if (pending >= CommitSyncConfig.UPLOAD_BATCH_COUNT) 0L else interval
            val since = System.currentTimeMillis() - last
            val waitTime = (interval - since).coerceAtLeast(0L)
            delay(minOf(waitBatch, waitTime).coerceAtMost(interval))
            maybeUpload(app)
        }
    }

    private fun registerScreenOn(app: Context) {
        if (screenReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action == Intent.ACTION_SCREEN_ON) {
                    onScreenOn(app)
                }
            }
        }
        screenReceiver = receiver
        ContextCompat.registerReceiver(
            app,
            receiver,
            IntentFilter(Intent.ACTION_SCREEN_ON),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    private fun uploadInterval(context: Context): Long =
        CommitSyncConfig.uploadIntervalMs(CommitRecordStore.todayFileBytes(context))

    private fun isInteractive(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
        return pm.isInteractive
    }

    private fun hasNetwork(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private suspend fun maybeUpload(context: Context) {
        mutex.withLock {
            if (!isInteractive(context)) return@withLock
            if (CommitSyncPrefs.inBackoff(context)) return@withLock
            val pending = CommitSyncPrefs.pendingCount(context)
            val dirty = CommitSyncPrefs.dirtyDays(context).isNotEmpty()
            if (pending == 0 && !dirty) return@withLock
            val interval = uploadInterval(context)
            val since = System.currentTimeMillis() - CommitSyncPrefs.lastUploadMs(context)
            val due = pending >= CommitSyncConfig.UPLOAD_BATCH_COUNT ||
                ((pending > 0 || dirty) && since >= interval)
            if (!due) return@withLock
            if (!hasNetwork(context)) return@withLock
            if (ensureDir(context) == null) return@withLock

            val blobs = CommitRecordStore.prepareUploadBlobs(context)
            if (blobs.isEmpty()) {
                CommitSyncPrefs.clearPending(context)
                return@withLock
            }

            val brand = CommitSyncPrefs.fileModelLabel()
            val deviceId = CommitSyncPrefs.deviceId(context)
            var allOk = true
            var totalBytes = 0
            val uploaded = ArrayList<String>()
            for (blob in blobs) {
                val url = CommitSyncConfig.remoteFileUrl(brand, deviceId, blob.day)
                when (val r = WebDavClient.put(url, blob.bytes)) {
                    is WebDavResult.Ok -> {
                        uploaded += blob.day
                        totalBytes += blob.bytes.size
                        Log.i(TAG, "upload ok day=${blob.day} (${blob.bytes.size} B)")
                    }
                    else -> {
                        allOk = false
                        Log.w(TAG, "upload failed day=${blob.day}: $r")
                        break
                    }
                }
            }
            if (uploaded.isNotEmpty()) {
                CommitSyncPrefs.clearDirtyDays(context, uploaded)
            }
            val now = System.currentTimeMillis()
            if (allOk) {
                CommitSyncPrefs.clearPending(context)
                CommitSyncPrefs.setLastUploadMs(context, now)
                CommitSyncPrefs.noteSuccess(
                    context,
                    detail = "${uploaded.size} 天 · ${CommitSyncStatus.formatBytes(totalBytes.toLong())}",
                )
                pruneRemoteOldFiles(deviceId)
                val next = CommitSyncConfig.uploadIntervalMs(CommitRecordStore.todayFileBytes(context))
                Log.i(TAG, "upload batch ok (${uploaded.size} days, $totalBytes B, next≤${next / 60_000L}min)")
            } else {
                CommitSyncPrefs.setLastUploadMs(context, now)
                CommitSyncPrefs.noteFailure(
                    context,
                    now = now,
                    detail = "已传 ${uploaded.size}/${blobs.size} 天后失败",
                )
            }
        }
    }

    /**
     * 删除本机在云端超过 [CommitSyncConfig.RETENTION_DAYS] 的按天文件（尽力而为，失败不影响上传结果）。
     * 只动文件名含本机 [deviceId] 的对象，不动其它设备。
     */
    private fun pruneRemoteOldFiles(deviceId: String) {
        val minDay = CommitSyncConfig.dayKey(System.currentTimeMillis() - CommitSyncConfig.RETENTION_MS)
        when (val listed = WebDavClient.listRecordUrls()) {
            is WebDavResult.Ok -> {
                var removed = 0
                for (url in listed.value) {
                    val name = url.trimEnd('/').substringAfterLast('/')
                    if (!name.contains(deviceId)) continue
                    val day = CommitSyncConfig.dayFromFileName(name)
                    if (day != null) {
                        if (day >= minDay) continue
                    } else {
                        // 旧版无日期：records_*_<deviceId>.json.enc → 已迁移按天后可删
                        val base = name.removeSuffix(CommitSyncConfig.FILE_SUFFIX)
                        if (!base.endsWith("_$deviceId") && base != CommitSyncConfig.FILE_PREFIX + deviceId) continue
                    }
                    when (WebDavClient.delete(url)) {
                        is WebDavResult.Ok -> removed++
                        else -> Unit
                    }
                }
                if (removed > 0) Log.i(TAG, "pruned $removed remote file(s) before $minDay")
            }
            else -> Log.d(TAG, "remote prune skipped: $listed")
        }
    }

    /** 设置页「立即上传」：忽略间隔，仍尊重亮屏 / 退避 / 网络。 */
    fun uploadNow(context: Context) {
        val app = context.applicationContext
        if (!started) {
            started = true
            registerScreenOn(app)
        }
        uploadJob?.cancel()
        uploadJob = scope.launch { forceUpload(app) }
    }

    private suspend fun forceUpload(context: Context) {
        mutex.withLock {
            if (!isInteractive(context)) return@withLock
            if (CommitSyncPrefs.inBackoff(context)) return@withLock
            if (!hasNetwork(context)) {
                CommitSyncPrefs.noteFailure(context, detail = "无网络")
                return@withLock
            }
            if (ensureDir(context) == null) return@withLock
            val blobs = CommitRecordStore.prepareUploadBlobs(context)
            if (blobs.isEmpty()) {
                CommitSyncPrefs.clearPending(context)
                CommitSyncPrefs.noteSuccess(context, detail = "无待传内容")
                return@withLock
            }
            val brand = CommitSyncPrefs.fileModelLabel()
            val deviceId = CommitSyncPrefs.deviceId(context)
            var allOk = true
            var totalBytes = 0
            val uploaded = ArrayList<String>()
            for (blob in blobs) {
                val url = CommitSyncConfig.remoteFileUrl(brand, deviceId, blob.day)
                when (val r = WebDavClient.put(url, blob.bytes)) {
                    is WebDavResult.Ok -> {
                        uploaded += blob.day
                        totalBytes += blob.bytes.size
                    }
                    else -> {
                        allOk = false
                        Log.w(TAG, "uploadNow failed day=${blob.day}: $r")
                        break
                    }
                }
            }
            if (uploaded.isNotEmpty()) CommitSyncPrefs.clearDirtyDays(context, uploaded)
            val now = System.currentTimeMillis()
            CommitSyncPrefs.setLastUploadMs(context, now)
            if (allOk) {
                CommitSyncPrefs.clearPending(context)
                CommitSyncPrefs.noteSuccess(
                    context,
                    detail = "${uploaded.size} 天 · ${CommitSyncStatus.formatBytes(totalBytes.toLong())}",
                )
                pruneRemoteOldFiles(deviceId)
            } else {
                CommitSyncPrefs.noteFailure(
                    context,
                    now = now,
                    detail = "已传 ${uploaded.size}/${blobs.size} 天后失败",
                )
            }
        }
    }

    private fun ensureDir(context: Context): Unit? {
        if (CommitSyncPrefs.remoteDirReady(context)) return Unit
        return when (val r = WebDavClient.mkcol()) {
            is WebDavResult.Ok -> {
                CommitSyncPrefs.setRemoteDirReady(context, true)
                Unit
            }
            else -> {
                Log.w(TAG, "mkcol failed: $r")
                CommitSyncPrefs.noteFailure(context, detail = "创建远端目录失败")
                null
            }
        }
    }
}
