package com.hypy.godseye

import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class TimelineItem(
    val deviceId: String,
    val nickname: String,
    val ts: Long,
    val text: String,
    val type: String = "commit",
    val pkg: String = "",
    val seal: String = "",
)

data class DeviceInfo(
    val id: String,
    val label: String,
)

data class DevicePayload(
    val deviceId: String,
    val nickname: String,
    val records: List<TimelineItem>,
)

fun parsePayload(blob: ByteArray): DevicePayload {
    val plain = Crypto.decrypt(blob)
    val o = JSONObject(String(plain, Charsets.UTF_8))
    val deviceId = o.optString("id", o.optString("deviceId"))
    val nickname = o.optString("n", o.optString("nickname")).ifBlank { deviceId }
    val arr = o.optJSONArray("r") ?: o.optJSONArray("records") ?: JSONArray()
    val records = ArrayList<TimelineItem>(arr.length())
    var prev = 0L
    for (i in 0 until arr.length()) {
        val item = arr.opt(i) ?: continue
        val rec = when (item) {
            is JSONArray -> fromCompact(item, prev, deviceId, nickname)
            is JSONObject -> fromObject(item, deviceId, nickname)
            else -> null
        } ?: continue
        records += rec
        prev = rec.ts
    }
    return DevicePayload(deviceId, nickname, records)
}

private fun typeFrom(code: String): String = when (code) {
    "p", "paste" -> "paste"
    else -> "commit"
}

private fun sealFrom(code: String): String = when (code) {
    "s", "send" -> "send"
    "e", "empty" -> "empty"
    "t", "timeout" -> "timeout"
    "f", "finish" -> "finish"
    else -> ""
}

private fun fromCompact(arr: JSONArray, prevTs: Long, deviceId: String, nickname: String): TimelineItem? {
    if (arr.length() < 2) return null
    val rawT = arr.optLong(0)
    val ts = when {
        prevTs <= 0L -> rawT
        rawT in 1 until 1_000_000_000_000L -> prevTs + rawT
        else -> rawT
    }
    val text = arr.optString(1)
    if (text.isEmpty()) return null
    val y = if (arr.length() > 2) arr.optString(2) else "c"
    val pkg = if (arr.length() > 3) arr.optString(3) else ""
    val seal = if (arr.length() > 4) sealFrom(arr.optString(4)) else ""
    return TimelineItem(deviceId, nickname, ts, text, typeFrom(y), pkg, seal)
}

private fun fromObject(o: JSONObject, deviceId: String, nickname: String): TimelineItem? {
    val text = o.optString("x", o.optString("text"))
    if (text.isEmpty()) return null
    return TimelineItem(
        deviceId = deviceId,
        nickname = nickname,
        ts = o.optLong("t", o.optLong("ts")),
        text = text,
        type = typeFrom(o.optString("y", o.optString("type", "c"))),
        pkg = o.optString("p", o.optString("pkg")),
        seal = sealFrom(o.optString("s", o.optString("seal"))),
    )
}

fun coalesce(items: List<TimelineItem>, gapMs: Long = Config.DISPLAY_COALESCE_GAP_MS): List<TimelineItem> {
    if (items.isEmpty()) return emptyList()
    val chrono = items.sortedWith(compareBy({ it.ts }, { it.deviceId }, { it.text }))
    val out = ArrayList<TimelineItem>()
    for (it in chrono) {
        val last = out.lastOrNull()
        if (
            last != null &&
            last.deviceId == it.deviceId &&
            last.type == "commit" && it.type == "commit" &&
            it.ts - last.ts in 0..gapMs &&
            '\n' !in last.text &&
            '\n' !in it.text
        ) {
            out[out.lastIndex] = last.copy(
                ts = it.ts,
                text = last.text + it.text,
                pkg = it.pkg.ifBlank { last.pkg },
                seal = it.seal.ifBlank { last.seal },
            )
        } else {
            out += it
        }
    }
    return out.sortedByDescending { it.ts }
}

fun mergePayloads(
    payloads: List<DevicePayload>,
    fromTs: Long,
    toTs: Long,
    deviceId: String = "",
    pkg: String = "",
): List<TimelineItem> {
    val items = ArrayList<TimelineItem>()
    for (p in payloads) {
        if (deviceId.isNotBlank() && !sameDevice(deviceId, p.deviceId, p.nickname)) continue
        for (r in p.records) {
            if (r.ts !in fromTs..toTs) continue
            if (pkg.isNotBlank() && r.pkg != pkg) continue
            items += r
        }
    }
    return coalesce(items)
}

fun devicesFrom(payloads: List<DevicePayload>): List<DeviceInfo> {
    val map = LinkedHashMap<String, String>()
    for (p in payloads) {
        val id = p.deviceId.ifBlank { shortId(p.nickname) }
        if (id.isBlank()) continue
        val nick = p.nickname.ifBlank { id }
        val prev = map[id].orEmpty()
        if (nick.length > prev.length) map[id] = nick else map.putIfAbsent(id, nick)
    }
    return map.entries
        .map { DeviceInfo(it.key, it.value.ifBlank { it.key }) }
        .sortedBy { it.label.lowercase(Locale.ROOT) }
}

fun shortId(name: String): String {
    val n = name.trim()
    if (n.isEmpty()) return ""
    return when {
        "-" in n -> n.substringAfterLast('-')
        "_" in n -> n.substringAfterLast('_')
        else -> n
    }
}

fun sameDevice(filterId: String, deviceId: String, nickname: String): Boolean {
    if (filterId.isBlank()) return true
    if (filterId == deviceId || filterId == nickname) return true
    if (deviceId.isNotBlank() && (nickname.endsWith("-$deviceId") || nickname.endsWith("_$deviceId"))) {
        if (filterId == deviceId || filterId.endsWith("-$deviceId") || filterId.endsWith("_$deviceId")) return true
    }
    return false
}

fun resolveLabel(item: TimelineItem, aliases: Map<String, String>): String {
    aliases[item.nickname]?.takeIf { it.isNotBlank() }?.let { return it }
    aliases[item.deviceId]?.takeIf { it.isNotBlank() }?.let { return it }
    return item.nickname.ifBlank { item.deviceId }.ifBlank { "未命名" }
}

private val stampFmt = ThreadLocal.withInitial {
    SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA).apply {
        timeZone = TimeZone.getDefault()
    }
}

fun formatStamp(ts: Long): String = stampFmt.get()!!.format(Date(ts))

/** 类型/封口中文标签（与 PC timeline、输入法 seal 码对齐）。 */
fun typeLabel(type: String): String? = when (type) {
    "paste" -> "粘贴"
    else -> null
}

fun sealLabel(seal: String): String? = when (seal) {
    "send" -> "发送"
    "empty" -> "清空"
    "timeout" -> "停顿落盘"
    "finish" -> "离框"
    else -> null
}

fun metaTags(item: TimelineItem): List<String> = buildList {
    typeLabel(item.type)?.let { add(it) }
    sealLabel(item.seal)?.let { add(it) }
}

fun formatLine(item: TimelineItem, aliases: Map<String, String>): String {
    val tags = buildList {
        addAll(metaTags(item))
        if (item.pkg.isNotBlank()) add(PkgNames.label(item.pkg))
    }
    val tag = if (tags.isEmpty()) "" else " 〔${tags.joinToString(" · ")}〕"
    return "[${formatStamp(item.ts)}] ${resolveLabel(item, aliases)}: ${item.text}$tag"
}
