package com.kingzcheung.xime.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class LangPackTest {
    @Test
    fun parseManifest_letter() {
        val m = LangPack.parseManifest(
            """
            format: cyime-lang/1
            id: es
            name: 西班牙语
            version: "1.0.0"
            minApp: "1.16.13"
            files:
              - files/cyime-words-es-v1.txt
            sha256:
              files/cyime-words-es-v1.txt: "abc"
            """.trimIndent()
        )
        assertNotNull(m)
        assertEquals("es", m!!.id)
        assertEquals(listOf("files/cyime-words-es-v1.txt"), m.files)
        assertEquals("abc", m.sha256["files/cyime-words-es-v1.txt"])
    }

    @Test
    fun compareVersion() {
        assertEquals(-1, LangPack.compareVersion("1.16.0", "1.16.13").sign)
        assertEquals(0, LangPack.compareVersion("1.16.13", "1.16.13"))
        assertEquals(1, LangPack.compareVersion("1.17.0", "1.16.13").sign)
    }

    @Test
    fun parseManifest_rejectsBlank() {
        assertNull(LangPack.parseManifest("id: es\n"))
    }
}

private val Int.sign: Int get() = when {
    this < 0 -> -1
    this > 0 -> 1
    else -> 0
}
