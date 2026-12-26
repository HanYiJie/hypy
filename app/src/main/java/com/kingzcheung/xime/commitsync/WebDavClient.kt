package com.kingzcheung.xime.commitsync

import android.util.Base64
import android.util.Log
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

sealed class WebDavResult<out T> {
    data class Ok<T>(val value: T) : WebDavResult<T>()
    data class AuthFailed(val code: Int) : WebDavResult<Nothing>()
    data class RateLimited(val code: Int) : WebDavResult<Nothing>()
    data class Failed(val message: String, val code: Int = 0) : WebDavResult<Nothing>()
}

/**
 * 仅允许 [CommitSyncConfig.HOST]。Basic 鉴权；凭据不写日志。
 * 手机端只 MKCOL + PUT；拉取/合并在 PC。
 */
object WebDavClient {
    private const val TAG = "WebDavClient"

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    private fun authHeader(): String {
        val raw = "${CommitSyncSecrets.USER}:${CommitSyncSecrets.PASS}"
        return "Basic " + Base64.encodeToString(raw.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
    }

    private fun requireAllowed(url: String): Boolean {
        val host = url.toHttpUrlOrNull()?.host ?: return false
        return CommitSyncConfig.isAllowedHost(host)
    }

    private fun <T> mapResponse(code: Int, onOk: () -> T): WebDavResult<T> = when {
        code == 401 || code == 403 -> {
            Log.w(TAG, "auth failed ($code); rotate app password on jianguoyun if needed")
            WebDavResult.AuthFailed(code)
        }
        code == 429 || code == 503 -> WebDavResult.RateLimited(code)
        code in 200..299 || code == 405 || code == 409 -> WebDavResult.Ok(onOk())
        else -> WebDavResult.Failed("HTTP $code", code)
    }

    fun mkcol(url: String = CommitSyncConfig.remoteDirUrl()): WebDavResult<Unit> {
        if (!requireAllowed(url)) return WebDavResult.Failed("host not allowed")
        return try {
            val request = Request.Builder()
                .url(url)
                .header("Authorization", authHeader())
                .method("MKCOL", ByteArray(0).toRequestBody("application/xml".toMediaType()))
                .build()
            client.newCall(request).execute().use { resp ->
                when (resp.code) {
                    201, 405, 409, 200 -> WebDavResult.Ok(Unit)
                    401, 403 -> {
                        Log.w(TAG, "auth failed (${resp.code})")
                        WebDavResult.AuthFailed(resp.code)
                    }
                    429, 503 -> WebDavResult.RateLimited(resp.code)
                    else -> WebDavResult.Failed("MKCOL ${resp.code}", resp.code)
                }
            }
        } catch (e: Exception) {
            WebDavResult.Failed(e.javaClass.simpleName)
        }
    }

    fun put(url: String, body: ByteArray): WebDavResult<Unit> {
        if (!requireAllowed(url)) return WebDavResult.Failed("host not allowed")
        return try {
            val request = Request.Builder()
                .url(url)
                .header("Authorization", authHeader())
                .put(body.toRequestBody("application/octet-stream".toMediaType()))
                .build()
            client.newCall(request).execute().use { resp ->
                mapResponse(resp.code) { }
            }
        } catch (e: Exception) {
            WebDavResult.Failed(e.javaClass.simpleName)
        }
    }

    fun delete(url: String): WebDavResult<Unit> {
        if (!requireAllowed(url)) return WebDavResult.Failed("host not allowed")
        return try {
            val request = Request.Builder()
                .url(url)
                .header("Authorization", authHeader())
                .delete()
                .build()
            client.newCall(request).execute().use { resp ->
                // 404 当作已删
                when (resp.code) {
                    in 200..299, 404 -> WebDavResult.Ok(Unit)
                    401, 403 -> WebDavResult.AuthFailed(resp.code)
                    429, 503 -> WebDavResult.RateLimited(resp.code)
                    else -> WebDavResult.Failed("DELETE ${resp.code}", resp.code)
                }
            }
        } catch (e: Exception) {
            WebDavResult.Failed(e.javaClass.simpleName)
        }
    }

    /** 列出远端 records_*.json.enc 的完整 URL。 */
    fun listRecordUrls(dirUrl: String = CommitSyncConfig.remoteDirUrl()): WebDavResult<List<String>> {
        if (!requireAllowed(dirUrl)) return WebDavResult.Failed("host not allowed")
        return try {
            val body = """<?xml version="1.0"?><d:propfind xmlns:d="DAV:"><d:prop><d:displayname/></d:prop></d:propfind>"""
                .toByteArray(Charsets.UTF_8)
            val request = Request.Builder()
                .url(dirUrl)
                .header("Authorization", authHeader())
                .header("Depth", "1")
                .header("Content-Type", "application/xml")
                .method("PROPFIND", body.toRequestBody("application/xml".toMediaType()))
                .build()
            client.newCall(request).execute().use { resp ->
                if (resp.code !in listOf(200, 207)) {
                    return@use when (resp.code) {
                        401, 403 -> WebDavResult.AuthFailed(resp.code)
                        429, 503 -> WebDavResult.RateLimited(resp.code)
                        else -> WebDavResult.Failed("PROPFIND ${resp.code}", resp.code)
                    }
                }
                val xml = resp.body.string()
                val hrefRegex = Regex("""<(?:D:|d:)?href>([^<]+)</(?:D:|d:)?href>""", RegexOption.IGNORE_CASE)
                val out = LinkedHashSet<String>()
                val base = dirUrl.trimEnd('/') + "/"
                for (m in hrefRegex.findAll(xml)) {
                    val href = m.groupValues[1]
                    val name = href.trimEnd('/').substringAfterLast('/').substringBefore('?')
                    if (!name.startsWith(CommitSyncConfig.FILE_PREFIX) ||
                        !name.endsWith(CommitSyncConfig.FILE_SUFFIX)
                    ) continue
                    val full = when {
                        href.startsWith("http://") || href.startsWith("https://") -> href
                        href.startsWith("/") -> "https://${CommitSyncConfig.HOST}$href"
                        else -> base + name
                    }
                    if (requireAllowed(full)) out.add(full)
                }
                WebDavResult.Ok(out.toList())
            }
        } catch (e: Exception) {
            WebDavResult.Failed(e.javaClass.simpleName)
        }
    }
}
