package com.kingzcheung.xime.settings

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/** 词典/方案文本的原子写入与内容摘要（原 CellDictionaryStore 里仍在用的那部分）。 */
object DictFiles {
    fun digest(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
        .digest(bytes).joinToString("") { "%02x".format(it) }

    fun writeAtomic(file: File, text: String) {
        if (file.isFile && file.readText() == text) return
        file.parentFile?.mkdirs()
        val temp = File.createTempFile(".dict-", ".tmp", file.parentFile)
        try {
            temp.writeText(text, Charsets.UTF_8)
            Files.move(
                temp.toPath(), file.toPath(),
                StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE,
            )
        } finally {
            temp.delete()
        }
    }
}

/** 没写拼音的词按内置词库注音（导入 TXT 用）。 */
object TxtCellDictionary {
    const val MAX_BYTES = 128L * 1024 * 1024

    fun interface Annotator {
        fun readings(wanted: Set<String>): Map<String, String>
        fun rareReadings(missing: Set<String>): Map<String, String> = emptyMap()
        fun annotate(word: String): String? = readings(setOf(word))[word]
    }
}

/** 搜狗 SCEL 导入上限（格式解析已下线，常量留给便携备份校验）。 */
object ScelDictionary {
    const val MAX_ENTRIES = 250_000
}

/** 导入词库里的英文词：取可打字母；依赖方案 id 识别。 */
object CellDictionaryEnglish {
    fun letters(text: String): String =
        text.lowercase(java.util.Locale.ROOT).filter { it in 'a'..'z' || it in '0'..'9' }

    fun isDependency(schemaId: String): Boolean =
        schemaId.startsWith("user_cyime_cells_en")
}

/** 方案 custom 里细胞词库托管段的起止标记（清理旧补丁用）。 */
object CellDictionaryRime {
    const val START = "# BEGIN CYIME CELL DICTIONARIES"
    const val END = "# END CYIME CELL DICTIONARIES"
}
