package com.kingzcheung.xime.service

import com.kingzcheung.xime.rime.RimeCandidate

/**
 * Japanese conversion was removed for the offline Chinese/English build.
 * Call sites keep this no-op so Chinese/English input paths stay unchanged.
 */
internal class JapaneseInputController(private val service: XimeInputMethodService) {
    fun displayCandidates(input: String): List<RimeCandidate>? = null
    fun normalizePreedit(input: String, preedit: String): String = preedit.ifEmpty { input }
    fun conversionPreview(): String? = null
    fun canDragReading(): Boolean = false
    suspend fun moveCaret(steps: Int): Boolean = false
    suspend fun placeCaret(offset: Int): Boolean = false
    suspend fun cancel() {}
    suspend fun commit(index: Int? = null): Boolean = false
    suspend fun prepareKana(modify: Boolean) {}
    suspend fun handleKey(key: String, shifted: Boolean = false): Boolean = false
    suspend fun deleteKana(): Boolean = false
}
