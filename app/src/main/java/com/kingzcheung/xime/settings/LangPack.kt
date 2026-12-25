package com.kingzcheung.xime.settings

import android.content.Context
import android.net.Uri
import com.kingzcheung.xime.BuildConfig
import com.kingzcheung.xime.association.WordCompletion
import com.kingzcheung.xime.model.BuiltinModelCatalog
import com.kingzcheung.xime.model.ModelStorage
import com.kingzcheung.xime.model.NativeAbi
import com.kingzcheung.xime.util.FileLogger
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/**
 * 离线语言包（cyime-lang/1）：单独导入一种语言，不联网。
 * 包名建议 `cyime-lang-<id>-<version>.zip`；根目录含 `manifest.yaml` + `files/`。
 */
object LangPack {
    private const val TAG = "LangPack"
    const val FORMAT = "cyime-lang/1"
    private const val PREFS = "lang_packs"
    private const val KEY_PREFIX = "installed_"

    /** 需要离线包才能开的语言 id（与 manifest.id 一致）。 */
    val PACK_IDS = setOf("ja", "es", "de", "fr", "it", "ru", "ko", "vi", "ms")

    fun packIdOf(language: InputLanguage): String? = when (language) {
        InputLanguage.JAPANESE -> "ja"
        else -> LetterLanguage.of(language)?.let { letter ->
            when (letter) {
                LetterLanguage.SPANISH -> "es"
                LetterLanguage.GERMAN -> "de"
                LetterLanguage.FRENCH -> "fr"
                LetterLanguage.ITALIAN -> "it"
                LetterLanguage.RUSSIAN -> "ru"
                LetterLanguage.KOREAN -> "ko"
                LetterLanguage.VIETNAMESE -> "vi"
                LetterLanguage.MALAY -> "ms"
            }
        }
    }

    fun languageOf(packId: String): InputLanguage? = when (packId) {
        "ja" -> InputLanguage.JAPANESE
        "es" -> InputLanguage.SPANISH
        "de" -> InputLanguage.GERMAN
        "fr" -> InputLanguage.FRENCH
        "it" -> InputLanguage.ITALIAN
        "ru" -> InputLanguage.RUSSIAN
        "ko" -> InputLanguage.KOREAN
        "vi" -> InputLanguage.VIETNAMESE
        "ms" -> InputLanguage.MALAY
        else -> null
    }

    fun needsPack(language: InputLanguage): Boolean = packIdOf(language) != null

    fun installedVersion(context: Context, packId: String): String? =
        prefs(context).getString(KEY_PREFIX + packId, null)

    fun isInstalled(context: Context, packId: String): Boolean =
        !installedVersion(context, packId).isNullOrBlank() && dataReady(context, packId)

    fun isReady(context: Context, language: InputLanguage): Boolean {
        val id = packIdOf(language) ?: return true
        return isInstalled(context, id)
    }

    fun looksLikeLangPack(fileName: String): Boolean {
        val n = fileName.lowercase()
        return n.endsWith(".zip") && (n.startsWith("cyime-lang-") || n.contains("cyime-lang"))
    }

    sealed class Result {
        data class Ok(val packId: String, val name: String, val version: String, val message: String) : Result()
        data class Err(val reason: String) : Result()
    }

    fun import(context: Context, uri: Uri): Result {
        val app = context.applicationContext
        return try {
            val stream = when (uri.scheme) {
                "file" -> java.io.FileInputStream(requireNotNull(uri.path))
                else -> app.contentResolver.openInputStream(uri)
            } ?: return Result.Err("无法读取文件")
            stream.use { importZip(app, it) }
        } catch (e: Exception) {
            FileLogger.e(TAG, "import failed", e)
            Result.Err(e.message ?: "导入失败")
        }
    }

