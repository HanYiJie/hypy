package com.kingzcheung.xime.commitsync

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** 与上帝之眼 PC `crypto.py` 线格式互操作：IV(12)+ciphertext||tag；gzip 明文。 */
class CommitCryptoTest {
    /** 仅单测用假密钥，与线上 FILE_KEY 无关。 */
    private val keyHex = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"

    @Test
    fun roundTripAesGcmGzip() {
        val key = CommitCrypto.keyFromHex(keyHex)
        val plain = """{"v":2,"id":"abcd","n":"t","r":[[1,"hi"]]}""".toByteArray(Charsets.UTF_8)
        val blob = CommitCrypto.encrypt(plain, key)
        assertTrue(blob.size > 12)
        assertArrayEquals(plain, CommitCrypto.decrypt(blob, key))
    }

    @Test
    fun payloadCompactJson() {
        val payload = CommitFilePayload(
            deviceId = "abcd1234",
            nickname = "测",
            records = listOf(
                CommitRecord(ts = 1000L, text = "3"),
                CommitRecord(ts = 1100L, text = "4", pkg = "com.tencent.mm", seal = CommitRecord.SEAL_SEND),
                CommitRecord(ts = 2000L, type = CommitRecord.TYPE_PASTE, text = "粘"),
            ),
        )
        val again = CommitFilePayload.fromJsonBytes(payload.toJsonBytes())
        assertEquals("abcd1234", again.deviceId)
        assertEquals(3, again.records.size)
        assertEquals("3", again.records[0].text)
        assertEquals("4", again.records[1].text)
        assertEquals("com.tencent.mm", again.records[1].pkg)
        assertEquals(CommitRecord.SEAL_SEND, again.records[1].seal)
        assertEquals(CommitRecord.TYPE_PASTE, again.records[2].type)
        assertEquals(1100L, again.records[1].ts)
    }

    @Test
    fun decryptLegacyUncompressedBlob() {
        val key = CommitCrypto.keyFromHex(keyHex)
        val plain = """{"v":2,"id":"pc","n":"pc","r":[[1,"x"]]}""".toByteArray(Charsets.UTF_8)
        // 旧版：明文不经 gzip，直接进 AES-GCM
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        val blob = iv + cipher.doFinal(plain)
        val got = CommitCrypto.decrypt(blob, key)
        val payload = CommitFilePayload.fromJsonBytes(got)
        assertEquals("pc", payload.deviceId)
        assertEquals("x", payload.records.single().text)
    }
}
