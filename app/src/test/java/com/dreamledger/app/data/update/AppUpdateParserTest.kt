package com.dreamledger.app.data.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateParserTest {

    private val sampleApkSha = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
    private val sampleReleasesJson = """
        [
          {
            "tag_name": "v1.1.0-beta.1",
            "name": "夢账 DreamLedger v1.1.0-beta.1",
            "body": "测试版新特性\n| **APK SHA-256** | `$sampleApkSha` |",
            "draft": false,
            "prerelease": true,
            "published_at": "2027-01-10T08:30:00Z",
            "html_url": "https://github.com/mengkuikun/DreamLedger/releases/tag/v1.1.0-beta.1",
            "assets": [
              {
                "name": "DreamLedger-v1.1.0-beta.1-release.apk",
                "size": 2621440,
                "browser_download_url": "https://github.com/mengkuikun/DreamLedger/releases/download/v1.1.0-beta.1/DreamLedger-v1.1.0-beta.1-release.apk"
              },
              {
                "name": "SHA256SUMS.txt",
                "size": 102,
                "browser_download_url": "https://github.com/mengkuikun/DreamLedger/releases/download/v1.1.0-beta.1/SHA256SUMS.txt"
              }
            ]
          },
          {
            "tag_name": "v2.0.0",
            "name": "Draft Release",
            "body": "Unpublished draft",
            "draft": true,
            "prerelease": false,
            "published_at": "2027-02-01T00:00:00Z",
            "html_url": "https://github.com/mengkuikun/DreamLedger/releases/tag/v2.0.0",
            "assets": []
          },
          {
            "tag_name": "nightly-build",
            "name": "Invalid SemVer Tag",
            "draft": false,
            "prerelease": false,
            "assets": []
          },
          {
            "tag_name": "v1.0.0",
            "name": "夢账 DreamLedger v1.0.0",
            "body": "正式首版发布\n| **签名证书 SHA-256** | `5F:CB:4B:09:A5:01:25:7F:A7:89:67:76:6F:B7:AC:47:77:70:DA:9D:23:80:39:E6:D8:87:6B:95:55:6B:2F:23` |\n| **APK SHA-256** | `$sampleApkSha` |",
            "draft": false,
            "prerelease": false,
            "published_at": "2027-01-01T12:00:00Z",
            "html_url": "https://github.com/mengkuikun/DreamLedger/releases/tag/v1.0.0",
            "assets": [
              {
                "name": "DreamLedger-v1.0.0-debug.apk",
                "size": 9000000,
                "browser_download_url": "https://example.com/debug.apk"
              },
              {
                "name": "DreamLedger-v1.0.0-release.apk",
                "size": 2516582,
                "browser_download_url": "https://github.com/mengkuikun/DreamLedger/releases/download/v1.0.0/DreamLedger-v1.0.0-release.apk"
              },
              {
                "name": "SHA256SUMS.txt",
                "size": 100,
                "browser_download_url": "https://github.com/mengkuikun/DreamLedger/releases/download/v1.0.0/SHA256SUMS.txt"
              }
            ]
          }
        ]
    """.trimIndent()

    @Test
    fun stableChannelSkipsDraftInvalidAndPreReleaseAndPicksReleaseApk() {
        val dtos = AppUpdateParser.parseReleasesJson(sampleReleasesJson)
        val selected = AppUpdateParser.selectLatestUpdate(
            releases = dtos,
            currentVersionName = "1.0.0-beta.2",
            includePreReleases = false
        )

        assertNotNull(selected)
        assertEquals("1.0.0", selected!!.versionName)
        assertEquals("v1.0.0", selected.tagName)
        assertFalse(selected.isPreRelease)
        assertEquals("2027-01-01", selected.publishedDate)
        assertEquals("DreamLedger-v1.0.0-release.apk", selected.apkFileName)
        assertEquals(sampleApkSha, selected.expectedSha256)
    }

    @Test
    fun preReleaseChannelSelectsHighestBetaRelease() {
        val dtos = AppUpdateParser.parseReleasesJson(sampleReleasesJson)
        val selected = AppUpdateParser.selectLatestUpdate(
            releases = dtos,
            currentVersionName = "1.0.0",
            includePreReleases = true
        )

        assertNotNull(selected)
        assertEquals("1.1.0-beta.1", selected!!.versionName)
        assertTrue(selected.isPreRelease)
        assertEquals("2027-01-10", selected.publishedDate)
    }

    @Test
    fun returnsNullWhenAlreadyAtOrAboveLatestVersion() {
        val dtos = AppUpdateParser.parseReleasesJson(sampleReleasesJson)
        assertNull(
            AppUpdateParser.selectLatestUpdate(
                releases = dtos,
                currentVersionName = "1.0.0",
                includePreReleases = false
            )
        )
        assertNull(
            AppUpdateParser.selectLatestUpdate(
                releases = dtos,
                currentVersionName = "1.1.0-beta.1",
                includePreReleases = true
            )
        )
    }

    @Test
    fun extractsChecksumMatchingTargetFilenameAndSanitizesPaths() {
        val otherSha = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
        val sums = """
            $otherSha  other-file.zip
            $sampleApkSha  DreamLedger-v1.0.0-release.apk
        """.trimIndent()

        assertEquals(
            sampleApkSha,
            AppUpdateParser.extractSha256FromChecksumFile(sums, "DreamLedger-v1.0.0-release.apk")
        )
        assertEquals(
            "DreamLedger-v1.0.0-release.apk",
            AppUpdateParser.sanitizeApkFileName("DreamLedger-v1.0.0-release.apk", "1.0.0")
        )
        assertEquals(
            ".._.._evil.apk",
            AppUpdateParser.sanitizeApkFileName("../../evil.apk", "1.0.0")
        )
        assertEquals(
            "DreamLedger-v1.0.0-release.apk",
            AppUpdateParser.sanitizeApkFileName("not-an-apk.txt", "1.0.0")
        )
    }

    @Test
    fun parseReleasesAtomFallbackExtractsTagNotesAndApkAssets() {
        val atomXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom">
              <entry>
                <id>tag:github.com,2008:Repository/12345/v1.0.0-beta.3</id>
                <updated>2026-12-27T17:00:00Z</updated>
                <link rel="alternate" type="text/html" href="https://github.com/mengkuikun/DreamLedger/releases/tag/v1.0.0-beta.3"/>
                <title>夢账 DreamLedger v1.0.0-beta.3</title>
                <content type="html">&lt;p&gt;APK SHA-256: $sampleApkSha&lt;/p&gt;</content>
              </entry>
            </feed>
        """.trimIndent()

        val dtos = AppUpdateParser.parseReleasesAtom(atomXml)
        assertEquals(1, dtos.size)
        val selected = AppUpdateParser.selectLatestUpdate(
            releases = dtos,
            currentVersionName = "1.0.0-beta.2",
            includePreReleases = true
        )
        assertNotNull(selected)
        assertEquals("1.0.0-beta.3", selected!!.versionName)
        assertTrue(selected.isPreRelease)
        assertEquals("DreamLedger-v1.0.0-beta.3-release.apk", selected.apkFileName)
        assertEquals(sampleApkSha, selected.expectedSha256)
    }

    @Test
    fun failClosedSha256VerificationRejectsMissingOrMismatchedDigest() {
        // Exact match (case-insensitive) passes
        AppUpdateParser.requireVerifiedSha256(sampleApkSha.uppercase(), sampleApkSha)

        // Missing or blank expected digest MUST throw SecurityException (never allow unverified install)
        for (badExpected in listOf(null, "", "   ", "not-a-sha256")) {
            var threw = false
            try {
                AppUpdateParser.requireVerifiedSha256(sampleApkSha, badExpected)
            } catch (_: SecurityException) {
                threw = true
            }
            assertTrue("Expected SecurityException for missing/invalid expected SHA: $badExpected", threw)
        }

        // Digest mismatch MUST throw SecurityException
        val tampered = "ffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffff"
        var mismatchThrew = false
        try {
            AppUpdateParser.requireVerifiedSha256(tampered, sampleApkSha)
        } catch (_: SecurityException) {
            mismatchThrew = true
        }
        assertTrue("Expected SecurityException for SHA-256 mismatch", mismatchThrew)
    }

    @Test
    fun formatsReleaseNotesStrippingCiTableWhilePreservingSha256Extraction() {
        val combinedBody = """
            ### 安全与稳定性修复
            - **口语记账整单实付**：自动识别整单优惠并按比例分摊到子项。
            - **更新校验加固**：强制校验 `SHA-256` 后才允许拉起安装。

            ---

            | 构建校验项 | 详情 |
            | :--- | :--- |
            | **安装包** | `DreamLedger-v1.0.0-beta.5-release.apk` |
            | **APK SHA-256** | `$sampleApkSha` |
        """.trimIndent()

        val formatted = AppUpdateParser.formatReleaseNotesForDisplay(combinedBody)
        assertTrue(formatted.contains("【安全与稳定性修复】"))
        assertTrue(formatted.contains("• 口语记账整单实付：自动识别整单优惠并按比例分摊到子项。"))
        assertTrue(formatted.contains("• 更新校验加固：强制校验 SHA-256 后才允许拉起安装。"))
        assertFalse(formatted.contains("|"))
        assertFalse(formatted.contains("---"))
        assertFalse(formatted.contains(sampleApkSha))

        // Raw SHA-256 extraction must still succeed before display formatting
        val selected = AppUpdateParser.selectLatestUpdate(
            releases = listOf(
                GitHubReleaseDto(
                    tagName = "v1.0.0-beta.5",
                    name = "夢账 DreamLedger v1.0.0-beta.5",
                    body = combinedBody,
                    draft = false,
                    prerelease = true,
                    publishedAt = "2026-12-28T10:00:00Z",
                    htmlUrl = "https://github.com/mengkuikun/DreamLedger/releases/tag/v1.0.0-beta.5",
                    assets = listOf(
                        GitHubReleaseAssetDto(
                            name = "DreamLedger-v1.0.0-beta.5-release.apk",
                            size = 2500000L,
                            browserDownloadUrl = "https://github.com/mengkuikun/DreamLedger/releases/download/v1.0.0-beta.5/DreamLedger-v1.0.0-beta.5-release.apk"
                        )
                    )
                )
            ),
            currentVersionName = "1.0.0-beta.4",
            includePreReleases = true
        )
        assertNotNull(selected)
        assertEquals(sampleApkSha, selected!!.expectedSha256)
        assertEquals(formatted, selected.releaseNotes)

        // Legacy CI-table-only release body should format to empty so dialog displays clean fallback
        val legacyCiOnlyBody = """
            ## 夢账 DreamLedger v1.0.0-beta.4

            由 GitHub Actions 自动完成全部 JVM 单元测试、Android Lint 静态检查。

            | 项目 | 详情 |
            | :--- | :--- |
            | **APK SHA-256** | `$sampleApkSha` |
            | **详细变更** | 请查看仓库根目录 `CHANGELOG.md` |
        """.trimIndent()
        assertEquals("", AppUpdateParser.formatReleaseNotesForDisplay(legacyCiOnlyBody))
    }

    @Test
    fun mapsRawDownloadExceptionsToFriendlyChineseMessages() {
        val h2Preface = AppUpdateParser.describeDownloadError(
            java.io.IOException("Required SETTINGS preface not received")
        )
        assertTrue(h2Preface.contains("中断"))
        assertFalse(h2Preface.contains("SETTINGS"))

        val timeout = AppUpdateParser.describeDownloadError(java.net.SocketTimeoutException("timeout"))
        assertTrue(timeout.contains("超时"))

        val dns = AppUpdateParser.describeDownloadError(java.net.UnknownHostException("objects.githubusercontent.com"))
        assertTrue(dns.contains("地址"))

        val ssl = AppUpdateParser.describeDownloadError(javax.net.ssl.SSLHandshakeException("handshake failed"))
        assertTrue(ssl.contains("安全连接"))

        val localizedHttp = AppUpdateParser.describeDownloadError(java.io.IOException("下载安装包失败（HTTP 502）"))
        assertEquals("下载安装包失败（HTTP 502）", localizedHttp)

        val sec = AppUpdateParser.describeDownloadError(SecurityException("安装包 SHA-256 校验失败"))
        assertEquals("安装包 SHA-256 校验失败", sec)
    }
}
