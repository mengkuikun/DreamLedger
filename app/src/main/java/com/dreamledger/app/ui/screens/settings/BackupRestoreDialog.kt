package com.dreamledger.app.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.R as LucideR
import com.dreamledger.app.data.backup.BackupRestorePreview
import com.dreamledger.app.data.backup.LedgerSummarySnapshot
import com.dreamledger.app.ui.theme.LocalDreamColors
import com.kyant.shapes.RoundedRectangle
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val RESTORE_DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")
private val RESTORE_DATETIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

internal fun formatBackupDate(millis: Long?): String {
    if (millis == null || millis <= 0L) return "无流水"
    return runCatching {
        Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(RESTORE_DATE_FMT)
    }.getOrDefault("无流水")
}

internal fun formatBackupDateTime(millis: Long): String {
    if (millis <= 0L) return "未知时间"
    return runCatching {
        Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(RESTORE_DATETIME_FMT)
    }.getOrDefault("未知时间")
}

@Composable
fun BackupRestoreConfirmDialog(
    state: BackupRestoreUiState,
    onDismiss: () -> Unit,
    onConfirmRestore: (allowEmptyTransactions: Boolean) -> Unit,
    onDeleteSafetySnapshot: (() -> Unit)? = null
) {
    val preview = state.preview
    val show = preview != null || state.errorMessage != null
    val dreamColors = LocalDreamColors.current
    var emptyConfirmed by remember(preview) { mutableStateOf(false) }

    val title = when {
        preview == null -> "无法恢复备份"
        preview.isSafetySnapshot -> "确认回滚安全快照？"
        preview.blockingReason != null -> "备份异常，已拦截恢复"
        else -> "确认覆盖恢复账本？"
    }

    OverlayDialog(
        show = show,
        title = title,
        onDismissRequest = { if (!state.isRestoring) onDismiss() }
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (preview != null) {
                    Text(
                        text = "${preview.sourceLabel} · Schema v${preview.schemaVersion} · 导出于 ${formatBackupDateTime(preview.exportedAt)}",
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SummaryComparisonCard(
                            label = "当前账本（将被替换）",
                            summary = preview.currentSummary,
                            accent = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.weight(1f)
                        )
                        SummaryComparisonCard(
                            label = if (preview.isSafetySnapshot) "安全快照" else "待恢复备份",
                            summary = preview.backupSummary,
                            accent = MiuixTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (preview.blockingReason != null) {
                        AlertBox(
                            text = preview.blockingReason,
                            tint = dreamColors.expense,
                            background = dreamColors.expense.copy(alpha = 0.10f)
                        )
                    } else {
                        if (preview.skippedTransactionCount > 0 || preview.skippedMerchantRuleCount > 0) {
                            val parts = buildList {
                                if (preview.skippedTransactionCount > 0) {
                                    add("${preview.skippedTransactionCount} 笔引用缺失/无效的流水")
                                }
                                if (preview.skippedMerchantRuleCount > 0) {
                                    add("${preview.skippedMerchantRuleCount} 条无效商户规则")
                                }
                            }
                            AlertBox(
                                text = "检测到部分不完整引用：恢复时将自动跳过 ${parts.joinToString("、")}。",
                                tint = Color(0xFFD97706),
                                background = Color(0xFFF59E0B).copy(alpha = 0.12f)
                            )
                        }

                        if (preview.requiresEmptyLedgerConfirm) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedRectangle(14.dp))
                                    .background(dreamColors.expense.copy(alpha = 0.10f))
                                    .border(0.8.dp, dreamColors.expense.copy(alpha = 0.30f), RoundedRectangle(14.dp))
                                    .clickable(enabled = !state.isRestoring) { emptyConfirmed = !emptyConfirmed }
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(20.dp)
                                            .clip(RoundedRectangle(6.dp))
                                            .background(
                                                if (emptyConfirmed) dreamColors.expense
                                                else MiuixTheme.colorScheme.surface
                                            )
                                            .border(
                                                1.2.dp,
                                                dreamColors.expense,
                                                RoundedRectangle(6.dp)
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (emptyConfirmed) {
                                            Icon(
                                                painter = painterResource(LucideR.drawable.lucide_ic_check),
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(13.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "我确认用 0 笔流水的空账本覆盖当前 ${preview.currentSummary.transactionCount} 笔账单",
                                        color = dreamColors.expense,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        lineHeight = 17.sp,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }

                        val protectionText = when {
                            !preview.currentSummary.hasDataToClear ->
                                "当前账本为空，恢复后不会生成多余的 0 笔空快照。"
                            preview.isSafetySnapshot ->
                                "安全保护：回滚前会自动把当前账本反向保存为新的安全快照；若误点回滚，可随时再次回滚无损撤回。"
                            else ->
                                "安全保护：覆盖前会强制在本地写入一份恢复前安全快照；若快照写入失败将立即中止恢复，绝不改动原账本。"
                        }
                        AlertBox(
                            text = protectionText,
                            tint = MiuixTheme.colorScheme.primary,
                            background = MiuixTheme.colorScheme.primary.copy(alpha = 0.08f)
                        )
                    }
                }

                if (!state.errorMessage.isNullOrBlank()) {
                    AlertBox(
                        text = state.errorMessage,
                        tint = dreamColors.expense,
                        background = dreamColors.expense.copy(alpha = 0.10f)
                    )
                }

                if (preview?.isSafetySnapshot == true && onDeleteSafetySnapshot != null && !state.isRestoring) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedRectangle(12.dp))
                            .background(dreamColors.expense.copy(alpha = 0.08f))
                            .clickable(onClick = onDeleteSafetySnapshot)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painter = painterResource(LucideR.drawable.lucide_ic_trash_2),
                            contentDescription = null,
                            tint = dreamColors.expense,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "删除此安全快照（不再显示回滚入口）",
                            color = dreamColors.expense,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            val canConfirm = preview != null &&
                preview.canProceed &&
                (!preview.requiresEmptyLedgerConfirm || emptyConfirmed) &&
                !state.isRestoring

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TextButton(
                    text = if (preview == null || !preview.canProceed) "关闭" else "取消",
                    enabled = !state.isRestoring,
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 46.dp)
                )
                if (preview != null && preview.canProceed) {
                    TextButton(
                        text = when {
                            state.isRestoring -> "正在恢复..."
                            preview.isSafetySnapshot -> "确认回滚"
                            else -> "确认覆盖恢复"
                        },
                        enabled = canConfirm,
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                        onClick = { onConfirmRestore(emptyConfirmed) },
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
private fun SummaryComparisonCard(
    label: String,
    summary: LedgerSummarySnapshot,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedRectangle(14.dp))
            .background(MiuixTheme.colorScheme.surface)
            .padding(11.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            color = accent,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = "${summary.transactionCount} 笔流水",
            color = MiuixTheme.colorScheme.onSurface,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold
        )
        val accountCategoryLine = if (summary.transactionCount == 0 && summary.nonZeroAccountCount > 0) {
            "${summary.accountCount} 账户（${summary.nonZeroAccountCount} 个有余额）· ${summary.categoryCount} 分类"
        } else {
            "${summary.accountCount} 账户 · ${summary.categoryCount} 分类"
        }
        Text(
            text = accountCategoryLine,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            fontSize = 11.sp
        )
        Text(
            text = "最新：${formatBackupDate(summary.latestOccurredAt)}",
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            fontSize = 11.sp
        )
    }
}

@Composable
private fun AlertBox(
    text: String,
    tint: Color,
    background: Color
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedRectangle(12.dp))
            .background(background)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(
            text = text,
            color = tint,
            fontSize = 12.sp,
            lineHeight = 18.sp
        )
    }
}
