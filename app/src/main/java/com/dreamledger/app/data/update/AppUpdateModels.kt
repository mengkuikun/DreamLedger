package com.dreamledger.app.data.update

import androidx.compose.runtime.Immutable
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.io.File

@Serializable
data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    @SerialName("name") val name: String = "",
    @SerialName("body") val body: String = "",
    @SerialName("draft") val draft: Boolean = false,
    @SerialName("prerelease") val prerelease: Boolean = false,
    @SerialName("published_at") val publishedAt: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("assets") val assets: List<GitHubReleaseAssetDto> = emptyList()
)

@Serializable
data class GitHubReleaseAssetDto(
    @SerialName("name") val name: String = "",
    @SerialName("size") val size: Long = 0L,
    @SerialName("browser_download_url") val browserDownloadUrl: String = "",
    @SerialName("content_type") val contentType: String = ""
)

@Immutable
data class AppUpdateRelease(
    val versionName: String,
    val tagName: String,
    val title: String,
    val releaseNotes: String,
    val publishedDate: String,
    val isPreRelease: Boolean,
    val htmlUrl: String,
    val apkDownloadUrl: String?,
    val apkFileName: String?,
    val apkSizeBytes: Long,
    val sha256AssetUrl: String?,
    val expectedSha256: String?
)

enum class UpdateErrorKind {
    PRIVATE_OR_NOT_FOUND,
    RATE_LIMITED,
    NETWORK,
    UNKNOWN
}

sealed interface UpdateCheckResult {
    data class UpdateAvailable(
        val release: AppUpdateRelease,
        val etag: String?
    ) : UpdateCheckResult

    data class UpToDate(
        val currentVersion: String,
        val etag: String?
    ) : UpdateCheckResult

    data object NotModified : UpdateCheckResult

    data class Error(
        val message: String,
        val kind: UpdateErrorKind
    ) : UpdateCheckResult
}

enum class ApkDownloadPhase {
    DOWNLOADING,
    VERIFYING
}

@Immutable
data class ApkDownloadProgress(
    val downloadedBytes: Long,
    val totalBytes: Long,
    val phase: ApkDownloadPhase
) {
    val fraction: Float?
        get() = if (totalBytes > 0L) {
            (downloadedBytes.toDouble() / totalBytes.toDouble()).toFloat().coerceIn(0f, 1f)
        } else {
            null
        }
}

data class ApkDownloadOutcome(
    val apkFile: File,
    val actualSha256: String,
    val sha256Verified: Boolean
)
