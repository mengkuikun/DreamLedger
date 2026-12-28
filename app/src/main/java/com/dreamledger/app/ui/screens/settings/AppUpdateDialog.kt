package com.dreamledger.app.ui.screens.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.R as LucideR
import com.dreamledger.app.BuildConfig
import com.dreamledger.app.data.update.ApkDownloadPhase
import com.dreamledger.app.data.update.ApkInstallLaunchResult
import com.dreamledger.app.data.update.ApkInstaller
import com.dreamledger.app.data.update.AppUpdateParser
import com.dreamledger.app.data.update.AppUpdateRelease
import com.dreamledger.app.ui.theme.LocalDreamColors
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.io.File

@Composable
fun AppUpdateDialog(
    state: AppUpdateUiState,
    onDismiss: () -> Unit,
    onRetryCheck: () -> Unit,
    onIgnoreVersion: () -> Unit,
    onStartDownloadAndVerify: (onReadyToInstall: (File) -> Unit) -> Unit,
    onCancelDownload: () -> Unit,
    onNeedsInstallPermission: (Boolean) -> Unit,
    onInstallError: (String) -> Unit,
    onCopyMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val dreamColors = LocalDreamColors.current
    val release = state.availableRelease

    val dialogTitle = when {
        release != null -> "发现新版本 v${release.versionName}"
        state.isError -> "检查更新失败"
        else -> "应用更新"
    }

    val launchInstall: (File) -> Unit = { apkFile ->
        when (ApkInstaller.launchSystemInstaller(context, apkFile)) {
            ApkInstallLaunchResult.LAUNCHED -> {
                onNeedsInstallPermission(false)
            }
            ApkInstallLaunchResult.NEEDS_UNKNOWN_SOURCES_PERMISSION -> {
                onNeedsInstallPermission(true)
            }
            ApkInstallLaunchResult.FAILED -> {
                onInstallError("无法拉起系统安装器，请点击下方「浏览器下载」手动安装。")
            }
        }
    }

    OverlayDialog(
        show = state.showDialog,
        title = dialogTitle,
        onDismissRequest = onDismiss
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (release != null) {
                    UpdateReleaseContent(
                        release = release,
                        state = state,
                        onCopySha = { sha ->
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("DreamLedger APK SHA-256", sha))
                            onCopyMessage("已复制安装包 SHA-256 校验值")
                        },
                        onOpenUnknownSources = {
                            ApkInstaller.openUnknownSourcesSettings(context)
                        },
                        onIgnoreVersion = onIgnoreVersion
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedRectangle(14.dp))
                            .background(dreamColors.expense.copy(alpha = 0.08f))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = state.statusMessage ?: "暂无法获取最新版本信息，请稍后重试。",
                            color = MiuixTheme.colorScheme.onSurface,
                            fontSize = 13.sp,
                            lineHeight = 19.sp
                        )
                        Row(
                            modifier = Modifier
                                .clip(Capsule())
                                .clickable { openUpdateUrl(context, AppUpdateParser.RELEASES_WEB_URL) }
                                .padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "前往 GitHub 发布页查看",
                                color = MiuixTheme.colorScheme.primary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Icon(
                                painter = painterResource(LucideR.drawable.lucide_ic_external_link),
                                contentDescription = null,
                                tint = MiuixTheme.colorScheme.primary,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (release != null) {
                if (state.isDownloading) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TextButton(
                            text = "取消下载",
                            onClick = onCancelDownload,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 46.dp)
                        )
                        TextButton(
                            text = "后台下载",
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            onClick = onDismiss,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 46.dp)
                        )
                    }
                } else {
                    val directApkUrl = release.apkDownloadUrl?.takeIf { it.isNotBlank() }
                    val hasDirectApk = directApkUrl != null
                    val isAlreadyDownloaded = !state.downloadedApkPath.isNullOrBlank() &&
                        File(state.downloadedApkPath).isFile
                    val primaryText = when {
                        !hasDirectApk -> "前往发布页"
                        isAlreadyDownloaded -> "立即安装"
                        else -> "下载并安装"
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (directApkUrl != null) {
                            TextButton(
                                text = "浏览器下载",
                                onClick = {
                                    openUpdateUrl(context, directApkUrl)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 46.dp)
                            )
                        } else {
                            TextButton(
                                text = "关闭",
                                onClick = onDismiss,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 46.dp)
                            )
                        }
                        TextButton(
                            text = primaryText,
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            onClick = {
                                if (hasDirectApk) {
                                    onStartDownloadAndVerify(launchInstall)
                                } else {
                                    openUpdateUrl(context, release.htmlUrl)
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 46.dp)
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TextButton(
                        text = "关闭",
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 46.dp)
                    )
                    TextButton(
                        text = "重试",
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                        onClick = onRetryCheck,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 46.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun UpdateReleaseContent(
    release: AppUpdateRelease,
    state: AppUpdateUiState,
    onCopySha: (String) -> Unit,
    onOpenUnknownSources: () -> Unit,
    onIgnoreVersion: () -> Unit
) {
    val dreamColors = LocalDreamColors.current

    // Version meta pills
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        UpdateMetaPill(
            text = "v${BuildConfig.VERSION_NAME} → v${release.versionName}",
            accent = true
        )
        if (release.isPreRelease) {
            UpdateMetaPill(text = "测试版", accent = false)
        }
        if (release.apkSizeBytes > 0L) {
            UpdateMetaPill(text = AppUpdateParser.formatFileSize(release.apkSizeBytes), accent = false)
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = if (release.publishedDate.isNotBlank()) "发布日期：${release.publishedDate}" else "GitHub Releases",
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            fontSize = 12.sp
        )
        if (!state.isDownloading) {
            Text(
                text = "忽略此版本",
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(Capsule())
                    .clickable(onClick = onIgnoreVersion)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }

    // Unknown sources permission guidance (Android 8+) — pinned above release notes so CTA button is never hidden below scroll fold
    if (state.needsInstallPermissionHint && state.downloadedSha256Verified) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedRectangle(14.dp))
                .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.10f))
                .border(0.8.dp, MiuixTheme.colorScheme.primary.copy(alpha = 0.25f), RoundedRectangle(14.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "需要「安装未知应用」权限",
                color = MiuixTheme.colorScheme.primary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "安装包已下载并通过 SHA-256 校验。请在系统设置中允许夢账安装应用，返回后点击「立即安装」即可直接完成升级，无需重复下载。",
                color = MiuixTheme.colorScheme.onSurface,
                fontSize = 12.sp,
                lineHeight = 18.sp
            )
            TextButton(
                text = "前往系统设置授权",
                colors = ButtonDefaults.textButtonColorsPrimary(),
                onClick = onOpenUnknownSources,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 42.dp)
            )
        }
    }

    // Release notes box
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedRectangle(14.dp))
            .background(MiuixTheme.colorScheme.surface)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "更新内容",
            color = MiuixTheme.colorScheme.onSurface,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = release.releaseNotes.ifBlank { "本次更新包含体验优化与稳定性修复，点击下方「在浏览器中查看发布页」可浏览完整说明。" },
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            fontSize = 12.sp,
            lineHeight = 18.sp
        )
    }

    // SHA-256 verification summary box
    val displaySha = state.downloadedSha256 ?: release.expectedSha256
    if (!displaySha.isNullOrBlank()) {
        val verified = state.downloadedSha256Verified
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedRectangle(14.dp))
                .background(
                    if (verified) dreamColors.income.copy(alpha = 0.10f)
                    else MiuixTheme.colorScheme.surface
                )
                .clickable { onCopySha(displaySha) }
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (verified) "APK SHA-256（已强校验通过）" else "APK SHA-256（安装前自动校验）",
                    color = if (verified) dreamColors.income else MiuixTheme.colorScheme.onSurface,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Icon(
                    painter = painterResource(LucideR.drawable.lucide_ic_copy),
                    contentDescription = "复制 SHA-256",
                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.size(13.dp)
                )
            }
            Text(
                text = displaySha,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                fontSize = 10.sp,
                lineHeight = 14.sp,
                fontFamily = FontFamily.Monospace
            )
        }
    }

    // Streaming download & SHA-256 verification progress card
    if (state.isDownloading) {
        val progress = state.downloadProgress
        val phaseText = when (progress?.phase) {
            ApkDownloadPhase.VERIFYING -> "正在校验安装包 SHA-256 完整性..."
            else -> {
                val downloaded = AppUpdateParser.formatFileSize(progress?.downloadedBytes ?: 0L)
                val total = if ((progress?.totalBytes ?: 0L) > 0L) {
                    AppUpdateParser.formatFileSize(progress!!.totalBytes)
                } else {
                    "未知大小"
                }
                val pct = progress?.fraction?.let { " (${(it * 100).toInt()}%)" } ?: ""
                "正在下载安装包：$downloaded / $total$pct"
            }
        }
        val barFraction = when (progress?.phase) {
            ApkDownloadPhase.VERIFYING -> 1f
            else -> progress?.fraction ?: 0.15f
        }.coerceIn(0.04f, 1f)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedRectangle(14.dp))
                .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.08f))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = phaseText,
                color = MiuixTheme.colorScheme.onSurface,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(Capsule())
                    .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.10f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(barFraction)
                        .fillMaxHeight()
                        .clip(Capsule())
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    MiuixTheme.colorScheme.primary,
                                    MiuixTheme.colorScheme.primary.copy(alpha = 0.78f)
                                )
                            )
                        )
                )
            }
        }
    }

    // Download / verification failure card
    if (!state.downloadErrorMessage.isNullOrBlank()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedRectangle(14.dp))
                .background(dreamColors.expense.copy(alpha = 0.10f))
                .padding(12.dp)
        ) {
            Text(
                text = state.downloadErrorMessage,
                color = dreamColors.expense,
                fontSize = 12.sp,
                lineHeight = 18.sp
            )
        }
    }
}

@Composable
private fun UpdateMetaPill(
    text: String,
    accent: Boolean
) {
    Box(
        modifier = Modifier
            .clip(Capsule())
            .background(
                if (accent) MiuixTheme.colorScheme.primary.copy(alpha = 0.14f)
                else MiuixTheme.colorScheme.surface
            )
            .padding(horizontal = 9.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            color = if (accent) MiuixTheme.colorScheme.primary
            else MiuixTheme.colorScheme.onSurfaceVariantSummary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

private fun openUpdateUrl(context: Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
    }
}
