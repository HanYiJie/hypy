package com.hypy.godseye

import java.io.ByteArrayInputStream
import java.util.zip.GZIPInputStream
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** AES-256-GCM：IV(12)+ct||tag；解密后若为 gzip 则解压（兼容旧版裸 JSON）。 */
object Crypto {
    private const val IV_LEN = 12
    private const val TAG_BITS = 128

    fun keyFromHex(hex: String = Secrets.FILE_KEY): ByteArray {
        require(hex.length == 64) { "FILE_KEY must be 64 hex chars" }
        return hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    }

    fun decrypt(blob: ByteArray, key: ByteArray = keyFromHex()): ByteArray {
        require(blob.size > IV_LEN) { "cipher blob too short" }
        val iv = blob.copyOfRange(0, IV_LEN)
        val body = blob.copyOfRange(IV_LEN, blob.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, iv))
        val raw = cipher.doFinal(body)
        return if (isGzip(raw)) gunzip(raw) else raw
    }

    private fun isGzip(bytes: ByteArray): Boolean =
        bytes.size >= 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()

    private fun gunzip(bytes: ByteArray): ByteArray =
        GZIPInputStream(ByteArrayInputStream(bytes)).use { it.readBytes() }
}
