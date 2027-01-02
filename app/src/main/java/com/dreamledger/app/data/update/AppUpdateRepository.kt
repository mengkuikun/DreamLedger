package com.dreamledger.app.data.update

import android.content.Context
import com.dreamledger.app.BuildConfig
import com.dreamledger.app.core.logging.DreamLogger
import com.dreamledger.app.domain.util.SemVer
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler
import java.io.File
import java.io.IOException
import java.io.StringReader
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.SSLException
import javax.xml.parsers.SAXParserFactory
import kotlin.coroutines.coroutineContext

/**
 * Pure Kotlin parser helpers for GitHub Releases payloads, Atom feed fallback, and SHA-256 verification.
 */
object AppUpdateParser {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private val SHA256_LINE_REGEX = Regex("""\b([0-9a-fA-F]{64})\b""")
    private val RELEASE_NOTES_APK_SHA_REGEX = Regex(
        pattern = """APK\s*SHA-256[^0-9a-fA-F]{0,20}([0-9a-fA-F]{64})""",
        option = RegexOption.IGNORE_CASE
    )
    private val CERT_LINE_REGEX = Regex("""签名证书\s*SHA-256""", RegexOption.IGNORE_CASE)
    private val HTML_TAG_REGEX = Regex("""<[^>]+>""")

    fun parseReleasesJson(rawJson: String): List<GitHubReleaseDto> {
        if (rawJson.isBlank()) return emptyList()
        return json.decodeFromString<List<GitHubReleaseDto>>(rawJson)
    }

