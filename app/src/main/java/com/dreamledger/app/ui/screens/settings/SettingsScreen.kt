package com.dreamledger.app.ui.screens.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.lucide.R as LucideR
import com.dreamledger.app.BuildConfig
import com.dreamledger.app.core.logging.DreamLogLevel
import com.dreamledger.app.domain.model.TransactionType
import com.dreamledger.app.ui.components.kernelsu.DreamSectionCard
import com.dreamledger.app.ui.components.kernelsu.DreamSectionHeader
import com.dreamledger.app.ui.components.onboarding.LocalOnboardingRegistry
import com.dreamledger.app.ui.components.onboarding.OnboardingTarget
import com.dreamledger.app.ui.components.onboarding.onboardingTarget
import com.dreamledger.app.ui.theme.CategoryIconRegistry
import com.dreamledger.app.ui.theme.LocalDreamColors
import com.dreamledger.app.ui.util.dreamScrollEndHaptic
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.TabRowWithContour
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.LocalDate

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    maxRefreshRateHz: Int,
    bottomContentPadding: Dp,
    scrollToDataSectionSignal: Int = 0,
    onConsumeScrollToDataSignal: () -> Unit = {},
    onOpenSubPage: (SettingsSubPage) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val dreamColors = LocalDreamColors.current
    val onboardingRegistry = LocalOnboardingRegistry.current
    val listState = rememberLazyListState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val hasPendingUpdateBanner = state.hasUpdateBadge && state.appUpdate.availableRelease != null
    val dataSectionIndex = if (hasPendingUpdateBanner) 3 else 2

    LaunchedEffect(scrollToDataSectionSignal) {
        if (scrollToDataSectionSignal > 0) {
            try {
                listState.animateScrollToItem(index = dataSectionIndex)
            } finally {
                onConsumeScrollToDataSignal()
            }
        }
    }

    var showDemoConfirm by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var showAddCategoryDialog by remember { mutableStateOf(false) }
    var showWebDavDialog by remember { mutableStateOf(false) }
    var showExternalImportDialog by remember { mutableStateOf(false) }
    var showDebugLogDialog by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val result = viewModel.exportBackupJson()
                result.onSuccess { json ->
                    val bytes = json.toByteArray(Charsets.UTF_8)
                    val writeResult = withContext(Dispatchers.IO) {
                        runCatching {
                            val stream = context.contentResolver.openOutputStream(uri)
                                ?: throw java.io.IOException("无法打开目标文件输出流")
                            stream.use { out ->
                                out.write(bytes)
                                out.flush()
                            }
                            bytes.size
                        }
                    }
                    writeResult.onSuccess { writtenBytes ->
                        viewModel.onLocalBackupExportWritten(writtenBytes)
                    }.onFailure { err ->
                        viewModel.onLocalBackupExportFailed(err)
                    }
                }.onFailure { err ->
                    viewModel.onLocalBackupExportFailed(err)
                }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val readResult = withContext(Dispatchers.IO) {
                    runCatching {
                        val name = resolveDisplayFileName(context, uri)
                        val raw = context.contentResolver.openInputStream(uri)
                            ?.bufferedReader(Charsets.UTF_8)
                            ?.use { it.readText() }
                            ?: throw java.io.IOException("无法读取所选备份文件")
                        name to raw
                    }
                }
                readResult.onSuccess { (fileName, raw) ->
                    viewModel.prepareLocalBackupRestore(raw, fileName)
                }.onFailure { err ->
                    viewModel.showStatusMessage("读取备份失败：${err.message ?: "文件不可读"}")
                }
            }
        }
    }

    val externalBillPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val readResult = withContext(Dispatchers.IO) {
                    runCatching {
                        val name = resolveDisplayFileName(context, uri)
                        val data = context.contentResolver.openInputStream(uri)
                            ?.use { it.readBytes() }
                            ?: throw java.io.IOException("无法读取所选账单文件")
                        name to data
                    }
                }
                readResult.onSuccess { (fileName, bytes) ->
                    viewModel.parseExternalBillFile(bytes, fileName)
                }.onFailure { err ->
                    viewModel.showStatusMessage("读取账单文件失败：${err.message ?: "文件不可读"}")
                }
            }
        }
    }

    val exportLogLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val logText = viewModel.exportDiagnosticLogs()
                val writeResult = withContext(Dispatchers.IO) {
                    runCatching {
                        val bytes = logText.toByteArray(Charsets.UTF_8)
                        val stream = context.contentResolver.openOutputStream(uri)
                            ?: throw java.io.IOException("无法打开日志导出输出流")
                        stream.use { out ->
                            out.write(bytes)
                            out.flush()
                        }
                    }
                }
                writeResult.onSuccess {
                    viewModel.showStatusMessage("诊断日志已导出")
                }.onFailure { err ->
                    viewModel.showStatusMessage("导出诊断日志失败：${err.message ?: "写入异常"}")
                }
            }
        }
    }

    LaunchedEffect(state.statusBanner) {
        if (state.statusBanner != null) {
            delay(2800L)
            viewModel.consumeBanner()
        }
    }

    val currencies = remember { listOf("¥" to "人民币 (¥)", "$" to "美元 ($)", "€" to "欧元 (€)", "HK$" to "港币 (HK$)") }
    val errorLogCount = remember(state.logEntries) {
        state.logEntries.count { it.level == DreamLogLevel.ERROR }
    }
    val themeSummary = remember(state.preferences) {
        val prefs = state.preferences
        val monetPart = if (prefs.monetEnabled) {
            "Monet · ${prefs.monetPaletteStyle.label}"
        } else {
            "经典配色"
        }
        "${prefs.themeMode.label} · $monetPart · ${prefs.glassMode.label}"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.surface)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "设置",
                color = MiuixTheme.colorScheme.onSurface,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold
            )
        }

        state.statusBanner?.let { banner ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 8.dp)
                    .clip(RoundedRectangle(14.dp))
                    .background(dreamColors.accentBlue.copy(alpha = 0.14f))
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(
                    text = banner,
                    color = dreamColors.accentBlue,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .dreamScrollEndHaptic(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 4.dp,
                bottom = bottomContentPadding
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val pendingUpdate = state.appUpdate.availableRelease
            if (state.hasUpdateBadge && pendingUpdate != null) {
                item(key = "section_pending_update", contentType = "update_banner") {
                    DreamSectionCard {
                        ArrowPreference(
                            title = "发现新版本 v${pendingUpdate.versionName}",
                            summary = if (pendingUpdate.isPreRelease) {
                                "测试版更新已就绪 · 点击查看更新内容与 SHA-256 校验安装"
                            } else {
                                "正式版更新已就绪 · 点击查看更新内容与 SHA-256 校验安装"
                            },
                            startAction = {
                                SettingsLeadingIcon(
                                    iconRes = com.dreamledger.app.R.drawable.ic_pref_system_update,
                                    tint = MiuixTheme.colorScheme.primary
                                )
                            },
                            onClick = viewModel::openUpdateDialog
                        )
                    }
                }
            }

            item(key = "section_appearance", contentType = "pref_group") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    DreamSectionHeader(title = "外观、触感与高刷")
                    DreamSectionCard {
                        ArrowPreference(
                            title = "主题与外观设置",
                            summary = themeSummary,
                            startAction = { SettingsLeadingIcon(com.dreamledger.app.R.drawable.ic_pref_palette) },
                            onClick = { onOpenSubPage(SettingsSubPage.THEME) }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            thickness = 0.6.dp,
                            color = MiuixTheme.colorScheme.dividerLine
                        )
                        SwitchPreference(
                            checked = state.preferences.hapticsEnabled,
                            onCheckedChange = viewModel::setHapticsEnabled,
                            title = "底栏与控件触感",
                            summary = "控制底栏拖拽/点按、记账计算器与日历的轻微震动反馈",
                            startAction = { SettingsLeadingIcon(com.dreamledger.app.R.drawable.ic_pref_vibration) }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            thickness = 0.6.dp,
                            color = MiuixTheme.colorScheme.dividerLine
                        )
                        SwitchPreference(
                            checked = state.preferences.scrollEndHapticsEnabled,
                            onCheckedChange = viewModel::setScrollEndHapticsEnabled,
                            title = "列表触顶/触底轻震",
                            summary = "页面列表快速滑到顶部或底部边界时触发单次轻微震动",
                            startAction = { SettingsLeadingIcon(com.dreamledger.app.R.drawable.ic_pref_swap_vert) }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            thickness = 0.6.dp,
                            color = MiuixTheme.colorScheme.dividerLine
                        )
                        SwitchPreference(
                            checked = state.preferences.highRefreshRateEnabled,
                            onCheckedChange = viewModel::setHighRefreshRate,
                            title = "高刷优先模式",
                            summary = "当前屏幕最高支持 ${maxRefreshRateHz}Hz，自动请求最高刷新率渲染",
                            startAction = { SettingsLeadingIcon(com.dreamledger.app.R.drawable.ic_pref_speed) }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            thickness = 0.6.dp,
                            color = MiuixTheme.colorScheme.dividerLine
                        )
                        SwitchPreference(
                            checked = state.preferences.showFpsHud,
                            onCheckedChange = viewModel::setShowFpsHud,
                            title = "实时帧率监测浮标（FPS HUD）",
                            summary = "在顶部角落实时显示当前 FPS 与 P95 帧耗时，用于性能验收",
                            startAction = { SettingsLeadingIcon(com.dreamledger.app.R.drawable.ic_pref_insights) }
                        )
                    }
                }
            }

            item(key = "section_ledger", contentType = "pref_group") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    DreamSectionHeader(title = "账本与分类")
                    DreamSectionCard {
                        val currentCurrencyIdx = currencies.indexOfFirst { it.first == state.preferences.currencySymbol }
                            .coerceAtLeast(0)
                        OverlayDropdownPreference(
                            title = "货币符号",
                            startAction = { SettingsLeadingIcon(com.dreamledger.app.R.drawable.ic_pref_payments) },
                            items = currencies.map { it.second },
                            selectedIndex = currentCurrencyIdx,
                            onSelectedIndexChange = { idx ->
                                viewModel.setCurrencySymbol(currencies[idx].first)
                            }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            thickness = 0.6.dp,
                            color = MiuixTheme.colorScheme.dividerLine
                        )
                        ArrowPreference(
                            title = "新增自定义分类",
                            summary = "当前共 ${state.categories.size} 个收支分类，可选 Lucide 矢量图标",
                            startAction = { SettingsLeadingIcon(com.dreamledger.app.R.drawable.ic_pref_category) },
                            onClick = { showAddCategoryDialog = true }
                        )
                    }
                }
            }

            item(key = "section_data", contentType = "pref_group") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    DreamSectionHeader(title = "数据备份、云同步与导入")
                    DreamSectionCard {
                        // Focused anchor wraps ONLY the top 2 core rows (Import + WebDAV) so Step 6
                        // spotlight cutout aligns cleanly on full row boundaries without mid-line clipping.
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .onboardingTarget(OnboardingTarget.SETTINGS_DATA_CARD, onboardingRegistry)
                        ) {
                            ArrowPreference(
                                title = "微信 / 支付宝账单导入",
                                summary = "解析官方 .xlsx / .csv 对账单，自动分类去重，内置 dreamledger://add 协议",
                                startAction = { SettingsLeadingIcon(com.dreamledger.app.R.drawable.ic_pref_receipt_long) },
                                onClick = {
                                    viewModel.clearExternalImportState()
                                    showExternalImportDialog = true
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                thickness = 0.6.dp,
                                color = MiuixTheme.colorScheme.dividerLine
                            )
                            ArrowPreference(
                                title = "WebDAV 云备份与恢复",
                                summary = if (state.webDav.config.isConfigured) {
                                    "已配置 ${state.webDav.config.remoteDir} · 支持坚果云 / Nextcloud / Alist"
                                } else {
                                    "配置坚果云、Nextcloud 或自建 WebDAV，加密保存凭据并随时云端还原"
                                },
                                startAction = { SettingsLeadingIcon(com.dreamledger.app.R.drawable.ic_pref_cloud_sync) },
                                onClick = { showWebDavDialog = true }
                            )
                        }
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            thickness = 0.6.dp,
                            color = MiuixTheme.colorScheme.dividerLine
                        )
                        ArrowPreference(
                            title = "导出 JSON 本地备份",
                            summary = "完整导出账户、分类、账单、团购券、导入批次、商户规则与预算配置",
                            startAction = { SettingsLeadingIcon(com.dreamledger.app.R.drawable.ic_pref_archive) },
                            onClick = {
                                exportLauncher.launch("DreamLedger_${LocalDate.now()}.json")
                            }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            thickness = 0.6.dp,
                            color = MiuixTheme.colorScheme.dividerLine
                        )
                        ArrowPreference(
                            title = "从 JSON 备份恢复",
                            summary = "预览对比后导入备份文件（兼容 v1 / v2 / v3，覆盖前自动留存安全快照）",
                            startAction = { SettingsLeadingIcon(com.dreamledger.app.R.drawable.ic_pref_settings_backup_restore) },
                            onClick = {
                                importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                            }
                        )
                        val snapshotMeta = state.backupRestore.safetySnapshot
                        if (snapshotMeta != null) {
                            val isZeroTxSnapshot = snapshotMeta.transactionCount == 0
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                thickness = 0.6.dp,
                                color = MiuixTheme.colorScheme.dividerLine
                            )
                            ArrowPreference(
                                title = if (isZeroTxSnapshot) "回滚安全快照（0 笔空账本）" else "回滚最近安全快照",
                                summary = if (isZeroTxSnapshot) {
                                    "保存于 ${formatBackupDateTime(snapshotMeta.savedAtMs)} · 含 0 笔流水，回滚将清空当前流水（可点入删除）"
                                } else {
                                    "保存于 ${formatBackupDateTime(snapshotMeta.savedAtMs)} · ${snapshotMeta.accountCount} 账户 / ${snapshotMeta.transactionCount} 笔流水"
                                },
                                startAction = {
                                    SettingsLeadingIcon(
                                        iconRes = com.dreamledger.app.R.drawable.ic_pref_undo,
                                        tint = if (isZeroTxSnapshot) dreamColors.expense else MiuixTheme.colorScheme.primary
                                    )
                                },
                                onClick = viewModel::prepareSafetySnapshotRollback
                            )
                        }
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            thickness = 0.6.dp,
                            color = MiuixTheme.colorScheme.dividerLine
                        )
                        ArrowPreference(
                            title = if (state.hasDemoData) "撤回演示数据" else "加载演示数据体验",
                            summary = if (state.hasDemoData) {
                                "仅移除演示批次流水并精确还原对应余额，不影响你的真实账单"
                            } else {
                                "写入 16 笔体验账单，随时可一键无损撤回、绝不污染真实账单"
                            },
                            startAction = {
                                SettingsLeadingIcon(
                                    iconRes = if (state.hasDemoData) {
                                        com.dreamledger.app.R.drawable.ic_pref_undo
                                    } else {
                                        com.dreamledger.app.R.drawable.ic_pref_science
                                    },
                                    tint = if (state.hasDemoData) {
                                        MiuixTheme.colorScheme.primary
                                    } else {
                                        MiuixTheme.colorScheme.onBackground
                                    }
                                )
                            },
                            onClick = { showDemoConfirm = true }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            thickness = 0.6.dp,
                            color = MiuixTheme.colorScheme.dividerLine
                        )
                        ArrowPreference(
                            title = "清空所有账单与余额",
                            summary = "清空全部交易与导入记录并将账户余额归零，开启全新记账",
                            startAction = {
                                SettingsLeadingIcon(
                                    iconRes = com.dreamledger.app.R.drawable.ic_pref_delete_forever,
                                    tint = dreamColors.expense
                                )
                            },
                            onClick = { showClearConfirm = true }
                        )
                    }
                }
            }

            item(key = "section_about", contentType = "pref_group") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    DreamSectionHeader(title = "诊断与关于")
                    DreamSectionCard {
                        ArrowPreference(
                            title = "诊断与调试日志",
                            summary = if (errorLogCount > 0) {
                                "共 ${state.logEntries.size} 条记录（含 $errorLogCount 条错误/崩溃），支持复制与导出"
                            } else {
                                "自动捕获崩溃与异常（已记录 ${state.logEntries.size} 条），便于精准排查问题"
                            },
                            startAction = { SettingsLeadingIcon(com.dreamledger.app.R.drawable.ic_pref_bug_report) },
                            onClick = { showDebugLogDialog = true }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            thickness = 0.6.dp,
                            color = MiuixTheme.colorScheme.dividerLine
                        )
                        val updateRel = state.appUpdate.availableRelease
                        ArrowPreference(
                            title = "关于夢账",
                            summary = if (state.hasUpdateBadge && updateRel != null) {
                                "发现新版本 v${updateRel.versionName} · 点击进入检查更新与安装"
                            } else {
                                "v${BuildConfig.VERSION_NAME} · 检查更新、更新日志与开源库致谢"
                            },
                            startAction = {
                                SettingsLeadingIcon(
                                    iconRes = com.dreamledger.app.R.drawable.ic_pref_info,
                                    tint = if (state.hasUpdateBadge) {
                                        MiuixTheme.colorScheme.primary
                                    } else {
                                        MiuixTheme.colorScheme.onBackground
                                    }
                                )
                            },
                            onClick = { onOpenSubPage(SettingsSubPage.ABOUT) }
                        )
                    }
                }
            }
        }
    }

    OverlayDialog(
        show = showDemoConfirm,
        title = if (state.hasDemoData) "撤回演示数据？" else "加载演示数据体验？",
        summary = if (state.hasDemoData) {
            "将仅删除带演示批次标记的体验流水，并按分精确回滚对应账户余额，你记录的真实账单与余额完全不受影响。"
        } else {
            "将写入 16 笔带独立批次标记的演示账单用于体验统计图表与卡包效果；体验完可随时点击「撤回演示数据」无损还原，绝不污染真实账单。"
        },
        onDismissRequest = { showDemoConfirm = false }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TextButton(
                text = "取消",
                onClick = { showDemoConfirm = false },
                modifier = Modifier.weight(1f)
            )
            TextButton(
                text = if (state.hasDemoData) "确认撤回" else "加载体验",
                colors = ButtonDefaults.textButtonColorsPrimary(),
                onClick = {
                    showDemoConfirm = false
                    if (state.hasDemoData) {
                        viewModel.undoDemoData()
                    } else {
                        viewModel.loadDemoData()
                    }
                },
                modifier = Modifier.weight(1f)
            )
        }
    }

    OverlayDialog(
        show = showClearConfirm,
        title = "清空全部账单并归零余额？",
        summary = "清空前将自动留存本地安全快照（可在数据备份区一键回滚），但仍建议重要数据先导出备份。",
        onDismissRequest = { showClearConfirm = false }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TextButton(
                text = "取消",
                onClick = { showClearConfirm = false },
                modifier = Modifier.weight(1f)
            )
            TextButton(
                text = "确认清空",
                colors = ButtonDefaults.textButtonColorsPrimary(),
                onClick = {
                    showClearConfirm = false
                    viewModel.clearDemoTransactions()
                },
                modifier = Modifier.weight(1f)
            )
        }
    }

    AddCustomCategoryDialog(
        show = showAddCategoryDialog,
        onDismiss = { showAddCategoryDialog = false },
        onSave = { name, type, iconKey, colorArgb ->
            viewModel.addCustomCategory(name, type, iconKey, colorArgb)
            showAddCategoryDialog = false
        }
    )

    WebDavSyncDialog(
        show = showWebDavDialog,
        state = state.webDav,
        onDismiss = { showWebDavDialog = false },
        onSaveAndTest = viewModel::saveAndTestWebDav,
        onUploadNow = viewModel::uploadWebDavBackup,
        onRefreshList = viewModel::refreshWebDavBackups,
        onRestoreFile = { file ->
            viewModel.prepareWebDavBackupRestore(file) {
                showWebDavDialog = false
            }
        }
    )

    BackupRestoreConfirmDialog(
        state = state.backupRestore,
        onDismiss = viewModel::dismissBackupRestoreDialog,
        onConfirmRestore = { allowEmpty ->
            viewModel.confirmBackupRestore(allowEmptyTransactions = allowEmpty)
        },
        onDeleteSafetySnapshot = viewModel::deleteSafetySnapshot
    )

    ExternalBillImportDialog(
        show = showExternalImportDialog,
        state = state.externalImport,
        accounts = state.accounts,
        categories = state.categories,
        importBatches = state.importBatches,
        currencySymbol = state.preferences.currencySymbol,
        onDismiss = { showExternalImportDialog = false },
        onPickFile = {
            externalBillPickerLauncher.launch(
                arrayOf(
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    "text/csv",
                    "text/comma-separated-values",
                    "text/plain",
                    "*/*"
                )
            )
        },
        onUpdateCategory = viewModel::updatePreviewItemCategory,
        onUpdateAccount = viewModel::updatePreviewItemAccount,
        onToggleSuspectedDuplicate = viewModel::toggleSuspectedDuplicate,
        onToggleUpdateBalances = viewModel::setExternalImportUpdateBalances,
        onConfirmImport = {
            viewModel.confirmExternalBillImport {
                showExternalImportDialog = false
            }
        },
        onUndoBatch = viewModel::undoImportBatch,
        onCopyDeepLinkTemplate = viewModel::showStatusMessage
    )

    DebugLogDialog(
        show = showDebugLogDialog,
        verboseEnabled = state.preferences.verboseDebugLogEnabled,
        entries = state.logEntries,
        onToggleVerbose = viewModel::setVerboseDebugLog,
        onCopyAll = {
            scope.launch {
                val text = viewModel.exportDiagnosticLogs()
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("DreamLedger Diagnostic Logs", text))
                viewModel.showStatusMessage("已复制诊断日志到剪贴板")
            }
        },
        onExportLogFile = {
            exportLogLauncher.launch("DreamLedger_Diagnostic_${LocalDate.now()}.log")
        },
        onClearLogs = viewModel::clearDiagnosticLogs,
        onDismiss = { showDebugLogDialog = false }
    )
}

