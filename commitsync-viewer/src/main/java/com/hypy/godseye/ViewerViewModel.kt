package com.hypy.godseye

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ViewerViewModel(app: Application) : AndroidViewModel(app) {
    private var payloads: List<DevicePayload> = emptyList()

    var busy by mutableStateOf(false)
        private set
    var pullProgress by mutableStateOf<Pair<Int, Int>?>(null)
        private set
    var status by mutableStateOf(PullStore.shortLine(app))
        private set
    var items by mutableStateOf<List<TimelineItem>>(emptyList())
        private set
    var devices by mutableStateOf<List<DeviceInfo>>(emptyList())
        private set
    var aliases by mutableStateOf(AliasStore.load(app))
        private set
    var fromTs by mutableStateOf(System.currentTimeMillis() - Config.DEFAULT_RANGE_MS)
        private set
    var toTs by mutableStateOf(System.currentTimeMillis())
        private set
    var filterDeviceId by mutableStateOf("")
        private set
    var filterPkg by mutableStateOf("")
        private set
    var packages by mutableStateOf<List<PkgNames.Entry>>(emptyList())
        private set
    var aliasDraft by mutableStateOf("")

    val hasData: Boolean get() = payloads.isNotEmpty()

    fun setRange(from: Long, to: Long) {
        val lo = minOf(from, to)
        val hi = maxOf(from, to)
        fromTs = lo
        toTs = hi
        if (hasData) render()
    }

    fun presetDays(days: Int) {
        val now = System.currentTimeMillis()
        setRange(now - days * 24L * 60 * 60 * 1000, now)
    }

    fun pull() {
        if (busy) return
        busy = true
        pullProgress = null
        status = "连接坚果云…"
        viewModelScope.launch {
            try {
                val (parsed, skipped, total) = withContext(Dispatchers.IO) {
                    val urls = WebDav.propfind()
                    if (urls.isEmpty()) return@withContext Triple(emptyList<DevicePayload>(), 0, 0)
                    val out = ArrayList<DevicePayload>(urls.size)
                    var fail = 0
                    urls.forEachIndexed { i, url ->
                        withContext(Dispatchers.Main) {
                            pullProgress = (i + 1) to urls.size
                            status = "下载解密 ${i + 1}/${urls.size}…"
                        }
                        runCatching { out += parsePayload(WebDav.get(url)) }
                            .onFailure { fail++ }
                    }
                    Triple(out, fail, urls.size)
                }
                payloads = parsed
                devices = devicesFrom(parsed)
                packages = PkgNames.fromPayloads(parsed)
                if (filterPkg.isNotBlank() && packages.none { it.id == filterPkg }) {
                    filterPkg = ""
                }
                aliases = AliasStore.load(getApplication())
                pullProgress = null
                val appCtx = getApplication<Application>()
                when {
                    total == 0 -> {
                        items = emptyList()
                        status = "云端暂无记录文件"
                        PullStore.noteSuccess(appCtx, 0, 0, 0, 0, "云端暂无记录文件")
                    }
                    parsed.isEmpty() -> {
                        items = emptyList()
                        status = "拉取到 $total 个文件，全部解密失败"
                        PullStore.noteFailure(appCtx, "全部解密失败（$total 个文件）")
                    }
                    else -> {
                        render()
                        val skip = if (skipped > 0) "，跳过 $skipped 个" else ""
                        status = "已载入 ${parsed.size} 台设备$skip · ${items.size} 条"
                        PullStore.noteSuccess(
                            appCtx,
                            devices = parsed.size,
                            items = items.size,
                            files = total,
                            skipped = skipped,
                            detail = status,
                        )
                    }
                }
            } catch (e: Exception) {
                pullProgress = null
                val msg = friendlyError(e)
                status = "失败：$msg"
                PullStore.noteFailure(getApplication(), msg)
            } finally {
                busy = false
            }
        }
    }

    fun onFilterDevice(id: String) {
        filterDeviceId = id
        val d = devices.find { it.id == id }
        aliasDraft = when {
            d == null -> ""
            else -> aliases[d.id] ?: aliases[d.label].orEmpty()
        }
        if (hasData) render()
    }

    fun onFilterPkg(pkg: String) {
        filterPkg = pkg
        if (hasData) render()
    }

    fun saveAlias(name: String) {
        val id = filterDeviceId
        if (id.isBlank()) {
            status = "请先选一台设备，再改名"
            return
        }
        if (name.isBlank()) {
            status = "显示名不能为空"
            return
        }
        val nick = devices.find { it.id == id }?.label
        AliasStore.set(getApplication(), id, name.trim(), nick)
        aliases = AliasStore.load(getApplication())
        aliasDraft = name.trim()
        if (hasData) {
            render()
            status = "已将此设备显示为「${name.trim()}」· ${items.size} 条"
        } else {
            status = "已保存别名：${name.trim()}"
        }
    }

    private fun render() {
        items = mergePayloads(payloads, fromTs, toTs, filterDeviceId, filterPkg)
        val tag = if (filterDeviceId.isBlank()) "全部设备" else {
            val a = aliases[filterDeviceId] ?: devices.find { it.id == filterDeviceId }?.label
            a ?: filterDeviceId
        }
        val appTag = if (filterPkg.isBlank()) "" else " · ${PkgNames.label(filterPkg)}"
        status = "$tag$appTag · ${items.size} 条"
    }

    private fun friendlyError(e: Exception): String {
        val msg = e.message.orEmpty()
        return when {
            msg.contains("401") || msg.contains("403") || msg.contains("auth", true) ->
                "鉴权失败，请检查 Secrets 里的坚果云账号/应用密码"
            msg.contains("Unable to resolve host") || msg.contains("UnknownHost") ->
                "网络不可用"
            msg.contains("timeout", true) || msg.contains("Timeout") ->
                "连接超时"
            msg.isNotBlank() -> msg.take(120)
            else -> e.javaClass.simpleName
        }
    }
}