    /**
     * Parses GitHub's public `releases.atom` XML feed using standard JDK [SAXParserFactory]
     * (XXE-disabled, JVM-testable) as a zero-quota fallback when shared proxy/VPN IPs hit
     * GitHub REST API anonymous rate limits (HTTP 403/429).
     */
    fun parseReleasesAtom(xml: String): List<GitHubReleaseDto> {
        if (xml.isBlank()) return emptyList()
        val results = ArrayList<GitHubReleaseDto>()
        val factory = SAXParserFactory.newInstance().apply {
            isNamespaceAware = true
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        }
        val parser = factory.newSAXParser()
        parser.parse(
            InputSource(StringReader(xml)),
            object : DefaultHandler() {
                private var inEntry = false
                private var currentTag = ""
                private val textBuf = StringBuilder()

                private var entryId = ""
                private var entryTitle = ""
                private var entryUpdated = ""
                private var entryContent = ""
                private var entryHtmlUrl = ""

                override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes?) {
                    val name = (localName?.takeIf { it.isNotEmpty() } ?: qName.orEmpty()).lowercase()
                    if (name == "entry") {
                        inEntry = true
                        entryId = ""
                        entryTitle = ""
                        entryUpdated = ""
                        entryContent = ""
                        entryHtmlUrl = ""
                    } else if (inEntry) {
                        currentTag = name
                        textBuf.setLength(0)
                        if (name == "link" && attributes != null) {
                            val href = attributes.getValue("href").orEmpty().trim()
                            if (href.contains("/releases/tag/")) {
                                entryHtmlUrl = href
                            }
                        }
                    }
                }

                override fun characters(ch: CharArray?, start: Int, length: Int) {
                    if (inEntry && ch != null && length > 0) {
                        textBuf.append(ch, start, length)
                    }
                }

                override fun endElement(uri: String?, localName: String?, qName: String?) {
                    val name = (localName?.takeIf { it.isNotEmpty() } ?: qName.orEmpty()).lowercase()
                    if (!inEntry) return
                    when (name) {
                        "id" -> entryId = textBuf.toString().trim()
                        "title" -> entryTitle = textBuf.toString().trim()
                        "updated" -> entryUpdated = textBuf.toString().trim()
                        "content" -> entryContent = textBuf.toString().trim()
                        "entry" -> {
                            inEntry = false
                            val tagFromUrl = entryHtmlUrl.substringAfter("/releases/tag/", "").substringBefore('?').trim()
                            val tagFromId = entryId.substringAfterLast('/', "").trim()
                            val tagName = tagFromUrl.ifBlank { tagFromId }
                            if (tagName.isNotBlank()) {
                                val normalizedNotes = decodeHtmlEntities(HTML_TAG_REGEX.replace(entryContent, " "))
                                    .replace(Regex("""[ \t]{2,}"""), " ")
                                    .replace(Regex("""\n{3,}"""), "\n\n")
                                    .trim()
                                val apkFileName = "DreamLedger-$tagName-release.apk"
                                val downloadBase = "$REPO_WEB_URL/releases/download/$tagName"
                                results.add(
                                    GitHubReleaseDto(
                                        tagName = tagName,
                                        name = entryTitle.ifBlank { "夢账 DreamLedger $tagName" },
                                        body = normalizedNotes,
                                        draft = false,
                                        prerelease = SemVer.isPreReleaseVersion(tagName),
                                        publishedAt = entryUpdated,
                                        htmlUrl = entryHtmlUrl.ifBlank { "$REPO_WEB_URL/releases/tag/$tagName" },
                                        assets = listOf(
                                            GitHubReleaseAssetDto(
                                                name = apkFileName,
                                                size = 0L,
                                                browserDownloadUrl = "$downloadBase/$apkFileName"
                                            ),
                                            GitHubReleaseAssetDto(
                                                name = "SHA256SUMS.txt",
                                                size = 0L,
                                                browserDownloadUrl = "$downloadBase/SHA256SUMS.txt"
                                            )
                                        )
                                    )
                                )
                            }
                        }
                    }
                    currentTag = ""
                    textBuf.setLength(0)
                }
            }
        )
        return results
    }

    private fun decodeHtmlEntities(input: String): String = input
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&nbsp;", " ")

    /**
     * Selects the highest SemVer release strictly newer than [currentVersionName].
     * Draft releases and unparseable tags are skipped safely.
     */
    fun selectLatestUpdate(
        releases: List<GitHubReleaseDto>,
        currentVersionName: String,
        includePreReleases: Boolean
    ): AppUpdateRelease? {
        val currentSemVer = SemVer.parse(currentVersionName) ?: return null

        var bestPair: Pair<SemVer, GitHubReleaseDto>? = null
        for (dto in releases) {
            if (dto.draft) continue
            val semVer = SemVer.parse(dto.tagName) ?: continue
            val effectivePreRelease = dto.prerelease || semVer.isPreRelease
            if (effectivePreRelease && !includePreReleases) continue
            if (semVer <= currentSemVer) continue

            val existing = bestPair
            if (existing == null || semVer > existing.first) {
                bestPair = semVer to dto
            }
        }

        val (bestSemVer, bestDto) = bestPair ?: return null
        val apkAsset = pickApkAsset(bestDto.assets)
        val shaAsset = bestDto.assets.firstOrNull { asset ->
            asset.name.equals("SHA256SUMS.txt", ignoreCase = true) ||
                asset.name.endsWith(".sha256", ignoreCase = true) ||
                asset.name.endsWith(".sha256.txt", ignoreCase = true)
        }
        val notesSha = extractApkSha256FromNotes(bestDto.body)
        val cleanNotes = formatReleaseNotesForDisplay(bestDto.body)

        return AppUpdateRelease(
            versionName = bestSemVer.normalizedString,
            tagName = bestDto.tagName.ifBlank { "v${bestSemVer.normalizedString}" },
            title = bestDto.name.ifBlank { "夢账 DreamLedger v${bestSemVer.normalizedString}" },
            releaseNotes = cleanNotes,
            publishedDate = formatPublishedDate(bestDto.publishedAt),
            isPreRelease = bestDto.prerelease || bestSemVer.isPreRelease,
            htmlUrl = bestDto.htmlUrl.ifBlank { RELEASES_WEB_URL },
            apkDownloadUrl = apkAsset?.browserDownloadUrl?.takeIf { it.isNotBlank() },
            apkFileName = apkAsset?.name?.takeIf { it.isNotBlank() },
            apkSizeBytes = apkAsset?.size ?: 0L,
            sha256AssetUrl = shaAsset?.browserDownloadUrl?.takeIf { it.isNotBlank() },
            expectedSha256 = notesSha
        )
    }

    /**
     * Strips raw Markdown CI checksum tables and boilerplate from GitHub Release notes,
     * formatting headings and bullets into clean, readable plain text for the in-app update dialog.
     */
    fun formatReleaseNotesForDisplay(rawNotes: String): String {
        if (rawNotes.isBlank()) return ""
        val cleanedLines = ArrayList<String>()
        for (rawLine in rawNotes.replace("\r\n", "\n").lineSequence()) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) {
                if (cleanedLines.isNotEmpty() && cleanedLines.last().isNotEmpty()) {
                    cleanedLines.add("")
                }
                continue
            }
            if (trimmed.startsWith("|") && trimmed.endsWith("|")) continue
            if (trimmed == "---" || trimmed == "***" || trimmed == "___") continue
            if (trimmed.startsWith("## 夢账 DreamLedger")) continue
            if (trimmed.startsWith("由 GitHub Actions 自动完成")) continue
            if (trimmed.contains("CHANGELOG.md") && trimmed.contains("详细变更")) continue

            val formatted = when {
                trimmed.startsWith("### ") -> "【${stripInlineMarkdown(trimmed.removePrefix("### ").trim())}】"
                trimmed.startsWith("## ") -> "【${stripInlineMarkdown(trimmed.removePrefix("## ").trim())}】"
                trimmed.startsWith("- ") || trimmed.startsWith("* ") ->
                    "• ${stripInlineMarkdown(trimmed.substring(2).trim())}"
                else -> stripInlineMarkdown(trimmed)
            }
            if (formatted.isNotBlank()) {
                cleanedLines.add(formatted)
            }
        }
        while (cleanedLines.isNotEmpty() && cleanedLines.last().isEmpty()) {
            cleanedLines.removeAt(cleanedLines.lastIndex)
        }
        return cleanedLines.joinToString("\n").trim()
    }

    private fun stripInlineMarkdown(text: String): String = text
        .replace(Regex("""\*\*(.+?)\*\*"""), "$1")
        .replace(Regex("""`([^`]+)`"""), "$1")
        .replace(Regex("""\[([^]]+)]\([^)]+\)"""), "$1")
        .trim()

    /**
     * Parses `SHA256SUMS.txt` content (`<64-hex>  <filename>`) matching [targetFileName] if provided.
     */
    fun extractSha256FromChecksumFile(content: String, targetFileName: String?): String? {
        if (content.isBlank()) return null
        val lines = content.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (!targetFileName.isNullOrBlank()) {
            val matchedLine = lines.firstOrNull { line ->
                line.contains(targetFileName, ignoreCase = true)
            }
            if (matchedLine != null) {
                val hex = SHA256_LINE_REGEX.find(matchedLine)?.groupValues?.get(1)
                if (hex != null) return hex.lowercase()
            }
        }
        return lines.firstNotNullOfOrNull { line ->
            SHA256_LINE_REGEX.find(line)?.groupValues?.get(1)?.lowercase()
        }
    }

    /**
     * Extracts APK SHA-256 from GitHub release notes while avoiding signing certificate fingerprints.
     */
    fun extractApkSha256FromNotes(notes: String): String? {
        if (notes.isBlank()) return null
        RELEASE_NOTES_APK_SHA_REGEX.find(notes)?.groupValues?.get(1)?.let {
            return it.lowercase()
        }
        for (line in notes.lineSequence()) {
            if (CERT_LINE_REGEX.containsMatchIn(line)) continue
            if (line.contains("SHA-256", ignoreCase = true) || line.contains("SHA256", ignoreCase = true)) {
                SHA256_LINE_REGEX.find(line)?.groupValues?.get(1)?.let {
                    return it.lowercase()
                }
            }
        }
        return null
    }

    /**
     * Fail-closed SHA-256 verification: rejects both missing expected digests and digest mismatches.
     */
    fun requireVerifiedSha256(actualSha256: String, expectedSha256: String?) {
        val normalizedExpected = expectedSha256?.trim().orEmpty()
        if (normalizedExpected.length != 64 || !SHA256_LINE_REGEX.matches(normalizedExpected)) {
            throw SecurityException(
                "无法获取该版本的官方 SHA-256 校验摘要，为确保安全已拦截自动安装。请点击重试，或前往 GitHub Releases 页面核对下载。"
            )
        }
        val normalizedActual = actualSha256.trim()
        if (!normalizedActual.equals(normalizedExpected, ignoreCase = true)) {
            throw SecurityException("安装包 SHA-256 校验失败，文件可能已损坏或不完整，已自动拦截安装。")
        }
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "未知大小"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(java.util.Locale.US, "%.0f KB", kb)
        val mb = kb / 1024.0
        return String.format(java.util.Locale.US, "%.2f MB", mb)
    }

    fun formatPublishedDate(isoTimestamp: String): String {
        val trimmed = isoTimestamp.trim()
        return if (trimmed.length >= 10) trimmed.substring(0, 10) else trimmed
    }

    fun sanitizeApkFileName(rawName: String?, fallbackVersion: String): String {
        val candidate = rawName?.trim()?.takeIf { it.endsWith(".apk", ignoreCase = true) }
            ?: "DreamLedger-v$fallbackVersion-release.apk"
        return candidate.replace(Regex("""[^A-Za-z0-9._-]"""), "_")
    }

    /**
     * Maps raw OkHttp / JVM download exceptions into friendly Chinese guidance for the update dialog
     * while preserving already-localized business/security messages.
     */
    fun describeDownloadError(error: Throwable): String {
        if (error is SecurityException) {
            return error.message?.takeIf { it.isNotBlank() }
                ?: "安装包安全校验未通过，已拦截自动安装。"
        }
        val rawMsg = error.message.orEmpty()
        if (rawMsg.any { it in '\u4E00'..'\u9FFF' }) {
            return rawMsg
        }
        return when (error) {
            is UnknownHostException ->
                "无法解析 GitHub 下载地址，请检查网络或切换线路后重试。"
            is SocketTimeoutException ->
                "安装包下载超时，当前网络波动较大，请点击重试或改用浏览器下载。"
            is SSLException ->
                "下载安全连接握手失败，请检查网络/代理环境后重试，或改用浏览器下载。"
            is IOException ->
                "下载连接意外中断（网络波动或节点异常），请点击重试或改用浏览器下载。"
            else ->
                "下载或校验安装包失败，请点击重试或改用浏览器下载。"
        }
    }

    private fun pickApkAsset(assets: List<GitHubReleaseAssetDto>): GitHubReleaseAssetDto? {
        val apks = assets.filter {
            it.name.endsWith(".apk", ignoreCase = true) && it.browserDownloadUrl.isNotBlank()
        }
        if (apks.isEmpty()) return null
        return apks.firstOrNull { it.name.contains("release", ignoreCase = true) }
            ?: apks.firstOrNull { !it.name.contains("debug", ignoreCase = true) }
            ?: apks.first()
    }

    const val REPO_WEB_URL = "https://github.com/mengkuikun/DreamLedger"
    const val RELEASES_API_URL = "https://api.github.com/repos/mengkuikun/DreamLedger/releases?per_page=15"
    const val RELEASES_ATOM_URL = "$REPO_WEB_URL/releases.atom"
    const val RELEASES_WEB_URL = "$REPO_WEB_URL/releases"
}

