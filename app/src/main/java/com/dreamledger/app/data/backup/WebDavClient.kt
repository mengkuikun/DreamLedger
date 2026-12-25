package com.dreamledger.app.data.backup

import androidx.compose.runtime.Immutable
import com.dreamledger.app.core.logging.DreamLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler
import java.io.IOException
import java.io.StringReader
import java.net.URI
import java.net.URLDecoder
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import javax.xml.parsers.SAXParserFactory

@Immutable
data class WebDavConfig(
    val serverUrl: String = "",
    val remoteDir: String = "DreamLedger",
    val username: String = "",
    val password: String = "",
    val lastSyncAt: Long = 0L
) {
    val isConfigured: Boolean
        get() = serverUrl.isNotBlank() && username.isNotBlank() && password.isNotBlank()
}

@Immutable
data class WebDavBackupFile(
    val fileName: String,
    val remoteUrl: String,
    val sizeBytes: Long,
    val lastModified: String
)

/**
 * Pure Kotlin parser for WebDAV PROPFIND (RFC 4918) XML multistatus responses
 * supporting InfiniCLOUD (TeraCLOUD), Jianguoyun, Nextcloud, OwnCloud, Alist, and Synology NAS.
 */
object WebDavPropfindParser {

    fun normalizeBaseUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return ""
        val withScheme = if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "https://$trimmed"
        }
        return withScheme.trimEnd('/') + "/"
    }

    fun buildFolderUrl(serverUrl: String, remoteDir: String): String {
        val base = normalizeBaseUrl(serverUrl)
        val cleanDir = remoteDir.trim().trim('/')
        return if (cleanDir.isEmpty()) base else "$base$cleanDir/"
    }

    fun parseBackupEntries(xml: String, folderUrl: String): List<WebDavBackupFile> {
        if (xml.isBlank()) return emptyList()
        val baseUri = runCatching { URI(folderUrl) }.getOrNull()
        val results = ArrayList<WebDavBackupFile>()

        val factory = SAXParserFactory.newInstance().apply {
            isNamespaceAware = true
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        }
        val parser = factory.newSAXParser()

        val handler = object : DefaultHandler() {
            private var inResponse = false
            private var currentTag = ""
            private val hrefBuf = StringBuilder()
            private val lastModBuf = StringBuilder()
            private val sizeBuf = StringBuilder()

            override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes?) {
                val tag = (localName?.takeIf { it.isNotEmpty() } ?: qName.orEmpty().substringAfter(':')).lowercase()
                currentTag = tag
                if (tag == "response") {
                    inResponse = true
                    hrefBuf.clear()
                    lastModBuf.clear()
                    sizeBuf.clear()
                }
            }

            override fun characters(ch: CharArray?, start: Int, length: Int) {
                if (!inResponse || ch == null) return
                when (currentTag) {
                    "href" -> hrefBuf.append(ch, start, length)
                    "getlastmodified" -> lastModBuf.append(ch, start, length)
                    "getcontentlength" -> sizeBuf.append(ch, start, length)
                }
            }

            override fun endElement(uri: String?, localName: String?, qName: String?) {
                val tag = (localName?.takeIf { it.isNotEmpty() } ?: qName.orEmpty().substringAfter(':')).lowercase()
                if (tag == "response" && inResponse) {
                    inResponse = false
                    val rawHref = hrefBuf.toString().trim()
                    val decodedPath = runCatching { URLDecoder.decode(rawHref, "UTF-8") }.getOrDefault(rawHref)
                    val fileName = decodedPath.trimEnd('/').substringAfterLast('/')
                    if (fileName.endsWith(".json", ignoreCase = true)) {
                        results.add(
                            WebDavBackupFile(
                                fileName = fileName,
                                remoteUrl = resolveHref(baseUri, folderUrl, rawHref),
                                sizeBytes = sizeBuf.toString().trim().toLongOrNull() ?: 0L,
                                lastModified = lastModBuf.toString().trim()
                            )
                        )
                    }
                }
                currentTag = ""
            }
        }

        parser.parse(InputSource(StringReader(xml)), handler)

        // Newest filename first (DreamLedger_yyyyMMdd_HHmmss.json sorts chronologically descending)
        return results.sortedByDescending { it.fileName }
    }

    private fun resolveHref(baseUri: URI?, folderUrl: String, href: String): String {
        if (href.startsWith("http://", ignoreCase = true) ||
            href.startsWith("https://", ignoreCase = true)
        ) {
            return href
        }
        if (baseUri != null) {
            val resolved = runCatching { baseUri.resolve(href).toString() }.getOrNull()
            if (!resolved.isNullOrBlank()) return resolved
        }
        return folderUrl.trimEnd('/') + "/" + href.trimStart('/')
    }
}

