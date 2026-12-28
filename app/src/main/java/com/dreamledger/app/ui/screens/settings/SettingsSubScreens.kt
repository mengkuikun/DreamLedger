package com.dreamledger.app.ui.screens.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.R as LucideR
import com.dreamledger.app.BuildConfig
import com.dreamledger.app.domain.model.UserPreferences
import com.dreamledger.app.ui.components.glass.describeDeviceGlassCapability
import com.dreamledger.app.ui.components.kernelsu.DreamSectionCard
import com.dreamledger.app.ui.components.kernelsu.DreamSectionHeader
import com.dreamledger.app.ui.theme.LocalDreamColors
import com.dreamledger.app.ui.util.dreamScrollEndHaptic
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import java.io.File

enum class SettingsSubPage {
    THEME,
    ABOUT,
    CHANGELOG,
    OPEN_SOURCE
}

@Composable
internal fun SettingsLeadingIcon(
    @androidx.annotation.DrawableRes iconRes: Int,
    tint: Color = MiuixTheme.colorScheme.onBackground
) {
    Icon(
        painter = painterResource(iconRes),
        contentDescription = null,
        tint = tint,
        modifier = Modifier
            .padding(end = 16.dp)
            .size(24.dp)
    )
}

@Composable
private fun SubPageTopBar(
    title: String,
    onBack: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(Capsule())
                .background(MiuixTheme.colorScheme.surfaceContainer)
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(LucideR.drawable.lucide_ic_arrow_left),
                contentDescription = "返回",
                tint = MiuixTheme.colorScheme.onSurface,
                modifier = Modifier.size(18.dp)
            )
        }
        Text(
            text = title,
            color = MiuixTheme.colorScheme.onSurface,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun AboutSubScreen(
    maxRefreshRateHz: Int,
    preferences: UserPreferences,
    updateState: AppUpdateUiState,
    hasUpdateBadge: Boolean,
    statusBanner: String?,
    onConsumeBanner: () -> Unit,
    onSetAutoCheckUpdates: (Boolean) -> Unit,
    onSetReceivePreReleases: (Boolean) -> Unit,
    onCheckUpdatesManually: () -> Unit,
    onOpenUpdateDialog: () -> Unit,
    onDismissUpdateDialog: () -> Unit,
    onIgnoreUpdateVersion: () -> Unit,
    onStartApkDownloadAndVerify: ((File) -> Unit) -> Unit,
    onCancelApkDownload: () -> Unit,
    onSetNeedsInstallPermissionHint: (Boolean) -> Unit,
    onSetDownloadErrorMessage: (String?) -> Unit,
    onBack: () -> Unit,
    onOpenChangelog: () -> Unit,
    onOpenOpenSource: () -> Unit,
    onReplayOnboarding: () -> Unit,
    onCopyMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val dreamColors = LocalDreamColors.current
    val isDark = dreamColors.isDark
    var showReplayConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(statusBanner) {
        if (!statusBanner.isNullOrBlank()) {
            delay(3_200L)
            onConsumeBanner()
        }
    }

    val heroBase = lerp(
        MiuixTheme.colorScheme.surfaceContainer,
        MiuixTheme.colorScheme.primaryContainer,
        if (isDark) 0.50f else 0.72f
    )
    val heroShape = RoundedRectangle(24.dp)
    val rimBrush = Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = if (isDark) 0.18f else 0.85f),
            MiuixTheme.colorScheme.primary.copy(alpha = 0.12f)
        )
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.surface)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        SubPageTopBar(title = "关于夢账", onBack = onBack)

        AnimatedVisibility(
            visible = !statusBanner.isNullOrBlank(),
            enter = expandVertically() + fadeIn(tween(160)),
            exit = shrinkVertically() + fadeOut(tween(140))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(RoundedRectangle(14.dp))
                    .background(MiuixTheme.colorScheme.primaryContainer)
                    .clickable(onClick = onConsumeBanner)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(
                    text = statusBanner.orEmpty(),
                    color = MiuixTheme.colorScheme.onPrimaryContainer,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .dreamScrollEndHaptic(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "about_hero") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(heroShape)
                        .background(heroBase)
                        .border(0.85.dp, rimBrush, heroShape)
                        .padding(horizontal = 22.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedRectangle(18.dp))
                            .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(LucideR.drawable.lucide_ic_wallet_cards),
                            contentDescription = null,
                            tint = MiuixTheme.colorScheme.primary,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "夢账 DreamLedger",
                        color = MiuixTheme.colorScheme.onSurface,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    if (hasUpdateBadge && updateState.availableRelease != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .clip(Capsule())
                                .background(MiuixTheme.colorScheme.primary)
                                .clickable(onClick = onOpenUpdateDialog)
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "发现新版本 v${updateState.availableRelease.versionName} · 点击更新",
                                color = MiuixTheme.colorScheme.onPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        InfoPill("${maxRefreshRateHz}Hz 高刷")
                        InfoPill("Android ${Build.VERSION.RELEASE}")
                        InfoPill("全离线账务")
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = describeDeviceGlassCapability(),
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        fontSize = 11.sp
                    )
                }
            }

            item(key = "about_updates") {
                val updateSummary = when {
                    updateState.isChecking -> "正在连接 GitHub 检查最新版本..."
                    updateState.isDownloading && updateState.availableRelease != null -> {
                        val pct = updateState.downloadProgress?.fraction?.let { " ${(it * 100).toInt()}%" }.orEmpty()
                        "正在下载 v${updateState.availableRelease.versionName}$pct · 点击查看进度"
                    }
                    hasUpdateBadge && updateState.availableRelease != null -> {
                        "发现新版本 v${updateState.availableRelease.versionName} · 点击查看日志与校验安装"
                    }
                    !updateState.statusMessage.isNullOrBlank() -> updateState.statusMessage
                    else -> "当前 v${BuildConfig.VERSION_NAME} · 从 GitHub Releases 检查并校验更新"
                }

                Column(modifier = Modifier.fillMaxWidth()) {
                    DreamSectionHeader(title = "应用更新")
                    DreamSectionCard {
                        ArrowPreference(
                            title = "检查更新",
                            summary = updateSummary,
                            startAction = {
                                SettingsLeadingIcon(
                                    iconRes = com.dreamledger.app.R.drawable.ic_pref_system_update,
                                    tint = if (hasUpdateBadge || updateState.isDownloading) {
                                        MiuixTheme.colorScheme.primary
                                    } else {
                                        MiuixTheme.colorScheme.onBackground
                                    }
                                )
                            },
                            onClick = {
                                if (updateState.isDownloading || (hasUpdateBadge && updateState.availableRelease != null)) {
                                    onOpenUpdateDialog()
                                } else {
                                    onCheckUpdatesManually()
                                }
                            }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            thickness = 0.6.dp,
                            color = MiuixTheme.colorScheme.dividerLine
                        )
                        SwitchPreference(
                            title = "启动时自动检查更新",
                            summary = "开启后冷启动静默检查（24 小时冷却、仅轻角标提示）；关闭后完全零联网，仅手动检查",
                            startAction = { SettingsLeadingIcon(com.dreamledger.app.R.drawable.ic_pref_schedule) },
                            checked = preferences.autoCheckUpdatesEnabled,
                            onCheckedChange = onSetAutoCheckUpdates
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            thickness = 0.6.dp,
                            color = MiuixTheme.colorScheme.dividerLine
                        )
                        SwitchPreference(
                            title = "接收测试版更新（Beta / RC）",
                            summary = "开启后可提前体验预发行测试版，关闭则仅追踪正式稳定版",
                            startAction = { SettingsLeadingIcon(com.dreamledger.app.R.drawable.ic_pref_rocket_launch) },
                            checked = preferences.receivePreReleaseUpdates,
                            onCheckedChange = onSetReceivePreReleases
                        )
                    }
                }
            }

            item(key = "about_entries") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    DreamSectionHeader(title = "版本与致谢")
                    DreamSectionCard {
                        ArrowPreference(
                            title = "更新日志",
                            summary = "查看 v${BuildConfig.VERSION_NAME} 及历史版本演进时间线",
                            startAction = { SettingsLeadingIcon(com.dreamledger.app.R.drawable.ic_pref_new_releases) },
                            onClick = onOpenChangelog
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            thickness = 0.6.dp,
                            color = MiuixTheme.colorScheme.dividerLine
                        )
                        ArrowPreference(
                            title = "开源协议与第三方致谢",
                            summary = "本项目采用 Apache-2.0 · 致谢 miuix、AndroidLiquidGlass、Lucide、Vico、OkHttp",
                            startAction = { SettingsLeadingIcon(com.dreamledger.app.R.drawable.ic_pref_balance) },
                            onClick = onOpenOpenSource
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            thickness = 0.6.dp,
                            color = MiuixTheme.colorScheme.dividerLine
                        )
                        ArrowPreference(
                            title = "重新体验使用引导",
                            summary = "30 秒聚光灯导览底栏拖拽、口语多笔记账与实体卡包",
                            startAction = { SettingsLeadingIcon(com.dreamledger.app.R.drawable.ic_pref_explore) },
                            onClick = { showReplayConfirm = true }
                        )
                    }
                }
            }

            item(key = "about_support") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    DreamSectionHeader(title = "项目与环境")
                    DreamSectionCard {
                        ArrowPreference(
                            title = "复制设备与版本摘要",
                            summary = "快速复制版本号、系统 API、刷新率与液态玻璃能力，便于反馈排查",
                            startAction = { SettingsLeadingIcon(com.dreamledger.app.R.drawable.ic_pref_content_copy) },
                            onClick = {
                                val summary = buildString {
                                    appendLine("App: 夢账 DreamLedger v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                                    appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
                                    appendLine("OS: Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
                                    appendLine("Display: max ${maxRefreshRateHz}Hz")
                                    append("Glass: ${describeDeviceGlassCapability()}")
                                }
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("DreamLedger Env Info", summary))
                                onCopyMessage("已复制版本与设备摘要到剪贴板")
                            }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            thickness = 0.6.dp,
                            color = MiuixTheme.colorScheme.dividerLine
                        )
                        ArrowPreference(
                            title = "GitHub 项目主页",
                            summary = "github.com/mengkuikun/DreamLedger",
                            startAction = { SettingsLeadingIcon(com.dreamledger.app.R.drawable.ic_pref_github) },
                            onClick = {
                                openExternalUrl(context, "https://github.com/mengkuikun/DreamLedger")
                            }
                        )
                    }
                }
            }
        }
    }

    AppUpdateDialog(
        state = updateState,
        onDismiss = onDismissUpdateDialog,
        onRetryCheck = onCheckUpdatesManually,
        onIgnoreVersion = onIgnoreUpdateVersion,
        onStartDownloadAndVerify = onStartApkDownloadAndVerify,
        onCancelDownload = onCancelApkDownload,
        onNeedsInstallPermission = onSetNeedsInstallPermissionHint,
        onInstallError = { msg -> onSetDownloadErrorMessage(msg) },
        onCopyMessage = onCopyMessage
    )

    OverlayDialog(
        show = showReplayConfirm,
        title = "重新进入使用引导？",
        summary = "将回到账单页并开启 6 步聚光灯导览，带你快速回顾底栏拖拽、口语记账与实体卡包，过程中可随时跳过。",
        onDismissRequest = { showReplayConfirm = false }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TextButton(
                text = "取消",
                onClick = { showReplayConfirm = false },
                modifier = Modifier.weight(1f)
            )
            TextButton(
                text = "开始引导",
                colors = ButtonDefaults.textButtonColorsPrimary(),
                onClick = {
                    showReplayConfirm = false
                    onReplayOnboarding()
                },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
fun ChangelogSubScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dreamColors = LocalDreamColors.current
    val haptic = LocalHapticFeedback.current
    val releases = remember { ChangelogRegistry.releases }
    // Default all collapsed + strict accordion (opening another release collapses the current one)
    var expandedVersion by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.surface)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        SubPageTopBar(title = "更新日志", onBack = onBack)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .dreamScrollEndHaptic(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            itemsIndexed(releases, key = { _, rel -> rel.version }) { index, release ->
                val expanded = expandedVersion == release.version
                val isLatest = index == 0
                val chevronRotation by animateFloatAsState(
                    targetValue = if (expanded) 180f else 0f,
                    animationSpec = spring(
                        dampingRatio = 0.82f,
                        stiffness = Spring.StiffnessMedium
                    ),
                    label = "changelog_chevron_rot"
                )

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 20.dp,
                    insideMargin = PaddingValues(16.dp),
                    colors = CardDefaults.defaultColors(
                        color = MiuixTheme.colorScheme.surfaceContainer
                    ),
                    pressFeedbackType = PressFeedbackType.Sink,
                    showIndication = false,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        expandedVersion = if (expanded) null else release.version
                    }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isLatest) MiuixTheme.colorScheme.primary
                                        else MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.45f)
                                    )
                            )
                            Text(
                                text = release.version,
                                color = MiuixTheme.colorScheme.onSurface,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Box(
                                modifier = Modifier
                                    .clip(Capsule())
                                    .background(
                                        if (isLatest) MiuixTheme.colorScheme.primary.copy(alpha = 0.14f)
                                        else MiuixTheme.colorScheme.surface
                                    )
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = release.badge,
                                    color = if (isLatest) MiuixTheme.colorScheme.primary
                                    else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = release.date,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                fontSize = 12.sp
                            )
                            Icon(
                                painter = painterResource(LucideR.drawable.lucide_ic_chevron_down),
                                contentDescription = null,
                                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier
                                    .size(16.dp)
                                    .graphicsLayer { rotationZ = chevronRotation }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = release.summary,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    )

                    AnimatedVisibility(
                        visible = expanded,
                        enter = expandVertically(
                            animationSpec = spring(
                                dampingRatio = 0.85f,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        ) + fadeIn(tween(180)),
                        exit = shrinkVertically(
                            animationSpec = spring(
                                dampingRatio = 0.90f,
                                stiffness = Spring.StiffnessMedium
                            )
                        ) + fadeOut(tween(140))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(9.dp)
                        ) {
                            HorizontalDivider(
                                thickness = 0.6.dp,
                                color = MiuixTheme.colorScheme.dividerLine
                            )
                            release.items.forEach { item ->
                                val tagColor = when (item.type) {
                                    ChangelogChangeType.ADDED -> dreamColors.income
                                    ChangelogChangeType.IMPROVED -> dreamColors.accentBlue
                                    ChangelogChangeType.FIXED -> Color(0xFFF59E0B)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .padding(top = 2.dp)
                                            .clip(Capsule())
                                            .background(tagColor.copy(alpha = 0.14f))
                                            .padding(horizontal = 7.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = item.type.label,
                                            color = tagColor,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    Text(
                                        text = item.text,
                                        color = MiuixTheme.colorScheme.onSurface,
                                        fontSize = 13.sp,
                                        lineHeight = 19.sp,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun OpenSourceSubScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val credits = remember { ChangelogRegistry.openSourceCredits }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.surface)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        SubPageTopBar(title = "第三方开源库致谢", onBack = onBack)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .dreamScrollEndHaptic(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "oss_header") {
                DreamSectionHeader(title = "核心依赖开源项目（点击可访问主页）")
            }

            items(credits, key = { it.name }) { credit ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 18.dp,
                    insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    colors = CardDefaults.defaultColors(
                        color = MiuixTheme.colorScheme.surfaceContainer
                    ),
                    pressFeedbackType = PressFeedbackType.Sink,
                    showIndication = false,
                    onClick = { openExternalUrl(context, credit.url) }
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = credit.name,
                                    color = MiuixTheme.colorScheme.onSurface,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(Capsule())
                                        .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.12f))
                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = credit.license,
                                        color = MiuixTheme.colorScheme.primary,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            Icon(
                                painter = painterResource(LucideR.drawable.lucide_ic_external_link),
                                contentDescription = "打开主页",
                                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Text(
                            text = "版本：${credit.version}",
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = credit.description,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            fontSize = 12.sp,
                            lineHeight = 18.sp
                        )
                    }
                }
            }

            item(key = "oss_inspirations") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    DreamSectionHeader(title = "交互与架构灵感致谢")
                    DreamSectionCard(
                        cornerRadius = 18.dp,
                        insideMargin = PaddingValues(16.dp)
                    ) {
                        Text(
                            text = "感谢 KernelSU（Miuix 卡片与边缘触感美学）、RiseDiary（液态玻璃双层底栏实践）与 Everett406/TiYu（聚光灯使用引导与更新日志呈现思路）带来的设计启发。本应用所有源码均为独立原创实现。",
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            fontSize = 12.sp,
                            lineHeight = 19.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoPill(text: String) {
    Box(
        modifier = Modifier
            .clip(Capsule())
            .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.65f))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            color = MiuixTheme.colorScheme.onSurface,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

private fun openExternalUrl(context: Context, url: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        context.startActivity(intent)
    }
}
