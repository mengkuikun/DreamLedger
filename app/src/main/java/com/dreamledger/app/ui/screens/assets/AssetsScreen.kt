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
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.lucide.R as LucideR
import com.dreamledger.app.domain.model.AccountModel
import com.dreamledger.app.domain.model.AccountType
import com.dreamledger.app.domain.util.AmountExpressionEvaluator
import com.dreamledger.app.domain.util.MoneyFormatter
import com.dreamledger.app.ui.components.kernelsu.CategoryIconBadge
import com.dreamledger.app.ui.components.kernelsu.DreamSectionCard
import com.dreamledger.app.ui.components.kernelsu.DreamSectionHeader
import com.dreamledger.app.ui.components.kernelsu.HeroStatusCard
import com.dreamledger.app.ui.components.kernelsu.MetricPairCards
import com.dreamledger.app.ui.theme.CategoryIconRegistry
import com.dreamledger.app.ui.theme.LocalDreamColors
import com.dreamledger.app.ui.util.dreamScrollEndHaptic
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun AssetsScreen(
    viewModel: AssetsViewModel,
    bottomContentPadding: Dp,
    onQuickTransfer: (Long?) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val dreamColors = LocalDreamColors.current
    var editingAccount by remember { mutableStateOf<AccountModel?>(null) }
    var showAccountDialog by remember { mutableStateOf(false) }

    LaunchedEffect(state.feedbackMessage) {
        if (state.feedbackMessage != null) {
            delay(2600L)
            viewModel.consumeFeedback()
        }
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
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "资产",
                color = MiuixTheme.colorScheme.onSurface,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .clip(Capsule())
                        .background(MiuixTheme.colorScheme.surfaceContainer)
                        .clickable { onQuickTransfer(null) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        painter = painterResource(LucideR.drawable.lucide_ic_arrow_left_right),
                        contentDescription = "转账",
                        tint = dreamColors.transfer,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "转账",
                        color = MiuixTheme.colorScheme.onSurface,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(Capsule())
                        .background(MiuixTheme.colorScheme.surfaceContainer)
                        .clickable {
                            editingAccount = null
                            showAccountDialog = true
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(LucideR.drawable.lucide_ic_plus),
                        contentDescription = "新建账户",
                        tint = MiuixTheme.colorScheme.onSurface,
                        modifier = Modifier.size(18.dp)
                    )
                }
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
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 4.dp,
                bottom = bottomContentPadding
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "assets_hero", contentType = "hero") {
                val overview = state.overview
                HeroStatusCard(
                    title = "当前净资产",
                    primaryValue = MoneyFormatter.formatCents(
                        cents = overview.netWorthCents,
                        currencySymbol = state.currencySymbol
                    ),
                    statusLabel = "共管理 ${overview.accountCount} 个账户",
                    iconRes = LucideR.drawable.lucide_ic_wallet,
                    accentStart = if (dreamColors.isDark) Color(0xFF134E4A) else Color(0xFF0E9F6E),
                    accentEnd = if (dreamColors.isDark) Color(0xFF1E293B) else Color(0xFF0D84FF)
                )
            }

            item(key = "assets_metrics", contentType = "metrics") {
                MetricPairCards(
                    leftTitle = "总资产",
                    leftValue = MoneyFormatter.formatCents(
                        cents = state.overview.totalAssetsCents,
                        currencySymbol = state.currencySymbol
                    ),
                    leftAccent = dreamColors.income,
                    leftIconRes = LucideR.drawable.lucide_ic_landmark,
                    rightTitle = "总负债",
                    rightValue = MoneyFormatter.formatCents(
                        cents = state.overview.totalLiabilitiesCents,
                        currencySymbol = state.currencySymbol
                    ),
                    rightAccent = dreamColors.expense,
                    rightIconRes = LucideR.drawable.lucide_ic_credit_card
                )
            }

            items(
                items = state.overview.groups,
                key = { it.type.name },
                contentType = { "account_group" }
            ) { group ->
                Column(modifier = Modifier.fillMaxWidth()) {
                    DreamSectionHeader(
                        title = group.type.label,
                        trailingText = MoneyFormatter.formatCents(group.totalCents, state.currencySymbol)
                    )
                    DreamSectionCard {
                        group.accounts.forEachIndexed { idx, acc ->
                            AccountRow(
                                account = acc,
                                currencySymbol = state.currencySymbol,
                                onClick = {
                                    editingAccount = acc
                                    showAccountDialog = true
                                }
                            )
                            if (idx < group.accounts.lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(start = 68.dp, end = 16.dp),
                                    thickness = 0.6.dp,
                                    color = MiuixTheme.colorScheme.dividerLine
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    AccountEditorDialog(
        show = showAccountDialog,
        existing = editingAccount,
        onDismiss = { showAccountDialog = false },
        onSave = { name, type, balanceCents, iconKey, colorArgb, includeInNetWorth ->
            viewModel.saveAccount(
                existingId = editingAccount?.id,
                name = name,
                type = type,
                balanceCents = balanceCents,
                iconKey = iconKey,
                accentColorArgb = colorArgb,
                includeInNetWorth = includeInNetWorth
            )
            showAccountDialog = false
        },
        onDelete = { acc ->
            viewModel.deleteAccount(acc.id, acc.name)
            showAccountDialog = false
        }
    )
}

@Composable
private fun AccountRow(
    account: AccountModel,
    currencySymbol: String,
    onClick: () -> Unit
) {
    val dreamColors = LocalDreamColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CategoryIconBadge(
            iconRes = CategoryIconRegistry.resolve(account.iconKey),
            accentColor = Color(account.accentColorArgb)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = account.name,
                color = MiuixTheme.colorScheme.onSurface,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = if (account.includeInNetWorth) account.type.label else "${account.type.label} · 不计入净资产",
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                fontSize = 12.sp
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = MoneyFormatter.formatCents(account.balanceCents, currencySymbol),
            color = if (account.balanceCents < 0L) dreamColors.expense else MiuixTheme.colorScheme.onSurface,
            style = TextStyle(
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum"
            )
        )
    }
}

@Composable
private fun AccountEditorDialog(
    show: Boolean,
    existing: AccountModel?,
    onDismiss: () -> Unit,
    onSave: (String, AccountType, Long, String, Long, Boolean) -> Unit,
    onDelete: (AccountModel) -> Unit
) {
    var name by remember(show, existing) { mutableStateOf(existing?.name.orEmpty()) }
    var balanceText by remember(show, existing) {
        mutableStateOf(
            existing?.let {
                MoneyFormatter.formatPlainCents(it.balanceCents).replace(",", "")
            } ?: "0.00"
        )
    }
    var selectedType by remember(show, existing) { mutableStateOf(existing?.type ?: AccountType.EWALLET) }
    var selectedIcon by remember(show, existing) { mutableStateOf(existing?.iconKey ?: "wallet") }
    var selectedColor by remember(show, existing) { mutableLongStateOf(existing?.accentColorArgb ?: 0xFF0D84FFL) }
    var includeInNetWorth by remember(show, existing) { mutableStateOf(existing?.includeInNetWorth ?: true) }
    var errorMsg by remember(show, existing) { mutableStateOf<String?>(null) }

    OverlayDialog(
        show = show,
        title = if (existing == null) "新建账户" else "编辑账户",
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
                TextField(
                    value = name,
                    onValueChange = {
                        name = it.take(18)
                        errorMsg = null
                    },
                    label = "账户名称（如 微信钱包、招行卡）",
                    useLabelAsPlaceholder = true,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                TextField(
                    value = balanceText,
                    onValueChange = {
                        balanceText = it.filter { ch -> ch.isDigit() || ch == '.' || ch == '-' }.take(14)
                        errorMsg = null
                    },
                    label = "当前余额（负债可填负数，如 -500）",
                    useLabelAsPlaceholder = true,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (existing != null) {
                    Text(
                        text = "可直接填写当前真实余额进行对账校准，不会影响历史收支统计。",
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        fontSize = 11.sp
                    )
                }

                Text(
                    text = "账户类型",
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    fontSize = 12.sp
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(AccountType.entries) { type ->
                        val active = type == selectedType
                        Box(
                            modifier = Modifier
                                .clip(Capsule())
                                .background(
                                    if (active) Color(selectedColor).copy(alpha = 0.18f)
                                    else MiuixTheme.colorScheme.surface
                                )
                                .clickable { selectedType = type }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = type.label,
                                color = if (active) Color(selectedColor) else MiuixTheme.colorScheme.onSurface,
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }

                Text(
                    text = "图标与色标",
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    fontSize = 12.sp
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(CategoryIconRegistry.selectableAccountIcons) { (key, _) ->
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

                SwitchPreference(
                    checked = includeInNetWorth,
                    onCheckedChange = { includeInNetWorth = it },
                    title = "计入净资产",
                    insideMargin = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
                )

                errorMsg?.let {
                    Text(
                        text = it,
                        color = LocalDreamColors.current.expense,
                        fontSize = 12.sp
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 46.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (existing != null) {
                    TextButton(
                        text = "删除",
                        onClick = { onDelete(existing) },
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    TextButton(
                        text = "取消",
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    )
                }
                TextButton(
                    text = "保存",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        val trimmed = name.trim()
                        if (trimmed.isEmpty()) {
                            errorMsg = "请填写账户名称"
                            return@TextButton
                        }
                        val parsedCents = parseSignedCents(balanceText)
                        if (parsedCents == null) {
                            errorMsg = "余额格式无效"
                            return@TextButton
                        }
                        onSave(trimmed, selectedType, parsedCents, selectedIcon, selectedColor, includeInNetWorth)
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

private fun parseSignedCents(input: String): Long? {
    val clean = input.trim()
    if (clean.isEmpty()) return 0L
    val negative = clean.startsWith("-")
    val body = if (negative) clean.drop(1) else clean
    val positiveCents = AmountExpressionEvaluator.evaluateToCents(body) ?: return null
    return if (negative) -positiveCents else positiveCents
}
