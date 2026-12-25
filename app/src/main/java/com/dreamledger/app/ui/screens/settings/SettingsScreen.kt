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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import com.dreamledger.app.core.logging.DreamLogLevel
import com.dreamledger.app.domain.model.GlassMode
import com.dreamledger.app.domain.model.ThemeMode
import com.dreamledger.app.domain.model.TransactionType
import com.dreamledger.app.ui.components.glass.describeDeviceGlassCapability
import com.dreamledger.app.ui.components.kernelsu.DreamSectionCard
import com.dreamledger.app.ui.components.kernelsu.DreamSectionHeader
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
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val dreamColors = LocalDreamColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showClearConfirm by remember { mutableStateOf(false) }
    var showAddCategoryDialog by remember { mutableStateOf(false) }
    var showOpenSourceDialog by remember { mutableStateOf(false) }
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
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { stream ->
                            stream.write(json.toByteArray(Charsets.UTF_8))
                        }
                    }
                }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val raw = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.readText()
                }
                if (raw != null) {
                    viewModel.importBackupJson(raw)
                }
            }
        }
    }

    val externalBillPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val (fileName, bytes) = withContext(Dispatchers.IO) {
                    val name = resolveDisplayFileName(context, uri)
                    val data = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    name to data
                }
                if (bytes != null) {
                    viewModel.parseExternalBillFile(bytes, fileName)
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
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(logText.toByteArray(Charsets.UTF_8))
                    }
                }
                viewModel.showStatusMessage("诊断日志已导出")
            }
        }
    }

    LaunchedEffect(state.statusBanner) {
        if (state.statusBanner != null) {
            delay(2800L)
            viewModel.consumeBanner()
        }
    }

    val themeModes = remember { ThemeMode.entries }
    val glassModes = remember { GlassMode.entries }
    val currencies = remember { listOf("¥" to "人民币 (¥)", "$" to "美元 ($)", "€" to "欧元 (€)", "HK$" to "港币 (HK$)") }
    val errorLogCount = remember(state.logEntries) {
        state.logEntries.count { it.level == DreamLogLevel.ERROR }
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
            item(key = "section_appearance", contentType = "pref_group") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    DreamSectionHeader(title = "外观与高刷性能")
                    DreamSectionCard {
                        OverlayDropdownPreference(
                            title = "主题外观",
                            summary = "支持澎湃浅色、AMOLED 纯黑与 Monet 动态取色",
                            items = themeModes.map { it.label },
                            selectedIndex = themeModes.indexOf(state.preferences.themeMode).coerceAtLeast(0),
                            onSelectedIndexChange = { idx ->
                                viewModel.setThemeMode(themeModes[idx])
                            }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            thickness = 0.6.dp,
                            color = MiuixTheme.colorScheme.dividerLine
                        )
                        OverlayDropdownPreference(
                            title = "液态玻璃底栏材质",
                            summary = describeDeviceGlassCapability(),
                            items = glassModes.map { it.label },
                            selectedIndex = glassModes.indexOf(state.preferences.glassMode).coerceAtLeast(0),
                            onSelectedIndexChange = { idx ->
                                viewModel.setGlassMode(glassModes[idx])
                            }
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
                            summary = "控制底栏拖拽/点按、记账计算器与日历的轻微震动反馈"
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
                            summary = "页面列表快速滑到顶部或底部边界时触发单次轻微震动"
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
                            summary = "当前屏幕最高支持 ${maxRefreshRateHz}Hz，自动请求最高刷新率渲染"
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
                            summary = "在顶部角落实时显示当前 FPS 与 P95 帧耗时，用于性能验收"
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
                            onClick = { showAddCategoryDialog = true }
                        )
                    }
                }
            }

            item(key = "section_data", contentType = "pref_group") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    DreamSectionHeader(title = "数据备份、云同步与导入")
                    DreamSectionCard {
                        ArrowPreference(
                            title = "微信 / 支付宝账单导入",
                            summary = "解析官方 .xlsx / .csv 对账单，自动分类去重，内置 dreamledger://add 协议",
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
                            onClick = { showWebDavDialog = true }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            thickness = 0.6.dp,
                            color = MiuixTheme.colorScheme.dividerLine
                        )
                        ArrowPreference(
                            title = "导出 JSON 本地备份",
                            summary = "完整导出账户、分类与所有历史账单",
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
                            summary = "导入先前导出的夢账备份文件",
                            onClick = {
                                importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                            }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            thickness = 0.6.dp,
                            color = MiuixTheme.colorScheme.dividerLine
                        )
                        ArrowPreference(
                            title = "清空演示账单与余额",
                            summary = "清空所有交易记录并将账户余额归零，开启全新记账",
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
                            onClick = { showDebugLogDialog = true }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            thickness = 0.6.dp,
                            color = MiuixTheme.colorScheme.dividerLine
                        )
                        ArrowPreference(
                            title = "开源库致谢",
                            summary = "miuix · Kyant0/AndroidLiquidGlass · Shapes · Lucide · Vico",
                            onClick = { showOpenSourceDialog = true }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            thickness = 0.6.dp,
                            color = MiuixTheme.colorScheme.dividerLine
                        )
                        ArrowPreference(
                            title = "版本信息",
                            summary = "夢账 v1.0.0 · 原生 Jetpack Compose + 120/144Hz 高刷架构",
                            onClick = {}
                        )
                    }
                }
            }
        }
    }

    OverlayDialog(
        show = showClearConfirm,
        title = "清空全部账单并归零余额？",
        summary = "此操作不可撤销，建议先导出 JSON 或 WebDAV 备份。",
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
            viewModel.restoreWebDavBackup(file) {
                showWebDavDialog = false
            }
        }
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

    OpenSourceCreditsDialog(
        show = showOpenSourceDialog,
        onDismiss = { showOpenSourceDialog = false }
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
    var name by remember(show) { mutableStateOf("") }
    var typeIndex by remember(show) { mutableIntStateOf(0) }
    var selectedIcon by remember(show) { mutableStateOf("sparkles") }
    var selectedColor by remember(show) { mutableLongStateOf(0xFF0D84FFL) }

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
                    value = name,
                    onValueChange = { name = it.take(10) },
                    label = "分类名称（如 宠物、摄影）",
                    useLabelAsPlaceholder = true,
                    singleLine = true,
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
                        val trimmed = name.trim()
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

@Composable
private fun OpenSourceCreditsDialog(
    show: Boolean,
    onDismiss: () -> Unit
) {
    val credits = remember {
        listOf(
            "miuix" to "compose-miuix-ui/miuix · HyperOS 风格 Compose UI",
            "AndroidLiquidGlass / Backdrop" to "Kyant0/AndroidLiquidGlass · 真·液态玻璃折射引擎",
            "Shapes (Capsule 继任库)" to "Kyant0/Shapes · G2 连续超椭圆平滑圆角",
            "Lucide Icons" to "lucide-icons/lucide · 极简线性矢量图标体系",
            "Vico 3" to "patrykandpatrick/vico · Compose 折线/柱状/环形图表",
            "OkHttp 5" to "square/okhttp · RFC 4918 WebDAV 云同步网络引擎",
            "AndroidX Jetpack & Hilt" to "Room · DataStore · Navigation · Hilt · ProfileInstaller"
        )
    }

    OverlayDialog(
        show = show,
        title = "第三方开源库致谢",
        summary = "衷心感谢以下优秀开源项目对「夢账」的支撑",
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            credits.forEach { (lib, desc) ->
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = lib,
                        color = MiuixTheme.colorScheme.onSurface,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = desc,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        fontSize = 12.sp
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            TextButton(
                text = "关闭",
                colors = ButtonDefaults.textButtonColorsPrimary(),
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