private fun resolveDisplayFileName(context: Context, uri: Uri): String {
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) return cursor.getString(idx).orEmpty().ifBlank { "bill.csv" }
                }
            }
    }
    return uri.lastPathSegment?.substringAfterLast('/') ?: "bill.csv"
}

@Composable
private fun AddCustomCategoryDialog(
    show: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, TransactionType, String, Long) -> Unit
) {
    val nameState = rememberTextFieldState()
    var typeIndex by remember(show) { mutableIntStateOf(0) }
    var selectedIcon by remember(show) { mutableStateOf("sparkles") }
    var selectedColor by remember(show) { mutableLongStateOf(0xFF0D84FFL) }

    LaunchedEffect(show) {
        if (show && nameState.text.isNotEmpty()) {
            nameState.clearText()
        }
    }

    OverlayDialog(
        show = show,
        title = "新增自定义分类",
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TabRowWithContour(
                    tabs = listOf("支出分类", "收入分类"),
                    selectedTabIndex = typeIndex,
                    onTabSelected = { typeIndex = it }
                )
                TextField(
                    state = nameState,
                    label = "分类名称（如 宠物、摄影）",
                    useLabelAsPlaceholder = true,
                    inputTransformation = InputTransformation.maxLengthTrim(10),
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(CategoryIconRegistry.selectableCategoryIcons) { (key, _) ->
                        val active = key == selectedIcon
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedRectangle(12.dp))
                                .background(
                                    if (active) Color(selectedColor).copy(alpha = 0.2f)
                                    else MiuixTheme.colorScheme.surface
                                )
                                .clickable { selectedIcon = key },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(CategoryIconRegistry.resolve(key)),
                                contentDescription = null,
                                tint = if (active) Color(selectedColor) else MiuixTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(CategoryIconRegistry.selectableAccentColors) { argb ->
                        val active = argb == selectedColor
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .then(
                                    if (active) Modifier.border(2.5.dp, MiuixTheme.colorScheme.onSurface, CircleShape)
                                    else Modifier
                                )
                                .clickable { selectedColor = argb }
                        )
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 46.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TextButton(text = "取消", onClick = onDismiss, modifier = Modifier.weight(1f))
                TextButton(
                    text = "添加",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        val trimmed = nameState.text.toString().trim()
                        if (trimmed.isNotEmpty()) {
                            onSave(
                                trimmed,
                                if (typeIndex == 0) TransactionType.EXPENSE else TransactionType.INCOME,
                                selectedIcon,
                                selectedColor
                            )
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