/**
 * Standards-compliant RFC 4918 WebDAV client powered by OkHttp 5.
 *
 * Uses true HTTP verbs (`PROPFIND`, `MKCOL`, `PUT`, `GET`) directly without `HttpURLConnection`
 * reflection hacks (which silently degrade `MKCOL`/`PROPFIND` to `GET`/`POST` under Android's
 * `HttpsURLConnectionImpl` wrapper). Supports recursive directory creation (`MKCOL` per path
 * segment), Happy Eyeballs IPv4/IPv6 fast connect, and InfiniCLOUD / Jianguoyun / Nextcloud / Alist.
 */
@Singleton
class WebDavClient @Inject constructor() {

    companion object {
        private val XML_MEDIA_TYPE = "application/xml; charset=utf-8".toMediaType()
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private const val PROPFIND_BODY = """<?xml version="1.0" encoding="utf-8"?>
<d:propfind xmlns:d="DAV:">
  <d:prop>
    <d:getlastmodified/>
    <d:getcontentlength/>
    <d:resourcetype/>
  </d:prop>
</d:propfind>"""
    }

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    suspend fun testConnection(config: WebDavConfig): Unit = withContext(Dispatchers.IO) {
        require(config.isConfigured) { "请先填写完整的 WebDAV 服务器地址、账号与密码" }
        val baseUrl = WebDavPropfindParser.normalizeBaseUrl(config.serverUrl)
        val (code, _) = execute(
            urlString = baseUrl,
            method = "PROPFIND",
            config = config,
            headers = mapOf("Depth" to "0"),
            body = PROPFIND_BODY.toRequestBody(XML_MEDIA_TYPE)
        )
        if (code !in setOf(200, 207)) {
            throw IOException(describeHttpError(code, "连接校验"))
        }
        ensureFolder(config)
    }

    /**
     * Checks whether the target remote directory exists; if not (HTTP 404), creates each missing
     * path segment sequentially via RFC 4918 `MKCOL`.
     */
    suspend fun ensureFolder(config: WebDavConfig): String = withContext(Dispatchers.IO) {
        val baseUrl = WebDavPropfindParser.normalizeBaseUrl(config.serverUrl)
        val segments = config.remoteDir
            .trim()
            .split('/')
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        if (segments.isEmpty()) return@withContext baseUrl

        var currentUrl = baseUrl
        for (segment in segments) {
            currentUrl = currentUrl.trimEnd('/') + "/" + segment + "/"
            val (probeCode, _) = execute(
                urlString = currentUrl,
                method = "PROPFIND",
                config = config,
                headers = mapOf("Depth" to "0"),
                body = PROPFIND_BODY.toRequestBody(XML_MEDIA_TYPE)
            )
            if (probeCode in setOf(200, 207)) {
                continue
            }
            if (probeCode == 401 || probeCode == 403) {
                throw IOException(describeHttpError(probeCode, "访问远端目录"))
            }

            // Directory does not exist (typically 404): create it via true MKCOL
            val (mkCode, _) = execute(
                urlString = currentUrl,
                method = "MKCOL",
                config = config,
                body = null
            )
            when (mkCode) {
                in setOf(200, 201, 204) -> {
                    DreamLogger.i("WebDAV", "Auto-created remote folder '$segment' (HTTP $mkCode)", alwaysRecord = true)
                }
                405 -> {
                    // Already exists on servers where PROPFIND differs
                    DreamLogger.i("WebDAV", "Remote folder '$segment' already exists (HTTP 405)")
                }
                else -> {
                    DreamLogger.w("WebDAV", "MKCOL '$segment' failed with HTTP $mkCode")
                    throw IOException(describeHttpError(mkCode, "自动创建远端目录「$segment」"))
                }
            }
        }
        currentUrl
    }