    fun importZip(context: Context, input: InputStream): Result {
        val staging = File(context.cacheDir, "langpack-import-${System.nanoTime()}").also {
            it.deleteRecursively()
            it.mkdirs()
        }
        try {
            unzip(input, staging)
            val manifestFile = File(staging, "manifest.yaml")
            if (!manifestFile.isFile) return Result.Err("缺少 manifest.yaml")
            val manifest = parseManifest(manifestFile.readText())
                ?: return Result.Err("无法解析 manifest.yaml")
            validate(manifest, staging)?.let { return Result.Err(it) }
            installFiles(context, manifest, staging)
            prefs(context).edit().putString(KEY_PREFIX + manifest.id, manifest.version).commit()
            return Result.Ok(
                manifest.id,
                manifest.name,
                manifest.version,
                "已导入「${manifest.name}」${manifest.version}，可在语言列表中开启",
            )
        } finally {
            staging.deleteRecursively()
        }
    }

    /** 删除一种语言包数据（不影响其它语言）。 */
    fun uninstall(context: Context, packId: String): Boolean {
        if (packId !in PACK_IDS) return false
        when (packId) {
            "ja" -> {
                File(context.filesDir, "rime/azookey/dictionary").deleteRecursively()
                ModelStorage.getModelDir(context, BuiltinModelCatalog.JAPANESE_ENGINE)
                    .resolve("libCyAzooKey.so").delete()
            }
            else -> {
                val letter = LetterLanguage.entries.firstOrNull {
                    packIdOf(it.language) == packId
                } ?: return false
                WordCompletion.file(context, letter)?.delete()
            }
        }
        prefs(context).edit().remove(KEY_PREFIX + packId).commit()
        return true
    }

    private fun dataReady(context: Context, packId: String): Boolean = when (packId) {
        "ja" -> JapanesePack.dictionaryReady(context) && JapanesePack.engineReady(context)
        else -> {
            val letter = LetterLanguage.entries.firstOrNull { packIdOf(it.language) == packId }
                ?: return false
            WordCompletion.isInstalled(context, letter)
        }
    }

    private fun validate(m: Manifest, root: File): String? {
        if (m.format != FORMAT) return "不支持的语言包格式：${m.format}"
        if (m.id !in PACK_IDS) return "未知语言 id：${m.id}"
        if (m.version.isBlank()) return "缺少 version"
        if (m.files.isEmpty()) return "manifest 未声明 files"
        if (compareVersion(BuildConfig.VERSION_NAME.substringBefore('-'), m.minApp) < 0)
            return "需要 App ≥ ${m.minApp}（当前 ${BuildConfig.VERSION_NAME}）"
        if (m.id == "ja") {
            val want = m.abi?.takeIf { it.isNotBlank() } ?: "arm64-v8a"
            if (want != "any" && want != NativeAbi.current)
                return "此日语包适用于 $want，当前设备是 ${NativeAbi.current}"
        }
        val maxBytes = if (m.id == "ja") 80L * 1024 * 1024 else 5L * 1024 * 1024
        var total = 0L
        for (rel in m.files) {
            if (".." in rel || rel.startsWith("/") || rel.startsWith("\\"))
                return "非法路径：$rel"
            val f = File(root, rel)
            if (!f.isFile) return "缺少文件：$rel"
            total += f.length()
            val expect = m.sha256[rel] ?: return "缺少校验：$rel"
            if (!expect.equals(sha256(f), ignoreCase = true)) return "校验失败：$rel"
        }
        if (total > maxBytes) return "语言包过大（${total / 1024 / 1024} MB）"
        return null
    }

