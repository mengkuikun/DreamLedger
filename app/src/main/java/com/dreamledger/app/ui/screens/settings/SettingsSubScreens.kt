package com.dreamledger.app.ui.screens.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.R as LucideR
import com.dreamledger.app.BuildConfig
import com.dreamledger.app.R
import com.dreamledger.app.domain.model.AutoUpdateCheckMode
import com.dreamledger.app.domain.model.UserPreferences
import com.dreamledger.app.ui.components.glass.describeDeviceGlassCapability
import com.dreamledger.app.ui.components.kernelsu.DreamSectionCard
import com.dreamledger.app.ui.components.kernelsu.DreamSectionHeader
import com.dreamledger.app.ui.theme.LocalDreamColors
import com.dreamledger.app.ui.util.dreamScrollEndHaptic
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType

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
    onSetAutoUpdateCheckMode: (AutoUpdateCheckMode) -> Unit,
    onSetReceivePreReleases: (Boolean) -> Unit,
    onCheckUpdatesManually: () -> Unit,
    onOpenUpdateDialog: () -> Unit,
    onBack: () -> Unit,
    onOpenChangelog: () -> Unit,
    onOpenOpenSource: () -> Unit,
    onReplayOnboarding: () -> Unit,
    onCopyMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showReplayConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(statusBanner) {
        if (!statusBanner.isNullOrBlank()) {
            delay(3_200L)
            onConsumeBanner()
        }
    }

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
                AboutBrandHeroCard(
                    maxRefreshRateHz = maxRefreshRateHz,
                    updateState = updateState,
                    hasUpdateBadge = hasUpdateBadge,
                    onOpenUpdateDialog = onOpenUpdateDialog,
                    onCopyVersionInfo = {
                        val info = buildString {
                            append("夢账 DreamLedger v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE}) · ")
                            append("Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ")
                            append("${maxRefreshRateHz}Hz · ${describeDeviceGlassCapability()}")
                        }
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("DreamLedger Version", info))
                        onCopyMessage("已复制版本与设备信息")
                    }
                )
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
                        val autoUpdateModes = remember { AutoUpdateCheckMode.entries }
                        OverlayDropdownPreference(
                            title = "启动自动检查更新",
                            summary = preferences.autoUpdateCheckMode.summary,
                            startAction = { SettingsLeadingIcon(com.dreamledger.app.R.drawable.ic_pref_schedule) },
                            items = autoUpdateModes.map { it.title },
                            selectedIndex = autoUpdateModes.indexOf(preferences.autoUpdateCheckMode).coerceAtLeast(0),
                            onSelectedIndexChange = { idx ->
                                onSetAutoUpdateCheckMode(autoUpdateModes[idx])
                            }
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
private fun AboutBrandHeroCard(
    maxRefreshRateHz: Int,
    updateState: AppUpdateUiState,
    hasUpdateBadge: Boolean,
    onOpenUpdateDialog: () -> Unit,
    onCopyVersionInfo: () -> Unit
) {
    val dreamColors = LocalDreamColors.current
    val isDark = dreamColors.isDark
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val heroShape = RoundedRectangle(26.dp)
    val primaryColor = MiuixTheme.colorScheme.primary
    val surfaceContainer = MiuixTheme.colorScheme.surfaceContainer
    val primaryContainer = MiuixTheme.colorScheme.primaryContainer
    val secondaryContainer = MiuixTheme.colorScheme.secondaryContainer

    val baseStart = lerp(surfaceContainer, primaryContainer, if (isDark) 0.56f else 0.84f)
    val baseEnd = lerp(surfaceContainer, secondaryContainer, if (isDark) 0.36f else 0.54f)
    val orbOneColor = primaryColor.copy(alpha = if (isDark) 0.30f else 0.22f)
    val orbTwoColor = lerp(primaryColor, dreamColors.accentBlue, 0.50f).copy(alpha = if (isDark) 0.24f else 0.18f)
    val rimBrush = Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = if (isDark) 0.24f else 0.88f),
            primaryColor.copy(alpha = if (isDark) 0.16f else 0.20f)
        )
    )

    // Smooth low-cost continuous aurora drift (GPU drawBehind only, zero layout/recomposition cost)
    val auroraTransition = rememberInfiniteTransition(label = "about_hero_aurora")
    val auroraPhase by auroraTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 10_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "about_hero_aurora_phase"
    )

    // Non-consuming pointer observer aligned with Miuix native PressFeedbackType.Tilt
    // (opposite-corner pivot, full ±8° quadrant tilt, 12x camera distance, crisp 0.6/400 spring)
    var cardSize by remember { mutableStateOf(IntSize.Zero) }
    var isPressed by remember { mutableStateOf(false) }
    var targetTiltX by remember { mutableFloatStateOf(0f) }
    var targetTiltY by remember { mutableFloatStateOf(0f) }
    var tiltOrigin by remember { mutableStateOf(TransformOrigin.Center) }
    var pointerPx by remember { mutableStateOf(Offset.Unspecified) }

    val tiltX by animateFloatAsState(
        targetValue = if (isPressed) targetTiltX else 0f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 400f),
        label = "hero_tilt_x"
    )
    val tiltY by animateFloatAsState(
        targetValue = if (isPressed) targetTiltY else 0f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 400f),
        label = "hero_tilt_y"
    )
    val sheenAlpha by animateFloatAsState(
        targetValue = if (isPressed) (if (isDark) 0.22f else 0.56f) else 0f,
        animationSpec = tween(durationMillis = if (isPressed) 110 else 320),
        label = "hero_sheen_alpha"
    )

    // Playful icon tap easter egg: jelly bounce + gentle twist + expanding halo + slogan cycle
    val slogans = remember {
        listOf(
            "静水流深 · 笔笔清朗",
            "原生高刷 · 零广告零追踪",
            "本地优先 · 账务完全由你掌控",
            "液态玻璃 · 让记账也成享受"
        )
    }
    var sloganIndex by remember { mutableIntStateOf(0) }
    val iconBounceScale = remember { Animatable(1f) }
    val iconTwistDeg = remember { Animatable(0f) }
    val haloProgress = remember { Animatable(1f) }
    val sparklePath = remember { Path() }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                rotationX = tiltX
                rotationY = tiltY
                cameraDistance = 12f * density.density
                transformOrigin = tiltOrigin
            }
            .onSizeChanged { cardSize = it }
            .pointerInput(Unit) {
                val touchSlop = viewConfiguration.touchSlop
                awaitEachGesture {
                    var downPos = Offset.Unspecified
                    var tiltCaptured = false
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val active = event.changes.firstOrNull { it.pressed }
                        if (active != null) {
                            val pos = active.position
                            pointerPx = pos
                            if (!tiltCaptured) {
                                downPos = pos
                                if (cardSize.width > 0 && cardSize.height > 0) {
                                    tiltCaptured = true
                                    val halfW = cardSize.width / 2f
                                    val halfH = cardSize.height / 2f
                                    tiltOrigin = TransformOrigin(
                                        pivotFractionX = if (pos.x < halfW) 1f else 0f,
                                        pivotFractionY = if (pos.y < halfH) 1f else 0f
                                    )
                                    targetTiltX = if (pos.y < halfH) 8f else -8f
                                    targetTiltY = if (pos.x < halfW) -8f else 8f
                                }
                                isPressed = true
                            } else if (downPos != Offset.Unspecified && (pos - downPos).getDistance() > touchSlop) {
                                // Release tilt cleanly if the user starts scrolling the list
                                isPressed = false
                            }
                        } else {
                            isPressed = false
                            break
                        }
                    }
                }
            }
            .shadow(
                elevation = if (isDark) 10.dp else 8.dp,
                shape = heroShape,
                ambientColor = primaryColor.copy(alpha = if (isDark) 0.25f else 0.14f),
                spotColor = primaryColor.copy(alpha = if (isDark) 0.32f else 0.18f)
            )
            .clip(heroShape)
            .background(Brush.linearGradient(colors = listOf(baseStart, baseEnd)))
            .drawBehind {
                // Slow breathing aurora orbs
                val orb1Center = Offset(
                    x = size.width * (0.22f + 0.14f * cos(auroraPhase)),
                    y = size.height * (0.20f + 0.12f * sin(auroraPhase))
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(orbOneColor, Color.Transparent),
                        center = orb1Center,
                        radius = size.maxDimension * 0.72f
                    ),
                    radius = size.maxDimension * 0.72f,
                    center = orb1Center
                )
                val orb2Center = Offset(
                    x = size.width * (0.80f - 0.13f * sin(auroraPhase * 0.85f)),
                    y = size.height * (0.82f + 0.10f * cos(auroraPhase * 0.85f))
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(orbTwoColor, Color.Transparent),
                        center = orb2Center,
                        radius = size.maxDimension * 0.68f
                    ),
                    radius = size.maxDimension * 0.68f,
                    center = orb2Center
                )
                // Top glass specular wash
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (isDark) 0.08f else 0.34f),
                            Color.Transparent
                        ),
                        startY = 0f,
                        endY = size.height * 0.42f
                    )
                )
                // Ledger-themed frosted-glass silver ¥ coins + subtle glass sparkles
                val floatWave = sin(auroraPhase)
                val counterWave = cos(auroraPhase)
                drawFrostedSilverCoin(
                    center = Offset(
                        x = size.width - 28.dp.toPx(),
                        y = size.height - 26.dp.toPx() + floatWave * 2.4.dp.toPx()
                    ),
                    radius = 50.dp.toPx(),
                    tiltDegrees = -14f + floatWave * 1.6f,
                    primaryColor = primaryColor,
                    isDark = isDark,
                    prominence = 1f
                )
                drawFrostedSilverCoin(
                    center = Offset(
                        x = 30.dp.toPx(),
                        y = 34.dp.toPx() + counterWave * 2.0.dp.toPx()
                    ),
                    radius = 25.dp.toPx(),
                    tiltDegrees = 16f + counterWave * 2.0f,
                    primaryColor = primaryColor,
                    isDark = isDark,
                    prominence = 0.86f
                )
                val sparkleBaseAlpha = if (isDark) 0.34f else 0.72f
                val sparkleColor = lerp(Color.White, primaryColor, if (isDark) 0.25f else 0.12f)
                drawGlassSparkle(
                    path = sparklePath,
                    center = Offset(size.width - 34.dp.toPx(), 32.dp.toPx()),
                    radius = 7.dp.toPx(),
                    color = sparkleColor.copy(alpha = sparkleBaseAlpha * (0.65f + 0.35f * floatWave))
                )
                drawGlassSparkle(
                    path = sparklePath,
                    center = Offset(36.dp.toPx(), size.height - 42.dp.toPx()),
                    radius = 5.5.dp.toPx(),
                    color = sparkleColor.copy(alpha = sparkleBaseAlpha * (0.65f + 0.35f * counterWave))
                )
                drawGlassSparkle(
                    path = sparklePath,
                    center = Offset(size.width - 86.dp.toPx(), size.height - 64.dp.toPx()),
                    radius = 4.2.dp.toPx(),
                    color = sparkleColor.copy(alpha = sparkleBaseAlpha * (0.60f - 0.30f * floatWave))
                )
                // Interactive fingertip specular sheen
                if (sheenAlpha > 0.005f && pointerPx != Offset.Unspecified) {
                    val sheenRadius = size.maxDimension * 0.52f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = sheenAlpha),
                                Color.White.copy(alpha = sheenAlpha * 0.25f),
                                Color.Transparent
                            ),
                            center = pointerPx,
                            radius = sheenRadius
                        ),
                        radius = sheenRadius,
                        center = pointerPx
                    )
                }
            }
            .border(1.dp, rimBrush, heroShape)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Real vector App icon with expanding tap ripple halo & playful jelly bounce
            Box(
                modifier = Modifier.size(84.dp),
                contentAlignment = Alignment.Center
            ) {
                val haloT = haloProgress.value
                if (haloT < 0.99f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .drawBehind {
                                val r = size.minDimension * (0.42f + 0.26f * haloT)
                                drawCircle(
                                    color = primaryColor.copy(alpha = (1f - haloT) * 0.45f),
                                    radius = r,
                                    style = Stroke(width = (3.dp.toPx() * (1f - haloT * 0.6f)).coerceAtLeast(1f))
                                )
                            }
                    )
                }

                val iconShape = RoundedRectangle(21.dp)
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .graphicsLayer {
                            scaleX = iconBounceScale.value
                            scaleY = iconBounceScale.value
                            rotationZ = iconTwistDeg.value
                        }
                        .shadow(
                            elevation = 12.dp,
                            shape = iconShape,
                            ambientColor = Color(0xFF0D84FF).copy(alpha = 0.34f),
                            spotColor = Color(0xFF0D84FF).copy(alpha = 0.46f)
                        )
                        .clip(iconShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            sloganIndex = (sloganIndex + 1) % slogans.size
                            scope.launch {
                                iconBounceScale.snapTo(0.86f)
                                iconBounceScale.animateTo(
                                    targetValue = 1f,
                                    animationSpec = spring(
                                        dampingRatio = 0.42f,
                                        stiffness = Spring.StiffnessMedium
                                    )
                                )
                            }
                            scope.launch {
                                iconTwistDeg.snapTo(if (sloganIndex % 2 == 0) -9f else 9f)
                                iconTwistDeg.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(
                                        dampingRatio = 0.46f,
                                        stiffness = Spring.StiffnessMediumLow
                                    )
                                )
                            }
                            scope.launch {
                                haloProgress.snapTo(0f)
                                haloProgress.animateTo(
                                    targetValue = 1f,
                                    animationSpec = tween(durationMillis = 480)
                                )
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_launcher_background),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Image(
                        painter = painterResource(R.drawable.ic_launcher_foreground),
                        contentDescription = "夢账图标",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = 1.18f
                                scaleY = 1.18f
                            }
                    )
                    // Specular top bevel highlight on app icon
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .border(
                                width = 1.dp,
                                brush = Brush.verticalGradient(
                                    listOf(
                                        Color.White.copy(alpha = 0.62f),
                                        Color.White.copy(alpha = 0.06f)
                                    )
                                ),
                                shape = iconShape
                            )
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "夢账",
                    color = MiuixTheme.colorScheme.onSurface,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "DreamLedger",
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 2.dp)
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            AnimatedContent(
                targetState = slogans[sloganIndex],
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                label = "hero_slogan_cycle"
            ) { slogan ->
                Text(
                    text = slogan,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Tappable frosted version badge (one-tap copy full diagnostics)
            Row(
                modifier = Modifier
                    .clip(Capsule())
                    .background(MiuixTheme.colorScheme.surface.copy(alpha = if (isDark) 0.45f else 0.72f))
                    .border(
                        width = 0.7.dp,
                        color = Color.White.copy(alpha = if (isDark) 0.14f else 0.80f),
                        shape = Capsule()
                    )
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onCopyVersionInfo()
                    }
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "v${BuildConfig.VERSION_NAME} · Build ${BuildConfig.VERSION_CODE}",
                    color = MiuixTheme.colorScheme.onSurface,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Icon(
                    painter = painterResource(LucideR.drawable.lucide_ic_copy),
                    contentDescription = "复制版本信息",
                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.size(11.dp)
                )
            }

            if (hasUpdateBadge && updateState.availableRelease != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .clip(Capsule())
                        .background(primaryColor)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onOpenUpdateDialog()
                        }
                        .padding(horizontal = 13.dp, vertical = 5.dp),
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

            Spacer(modifier = Modifier.height(13.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                InfoPill("${maxRefreshRateHz}Hz 高刷")
                InfoPill("Android ${Build.VERSION.RELEASE}")
                InfoPill(if (Build.VERSION.SDK_INT >= 33) "AGSL 折射" else "全离线账务")
            }
        }
    }
}

