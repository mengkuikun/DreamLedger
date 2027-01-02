package com.dreamledger.app.ui.screens.assets

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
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
import com.dreamledger.app.ui.components.onboarding.LocalOnboardingRegistry
import com.dreamledger.app.ui.components.onboarding.OnboardingTarget
import com.dreamledger.app.ui.components.onboarding.onboardingTarget
import com.dreamledger.app.ui.theme.CategoryIconRegistry
import com.dreamledger.app.ui.theme.LocalDreamColors
import com.dreamledger.app.ui.util.LocalPrivacyMaskEnabled
import com.dreamledger.app.ui.util.dreamScrollEndHaptic
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.OkHsvColorPicker
import top.yukonga.miuix.kmp.basic.SliderDefaults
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
    onQuickExpenseFromAccount: (Long) -> Unit = {},
    onEditTransaction: (Long) -> Unit = {},
    onOpenVouchers: () -> Unit = {},
    forceWalletPreviewForOnboarding: Boolean = false,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val dreamColors = LocalDreamColors.current
    val onboardingRegistry = LocalOnboardingRegistry.current
    var editingAccount by remember { mutableStateOf<AccountModel?>(null) }
    var showAccountDialog by remember { mutableStateOf(false) }
    var selectedFilterType by remember { mutableStateOf<AccountType?>(null) }

    LaunchedEffect(state.feedbackMessage) {
        if (state.feedbackMessage != null) {
            delay(2600L)
            viewModel.consumeFeedback()
        }
    }

    val allAccounts = remember(state.overview.groups) {
        state.overview.groups.flatMap { it.accounts }
    }
    val filteredAccounts = remember(allAccounts, selectedFilterType) {
        if (selectedFilterType == null) allAccounts
        else allAccounts.filter { it.type == selectedFilterType }
    }

    val masked = LocalPrivacyMaskEnabled.current || state.privacyMaskEnabled
    val maskedMoney = "${state.currencySymbol}••••"

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.surface)
            .statusBarsPadding()
    ) {
        // Crisp top bar with Wallet/List switch, Vouchers, Quick Transfer, and Add Account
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

            Row(
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(Capsule())
                        .background(MiuixTheme.colorScheme.surfaceContainer)
                        .clickable(onClick = viewModel::toggleWalletView),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(
                            if (state.walletViewEnabled) LucideR.drawable.lucide_ic_list
                            else LucideR.drawable.lucide_ic_wallet_cards
                        ),
                        contentDescription = if (state.walletViewEnabled) "切换分组列表" else "切换卡包视图",
                        tint = MiuixTheme.colorScheme.onSurface,
                        modifier = Modifier.size(17.dp)
                    )
                }

                Row(
                    modifier = Modifier
                        .clip(Capsule())
                        .background(MiuixTheme.colorScheme.surfaceContainer)
                        .clickable(onClick = onOpenVouchers)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        painter = painterResource(LucideR.drawable.lucide_ic_ticket),
                        contentDescription = "团购卡券",
                        tint = if (state.voucherSummary.expiringSoonCount > 0) {
                            dreamColors.expense
                        } else {
                            Color(0xFFF59E0BL)
                        },
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = if (state.voucherSummary.activeCount > 0) {
                            "卡券 ${state.voucherSummary.activeCount}"
                        } else {
                            "卡券"
                        },
                        color = MiuixTheme.colorScheme.onSurface,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Row(
                    modifier = Modifier
                        .clip(Capsule())
                        .background(MiuixTheme.colorScheme.surfaceContainer)
                        .clickable { onQuickTransfer(null) }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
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
                        fontSize = 12.sp,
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

        val showWalletDeck = state.walletViewEnabled || forceWalletPreviewForOnboarding
        if (showWalletDeck) {
            // Fixed non-scrolling stage so vertical card-deck gestures NEVER fight a LazyColumn!
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = bottomContentPadding),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CompactNetWorthStrip(
                    netWorthText = if (masked) maskedMoney else MoneyFormatter.formatCents(
                        state.overview.netWorthCents,
                        state.currencySymbol
                    ),
                    totalAssetsText = if (masked) maskedMoney else MoneyFormatter.formatCompactCents(
                        state.overview.totalAssetsCents,
                        state.currencySymbol
                    ),
                    totalLiabilitiesText = if (masked) maskedMoney else MoneyFormatter.formatCompactCents(
                        state.overview.totalLiabilitiesCents,
                        state.currencySymbol
                    ),
                    accountCount = state.overview.accountCount,
                    privacyMaskEnabled = masked,
                    onTogglePrivacy = viewModel::togglePrivacyMask
                )

                // Category filter capsules for effortless navigation even with 10+ cards
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item(key = "filter_all") {
                        WalletFilterChip(
                            label = "全部 (${allAccounts.size})",
                            selected = selectedFilterType == null,
                            onClick = {
                                selectedFilterType = null
                                viewModel.setExpandedAccount(null)
                            }
                        )
                    }
                    items(AccountType.entries, key = { it.name }) { type ->
                        val count = allAccounts.count { it.type == type }
                        if (count > 0) {
                            WalletFilterChip(
                                label = "${type.label} ($count)",
                                selected = selectedFilterType == type,
                                onClick = {
                                    selectedFilterType = type
                                    viewModel.setExpandedAccount(null)
                                }
                            )
                        }
                    }
                }

                WalletCardDeck(
                    accounts = filteredAccounts,
                    totalPositiveAssetsCents = state.overview.totalAssetsCents,
                    currencySymbol = state.currencySymbol,
                    privacyMaskEnabled = masked,
                    activeAccountId = state.expandedAccountId,
                    recentTransactions = state.recentTransactions,
                    deckOrientation = state.walletDeckOrientation,
                    onToggleDeckOrientation = viewModel::toggleWalletDeckOrientation,
                    onActiveAccountChange = viewModel::setExpandedAccount,
                    onEditAccount = { acc ->
                        editingAccount = acc
                        showAccountDialog = true
                    },
                    onQuickTransfer = { accId -> onQuickTransfer(accId) },
                    onQuickExpense = onQuickExpenseFromAccount,
                    onEditTransaction = onEditTransaction,
                    onCreateAccount = {
                        editingAccount = null
                        showAccountDialog = true
                    },
                    deckStageModifier = Modifier.onboardingTarget(
                        OnboardingTarget.ASSETS_WALLET_DECK,
                        onboardingRegistry
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .zIndex(2f)
                )
            }
        } else {
            // Classic grouped list mode (also upgraded with KernelSU tonal Hero + Privacy toggle)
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
                        primaryValue = if (masked) maskedMoney else MoneyFormatter.formatCents(
                            cents = overview.netWorthCents,
                            currencySymbol = state.currencySymbol
                        ),
                        statusLabel = "共管理 ${overview.accountCount} 个账户",
                        iconRes = LucideR.drawable.lucide_ic_wallet,
                        toneAccent = dreamColors.income,
                        onClick = viewModel::toggleWalletView,
                        modifier = Modifier.onboardingTarget(
                            OnboardingTarget.ASSETS_WALLET_DECK,
                            onboardingRegistry
                        ),
                        trailingAction = {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(Capsule())
                                    .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.55f))
                                    .clickable(onClick = viewModel::togglePrivacyMask),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(
                                        if (masked) LucideR.drawable.lucide_ic_eye_off
                                        else LucideR.drawable.lucide_ic_eye
                                    ),
                                    contentDescription = if (masked) "显示金额" else "隐藏金额",
                                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    )
                }

                item(key = "assets_metrics", contentType = "metrics") {
                    MetricPairCards(
                        leftTitle = "总资产",
                        leftValue = if (masked) maskedMoney else MoneyFormatter.formatCents(
                            cents = state.overview.totalAssetsCents,
                            currencySymbol = state.currencySymbol
                        ),
                        leftAccent = dreamColors.income,
                        leftIconRes = LucideR.drawable.lucide_ic_landmark,
                        rightTitle = "总负债",
                        rightValue = if (masked) maskedMoney else MoneyFormatter.formatCents(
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
                            trailingText = if (masked) "${group.accounts.size} 个账户" else MoneyFormatter.formatCents(
                                group.totalCents,
                                state.currencySymbol
                            )
                        )
                        DreamSectionCard {
                            group.accounts.forEachIndexed { idx, acc ->
                                AccountRow(
                                    account = acc,
                                    currencySymbol = state.currencySymbol,
                                    privacyMaskEnabled = masked,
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
private fun CompactNetWorthStrip(
    netWorthText: String,
    totalAssetsText: String,
    totalLiabilitiesText: String,
    accountCount: Int,
    privacyMaskEnabled: Boolean,
    onTogglePrivacy: () -> Unit
) {
    val dreamColors = LocalDreamColors.current
    val isDark = dreamColors.isDark
    val containerBase = lerp(
        MiuixTheme.colorScheme.surfaceContainer,
        MiuixTheme.colorScheme.primaryContainer,
        if (isDark) 0.42f else 0.56f
    )
    val shape = RoundedRectangle(20.dp)
    val rimBrush = Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = if (isDark) 0.16f else 0.80f),
            MiuixTheme.colorScheme.primary.copy(alpha = 0.10f)
        )
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(containerBase)
            .border(0.8.dp, rimBrush, shape)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "当前净资产 · $accountCount 张账户卡",
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = netWorthText,
                    color = MiuixTheme.colorScheme.onSurface,
                    style = TextStyle(
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.4).sp,
                        fontFeatureSettings = "tnum"
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(Capsule())
                    .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.62f))
                    .clickable(onClick = onTogglePrivacy),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(
                        if (privacyMaskEnabled) LucideR.drawable.lucide_ic_eye_off
                        else LucideR.drawable.lucide_ic_eye
                    ),
                    contentDescription = if (privacyMaskEnabled) "显示金额" else "隐藏金额",
                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(dreamColors.income)
                )
                Text(
                    text = "总资产 $totalAssetsText",
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    style = TextStyle(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        fontFeatureSettings = "tnum"
                    )
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(dreamColors.expense)
                )
                Text(
                    text = "总负债 $totalLiabilitiesText",
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    style = TextStyle(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        fontFeatureSettings = "tnum"
                    )
                )
            }
        }
    }
}