    suspend fun uploadJson(config: WebDavConfig, fileName: String, jsonContent: String): String =
        withContext(Dispatchers.IO) {
            require(config.isConfigured) { "WebDAV 未配置" }
            val folderUrl = ensureFolder(config)
            val targetUrl = folderUrl.trimEnd('/') + "/" + fileName
            val (code, _) = execute(
                urlString = targetUrl,
                method = "PUT",
                config = config,
                body = jsonContent.toRequestBody(JSON_MEDIA_TYPE)
            )
            if (code !in setOf(200, 201, 204)) {
                throw IOException(describeHttpError(code, "上传备份"))
            }
            targetUrl
        }

    suspend fun listBackups(config: WebDavConfig): List<WebDavBackupFile> = withContext(Dispatchers.IO) {
        require(config.isConfigured) { "WebDAV 未配置" }
        val folderUrl = ensureFolder(config)
        val (code, responseText) = execute(
            urlString = folderUrl,
            method = "PROPFIND",
            config = config,
            headers = mapOf("Depth" to "1"),
            body = PROPFIND_BODY.toRequestBody(XML_MEDIA_TYPE)
        )
        if (code == 404) return@withContext emptyList()
        if (code !in setOf(200, 207)) {
            throw IOException(describeHttpError(code, "读取备份列表"))
        }
        WebDavPropfindParser.parseBackupEntries(responseText, folderUrl)
    }

    suspend fun downloadJson(config: WebDavConfig, remoteUrl: String): String = withContext(Dispatchers.IO) {
        require(config.isConfigured) { "WebDAV 未配置" }
        val (code, responseText) = execute(
            urlString = remoteUrl,
            method = "GET",
            config = config,
            body = null
        )
        if (code != 200) {
            throw IOException(describeHttpError(code, "下载备份"))
        }
        responseText
    }

    private fun execute(
        urlString: String,
        method: String,
        config: WebDavConfig,
        headers: Map<String, String> = emptyMap(),
        body: RequestBody? = null
    ): Pair<Int, String> {
        val builder = Request.Builder()
            .url(urlString)
            .header("Authorization", Credentials.basic(config.username, config.password, Charsets.UTF_8))
            .header("User-Agent", "DreamLedger-Android/1.0")
            .header("Accept-Encoding", "identity")
            .method(method, body)

        headers.forEach { (k, v) -> builder.header(k, v) }

        httpClient.newCall(builder.build()).execute().use { response ->
            val code = response.code
            val text = response.body.string()
            DreamLogger.d("WebDAV", "$method -> HTTP $code (${text.length} bytes)")
            return code to text
        }
    }

    private fun describeHttpError(code: Int, action: String): String = when (code) {
        401 -> "${action}失败 (401)：账号或应用专用密码错误"
        403 -> "${action}失败 (403)：服务器拒绝访问该目录（请确认应用连接权限）"
        404 -> "${action}失败 (404)：远端路径不存在，请检查服务器地址"
        405 -> "${action}失败 (405)：服务器不允许该 WebDAV 操作"
        409 -> "${action}失败 (409)：父级目录不存在"
        507 -> "${action}失败 (507)：云盘空间不足"
        else -> "${action}失败 (HTTP $code)"
    }
}
