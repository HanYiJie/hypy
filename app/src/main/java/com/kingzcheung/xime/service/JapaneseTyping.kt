package com.kingzcheung.xime.service

/** Japanese kana typing removed; always false so Chinese/English key routing is used. */
object JapaneseTyping {
    fun usesKanaCase(schemaId: String, isAsciiMode: Boolean): Boolean = false
    fun keyCode(key: String, isShifted: Boolean): Int =
        if (isShifted) key.uppercase().firstOrNull()?.code ?: 0 else key.lowercase().firstOrNull()?.code ?: 0
}