@Composable
private fun WalletFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val bg = if (selected) {
        MiuixTheme.colorScheme.primary
    } else {
        MiuixTheme.colorScheme.surfaceContainer
    }
    val fg = if (selected) {
        MiuixTheme.colorScheme.onPrimary
    } else {
        MiuixTheme.colorScheme.onSurfaceVariantSummary
    }
    Box(
        modifier = Modifier
            .clip(Capsule())
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 7.dp)
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
        )
    }
}

@Composable
private fun AccountRow(
    account: AccountModel,
    currencySymbol: String,
    privacyMaskEnabled: Boolean,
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
            text = if (privacyMaskEnabled) "${currencySymbol}••••" else MoneyFormatter.formatCents(
                account.balanceCents,
                currencySymbol
            ),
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
    val nameState = rememberTextFieldState()
    val balanceState = rememberTextFieldState()
    val balanceInputTransformation = remember {
        InputTransformation {
            val raw = asCharSequence().toString()
            val filtered = raw.filter { ch -> ch.isDigit() || ch == '.' || ch == '-' }.take(14)
            if (filtered != raw) {
                replace(0, length, filtered)
            }
        }
    }
    var selectedType by remember(show, existing) { mutableStateOf(existing?.type ?: AccountType.EWALLET) }
    var selectedIcon by remember(show, existing) { mutableStateOf(existing?.iconKey ?: "wallet") }
    var selectedColor by remember(show, existing) { mutableLongStateOf(existing?.accentColorArgb ?: 0xFF0D84FFL) }
    var includeInNetWorth by remember(show, existing) { mutableStateOf(existing?.includeInNetWorth ?: true) }
    var showCustomColorPicker by remember(show, existing) { mutableStateOf(false) }
    var errorMsg by remember(show, existing) { mutableStateOf<String?>(null) }

    LaunchedEffect(show, existing?.id, existing?.name, existing?.balanceCents) {
        if (show) {
            val initialName = existing?.name.orEmpty()
            if (nameState.text.toString() != initialName) {
                nameState.setTextAndPlaceCursorAtEnd(initialName)
            }
            val initialBalance = existing?.let {
                MoneyFormatter.formatPlainCents(it.balanceCents).replace(",", "")
            } ?: "0.00"
            if (balanceState.text.toString() != initialBalance) {
                balanceState.setTextAndPlaceCursorAtEnd(initialBalance)
            }
        }
    }

    LaunchedEffect(nameState, balanceState) {
        snapshotFlow { nameState.text.toString() to balanceState.text.toString() }
            .distinctUntilChanged()
            .collect { errorMsg = null }
    }

    OverlayDialog(
        show = show,
        title = if (existing == null) "新建账户卡" else "编辑账户卡",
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
                // Live mini card-face preview
                val previewStart = lerp(Color(selectedColor), Color(0xFF0E1726), 0.34f)
                val previewEnd = lerp(Color(selectedColor), Color(0xFF0A0F1A), 0.62f)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedRectangle(14.dp))
                        .background(Brush.linearGradient(listOf(previewStart, previewEnd)))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            painter = painterResource(CategoryIconRegistry.resolve(selectedIcon)),
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = nameState.text.toString().ifBlank { "卡面实时预览" },
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = selectedType.label,
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 11.sp
                    )
                }

                TextField(
                    state = nameState,
                    label = "账户名称（如 微信钱包、招行卡）",
                    useLabelAsPlaceholder = true,
                    inputTransformation = InputTransformation.maxLengthTrim(18),
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth()
                )

                TextField(
                    state = balanceState,
                    label = "当前余额（负债可填负数，如 -500）",
                    useLabelAsPlaceholder = true,
                    inputTransformation = balanceInputTransformation,
                    lineLimits = TextFieldLineLimits.SingleLine,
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
                    text = "图标与卡面色",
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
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
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (showCustomColorPicker) "收起调色" else "自由调色",
                        color = LocalDreamColors.current.accentBlue,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { showCustomColorPicker = !showCustomColorPicker }
                    )
                }

                AnimatedVisibility(visible = showCustomColorPicker) {
                    OkHsvColorPicker(
                        color = Color(selectedColor),
                        onColorChanged = { picked ->
                            selectedColor = picked.copy(alpha = 1f).toArgb().toLong() and 0xFFFFFFFFL
                        },
                        showPreview = false,
                        hapticEffect = SliderDefaults.SliderHapticEffect.Step,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    )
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
                        val trimmed = nameState.text.toString().trim()
                        if (trimmed.isEmpty()) {
                            errorMsg = "请填写账户名称"
                            return@TextButton
                        }
                        val parsedCents = parseSignedCents(balanceState.text.toString())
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
