package com.hypy.godseye

import org.junit.Assert.assertEquals
import org.junit.Test
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** 与输入法 CommitRecord / PC timeline.py 对齐的合并与过滤。 */
class TimelineTest {
    @Test
    fun coalesce_mergesCloseCommits() {
        val a = TimelineItem("d1", "n1", 1000L, "你", "commit", "com.a", "")
        val b = TimelineItem("d1", "n1", 1200L, "好", "commit", "com.a", "send")
        val out = coalesce(listOf(a, b), gapMs = 500)
        assertEquals(1, out.size)
        assertEquals("你好", out[0].text)
        assertEquals("send", out[0].seal)
    }

    @Test
    fun coalesce_doesNotMergeAcrossGapOrNewline() {
        val a = TimelineItem("d1", "n1", 1000L, "a", "commit")
        val b = TimelineItem("d1", "n1", 5000L, "b", "commit")
        assertEquals(2, coalesce(listOf(a, b), gapMs = 320).size)

        val c = TimelineItem("d1", "n1", 1000L, "x\n", "commit")
        val d = TimelineItem("d1", "n1", 1100L, "y", "commit")
        assertEquals(2, coalesce(listOf(c, d), gapMs = 500).size)
    }

    @Test
    fun mergePayloads_filtersDeviceAndRange() {
        val p = DevicePayload(
            "id1",
            "Xiaomi-id1",
            listOf(
                TimelineItem("id1", "Xiaomi-id1", 1000L, "早", "commit"),
                TimelineItem("id1", "Xiaomi-id1", 9000L, "晚", "commit"),
            ),
        )
        val items = mergePayloads(listOf(p), fromTs = 500L, toTs = 2000L, deviceId = "id1")
        assertEquals(1, items.size)
        assertEquals("早", items[0].text)
    }

    @Test
    fun parsePayload_compactJsonViaAesGzip() {
        val keyHex = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
        val key = Crypto.keyFromHex(keyHex)
        val plain = JSONObject()
            .put("v", 2)
            .put("id", "abcd")
            .put("n", "测")
            .put("r", JSONArray().put(JSONArray().put(1000).put("hi").put("c").put("com.x").put("s")))
            .toString()
            .toByteArray(Charsets.UTF_8)
        val packed = ByteArrayOutputStream().use { bout ->
            GZIPOutputStream(bout).use { it.write(plain) }
            bout.toByteArray()
        }
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        val blob = iv + cipher.doFinal(packed)

        val dec = Crypto.decrypt(blob, key)
        val o = JSONObject(String(dec, Charsets.UTF_8))
        assertEquals("abcd", o.getString("id"))
        val row = o.getJSONArray("r").getJSONArray(0)
        assertEquals("hi", row.getString(1))
        assertEquals("com.x", row.getString(3))
        assertEquals("s", row.getString(4))
    }
}
