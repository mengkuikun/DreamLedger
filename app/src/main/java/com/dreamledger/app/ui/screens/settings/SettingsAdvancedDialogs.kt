package com.dreamledger.app.ui.screens.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.R as LucideR
import com.dreamledger.app.core.logging.DreamLogEntry
import com.dreamledger.app.core.logging.DreamLogLevel
import com.dreamledger.app.data.backup.WebDavBackupFile
import com.dreamledger.app.data.importer.ExternalBillPreviewItem
import com.dreamledger.app.data.importer.ExternalBillRowStatus
import com.dreamledger.app.data.local.entity.ImportBatchEntity
import com.dreamledger.app.domain.model.AccountModel
import com.dreamledger.app.domain.model.CategoryModel
import com.dreamledger.app.domain.model.TransactionType
import com.dreamledger.app.ui.theme.LocalDreamColors
import com.dreamledger.app.ui.util.LocalPrivacyMaskEnabled
import com.dreamledger.app.ui.util.PrivacyMoneyFormatter
import com.dreamledger.app.ui.util.dreamScrollEndHaptic
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.TabRowWithContour
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val previewDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm")
private val rangeDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")

private fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cm?.setPrimaryClip(ClipData.newPlainText(label, text))
}

@Composable
internal fun WebDavSyncDialog(
    show: Boolean,
    state: WebDavUiState,
    onDismiss: () -> Unit,
    onSaveAndTest: (url: String, dir: String, user: String, pass: String) -> Unit,
    onUploadNow: (url: String, dir: String, user: String, pass: String) -> Unit,
    onRefreshList: () -> Unit,
    onRestoreFile: (WebDavBackupFile) -> Unit
) {
    val dreamColors = LocalDreamColors.current
    val serverUrlState = rememberTextFieldState(initialText = state.config.serverUrl)
    val remoteDirState = rememberTextFieldState(initialText = state.config.remoteDir.ifBlank { "DreamLedger" })
    val usernameState = rememberTextFieldState(initialText = state.config.username)
    val passwordState = rememberTextFieldState(initialText = state.config.password)
    var showPassword by remember(show) { mutableStateOf(false) }

    LaunchedEffect(show, state.config) {
        if (show) {
            if (serverUrlState.text.toString() != state.config.serverUrl) {
                serverUrlState.setTextAndPlaceCursorAtEnd(state.config.serverUrl)
            }
            val resolvedDir = state.config.remoteDir.ifBlank { "DreamLedger" }
            if (remoteDirState.text.toString() != resolvedDir) {
                remoteDirState.setTextAndPlaceCursorAtEnd(resolvedDir)
            }
            if (usernameState.text.toString() != state.config.username) {
                usernameState.setTextAndPlaceCursorAtEnd(state.config.username)
            }
            if (passwordState.text.toString() != state.config.password) {
                passwordState.setTextAndPlaceCursorAtEnd(state.config.password)
            }
        }
    }

    LaunchedEffect(show) {
        if (show && state.config.isConfigured && state.remoteFiles.isEmpty()) {
            onRefreshList()
        }
    }

    OverlayDialog(
        show = show,
        title = "WebDAV 云备份与恢复",
        summary = "支持坚果云、InfiniCLOUD、Nextcloud 与 NAS，远端目录不存在时自动创建",
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                // Quick presets row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PresetChip(
                        label = "坚果云",
                        onClick = { serverUrlState.setTextAndPlaceCursorAtEnd("https://dav.jianguoyun.com/dav/") }
                    )
                    PresetChip(
                        label = "InfiniCLOUD",
                        onClick = { serverUrlState.setTextAndPlaceCursorAtEnd("https://yaene.infini-cloud.net/dav/") }
                    )
                    PresetChip(
                        label = "默认目录",
                        onClick = { remoteDirState.setTextAndPlaceCursorAtEnd("DreamLedger") }
                    )
                }

                TextField(
                    state = serverUrlState,
                    label = "服务器地址（如 https://dav.jianguoyun.com/dav/）",
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth()
                )
                TextField(
                    state = remoteDirState,
                    label = "远端文件夹（默认 DreamLedger）",
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth()
                )
                TextField(
                    state = usernameState,
                    label = "账号 / 邮箱",
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextField(
                        state = passwordState,
                        label = "应用专用密码",
                        useLabelAsPlaceholder = true,
                        lineLimits = TextFieldLineLimits.SingleLine,
                        outputTransformation = if (showPassword) null else OutputTransformation {
                            if (length > 0) replace(0, length, "•".repeat(length))
                        },
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedRectangle(12.dp))
                            .background(MiuixTheme.colorScheme.surface)
                            .clickable { showPassword = !showPassword },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(
                                if (showPassword) LucideR.drawable.lucide_ic_eye_off
                                else LucideR.drawable.lucide_ic_eye
                            ),
                            contentDescription = if (showPassword) "隐藏密码" else "显示密码",
                            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                state.message?.let { msg ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedRectangle(12.dp))
                            .background(
                                if (state.isError) dreamColors.expenseContainer
                                else dreamColors.accentBlue.copy(alpha = 0.12f)
                            )
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = msg,
                            color = if (state.isError) dreamColors.expense else dreamColors.accentBlue,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButton(
                        text = if (state.isBusy) "处理中..." else "保存并测试",
                        enabled = !state.isBusy,
                        onClick = {
                            onSaveAndTest(
                                serverUrlState.text.toString(),
                                remoteDirState.text.toString(),
                                usernameState.text.toString(),
                                passwordState.text.toString()
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        text = "立即上传",
                        enabled = !state.isBusy,
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                        onClick = {
                            onUploadNow(
                                serverUrlState.text.toString(),
                                remoteDirState.text.toString(),
                                usernameState.text.toString(),
                                passwordState.text.toString()
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                // Remote backup list section
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "云端历史备份（点击可恢复）",
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "刷新列表",
                        color = dreamColors.accentBlue,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(Capsule())
                            .clickable(enabled = !state.isBusy && state.config.isConfigured) {
                                onRefreshList()
                            }
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }

                if (state.remoteFiles.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedRectangle(12.dp))
                            .background(MiuixTheme.colorScheme.surface)
                            .padding(12.dp)
                    ) {
                        Text(
                            text = "暂无已拉取的云端备份，保存配置后可点「立即上传」或「刷新列表」",
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            fontSize = 12.sp
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.remoteFiles.take(8).forEach { file ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedRectangle(12.dp))
                                    .background(MiuixTheme.colorScheme.surface)
                                    .clickable(enabled = !state.isBusy) { onRestoreFile(file) }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = file.fileName,
                                        color = MiuixTheme.colorScheme.onSurface,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val sizeLabel = if (file.sizeBytes > 0L) {
                                        "${(file.sizeBytes / 1024.0).coerceAtLeast(0.1).let { "%.1f KB".format(it) }}"
                                    } else {
                                        "JSON 备份"
                                    }
                                    Text(
                                        text = listOf(sizeLabel, file.lastModified).filter { it.isNotBlank() }.joinToString(" · "),
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "预览恢复",
                                    color = dreamColors.accentBlue,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(start = 8.dp)
                                )
                            }
                        }
                    }
                }
            }

            TextButton(
                text = "关闭",
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 46.dp)
            )
        }
    }
}

