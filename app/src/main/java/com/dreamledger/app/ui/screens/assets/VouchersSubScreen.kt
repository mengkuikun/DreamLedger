package com.dreamledger.app.ui.screens.assets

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.maxLengthTrim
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.lucide.R as LucideR
import com.dreamledger.app.domain.model.AccountModel
import com.dreamledger.app.domain.model.CategoryModel
import com.dreamledger.app.domain.model.VoucherModel
import com.dreamledger.app.domain.model.VoucherStatus
import com.dreamledger.app.domain.util.AmountExpressionEvaluator
import com.dreamledger.app.domain.util.MoneyFormatter
import com.dreamledger.app.ui.components.calendar.DreamCalendarPickerDialog
import com.dreamledger.app.ui.components.kernelsu.CategoryIconBadge
import com.dreamledger.app.ui.components.kernelsu.DreamSectionCard
import com.dreamledger.app.ui.theme.CategoryIconRegistry
import com.dreamledger.app.ui.theme.LocalDreamColors
import com.dreamledger.app.ui.util.LocalPrivacyMaskEnabled
import com.dreamledger.app.ui.util.PrivacyMoneyFormatter
import com.dreamledger.app.ui.util.dreamScrollEndHaptic
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.TabRowWithContour
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

private val voucherShortDateFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("M月d日")
private val voucherFullDateFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy年M月d日")