@Composable
private fun InfoPill(text: String) {
    val isDark = LocalDreamColors.current.isDark
    Box(
        modifier = Modifier
            .clip(Capsule())
            .background(MiuixTheme.colorScheme.surface.copy(alpha = if (isDark) 0.42f else 0.66f))
            .border(
                width = 0.6.dp,
                color = Color.White.copy(alpha = if (isDark) 0.12f else 0.75f),
                shape = Capsule()
            )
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

private fun DrawScope.drawFrostedSilverCoin(
    center: Offset,
    radius: Float,
    tiltDegrees: Float,
    primaryColor: Color,
    isDark: Boolean,
    prominence: Float
) {
    val cx = center.x
    val cy = center.y
    val silverHighlight = Color.White
    val silverMid = lerp(Color.White, primaryColor, if (isDark) 0.36f else 0.24f)
    val silverEdge = lerp(primaryColor, Color.White, if (isDark) 0.22f else 0.08f)

    rotate(degrees = tiltDegrees, pivot = center) {
        // Frosted metallic-glass coin disc
        drawCircle(
            brush = Brush.linearGradient(
                colors = listOf(
                    silverHighlight.copy(alpha = (if (isDark) 0.16f else 0.56f) * prominence),
                    silverMid.copy(alpha = (if (isDark) 0.08f else 0.24f) * prominence),
                    silverEdge.copy(alpha = (if (isDark) 0.14f else 0.16f) * prominence)
                ),
                start = Offset(cx - radius, cy - radius),
                end = Offset(cx + radius, cy + radius)
            ),
            radius = radius,
            center = center
        )

        // Outer beveled silver rim
        val outerStroke = (radius * 0.036f).coerceIn(1.dp.toPx(), 1.6.dp.toPx())
        drawCircle(
            brush = Brush.linearGradient(
                colors = listOf(
                    silverHighlight.copy(alpha = (if (isDark) 0.34f else 0.88f) * prominence),
                    silverMid.copy(alpha = (if (isDark) 0.18f else 0.42f) * prominence),
                    silverEdge.copy(alpha = (if (isDark) 0.16f else 0.28f) * prominence)
                ),
                start = Offset(cx - radius, cy - radius),
                end = Offset(cx + radius, cy + radius)
            ),
            radius = radius - outerStroke * 0.5f,
            center = center,
            style = Stroke(width = outerStroke)
        )

        // Engraved inner coin ring
        val innerRadius = radius * 0.80f
        drawCircle(
            color = silverEdge.copy(alpha = (if (isDark) 0.20f else 0.22f) * prominence),
            radius = innerRadius,
            center = center,
            style = Stroke(width = (radius * 0.020f).coerceIn(0.75.dp.toPx(), 1.1.dp.toPx()))
        )

        // Top-left curved specular glass glint arc
        val glintRadius = radius * 0.90f
        drawArc(
            color = silverHighlight.copy(alpha = (if (isDark) 0.32f else 0.82f) * prominence),
            startAngle = 202f,
            sweepAngle = 54f,
            useCenter = false,
            topLeft = Offset(cx - glintRadius, cy - glintRadius),
            size = Size(glintRadius * 2f, glintRadius * 2f),
            style = Stroke(
                width = (radius * 0.034f).coerceIn(0.9.dp.toPx(), 1.6.dp.toPx()),
                cap = StrokeCap.Round
            )
        )

        // Embossed geometric ¥ emblem
        val emblemColor = lerp(primaryColor, Color.White, if (isDark) 0.56f else 0.14f)
            .copy(alpha = (if (isDark) 0.28f else 0.34f) * prominence)
        val emblemStroke = (radius * 0.086f).coerceIn(1.5.dp.toPx(), 4.2.dp.toPx())
        val junction = Offset(cx, cy - radius * 0.02f)

        drawLine(
            color = emblemColor,
            start = Offset(cx - radius * 0.27f, cy - radius * 0.35f),
            end = junction,
            strokeWidth = emblemStroke,
            cap = StrokeCap.Round
        )
        drawLine(
            color = emblemColor,
            start = Offset(cx + radius * 0.27f, cy - radius * 0.35f),
            end = junction,
            strokeWidth = emblemStroke,
            cap = StrokeCap.Round
        )
        drawLine(
            color = emblemColor,
            start = junction,
            end = Offset(cx, cy + radius * 0.38f),
            strokeWidth = emblemStroke,
            cap = StrokeCap.Round
        )
        drawLine(
            color = emblemColor,
            start = Offset(cx - radius * 0.24f, cy + radius * 0.08f),
            end = Offset(cx + radius * 0.24f, cy + radius * 0.08f),
            strokeWidth = emblemStroke * 0.92f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = emblemColor,
            start = Offset(cx - radius * 0.20f, cy + radius * 0.23f),
            end = Offset(cx + radius * 0.20f, cy + radius * 0.23f),
            strokeWidth = emblemStroke * 0.92f,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawGlassSparkle(
    path: Path,
    center: Offset,
    radius: Float,
    color: Color
) {
    val cx = center.x
    val cy = center.y
    path.reset()
    path.moveTo(cx, cy - radius)
    path.quadraticTo(cx, cy, cx + radius, cy)
    path.quadraticTo(cx, cy, cx, cy + radius)
    path.quadraticTo(cx, cy, cx - radius, cy)
    path.quadraticTo(cx, cy, cx, cy - radius)
    path.close()
    drawPath(path = path, color = color)
}

private fun openExternalUrl(context: Context, url: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        context.startActivity(intent)
    }
}