@Composable
internal fun ExternalBillImportDialog(
    show: Boolean,
    state: ExternalImportUiState,
    accounts: List<AccountModel>,
    categories: List<CategoryModel>,
    importBatches: List<ImportBatchEntity>,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onPickFile: () -> Unit,
    onUpdateCategory: (itemId: String, CategoryModel) -> Unit,
    onUpdateAccount: (itemId: String, AccountModel) -> Unit,
    onToggleSuspectedDuplicate: (itemId: String) -> Unit,
    onToggleUpdateBalances: (Boolean) -> Unit,
    onConfirmImport: () -> Unit,
    onUndoBatch: (ImportBatchEntity) -> Unit,
    onCopyDeepLinkTemplate: (String) -> Unit
) {
    val dreamColors = LocalDreamColors.current
    val globalPrivacyMasked = LocalPrivacyMaskEnabled.current
    val context = LocalContext.current
    val zone = remember { ZoneId.systemDefault() }
    val deepLinkTemplate = "dreamledger://add?type=expense&amount=28.5&account=微信&category=餐饮&note=牛肉面"

    var modeTab by remember(show) { mutableIntStateOf(0) } // 0 = 导入预览, 1 = 导入记录
    var filterTab by remember(state.preview) { mutableIntStateOf(0) } // 0 = 新增, 1 = 重复, 2 = 跳过/退款
    var maskPreviewAmounts by remember(state.preview) { mutableStateOf(false) }
    var editingCategoryItem by remember { mutableStateOf<ExternalBillPreviewItem?>(null) }
    var editingAccountItem by remember { mutableStateOf<ExternalBillPreviewItem?>(null) }
    var pendingUndoBatch by remember { mutableStateOf<ImportBatchEntity?>(null) }

    OverlayBottomSheet(
        show = show,
        title = "微信 / 支付宝账单导入",
        onDismissRequest = onDismiss,
        insideMargin = DpSize(16.dp, 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TabRowWithContour(
                tabs = listOf("账单导入与预览", "导入记录 (${importBatches.size})"),
                selectedTabIndex = modeTab,
                onTabSelected = { modeTab = it }
            )

            if (modeTab == 1) {
                // ---- Import Batch History & One-Tap Undo ----
                if (importBatches.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .clip(RoundedRectangle(14.dp))
                            .background(MiuixTheme.colorScheme.surface),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "暂无外部账单导入记录，导入后可在此一键整批撤销",
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            fontSize = 12.sp
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 160.dp, max = 380.dp)
                            .dreamScrollEndHaptic(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(items = importBatches, key = { it.batchId }) { batch ->
                            val timeStr = Instant.ofEpochMilli(batch.importedAt)
                                .atZone(zone)
                                .format(previewDateFormatter)
                            val balanceModeTag = if (batch.affectsBalance) "已同步余额" else "仅导入流水"
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedRectangle(14.dp))
                                    .background(MiuixTheme.colorScheme.surface)
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = "${batch.platform} · ${batch.importedCount} 笔 · $balanceModeTag",
                                        color = MiuixTheme.colorScheme.onSurface,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = batch.fileName,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val expenseStr = PrivacyMoneyFormatter.formatCents(
                                        batch.expenseCents,
                                        currencySymbol,
                                        globalPrivacyMasked
                                    )
                                    val incomeStr = PrivacyMoneyFormatter.formatCents(
                                        batch.incomeCents,
                                        currencySymbol,
                                        globalPrivacyMasked
                                    )
                                    Text(
                                        text = "$timeStr · 支出 $expenseStr · 收入 $incomeStr",
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        style = TextStyle(fontSize = 11.sp, fontFeatureSettings = "tnum")
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .padding(start = 8.dp)
                                        .clip(Capsule())
                                        .background(dreamColors.expenseContainer)
                                        .clickable { pendingUndoBatch = batch }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = "整批撤销",
                                        color = dreamColors.expense,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // ---- Tab 0: File Picker + Full Interactive Preview ----
                val preview = state.preview
                if (preview == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedRectangle(12.dp))
                            .background(MiuixTheme.colorScheme.surface)
                            .padding(11.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "本地离线解析（不上传账单）",
                                color = MiuixTheme.colorScheme.onSurface,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "• 微信：我 → 服务 → 钱包 → 账单 → 常见问题 → 下载账单 → 用于个人对账（解压 zip 后选 .xlsx 或 .csv）",
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                fontSize = 11.sp
                            )
                            Text(
                                text = "• 支付宝：我的 → 账单 → 右上角「开具交易流水证明」→ 用于个人对账（支持新旧版 GB18030/UTF-8 .csv）",
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                fontSize = 11.sp
                            )
                        }
                    }
                }

                TextButton(
                    text = when {
                        state.isParsing -> "正在解析账单..."
                        preview != null -> "重新选择账单文件 (.xlsx / .csv)"
                        else -> "选择微信 / 支付宝账单文件 (.xlsx / .csv)"
                    },
                    enabled = !state.isParsing && !state.isImporting,
                    colors = if (preview == null) ButtonDefaults.textButtonColorsPrimary() else ButtonDefaults.textButtonColors(),
                    onClick = onPickFile,
                    modifier = Modifier.fillMaxWidth()
                )

                state.errorMessage?.let { err ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedRectangle(12.dp))
                            .background(dreamColors.expenseContainer)
                            .padding(10.dp)
                    ) {
                        Text(
                            text = err,
                            color = dreamColors.expense,
                            fontSize = 12.sp
                        )
                    }
                }

                if (preview != null) {
                    // Summary Header Card
                    val rangeText = if (preview.dateRangeStartMillis != null && preview.dateRangeEndMillis != null) {
                        val s = Instant.ofEpochMilli(preview.dateRangeStartMillis).atZone(zone).format(rangeDateFormatter)
                        val e = Instant.ofEpochMilli(preview.dateRangeEndMillis).atZone(zone).format(rangeDateFormatter)
                        if (s == e) s else "$s ~ $e"
                    } else {
                        "无有效日期"
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedRectangle(14.dp))
                            .background(MiuixTheme.colorScheme.surface)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${preview.platform.label} · 共 ${preview.totalDataRows} 行",
                                color = dreamColors.accentBlue,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = rangeText,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                style = TextStyle(fontSize = 11.sp, fontFeatureSettings = "tnum")
                            )
                        }
                        Text(
                            text = "新增 ${preview.importableItems.size} · 重复 ${preview.duplicateCount + preview.suspectedDuplicateCount} · 中性跳过 ${preview.neutralSkippedCount} · 退款处理 ${preview.refundAdjustedCount + preview.closedOrFullRefundCount}",
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            fontSize = 11.sp
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val previewExpenseStr = PrivacyMoneyFormatter.formatCents(
                                preview.totalExpenseCents,
                                currencySymbol,
                                maskPreviewAmounts
                            )
                            val previewIncomeStr = PrivacyMoneyFormatter.formatCents(
                                preview.totalIncomeCents,
                                currencySymbol,
                                maskPreviewAmounts
                            )
                            Text(
                                text = "预计净支出 $previewExpenseStr   预计净收入 $previewIncomeStr",
                                color = MiuixTheme.colorScheme.onSurface,
                                style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                                modifier = Modifier.weight(1f)
                            )
                            Box(
                                modifier = Modifier
                                    .clip(Capsule())
                                    .background(MiuixTheme.colorScheme.surfaceContainer)
                                    .clickable { maskPreviewAmounts = !maskPreviewAmounts }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(
                                        if (maskPreviewAmounts) LucideR.drawable.lucide_ic_eye_off
                                        else LucideR.drawable.lucide_ic_eye
                                    ),
                                    contentDescription = if (maskPreviewAmounts) "显示核对金额" else "隐藏预览金额",
                                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }

                    // Filter Tabs: Importable / Duplicate / Skipped & Refunded
                    val dupTotal = preview.duplicateCount + preview.suspectedDuplicateCount
                    val skipTotal = preview.neutralSkippedCount + preview.closedOrFullRefundCount
                    TabRowWithContour(
                        tabs = listOf(
                            "将新增 (${preview.importableItems.size})",
                            "重复 ($dupTotal)",
                            "跳过/退款 ($skipTotal)"
                        ),
                        selectedTabIndex = filterTab,
                        onTabSelected = { filterTab = it }
                    )

                    val filteredItems = remember(preview.items, filterTab) {
                        when (filterTab) {
                            0 -> preview.items.filter { it.status == ExternalBillRowStatus.IMPORTABLE }
                            1 -> preview.items.filter {
                                it.status == ExternalBillRowStatus.DUPLICATE ||
                                    it.status == ExternalBillRowStatus.SUSPECTED_DUPLICATE
                            }
                            else -> preview.items.filter {
                                it.status == ExternalBillRowStatus.SKIPPED_NEUTRAL ||
                                    it.status == ExternalBillRowStatus.SKIPPED_CLOSED_OR_REFUNDED
                            }
                        }
                    }

                    if (filterTab == 0 && filteredItems.isNotEmpty()) {
                        Text(
                            text = "点击分类可微调并记住该商户分类规则；点击账户仅调整本笔入账账户",
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            fontSize = 11.sp
                        )
                    }

                    if (filteredItems.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(120.dp)
                                .clip(RoundedRectangle(12.dp))
                                .background(MiuixTheme.colorScheme.surface),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "该分组下暂无记录",
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                fontSize = 12.sp
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 120.dp, max = 236.dp)
                                .dreamScrollEndHaptic(),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            items(items = filteredItems, key = { it.id }) { item ->
                                PreviewBillItemCard(
                                    item = item,
                                    currencySymbol = currencySymbol,
                                    privacyMaskEnabled = maskPreviewAmounts,
                                    zone = zone,
                                    onEditCategory = { editingCategoryItem = item },
                                    onEditAccount = { editingAccountItem = item },
                                    onToggleSuspected = { onToggleSuspectedDuplicate(item.id) }
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedRectangle(12.dp))
                            .background(MiuixTheme.colorScheme.surface)
                    ) {
                        SwitchPreference(
                            checked = state.updateAccountBalances,
                            onCheckedChange = onToggleUpdateBalances,
                            title = "同步更新账户余额",
                            summary = if (state.updateAccountBalances) {
                                "将按每笔账单同步增减对应账户余额（适合已设期初余额或增量导入）"
                            } else {
                                "关闭：仅导入历史流水用于账单与统计，不改动当前真实资产（推荐）"
                            },
                            insideMargin = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }

                    TextButton(
                        text = when {
                            state.isImporting -> "正在原子写入账本..."
                            preview.importableItems.isEmpty() -> "暂无可新增账单（全部已去重或跳过）"
                            else -> "确认导入 ${preview.importableItems.size} 笔账单"
                        },
                        enabled = !state.isImporting && preview.importableItems.isNotEmpty(),
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                        onClick = onConfirmImport,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    // External DeepLink protocol card (AutoAccounting / Tasker)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedRectangle(12.dp))
                            .background(dreamColors.accentBlue.copy(alpha = 0.08f))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "自动记账 / 外部协议接口（已内置）",
                                color = dreamColors.accentBlue,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "复制模板",
                                color = dreamColors.accentBlue,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(Capsule())
                                    .clickable {
                                        copyToClipboard(context, "DreamLedger DeepLink", deepLinkTemplate)
                                        onCopyDeepLinkTemplate("已复制 dreamledger://add 协议模板")
                                    }
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                        Text(
                            text = "支持 AutoAccounting / Tasker 通过 dreamledger://add?type=expense&amount=... 或 ?text=口语记账 直达入账页。",
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }
    }

    // Inline Category Picker for Preview Row
    val catTarget = editingCategoryItem
    OverlayDialog(
        show = catTarget != null,
        title = "修改分类（自动记住商户规则）",
        summary = catTarget?.counterparty?.ifBlank { catTarget.goods }.orEmpty(),
        onDismissRequest = { editingCategoryItem = null }
    ) {
        val scopedCats = remember(categories, catTarget?.type) {
            categories.filter { it.type == (catTarget?.type ?: TransactionType.EXPENSE) }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 320.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            scopedCats.forEach { cat ->
                val active = cat.id == catTarget?.categoryId
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedRectangle(12.dp))
                        .background(
                            if (active) Color(cat.colorArgb).copy(alpha = 0.16f)
                            else MiuixTheme.colorScheme.surface
                        )
                        .clickable {
                            val target = catTarget
                            editingCategoryItem = null
                            if (target != null) onUpdateCategory(target.id, cat)
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = cat.name,
                        color = if (active) Color(cat.colorArgb) else MiuixTheme.colorScheme.onSurface,
                        fontSize = 13.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                    )
                    if (active) {
                        Text(text = "当前", color = Color(cat.colorArgb), fontSize = 11.sp)
                    }
                }
            }
        }
    }

    // Inline Account Picker for Preview Row
    val accTarget = editingAccountItem
    OverlayDialog(
        show = accTarget != null,
        title = "修改入账账户",
        summary = accTarget?.counterparty?.ifBlank { accTarget.goods }.orEmpty(),
        onDismissRequest = { editingAccountItem = null }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 280.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            accounts.forEach { acc ->
                val active = acc.id == accTarget?.accountId
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedRectangle(12.dp))
                        .background(
                            if (active) Color(acc.accentColorArgb).copy(alpha = 0.16f)
                            else MiuixTheme.colorScheme.surface
                        )
                        .clickable {
                            val target = accTarget
                            editingAccountItem = null
                            if (target != null) onUpdateAccount(target.id, acc)
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = acc.name,
                        color = if (active) Color(acc.accentColorArgb) else MiuixTheme.colorScheme.onSurface,
                        fontSize = 13.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                    )
                    if (active) {
                        Text(text = "当前", color = Color(acc.accentColorArgb), fontSize = 11.sp)
                    }
                }
            }
        }
    }

    // Confirm Batch Undo Dialog
    val undoTarget = pendingUndoBatch
    OverlayDialog(
        show = undoTarget != null,
        title = "确认整批撤销本次导入？",
        summary = if (undoTarget?.affectsBalance == true) {
            "将删除「${undoTarget.fileName}」导入的 ${undoTarget.importedCount} 笔账单，并精确回滚所有关联账户余额。"
        } else {
            "将删除「${undoTarget?.fileName.orEmpty()}」导入的 ${undoTarget?.importedCount ?: 0} 笔账单（该批次未改动资产余额，撤销后资产余额保持不变）。"
        },
        onDismissRequest = { pendingUndoBatch = null }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TextButton(
                text = "取消",
                onClick = { pendingUndoBatch = null },
                modifier = Modifier.weight(1f)
            )
            TextButton(
                text = "确认撤销",
                colors = ButtonDefaults.textButtonColorsPrimary(),
                onClick = {
                    val target = undoTarget
                    pendingUndoBatch = null
                    if (target != null) onUndoBatch(target)
                },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun PreviewBillItemCard(
    item: ExternalBillPreviewItem,
    currencySymbol: String,
    privacyMaskEnabled: Boolean,
    zone: ZoneId,
    onEditCategory: () -> Unit,
    onEditAccount: () -> Unit,
    onToggleSuspected: () -> Unit
) {
    val dreamColors = LocalDreamColors.current
    val dateStr = Instant.ofEpochMilli(item.occurredAt).atZone(zone).format(previewDateFormatter)
    val amountText = (if (item.type == TransactionType.INCOME) "+" else "-") +
        PrivacyMoneyFormatter.formatCents(item.amountCents, currencySymbol, privacyMaskEnabled)
    val amountColor = if (item.type == TransactionType.INCOME) dreamColors.income else dreamColors.expense

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedRectangle(12.dp))
            .background(MiuixTheme.colorScheme.surface)
            .padding(horizontal = 11.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.counterparty.ifBlank { item.goods.ifBlank { item.note } },
                    color = MiuixTheme.colorScheme.onSurface,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val sub = listOf(dateStr, item.goods.takeIf { it != item.counterparty && it != "/" }.orEmpty())
                    .filter { it.isNotBlank() }
                    .joinToString(" · ")
                Text(
                    text = sub,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = amountText,
                color = amountColor,
                style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                modifier = Modifier.padding(start = 8.dp)
            )
        }

        if (item.status == ExternalBillRowStatus.IMPORTABLE) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item {
                    val catColor = Color(item.categoryColorArgb)
                    Box(
                        modifier = Modifier
                            .clip(Capsule())
                            .background(catColor.copy(alpha = 0.14f))
                            .clickable(onClick = onEditCategory)
                            .padding(horizontal = 9.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "${item.categoryName} ▾",
                            color = catColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                item {
                    Box(
                        modifier = Modifier
                            .clip(Capsule())
                            .background(dreamColors.accentBlue.copy(alpha = 0.10f))
                            .clickable(onClick = onEditAccount)
                            .padding(horizontal = 9.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "${item.accountName} ▾",
                            color = dreamColors.accentBlue,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                if (item.needsCategoryReview) {
                    item {
                        Box(
                            modifier = Modifier
                                .clip(Capsule())
                                .background(Color(0xFFD97706).copy(alpha = 0.16f))
                                .clickable(onClick = onEditCategory)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "待确认",
                                color = Color(0xFFD97706),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                if (item.refundedCents > 0L) {
                    item {
                        Text(
                            text = item.statusReason,
                            color = dreamColors.income,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                item {
                    Box(
                        modifier = Modifier
                            .clip(Capsule())
                            .background(MiuixTheme.colorScheme.surfaceContainer)
                            .clickable(onClick = onToggleSuspected)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "不导入",
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = item.statusReason.ifBlank { item.status.label },
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    fontSize = 11.sp
                )
                if (item.status == ExternalBillRowStatus.SUSPECTED_DUPLICATE) {
                    Text(
                        text = "仍要导入",
                        color = dreamColors.accentBlue,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(Capsule())
                            .clickable(onClick = onToggleSuspected)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun DebugLogDialog(
    show: Boolean,
    verboseEnabled: Boolean,
    entries: List<DreamLogEntry>,
    onToggleVerbose: (Boolean) -> Unit,
    onCopyAll: () -> Unit,
    onExportLogFile: () -> Unit,
    onClearLogs: () -> Unit,
    onDismiss: () -> Unit
) {
    val dreamColors = LocalDreamColors.current
    var filterTab by remember(show) { mutableIntStateOf(0) }
    val filtered = remember(entries, filterTab) {
        val base = when (filterTab) {
            1 -> entries.filter { it.level == DreamLogLevel.WARN || it.level == DreamLogLevel.ERROR }
            2 -> entries.filter { it.level == DreamLogLevel.ERROR }
            else -> entries
        }
        base.asReversed()
    }

    OverlayDialog(
        show = show,
        title = "诊断与调试日志",
        summary = "自动记录崩溃堆栈与关键异常（已自动脱敏敏感凭据），用于精准定位 Bug",
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedRectangle(14.dp))
                    .background(MiuixTheme.colorScheme.surface)
            ) {
                SwitchPreference(
                    checked = verboseEnabled,
                    onCheckedChange = onToggleVerbose,
                    title = "记录详细操作轨迹",
                    summary = "关闭时仅记录警告与崩溃；开启后记录页面与操作事件"
                )
            }

            TabRowWithContour(
                tabs = listOf("全部 (${entries.size})", "警告+", "错误/崩溃"),
                selectedTabIndex = filterTab,
                onTabSelected = { filterTab = it }
            )

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .clip(RoundedRectangle(12.dp))
                        .background(MiuixTheme.colorScheme.surface),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "当前筛选条件下暂无日志记录",
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        fontSize = 12.sp
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .clip(RoundedRectangle(12.dp))
                        .background(MiuixTheme.colorScheme.surface)
                        .dreamScrollEndHaptic()
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(items = filtered, key = { it.id }) { entry ->
                        val badgeColor = when (entry.level) {
                            DreamLogLevel.ERROR -> dreamColors.expense
                            DreamLogLevel.WARN -> Color(0xFFD97706)
                            DreamLogLevel.INFO -> dreamColors.accentBlue
                            DreamLogLevel.DEBUG -> MiuixTheme.colorScheme.onSurfaceVariantSummary
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedRectangle(10.dp))
                                .background(badgeColor.copy(alpha = 0.08f))
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "[${entry.level.code}/${entry.tag}]",
                                    color = badgeColor,
                                    style = TextStyle(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                )
                                Text(
                                    text = entry.timestamp.substringAfter(' '),
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    style = TextStyle(fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                )
                            }
                            Text(
                                text = entry.message,
                                color = MiuixTheme.colorScheme.onSurface,
                                style = TextStyle(fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                            )
                            entry.stackTrace?.let { st ->
                                Text(
                                    text = st.lines().take(6).joinToString("\n"),
                                    color = dreamColors.expense.copy(alpha = 0.9f),
                                    style = TextStyle(fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TextButton(
                    text = "复制日志",
                    onClick = onCopyAll,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    text = "导出 .log",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = onExportLogFile,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TextButton(
                    text = "清空日志",
                    onClick = onClearLogs,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    text = "关闭",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun PresetChip(
    label: String,
    onClick: () -> Unit
) {
    val accent = LocalDreamColors.current.accentBlue
    Box(
        modifier = Modifier
            .clip(Capsule())
            .background(accent.copy(alpha = 0.12f))
            .border(0.6.dp, accent.copy(alpha = 0.35f), Capsule())
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            color = accent,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}