@Composable
fun VouchersSubScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: VouchersViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val dreamColors = LocalDreamColors.current
    val masked = LocalPrivacyMaskEnabled.current || state.privacyMaskEnabled

    var selectedTab by remember { mutableIntStateOf(0) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var redeemingVoucher by remember { mutableStateOf<VoucherModel?>(null) }
    var refundingVoucher by remember { mutableStateOf<VoucherModel?>(null) }
    var expiringVoucher by remember { mutableStateOf<VoucherModel?>(null) }
    var deletingVoucher by remember { mutableStateOf<VoucherModel?>(null) }

    LaunchedEffect(state.feedbackMessage) {
        if (state.feedbackMessage != null) {
            delay(2800L)
            viewModel.consumeFeedback()
        }
    }

    val displayed = if (selectedTab == 0) state.activeVouchers else state.archivedVouchers

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.surface)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Native Miuix sub-page top bar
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
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "团购卡券夹",
                    color = MiuixTheme.colorScheme.onSurface,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                Text(
                    text = "囤券记转账 · 核销计支出 · 退券零污染",
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                modifier = Modifier
                    .clip(Capsule())
                    .background(MiuixTheme.colorScheme.primary)
                    .clickable { showCreateDialog = true }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    painter = painterResource(LucideR.drawable.lucide_ic_plus),
                    contentDescription = "囤券",
                    tint = MiuixTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "囤券",
                    color = MiuixTheme.colorScheme.onPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        state.feedbackMessage?.let { msg ->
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
                    text = msg,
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
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "voucher_summary") {
                DreamSectionCard(insideMargin = PaddingValues(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CategoryIconBadge(
                            iconRes = LucideR.drawable.lucide_ic_ticket,
                            accentColor = Color(0xFFF59E0BL),
                            size = 44.dp,
                            iconSize = 20.dp,
                            cornerRadius = 14.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "待核销总价值",
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                fontSize = 12.sp
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = PrivacyMoneyFormatter.formatCents(
                                    cents = state.totalActiveRemainingCents,
                                    currencySymbol = state.currencySymbol,
                                    masked = masked
                                ),
                                color = MiuixTheme.colorScheme.onSurface,
                                style = TextStyle(
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum"
                                )
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "${state.activeVouchers.size} 张待用",
                                color = MiuixTheme.colorScheme.onSurface,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (state.expiringSoonCount > 0) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "${state.expiringSoonCount} 张临期/过期",
                                    color = dreamColors.expense,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }

            item(key = "voucher_tabs") {
                TabRowWithContour(
                    tabs = listOf(
                        "待核销 (${state.activeVouchers.size})",
                        "已归档 (${state.archivedVouchers.size})"
                    ),
                    selectedTabIndex = selectedTab,
                    onTabSelected = { selectedTab = it },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (displayed.isEmpty()) {
                item(key = "voucher_empty") {
                    DreamSectionCard(insideMargin = PaddingValues(vertical = 36.dp, horizontal = 20.dp)) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CategoryIconBadge(
                                iconRes = LucideR.drawable.lucide_ic_ticket,
                                accentColor = Color(0xFFF59E0BL),
                                size = 50.dp,
                                iconSize = 24.dp,
                                cornerRadius = 16.dp
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = if (selectedTab == 0) "暂无待核销的团购券" else "暂无已归档团购券",
                                color = MiuixTheme.colorScheme.onSurface,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (selectedTab == 0) {
                                    "点击右上角「+ 囤券」登记单次团购券或多次次卡，到店一键核销"
                                } else {
                                    "核销完、退券或过期作废的卡券会整理在这里"
                                },
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            } else {
                items(displayed, key = { it.id }) { voucher ->
                    VoucherCard(
                        voucher = voucher,
                        currencySymbol = state.currencySymbol,
                        masked = masked,
                        onRedeem = { redeemingVoucher = voucher },
                        onRefund = { refundingVoucher = voucher },
                        onExpire = { expiringVoucher = voucher },
                        onDelete = { deletingVoucher = voucher }
                    )
                }
            }
        }
    }

    CreateVoucherDialog(
        show = showCreateDialog,
        cashAccounts = state.cashAccounts,
        categories = state.expenseCategories,
        currencySymbol = state.currencySymbol,
        onDismiss = { showCreateDialog = false },
        onConfirm = { title, cents, count, sourceId, deductSource, catId, purchasedAt, expiresAt, note ->
            viewModel.createVoucher(
                title = title,
                totalPaidCents = cents,
                totalCount = count,
                sourceAccountId = sourceId,
                deductSourceAccount = deductSource,
                categoryId = catId,
                purchasedAt = purchasedAt,
                expiresAt = expiresAt,
                note = note,
                onSuccess = { showCreateDialog = false }
            )
        }
    )

    redeemingVoucher?.let { target ->
        RedeemVoucherDialog(
            voucher = target,
            categories = state.expenseCategories,
            currencySymbol = state.currencySymbol,
            onDismiss = { redeemingVoucher = null },
            onConfirm = { amountCents, catId, occurredAt, note ->
                viewModel.redeemVoucher(
                    voucher = target,
                    amountCents = amountCents,
                    categoryId = catId,
                    occurredAt = occurredAt,
                    note = note,
                    onSuccess = { redeemingVoucher = null }
                )
            }
        )
    }

    refundingVoucher?.let { target ->
        RefundVoucherDialog(
            voucher = target,
            cashAccounts = state.cashAccounts,
            currencySymbol = state.currencySymbol,
            onDismiss = { refundingVoucher = null },
            onConfirm = { refundCents, targetAccId, occurredAt, note ->
                viewModel.refundVoucher(
                    voucher = target,
                    refundAmountCents = refundCents,
                    targetAccountId = targetAccId,
                    occurredAt = occurredAt,
                    note = note,
                    onSuccess = { refundingVoucher = null }
                )
            }
        )
    }

    expiringVoucher?.let { target ->
        ExpireVoucherDialog(
            voucher = target,
            currencySymbol = state.currencySymbol,
            onDismiss = { expiringVoucher = null },
            onConfirm = { occurredAt, note ->
                viewModel.expireVoucher(
                    voucher = target,
                    occurredAt = occurredAt,
                    note = note,
                    onSuccess = { expiringVoucher = null }
                )
            }
        )
    }

    deletingVoucher?.let { target ->
        val isUnusedActive = target.status == VoucherStatus.ACTIVE && target.usedCount == 0
        OverlayDialog(
            show = true,
            title = if (isUnusedActive) "撤回此团购券？" else "删除归档记录？",
            onDismissRequest = { deletingVoucher = null }
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = if (isUnusedActive) {
                        "将删除「${target.title}」并自动撤销其购券转账，还原原支付账户与团购卡券余额。"
                    } else {
                        "仅清理「${target.title}」的归档卡券条目，不会改动已入账的历史核销或退券流水。"
                    },
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TextButton(
                        text = "取消",
                        onClick = { deletingVoucher = null },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 46.dp)
                    )
                    TextButton(
                        text = if (isUnusedActive) "确认撤回" else "确认删除",
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                        onClick = {
                            viewModel.deleteVoucher(target)
                            deletingVoucher = null
                        },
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
private fun VoucherCard(
    voucher: VoucherModel,
    currencySymbol: String,
    masked: Boolean,
    onRedeem: () -> Unit,
    onRefund: () -> Unit,
    onExpire: () -> Unit,
    onDelete: () -> Unit
) {
    val dreamColors = LocalDreamColors.current
    val today = remember { LocalDate.now() }
    val zone = remember { ZoneId.systemDefault() }
    val expiryBadge = remember(voucher.expiresAt, voucher.status, today) {
        if (voucher.status != VoucherStatus.ACTIVE || voucher.expiresAt == null) return@remember null
        val expDate = Instant.ofEpochMilli(voucher.expiresAt).atZone(zone).toLocalDate()
        val daysLeft = ChronoUnit.DAYS.between(today, expDate)
        when {
            daysLeft < 0 -> ("已过期 ${-daysLeft} 天" to true)
            daysLeft == 0L -> ("今天到期" to true)
            daysLeft <= 3L -> ("剩 $daysLeft 天到期" to true)
            else -> ("到期 ${formatVoucherDate(expDate, today.year)}" to false)
        }
    }

    DreamSectionCard(insideMargin = PaddingValues(14.dp)) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CategoryIconBadge(
                    iconRes = CategoryIconRegistry.resolve(voucher.categoryIconKey),
                    accentColor = Color(voucher.categoryColorArgb),
                    size = 42.dp,
                    iconSize = 19.dp,
                    cornerRadius = 13.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = voucher.title,
                            color = MiuixTheme.colorScheme.onSurface,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (voucher.status != VoucherStatus.ACTIVE) {
                            Box(
                                modifier = Modifier
                                    .clip(Capsule())
                                    .background(MiuixTheme.colorScheme.surface)
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = voucher.status.label,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    val subParts = buildList {
                        add(voucher.categoryName)
                        if (voucher.totalCount > 1) {
                            add("剩 ${voucher.remainingCount}/${voucher.totalCount} 次")
                        }
                        voucher.sourceAccountName?.let { add("购自 $it") }
                    }
                    Text(
                        text = subParts.joinToString(" · "),
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    val primaryCents = if (voucher.status == VoucherStatus.ACTIVE) {
                        voucher.remainingCents
                    } else {
                        voucher.totalPaidCents
                    }
                    Text(
                        text = PrivacyMoneyFormatter.formatCents(primaryCents, currencySymbol, masked = masked),
                        color = if (voucher.status == VoucherStatus.ACTIVE) {
                            MiuixTheme.colorScheme.onSurface
                        } else {
                            MiuixTheme.colorScheme.onSurfaceVariantSummary
                        },
                        style = TextStyle(
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        )
                    )
                    if (voucher.status == VoucherStatus.ACTIVE && voucher.remainingCents != voucher.totalPaidCents) {
                        Text(
                            text = "原付 ${PrivacyMoneyFormatter.formatCents(voucher.totalPaidCents, currencySymbol, masked = masked)}",
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            style = TextStyle(fontSize = 11.sp, fontFeatureSettings = "tnum")
                        )
                    }
                }
            }

            if (expiryBadge != null || voucher.note.isNotBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    expiryBadge?.let { (label, urgent) ->
                        Box(
                            modifier = Modifier
                                .clip(Capsule())
                                .background(
                                    if (urgent) dreamColors.expense.copy(alpha = 0.12f)
                                    else MiuixTheme.colorScheme.surface
                                )
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = label,
                                color = if (urgent) dreamColors.expense else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                fontSize = 11.sp,
                                fontWeight = if (urgent) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                    if (voucher.note.isNotBlank()) {
                        Text(
                            text = voucher.note,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            if (voucher.status == VoucherStatus.ACTIVE) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(Capsule())
                            .background(MiuixTheme.colorScheme.primary)
                            .clickable(onClick = onRedeem)
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (voucher.totalCount > 1) "核销 1 次" else "立即核销",
                            color = MiuixTheme.colorScheme.onPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(Capsule())
                            .background(MiuixTheme.colorScheme.surface)
                            .clickable(onClick = onRefund)
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "退券回款",
                            color = MiuixTheme.colorScheme.onSurface,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(Capsule())
                            .background(MiuixTheme.colorScheme.surface)
                            .clickable(onClick = onExpire)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "作废",
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    if (voucher.usedCount == 0) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(Capsule())
                                .background(dreamColors.expense.copy(alpha = 0.10f))
                                .clickable(onClick = onDelete),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(LucideR.drawable.lucide_ic_trash_2),
                                contentDescription = "撤回删除",
                                tint = dreamColors.expense,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            } else {
                val purchasedDate = Instant.ofEpochMilli(voucher.purchasedAt).atZone(zone).toLocalDate()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "购于 ${formatVoucherDate(purchasedDate, today.year)}",
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        fontSize = 11.sp
                    )
                    Row(
                        modifier = Modifier
                            .clip(Capsule())
                            .clickable(onClick = onDelete)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            painter = painterResource(LucideR.drawable.lucide_ic_trash_2),
                            contentDescription = "删除归档",
                            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "清理记录",
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateVoucherDialog(
    show: Boolean,
    cashAccounts: List<AccountModel>,
    categories: List<CategoryModel>,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onConfirm: (
        title: String,
        totalPaidCents: Long,
        totalCount: Int,
        sourceAccountId: Long?,
        deductSourceAccount: Boolean,
        categoryId: Long?,
        purchasedAt: Long,
        expiresAt: Long?,
        note: String
    ) -> Unit
) {
    val titleState = rememberTextFieldState()
    val amountState = rememberTextFieldState()
    val noteState = rememberTextFieldState()
    var totalCount by remember(show) { mutableIntStateOf(1) }
    var selectedAccountId by remember(show, cashAccounts) { mutableStateOf(cashAccounts.firstOrNull()?.id) }
    var selectedCategoryId by remember(show, categories) { mutableStateOf(categories.firstOrNull()?.id) }
    var deductSource by remember(show) { mutableStateOf(true) }
    var purchasedDate by remember(show) { mutableStateOf(LocalDate.now()) }
    var expiresDate by remember(show) { mutableStateOf<LocalDate?>(null) }
    var showPurchaseCalendar by remember { mutableStateOf(false) }
    var showExpiryCalendar by remember { mutableStateOf(false) }

    LaunchedEffect(show) {
        if (show) {
            titleState.clearText()
            amountState.clearText()
            noteState.clearText()
        }
    }

    val parsedCents = AmountExpressionEvaluator.evaluateToCents(amountState.text.toString())
    val canSave = titleState.text.toString().trim().isNotEmpty() &&
        parsedCents != null && parsedCents > 0L &&
        (!deductSource || selectedAccountId != null)
    val today = remember { LocalDate.now() }

    OverlayDialog(
        show = show,
        title = "囤入团购券",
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
                TextField(
                    state = titleState,
                    label = "券名（如：咖啡3次卡、火锅代金券）",
                    useLabelAsPlaceholder = true,
                    inputTransformation = InputTransformation.maxLengthTrim(40),
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth()
                )
                TextField(
                    state = amountState,
                    label = "实付总金额（$currencySymbol，按实际付款填）",
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "可用次数（单次券或多次次卡）",
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    fontSize = 12.sp
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf(1, 2, 3, 5, 10)) { cnt ->
                        VoucherSelectChip(
                            label = if (cnt == 1) "单次券" else "${cnt}次卡",
                            selected = totalCount == cnt,
                            onClick = { totalCount = cnt }
                        )
                    }
                }

                Text(
                    text = "预设消费分类（核销时可改）",
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    fontSize = 12.sp
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(categories, key = { it.id }) { cat ->
                        VoucherSelectChip(
                            label = cat.name,
                            selected = selectedCategoryId == cat.id,
                            onClick = { selectedCategoryId = cat.id }
                        )
                    }
                }

                Text(
                    text = "购买支付账户",
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    fontSize = 12.sp
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(cashAccounts, key = { it.id }) { acc ->
                        VoucherSelectChip(
                            label = acc.name,
                            selected = selectedAccountId == acc.id,
                            onClick = { selectedAccountId = acc.id }
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedRectangle(12.dp))
                        .background(MiuixTheme.colorScheme.surface)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            text = "同时从支付账户扣款",
                            color = MiuixTheme.colorScheme.onSurface,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = if (deductSource) {
                                "自动记「支付账户 → 团购卡券」转账，余额精准不计当月支出"
                            } else {
                                "补登手里已有旧券，直接入卡券夹、不重复扣减微信/银行卡"
                            },
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            fontSize = 11.sp,
                            lineHeight = 15.sp
                        )
                    }
                    Switch(
                        checked = deductSource,
                        onCheckedChange = { deductSource = it }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedRectangle(12.dp))
                            .background(MiuixTheme.colorScheme.surface)
                            .clickable { showPurchaseCalendar = true }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Column {
                            Text("购买日期", color = MiuixTheme.colorScheme.onSurfaceVariantSummary, fontSize = 11.sp)
                            Text(
                                text = formatVoucherDate(purchasedDate, today.year),
                                color = MiuixTheme.colorScheme.onSurface,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedRectangle(12.dp))
                            .background(MiuixTheme.colorScheme.surface)
                            .clickable { showExpiryCalendar = true }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Column {
                            Text("到期日（可选）", color = MiuixTheme.colorScheme.onSurfaceVariantSummary, fontSize = 11.sp)
                            Text(
                                text = expiresDate?.let { formatVoucherDate(it, today.year) } ?: "无期限",
                                color = MiuixTheme.colorScheme.onSurface,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        VoucherSelectChip(
                            label = "无期限",
                            selected = expiresDate == null,
                            onClick = { expiresDate = null }
                        )
                    }
                    items(listOf(7L to "7天后", 30L to "30天后", 90L to "90天后")) { (days, label) ->
                        val target = purchasedDate.plusDays(days)
                        VoucherSelectChip(
                            label = label,
                            selected = expiresDate == target,
                            onClick = { expiresDate = target }
                        )
                    }
                }

                TextField(
                    state = noteState,
                    label = "备注（可选，如平台/门店/规则）",
                    useLabelAsPlaceholder = true,
                    inputTransformation = InputTransformation.maxLengthTrim(50),
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TextButton(
                    text = "取消",
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 46.dp)
                )
                TextButton(
                    text = "确认囤券",
                    enabled = canSave,
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        val cents = parsedCents ?: return@TextButton
                        val zone = ZoneId.systemDefault()
                        val purchaseTs = purchasedDate.atTime(LocalTime.now()).atZone(zone).toInstant().toEpochMilli()
                        val expiryTs = expiresDate?.atTime(23, 59)?.atZone(zone)?.toInstant()?.toEpochMilli()
                        onConfirm(
                            titleState.text.toString(),
                            cents,
                            totalCount,
                            selectedAccountId,
                            deductSource,
                            selectedCategoryId,
                            purchaseTs,
                            expiryTs,
                            noteState.text.toString()
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 46.dp)
                )
            }
        }
    }

    DreamCalendarPickerDialog(
        show = showPurchaseCalendar,
        initialDate = purchasedDate,
        onDismiss = { showPurchaseCalendar = false },
        onConfirm = {
            purchasedDate = it
            showPurchaseCalendar = false
        }
    )

    DreamCalendarPickerDialog(
        show = showExpiryCalendar,
        initialDate = expiresDate ?: purchasedDate.plusDays(30),
        onDismiss = { showExpiryCalendar = false },
        onConfirm = {
            expiresDate = it
            showExpiryCalendar = false
        }
    )
}

@Composable
private fun RedeemVoucherDialog(
    voucher: VoucherModel,
    categories: List<CategoryModel>,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onConfirm: (amountCents: Long, categoryId: Long?, occurredAt: Long, note: String) -> Unit
) {
    val amountState = rememberTextFieldState()
    val noteState = rememberTextFieldState()
    var selectedCategoryId by remember(voucher.id) { mutableStateOf(voucher.categoryId ?: categories.firstOrNull()?.id) }
    var selectedDate by remember(voucher.id) { mutableStateOf(LocalDate.now()) }
    var showCalendar by remember { mutableStateOf(false) }

    LaunchedEffect(voucher.id) {
        amountState.setTextAndPlaceCursorAtEnd(MoneyFormatter.formatPlainCents(voucher.nextRedeemCents))
        noteState.clearText()
    }

    val parsedCents = AmountExpressionEvaluator.evaluateToCents(amountState.text.toString())
    val validAmount = parsedCents != null && parsedCents in 1L..voucher.remainingCents
    val today = remember { LocalDate.now() }

    OverlayDialog(
        show = true,
        title = "核销「${voucher.title}」",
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
                Text(
                    text = "将从「${voucher.voucherAccountName}」记一笔正式消费支出（剩余可用 ${MoneyFormatter.formatCents(voucher.remainingCents, currencySymbol)}）。",
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
                TextField(
                    state = amountState,
                    label = "本次核销金额（$currencySymbol）",
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("核销日期", color = MiuixTheme.colorScheme.onSurfaceVariantSummary, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    VoucherSelectChip("今天", selectedDate == today) { selectedDate = today }
                    VoucherSelectChip("昨天", selectedDate == today.minusDays(1)) { selectedDate = today.minusDays(1) }
                    VoucherSelectChip(
                        label = if (selectedDate != today && selectedDate != today.minusDays(1)) {
                            formatVoucherDate(selectedDate, today.year)
                        } else {
                            "选日期"
                        },
                        selected = selectedDate != today && selectedDate != today.minusDays(1),
                        onClick = { showCalendar = true }
                    )
                }
                Text("消费分类", color = MiuixTheme.colorScheme.onSurfaceVariantSummary, fontSize = 12.sp)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(categories, key = { it.id }) { cat ->
                        VoucherSelectChip(
                            label = cat.name,
                            selected = selectedCategoryId == cat.id,
                            onClick = { selectedCategoryId = cat.id }
                        )
                    }
                }
                TextField(
                    state = noteState,
                    label = "补充备注（可选）",
                    useLabelAsPlaceholder = true,
                    inputTransformation = InputTransformation.maxLengthTrim(40),
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TextButton(
                    text = "取消",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).heightIn(min = 46.dp)
                )
                TextButton(
                    text = "确认核销",
                    enabled = validAmount,
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        val cents = parsedCents ?: return@TextButton
                        val ts = selectedDate.atTime(LocalTime.now()).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                        onConfirm(cents, selectedCategoryId, ts, noteState.text.toString())
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 46.dp)
                )
            }
        }
    }

    DreamCalendarPickerDialog(
        show = showCalendar,
        initialDate = selectedDate,
        onDismiss = { showCalendar = false },
        onConfirm = {
            selectedDate = it
            showCalendar = false
        }
    )
}

@Composable
private fun RefundVoucherDialog(
    voucher: VoucherModel,
    cashAccounts: List<AccountModel>,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onConfirm: (refundAmountCents: Long, targetAccountId: Long, occurredAt: Long, note: String) -> Unit
) {
    val dreamColors = LocalDreamColors.current
    val amountState = rememberTextFieldState()
    val noteState = rememberTextFieldState()
    var targetAccountId by remember(voucher.id, cashAccounts) {
        mutableStateOf(
            cashAccounts.firstOrNull { it.id == voucher.sourceAccountId }?.id
                ?: cashAccounts.firstOrNull()?.id
        )
    }

    LaunchedEffect(voucher.id) {
        amountState.setTextAndPlaceCursorAtEnd(MoneyFormatter.formatPlainCents(voucher.remainingCents))
        noteState.clearText()
    }

    val parsedCents = AmountExpressionEvaluator.evaluateToCents(amountState.text.toString())
    val validAmount = parsedCents != null && parsedCents in 0L..voucher.remainingCents
    val feeCents = if (parsedCents != null && parsedCents in 0L..voucher.remainingCents) {
        voucher.remainingCents - parsedCents
    } else {
        0L
    }

    OverlayDialog(
        show = true,
        title = "退券回款「${voucher.title}」",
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
                Text(
                    text = "将记一笔「${voucher.voucherAccountName} → 退回账户」的反向转账，原路还原余额且不污染收支统计。",
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
                TextField(
                    state = amountState,
                    label = "实际退款到账金额（$currencySymbol）",
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth()
                )
                if (feeCents > 0L) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedRectangle(12.dp))
                            .background(dreamColors.expense.copy(alpha = 0.10f))
                            .border(0.6.dp, dreamColors.expense.copy(alpha = 0.25f), RoundedRectangle(12.dp))
                            .padding(10.dp)
                    ) {
                        Text(
                            text = "差额 ${MoneyFormatter.formatCents(feeCents, currencySymbol)} 将自动记为「退券手续费」支出，保证卡券账户归零平账。",
                            color = dreamColors.expense,
                            fontSize = 12.sp
                        )
                    }
                }
                Text("退款到账账户", color = MiuixTheme.colorScheme.onSurfaceVariantSummary, fontSize = 12.sp)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(cashAccounts, key = { it.id }) { acc ->
                        VoucherSelectChip(
                            label = acc.name,
                            selected = targetAccountId == acc.id,
                            onClick = { targetAccountId = acc.id }
                        )
                    }
                }
                TextField(
                    state = noteState,
                    label = "备注（可选）",
                    useLabelAsPlaceholder = true,
                    inputTransformation = InputTransformation.maxLengthTrim(40),
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TextButton(
                    text = "取消",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).heightIn(min = 46.dp)
                )
                TextButton(
                    text = "确认退券",
                    enabled = validAmount && (parsedCents == 0L || targetAccountId != null),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        val cents = parsedCents ?: return@TextButton
                        val accId = targetAccountId ?: voucher.voucherAccountId
                        onConfirm(cents, accId, System.currentTimeMillis(), noteState.text.toString())
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 46.dp)
                )
            }
        }
    }
}

@Composable
private fun ExpireVoucherDialog(
    voucher: VoucherModel,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onConfirm: (occurredAt: Long, note: String) -> Unit
) {
    val noteState = rememberTextFieldState()
    LaunchedEffect(voucher.id) { noteState.clearText() }

    OverlayDialog(
        show = true,
        title = "标记过期作废？",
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
                Text(
                    text = "适用于不可退且已失效的团购券：将把剩余 ${MoneyFormatter.formatCents(voucher.remainingCents, currencySymbol)} 从「${voucher.voucherAccountName}」记为一笔作废支出并归零平账。",
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
                TextField(
                    state = noteState,
                    label = "备注（可选）",
                    useLabelAsPlaceholder = true,
                    inputTransformation = InputTransformation.maxLengthTrim(40),
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TextButton(
                    text = "取消",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).heightIn(min = 46.dp)
                )
                TextButton(
                    text = "确认作废",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = { onConfirm(System.currentTimeMillis(), noteState.text.toString()) },
                    modifier = Modifier.weight(1f).heightIn(min = 46.dp)
                )
            }
        }
    }
}

@Composable
private fun VoucherSelectChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(Capsule())
            .background(
                if (selected) MiuixTheme.colorScheme.primary
                else MiuixTheme.colorScheme.surface
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) MiuixTheme.colorScheme.onPrimary else MiuixTheme.colorScheme.onSurfaceVariantSummary,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
        )
    }
}

private fun formatVoucherDate(date: LocalDate, referenceYear: Int): String =
    date.format(if (date.year != referenceYear) voucherFullDateFmt else voucherShortDateFmt)
