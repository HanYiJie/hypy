package com.kingzcheung.xime.commitsync

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * 与上帝之眼 PC 端对齐（HyPy：`tools/commitsync/crypto.py`；独立仓：`pc/crypto.py`）：
 * AES-256-GCM，输出 = 12 字节 IV + ciphertext||tag。
 * 明文侧优先 gzip（魔数 1F 8B）；解密后自动识别旧版未压缩 JSON。
 */
object CommitCrypto {
    private const val IV_LEN = 12
    private const val TAG_BITS = 128
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    fun keyFromHex(hex: String = CommitSyncSecrets.FILE_KEY): ByteArray {
        require(hex.length == 64) { "FILE_KEY must be 64 hex chars" }
        return hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    }

    fun encrypt(plain: ByteArray, key: ByteArray = keyFromHex()): ByteArray {
        val packed = gzip(plain)
        val iv = ByteArray(IV_LEN).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, iv))
        return iv + cipher.doFinal(packed)
    }

    fun decrypt(blob: ByteArray, key: ByteArray = keyFromHex()): ByteArray {
        require(blob.size > IV_LEN) { "cipher blob too short" }
        val iv = blob.copyOfRange(0, IV_LEN)
        val body = blob.copyOfRange(IV_LEN, blob.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, iv))
        val raw = cipher.doFinal(body)
        return if (isGzip(raw)) gunzip(raw) else raw
    }

    private fun isGzip(bytes: ByteArray): Boolean =
        bytes.size >= 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()

    private fun gzip(plain: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(plain.size / 2 + 32)
        GZIPOutputStream(out).use { it.write(plain) }
        return out.toByteArray()
    }

    private fun gunzip(bytes: ByteArray): ByteArray =
        GZIPInputStream(ByteArrayInputStream(bytes)).use { it.readBytes() }
}