@Singleton
class AppUpdateRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val apiClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    // Single-file APK streaming download intentionally uses HTTP/1.1 to avoid HTTP/2
    // connection-preface / proxy-ALPN stalls ("Required SETTINGS preface not received")
    // on GitHub CDN redirects over mobile/proxied networks.
    private val downloadClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .protocols(listOf(Protocol.HTTP_1_1))
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .followRedirects(true)
            .retryOnConnectionFailure(true)
            .build()
    }

    private val userAgent: String
        get() = "DreamLedger/${BuildConfig.VERSION_NAME} (Android)"

    suspend fun checkForUpdates(
        currentVersionName: String = BuildConfig.VERSION_NAME,
        includePreReleases: Boolean,
        cachedEtag: String? = null,
        useConditionalEtag: Boolean = false
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        try {
            val reqBuilder = Request.Builder()
                .url(AppUpdateParser.RELEASES_API_URL)
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .header("User-Agent", userAgent)
                .get()

            if (useConditionalEtag && !cachedEtag.isNullOrBlank()) {
                reqBuilder.header("If-None-Match", cachedEtag)
            }

            apiClient.newCall(reqBuilder.build()).execute().use { response ->
                val elapsed = System.currentTimeMillis() - startMs
                val newEtag = response.header("ETag")

                if (response.code == 304) {
                    DreamLogger.i("Update", "GitHub Releases 304 Not Modified (${elapsed}ms)")
                    return@withContext UpdateCheckResult.NotModified
                }

                if (response.code == 404) {
                    DreamLogger.w("Update", "GitHub Releases 404 (${elapsed}ms) - repository may be private")
                    return@withContext UpdateCheckResult.Error(
                        message = "暂无法访问更新源（404）：仓库尚未公开或尚无公开版本，仓库公开后将自动生效。",
                        kind = UpdateErrorKind.PRIVATE_OR_NOT_FOUND
                    )
                }

                if (response.code == 403 || response.code == 429) {
                    DreamLogger.w("Update", "GitHub REST API rate limited HTTP ${response.code} (${elapsed}ms), trying releases.atom fallback")
                    val fallback = checkViaAtomFallback(
                        currentVersionName = currentVersionName,
                        includePreReleases = includePreReleases,
                        originalStatusCode = response.code
                    )
                    if (fallback != null) return@withContext fallback
                    return@withContext UpdateCheckResult.Error(
                        message = "当前网络请求 GitHub API 过于频繁（HTTP ${response.code}），请稍后再试或直接前往发布页查看。",
                        kind = UpdateErrorKind.RATE_LIMITED
                    )
                }

                if (!response.isSuccessful) {
                    DreamLogger.w("Update", "GitHub Releases HTTP ${response.code} (${elapsed}ms)")
                    return@withContext UpdateCheckResult.Error(
                        message = "检查更新失败（HTTP ${response.code}），请稍后重试。",
                        kind = UpdateErrorKind.UNKNOWN
                    )
                }

                val body = response.body.string()
                val releases = AppUpdateParser.parseReleasesJson(body)
                return@withContext buildCheckResult(
                    releases = releases,
                    currentVersionName = currentVersionName,
                    includePreReleases = includePreReleases,
                    newEtag = newEtag,
                    elapsedMs = elapsed,
                    source = "REST API"
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: UnknownHostException) {
            DreamLogger.w("Update", "Network unreachable during update check", e)
            UpdateCheckResult.Error(
                message = "无法连接到 GitHub，请检查网络连接或稍后再试。",
                kind = UpdateErrorKind.NETWORK
            )
        } catch (e: SocketTimeoutException) {
            DreamLogger.w("Update", "Timeout during update check", e)
            UpdateCheckResult.Error(
                message = "连接 GitHub 超时，请检查网络环境或稍后重试。",
                kind = UpdateErrorKind.NETWORK
            )
        } catch (e: IOException) {
            DreamLogger.w("Update", "IO failure during update check", e)
            UpdateCheckResult.Error(
                message = "网络请求失败：${e.message ?: "请检查网络连接"}",
                kind = UpdateErrorKind.NETWORK
            )
        } catch (e: Exception) {
            DreamLogger.e("Update", "Unexpected failure during update check", e)
            UpdateCheckResult.Error(
                message = "检查更新时发生异常：${e.message ?: "解析失败"}",
                kind = UpdateErrorKind.UNKNOWN
            )
        }
    }

    private fun checkViaAtomFallback(
        currentVersionName: String,
        includePreReleases: Boolean,
        originalStatusCode: Int
    ): UpdateCheckResult? = runCatching {
        val startMs = System.currentTimeMillis()
        val req = Request.Builder()
            .url(AppUpdateParser.RELEASES_ATOM_URL)
            .header("Accept", "application/atom+xml, application/xml, text/xml")
            .header("User-Agent", userAgent)
            .get()
            .build()
        apiClient.newCall(req).execute().use { resp ->
            val elapsed = System.currentTimeMillis() - startMs
            if (resp.code == 404) {
                DreamLogger.w("Update", "releases.atom returned 404 after API $originalStatusCode (${elapsed}ms)")
                return@runCatching UpdateCheckResult.Error(
                    message = "暂无法访问更新源（仓库尚未公开或尚无公开版本），仓库公开后将自动生效。",
                    kind = UpdateErrorKind.PRIVATE_OR_NOT_FOUND
                )
            }
            if (!resp.isSuccessful) return@runCatching null
            val xml = resp.body.string()
            val releases = AppUpdateParser.parseReleasesAtom(xml)
            buildCheckResult(
                releases = releases,
                currentVersionName = currentVersionName,
                includePreReleases = includePreReleases,
                newEtag = null,
                elapsedMs = elapsed,
                source = "releases.atom"
            )
        }
    }.getOrNull()

    private fun buildCheckResult(
        releases: List<GitHubReleaseDto>,
        currentVersionName: String,
        includePreReleases: Boolean,
        newEtag: String?,
        elapsedMs: Long,
        source: String
    ): UpdateCheckResult {
        var latest = AppUpdateParser.selectLatestUpdate(
            releases = releases,
            currentVersionName = currentVersionName,
            includePreReleases = includePreReleases
        )

        if (latest != null && latest.expectedSha256.isNullOrBlank() && !latest.sha256AssetUrl.isNullOrBlank()) {
            val fetchedSha = fetchSha256FromAsset(
                url = latest.sha256AssetUrl,
                targetFileName = latest.apkFileName
            )
            if (!fetchedSha.isNullOrBlank()) {
                latest = latest.copy(expectedSha256 = fetchedSha)
            }
        }

        return if (latest != null) {
            DreamLogger.i(
                "Update",
                "Update available via $source: v${latest.versionName} (current v$currentVersionName, pre=${latest.isPreRelease}, ${elapsedMs}ms)",
                alwaysRecord = true
            )
            UpdateCheckResult.UpdateAvailable(release = latest, etag = newEtag)
        } else {
            DreamLogger.i(
                "Update",
                "Already up to date via $source: v$currentVersionName (pre=$includePreReleases, ${elapsedMs}ms)"
            )
            UpdateCheckResult.UpToDate(currentVersion = currentVersionName, etag = newEtag)
        }
    }

    /**
     * Streams the APK into `cacheDir/updates/`, computes SHA-256 on the fly, strictly verifies
     * against [AppUpdateRelease.expectedSha256] (if available, also fetching `SHA256SUMS.txt` if needed),
     * and cleans up stale cached APKs.
     */
    suspend fun downloadAndVerifyApk(
        release: AppUpdateRelease,
        onProgress: (ApkDownloadProgress) -> Unit
    ): Result<ApkDownloadOutcome> = withContext(Dispatchers.IO) {
        val downloadUrl = release.apkDownloadUrl
            ?: return@withContext Result.failure(IOException("该版本未提供可直接下载的 APK 安装包"))

        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val fileName = AppUpdateParser.sanitizeApkFileName(release.apkFileName, release.versionName)
        val targetFile = File(updatesDir, fileName)
        val tempFile = File(updatesDir, "$fileName.part")

        try {
            // Fail-closed: expected SHA-256 is mandatory before allowing in-app installation.
            val expectedSha = release.expectedSha256?.takeIf { it.isNotBlank() }
                ?: release.sha256AssetUrl?.let { fetchSha256FromAsset(it, release.apkFileName) }
            if (expectedSha.isNullOrBlank()) {
                if (tempFile.exists()) runCatching { tempFile.delete() }
                DreamLogger.w("Update", "Aborted in-app APK install: expected SHA-256 digest unavailable for ${release.tagName}")
                throw SecurityException(
                    "无法获取该版本的官方 SHA-256 校验摘要，为确保安全已拦截自动安装。请点击重试，或前往 GitHub Releases 页面核对下载。"
                )
            }

            // Reuse already downloaded valid APK if present and matching expected SHA-256
            if (targetFile.isFile && targetFile.length() > 0L) {
                onProgress(
                    ApkDownloadProgress(
                        downloadedBytes = targetFile.length(),
                        totalBytes = targetFile.length(),
                        phase = ApkDownloadPhase.VERIFYING
                    )
                )
                val existingSha = computeFileSha256(targetFile)
                if (existingSha.equals(expectedSha, ignoreCase = true)) {
                    DreamLogger.i("Update", "Reusing verified cached APK ${targetFile.name}", alwaysRecord = true)
                    return@withContext Result.success(
                        ApkDownloadOutcome(
                            apkFile = targetFile,
                            actualSha256 = existingSha,
                            sha256Verified = true
                        )
                    )
                } else {
                    runCatching { targetFile.delete() }
                }
            }

            var lastIoError: IOException? = null
            var downloadedOutcome: ApkDownloadOutcome? = null

            for (attempt in 1..2) {
                coroutineContext.ensureActive()
                if (tempFile.exists()) tempFile.delete()
                if (attempt > 1) {
                    // Evict stale sockets so retry opens a fresh TCP connection / CDN edge
                    runCatching { downloadClient.connectionPool.evictAll() }
                    DreamLogger.w("Update", "Retrying APK download (attempt $attempt/2) after transient IO error", lastIoError)
                }

                try {
                    val request = Request.Builder()
                        .url(downloadUrl)
                        .header("User-Agent", userAgent)
                        .header("Connection", "close")
                        .get()
                        .build()

                    downloadClient.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) {
                            val code = response.code
                            val msg = "下载安装包失败（HTTP $code）"
                            // Do not retry client 4xx errors
                            if (code in 400..499) {
                                throw IllegalStateException(msg)
                            }
                            throw IOException(msg)
                        }

                        val body = response.body
                        val contentLength = body.contentLength().takeIf { it > 0L } ?: release.apkSizeBytes
                        val digest = MessageDigest.getInstance("SHA-256")
                        var downloaded = 0L
                        var lastReportMs = 0L

                        onProgress(
                            ApkDownloadProgress(
                                downloadedBytes = 0L,
                                totalBytes = contentLength,
                                phase = ApkDownloadPhase.DOWNLOADING
                            )
                        )

                        body.byteStream().use { input ->
                            tempFile.outputStream().use { output ->
                                val buffer = ByteArray(16 * 1024)
                                while (true) {
                                    coroutineContext.ensureActive()
                                    val read = input.read(buffer)
                                    if (read == -1) break
                                    output.write(buffer, 0, read)
                                    digest.update(buffer, 0, read)
                                    downloaded += read
                                    val now = System.currentTimeMillis()
                                    if (now - lastReportMs >= 80L || (contentLength > 0L && downloaded >= contentLength)) {
                                        lastReportMs = now
                                        onProgress(
                                            ApkDownloadProgress(
                                                downloadedBytes = downloaded,
                                                totalBytes = contentLength,
                                                phase = ApkDownloadPhase.DOWNLOADING
                                            )
                                        )
                                    }
                                }
                                output.flush()
                            }
                        }

                        onProgress(
                            ApkDownloadProgress(
                                downloadedBytes = downloaded,
                                totalBytes = if (contentLength > 0L) contentLength else downloaded,
                                phase = ApkDownloadPhase.VERIFYING
                            )
                        )

                        val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
                        try {
                            AppUpdateParser.requireVerifiedSha256(actualSha, expectedSha)
                        } catch (sec: SecurityException) {
                            tempFile.delete()
                            DreamLogger.e(
                                "Update",
                                "APK SHA-256 verification failed! expected=$expectedSha actual=$actualSha"
                            )
                            throw sec
                        }

                        // Clean up older cached APKs and move verified temp file into place
                        updatesDir.listFiles()?.forEach { file ->
                            if (file.name != tempFile.name && file.name != targetFile.name) {
                                runCatching { file.delete() }
                            }
                        }
                        if (targetFile.exists()) targetFile.delete()
                        if (!tempFile.renameTo(targetFile)) {
                            tempFile.copyTo(targetFile, overwrite = true)
                            tempFile.delete()
                        }

                        DreamLogger.i(
                            "Update",
                            "Downloaded and SHA-256 verified APK ${targetFile.name} ($downloaded bytes, attempt=$attempt)",
                            alwaysRecord = true
                        )

                        downloadedOutcome = ApkDownloadOutcome(
                            apkFile = targetFile,
                            actualSha256 = actualSha,
                            sha256Verified = true
                        )
                    }
                    break
                } catch (e: CancellationException) {
                    throw e
                } catch (e: SecurityException) {
                    throw e
                } catch (io: IOException) {
                    runCatching { tempFile.delete() }
                    lastIoError = io
                    if (attempt >= 2) throw io
                }
            }

            Result.success(
                downloadedOutcome ?: throw (lastIoError ?: IOException("安装包下载未完成"))
            )
        } catch (e: CancellationException) {
            runCatching { tempFile.delete() }
            throw e
        } catch (e: SecurityException) {
            runCatching { tempFile.delete() }
            DreamLogger.e("Update", "APK download/verify blocked by security check", e)
            Result.failure(e)
        } catch (e: Exception) {
            runCatching { tempFile.delete() }
            DreamLogger.e("Update", "APK download/verify failed", e)
            Result.failure(IOException(AppUpdateParser.describeDownloadError(e), e))
        }
    }

    private fun fetchSha256FromAsset(url: String, targetFileName: String?): String? = runCatching {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .get()
            .build()
        apiClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@runCatching null
            val text = response.body.string()
            AppUpdateParser.extractSha256FromChecksumFile(text, targetFileName)
        }
    }.getOrNull()

    /**
     * Deletes leftover `.part` temp files and any cached APK whose SemVer is `<= currentVersionName`
     * (so once the user upgrades to a newer release and opens it, the spent APK leaves zero residue).
     */
    suspend fun cleanupStaleCachedApks(currentVersionName: String): Int = withContext(Dispatchers.IO) {
        val updatesDir = File(context.cacheDir, "updates")
        if (!updatesDir.isDirectory) return@withContext 0
        val currentSemVer = SemVer.parse(currentVersionName)
        var removed = 0
        updatesDir.listFiles()?.forEach { file ->
            if (!file.isFile) return@forEach
            val shouldDelete = when {
                file.name.endsWith(".part", ignoreCase = true) -> true
                file.name.endsWith(".apk", ignoreCase = true) -> {
                    val fileVer = extractVersionFromApkFileName(file.name)
                    fileVer == null || (currentSemVer != null && fileVer <= currentSemVer)
                }
                else -> false
            }
            if (shouldDelete && runCatching { file.delete() }.getOrDefault(false)) {
                removed++
            }
        }
        if (removed > 0) {
            DreamLogger.i("Update", "Cleaned up $removed stale cached APK file(s)")
        }
        removed
    }

    /**
     * Removes all cached update APK files (invoked when the user ignores an update).
     */
    suspend fun clearAllCachedApks(): Int = withContext(Dispatchers.IO) {
        val updatesDir = File(context.cacheDir, "updates")
        if (!updatesDir.isDirectory) return@withContext 0
        var removed = 0
        updatesDir.listFiles()?.forEach { file ->
            if (file.isFile && runCatching { file.delete() }.getOrDefault(false)) {
                removed++
            }
        }
        if (removed > 0) {
            DreamLogger.i("Update", "Cleared $removed cached update APK file(s)")
        }
        removed
    }

    private fun extractVersionFromApkFileName(fileName: String): SemVer? {
        val match = Regex("""v?(\d+\.\d+\.\d+(?:-[0-9A-Za-z.-]+)?)""").find(fileName) ?: return null
        val candidate = match.groupValues[1].removeSuffix("-release").removeSuffix("-debug")
        return SemVer.parse(candidate)
    }

    private fun computeFileSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n == -1) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