    private fun installFiles(context: Context, m: Manifest, root: File) {
        when (m.id) {
            "ja" -> {
                val dict = m.files.firstOrNull { it.endsWith("dictionary.zip") }
                    ?: error("日语包缺少 dictionary.zip")
                val so = m.files.firstOrNull { it.endsWith("libCyAzooKey.so") }
                    ?: error("日语包缺少 libCyAzooKey.so")
                val engineDir = ModelStorage.getModelDir(context, BuiltinModelCatalog.JAPANESE_ENGINE)
                engineDir.mkdirs()
                File(root, so).copyTo(File(engineDir, "libCyAzooKey.so"), overwrite = true)
                File(engineDir, "libCyAzooKey.so").setWritable(false, false)
                JapanesePack.exportLibraryPath(context)
                val version = JapanesePack.DICTIONARY_VERSION
                JapaneseSchemas.installAzooKeyDictionary(File(context.filesDir, "rime")) { name ->
                    when (name) {
                        "azookey/dictionary.version" -> version.byteInputStream()
                        "azookey/dictionary.zip" -> File(root, dict).inputStream()
                        else -> error("unexpected $name")
                    }
                }
            }
            else -> {
                val letter = LetterLanguage.entries.first { packIdOf(it.language) == m.id }
                val wordsName = letter.wordsFile ?: error("no words file")
                val src = m.files.firstOrNull { it.endsWith(wordsName) || it.contains("cyime-words-") }
                    ?: error("缺少补全词表")
                val model = letter.wordsModel ?: error("no words model")
                val dir = ModelStorage.getModelDir(context, model)
                dir.mkdirs()
                File(root, src).copyTo(File(dir, wordsName), overwrite = true)
            }
        }
    }

    data class Manifest(
        val format: String,
        val id: String,
        val name: String,
        val version: String,
        val minApp: String,
        val abi: String?,
        val files: List<String>,
        val sha256: Map<String, String>,
    )

    /** 小 manifest 用手写解析，避免依赖复杂 YAML 映射。 */
    internal fun parseManifest(text: String): Manifest? {
        val lines = text.replace("\r\n", "\n").lines()
        fun scalar(key: String): String? {
            val prefix = "$key:"
            val line = lines.firstOrNull { it.trimStart().startsWith(prefix) } ?: return null
            return line.substringAfter(prefix).trim().trim('\'', '"')
        }
        val format = scalar("format") ?: return null
        val id = scalar("id") ?: return null
        val name = scalar("name") ?: id
        val version = scalar("version") ?: return null
        val minApp = scalar("minApp") ?: "1.16.0"
        val abi = scalar("abi")
        val files = mutableListOf<String>()
        val sha = linkedMapOf<String, String>()
        var section: String? = null
        for (raw in lines) {
            val line = raw.trimEnd()
            val t = line.trimStart()
            when {
                t.startsWith("files:") -> section = "files"
                t.startsWith("sha256:") -> section = "sha256"
                t.matches(Regex("""^[a-zA-Z].*:""")) && !t.startsWith("-") -> {
                    if (section == "files" || section == "sha256") section = null
                }
                section == "files" && t.startsWith("-") ->
                    files += t.removePrefix("-").trim().trim('\'', '"')
                section == "sha256" && t.contains(':') && !t.startsWith("sha256:") -> {
                    val k = t.substringBefore(':').trim().trim('\'', '"')
                    val v = t.substringAfter(':').trim().trim('\'', '"')
                    if (k.isNotEmpty() && v.isNotEmpty()) sha[k] = v
                }
            }
        }
        return Manifest(format, id, name, version, minApp, abi, files, sha)
    }

    private fun unzip(input: InputStream, dest: File) {
        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name.trimStart('/')
                if (name.isEmpty() || name.contains("..")) continue
                val out = File(dest, name)
                if (entry.isDirectory) {
                    out.mkdirs()
                } else {
                    out.parentFile?.mkdirs()
                    out.outputStream().use { zip.copyTo(it) }
                }
                zip.closeEntry()
            }
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** 简易 x.y.z 比较；a&lt;b → 负。 */
    internal fun compareVersion(a: String, b: String): Int {
        fun parts(s: String) = s.split('.', '-', '+').mapNotNull { it.toIntOrNull() }
        val pa = parts(a)
        val pb = parts(b)
        val n = maxOf(pa.size, pb.size)
        for (i in 0 until n) {
            val x = pa.getOrElse(i) { 0 }
            val y = pb.getOrElse(i) { 0 }
            if (x != y) return x.compareTo(y)
        }
        return 0
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
