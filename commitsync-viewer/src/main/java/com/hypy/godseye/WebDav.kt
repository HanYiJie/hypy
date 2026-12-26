package com.hypy.godseye

import android.util.Base64
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

object WebDav {
    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    private fun auth(): String {
        val raw = "${Secrets.USER}:${Secrets.PASS}"
        return "Basic " + Base64.encodeToString(raw.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
    }

    private fun requireHost(url: String) {
        val host = url.toHttpUrlOrNull()?.host
        require(Config.isAllowedHost(host)) { "host not allowed: $host" }
    }

    fun propfind(dirUrl: String = Config.remoteDirUrl()): List<String> {
        requireHost(dirUrl)
        val body = """<?xml version="1.0"?><d:propfind xmlns:d="DAV:"><d:prop><d:displayname/></d:prop></d:propfind>"""
            .toByteArray(Charsets.UTF_8)
        val request = Request.Builder()
            .url(dirUrl)
            .header("Authorization", auth())
            .header("Depth", "1")
            .header("Content-Type", "application/xml")
            .method("PROPFIND", body.toRequestBody("application/xml".toMediaType()))
            .build()
        client.newCall(request).execute().use { resp ->
            if (resp.code !in listOf(200, 207)) error("PROPFIND HTTP ${resp.code}")
            val xml = resp.body.string()
            return parseHrefs(xml, dirUrl)
        }
    }

    fun get(url: String): ByteArray {
        requireHost(url)
        val request = Request.Builder()
            .url(url)
            .header("Authorization", auth())
            .get()
            .build()
        client.newCall(request).execute().use { resp ->
            if (resp.code != 200) error("GET HTTP ${resp.code}")
            return resp.body.bytes()
        }
    }

    private fun parseHrefs(xml: String, dirUrl: String): List<String> {
        val hrefRegex = Regex("""<(?:D:|d:)?href>([^<]+)</(?:D:|d:)?href>""", RegexOption.IGNORE_CASE)
        val out = LinkedHashSet<String>()
        val base = dirUrl.trimEnd('/') + "/"
        for (m in hrefRegex.findAll(xml)) {
            val href = m.groupValues[1]
            val name = href.trimEnd('/').substringAfterLast('/').substringBefore('?')
            if (!name.startsWith(Config.FILE_PREFIX) || !name.endsWith(Config.FILE_SUFFIX)) continue
            val day = Config.dayFromFileName(name)
            if (day != null && day < Config.minRetentionDay()) continue
            val full = when {
                href.startsWith("http://") || href.startsWith("https://") -> href
                href.startsWith("/") -> "https://${Config.HOST}$href"
                else -> base + name
            }
            requireHost(full)
            out.add(full)
        }
        return out.toList()
    }
}
