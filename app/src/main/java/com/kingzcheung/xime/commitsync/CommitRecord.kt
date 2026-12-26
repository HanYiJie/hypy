package com.kingzcheung.xime.commitsync

import org.json.JSONArray
import org.json.JSONObject

/**
 * 单条上屏记录。
 *
 * 磁盘 v2 紧凑格式（短键 + 可选省略 + 时间增量 + gzip 后再 AES），
 * 读入时兼容旧版 `ts/type/text` 对象。
 */
data class CommitRecord(
    val ts: Long,
    val type: String = TYPE_COMMIT,
    val text: String,
    val pkg: String = "",
    val seal: String = "",
) {
    fun toCompactArray(prevTs: Long): JSONArray {
        val t = if (prevTs <= 0L) ts else (ts - prevTs).coerceAtLeast(0L)
        val y = typeToCode(type)
        val s = sealToCode(seal)
        val arr = JSONArray().put(t).put(text)
        val needY = y != CODE_COMMIT
        val needP = pkg.isNotEmpty()
        val needS = s.isNotEmpty()
        if (!needY && !needP && !needS) return arr
        arr.put(if (needY) y else CODE_COMMIT)
        if (!needP && !needS) return arr
        arr.put(pkg)
        if (needS) arr.put(s)
        return arr
    }

    companion object {
        const val TYPE_COMMIT = "commit"
        const val TYPE_PASTE = "paste"

        const val SEAL_SEND = "send"
        const val SEAL_EMPTY = "empty"
        const val SEAL_TIMEOUT = "timeout"
        const val SEAL_FINISH = "finish"

        private const val CODE_COMMIT = "c"
        private const val CODE_PASTE = "p"

        fun typeToCode(type: String): String = when (type) {
            TYPE_PASTE -> CODE_PASTE
            else -> CODE_COMMIT
        }

        fun typeFromCode(code: String): String = when (code) {
            CODE_PASTE, TYPE_PASTE -> TYPE_PASTE
            else -> TYPE_COMMIT
        }

        fun sealToCode(seal: String): String = when (seal) {
            SEAL_SEND -> "s"
            SEAL_EMPTY -> "e"
            SEAL_TIMEOUT -> "t"
            SEAL_FINISH -> "f"
            else -> ""
        }

        fun sealFromCode(code: String): String = when (code) {
            "s", SEAL_SEND -> SEAL_SEND
            "e", SEAL_EMPTY -> SEAL_EMPTY
            "t", SEAL_TIMEOUT -> SEAL_TIMEOUT
            "f", SEAL_FINISH -> SEAL_FINISH
            else -> ""
        }

        fun mapSealReason(reason: String): String = when {
            reason.isEmpty() -> ""
            "send" in reason || reason == "ime_action_send" || reason == "enter_key_send" ||
                reason == "ctrl_enter_send" -> SEAL_SEND
            reason == "host_cleared" -> SEAL_EMPTY
            reason == "finish_input" -> SEAL_FINISH
            reason == "timeout" -> SEAL_TIMEOUT
            else -> ""
        }

        fun fromJson(o: JSONObject): CommitRecord = CommitRecord(
            ts = o.optLong("t", o.optLong("ts")),
            type = typeFromCode(o.optString("y", o.optString("type", TYPE_COMMIT))),
            text = o.optString("x", o.optString("text")),
            pkg = o.optString("p", o.optString("pkg")),
            seal = sealFromCode(o.optString("s", o.optString("seal"))),
        )

        fun fromCompact(arr: JSONArray, prevTs: Long): CommitRecord? {
            if (arr.length() < 2) return null
            val rawT = arr.optLong(0)
            val ts = when {
                prevTs <= 0L -> rawT
                rawT in 1 until 1_000_000_000_000L -> prevTs + rawT // delta ms
                else -> rawT // absolute
            }
            val text = arr.optString(1)
            if (text.isEmpty()) return null
            val y = if (arr.length() > 2) arr.optString(2) else CODE_COMMIT
            val pkg = if (arr.length() > 3) arr.optString(3) else ""
            val seal = if (arr.length() > 4) sealFromCode(arr.optString(4)) else ""
            return CommitRecord(ts = ts, type = typeFromCode(y), text = text, pkg = pkg, seal = seal)
        }
    }
}

/** 单设备文件明文包装（写出为 v2 紧凑 JSON）。 */
data class CommitFilePayload(
    val deviceId: String,
    val nickname: String,
    val records: List<CommitRecord>,
) {
    fun toJson(): JSONObject {
        val arr = JSONArray()
        var prev = 0L
        // 按时间升序写，便于增量 ts
        val ordered = records.sortedBy { it.ts }
        for (r in ordered) {
            arr.put(r.toCompactArray(prev))
            prev = r.ts
        }
        return JSONObject()
            .put("v", 2)
            .put("id", deviceId)
            .put("n", nickname)
            .put("r", arr)
    }

    fun toJsonBytes(): ByteArray = toJson().toString().toByteArray(Charsets.UTF_8)

    companion object {
        fun fromJson(o: JSONObject): CommitFilePayload {
            val deviceId = o.optString("id", o.optString("deviceId"))
            val nickname = o.optString("n", o.optString("nickname")).ifBlank { deviceId }
            val arr = o.optJSONArray("r") ?: o.optJSONArray("records") ?: JSONArray()
            val list = ArrayList<CommitRecord>(arr.length())
            var prev = 0L
            for (i in 0 until arr.length()) {
                val item = arr.opt(i) ?: continue
                val rec = when (item) {
                    is JSONArray -> CommitRecord.fromCompact(item, prev)
                    is JSONObject -> CommitRecord.fromJson(item)
                    else -> null
                } ?: continue
                list.add(rec)
                prev = rec.ts
            }
            return CommitFilePayload(deviceId = deviceId, nickname = nickname, records = list)
        }

        fun fromJsonBytes(bytes: ByteArray): CommitFilePayload =
            fromJson(JSONObject(String(bytes, Charsets.UTF_8)))
    }
}
