package com.dreamledger.app.ui.screens.assets

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.composables.icons.lucide.R as LucideR
import com.dreamledger.app.domain.model.AccountModel
import com.dreamledger.app.domain.model.AccountType
import com.dreamledger.app.domain.model.TransactionRecord
import com.dreamledger.app.domain.model.TransactionType
import com.dreamledger.app.domain.util.MoneyFormatter
import com.dreamledger.app.ui.components.kernelsu.CategoryIconBadge
import com.dreamledger.app.ui.components.kernelsu.DreamSectionCard
import com.dreamledger.app.ui.theme.CategoryIconRegistry
import com.dreamledger.app.ui.theme.LocalDreamColors
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.ProgressIndicatorDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.roundToInt

private val walletTxDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm")

/**
 * Interactive Circular-Arc Flip Card Deck for Assets:
 * - Compact stacked cards at top (showing up to 3 subtle peeking rear layers).
 * - Swiping UP/DOWN smoothly flips cards over a sinusoidal top arc with infinite wrap-around and
 *   crisp haptic ticks, all rendered inside `graphicsLayer` at 120/144Hz.
 * - Live always-visible quick actions & recent 3 transactions below react immediately to whichever
 *   account card is currently in front (zero extra tap needed!).
 */
@Composable
fun WalletCardDeck(
    accounts: List<AccountModel>,
    totalPositiveAssetsCents: Long,
    currencySymbol: String,
    privacyMaskEnabled: Boolean,
    activeAccountId: Long?,
    recentTransactions: List<TransactionRecord>,
    onActiveAccountChange: (Long?) -> Unit,
    onEditAccount: (AccountModel) -> Unit,
    onQuickTransfer: (Long) -> Unit,
    onQuickExpense: (Long) -> Unit,
    onEditTransaction: (Long) -> Unit,
    onCreateAccount: () -> Unit,
    deckStageModifier: Modifier = Modifier,
    modifier: Modifier = Modifier
) {
    val dreamColors = LocalDreamColors.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val currentHaptic by rememberUpdatedState(LocalHapticFeedback.current)

    if (accounts.isEmpty()) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            DreamSectionCard(modifier = Modifier.padding(horizontal = 4.dp).then(deckStageModifier)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp, horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CategoryIconBadge(
                        iconRes = LucideR.drawable.lucide_ic_wallet_cards,
                        accentColor = dreamColors.accentBlue,
                        size = 54.dp,
                        iconSize = 24.dp,
                        cornerRadius = 16.dp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "当前分类下还没有账户卡片",
                        color = MiuixTheme.colorScheme.onSurface,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(Capsule())
                            .background(dreamColors.accentBlue.copy(alpha = 0.14f))
                            .clickable(onClick = onCreateAccount)
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "+ 添加一张账户卡",
                            color = dreamColors.accentBlue,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
        return
    }

    // Single continuous position Animatable eliminates stale MutableIntState closures in pointerInput
    // and guarantees pixel-continuous transitions with zero snapTo(0f) 1-frame flashes.
    val deckPosition = remember {
        Animatable(
            (accounts.indexOfFirst { it.id == activeAccountId }.takeIf { it >= 0 } ?: 0).toFloat()
        )
    }
    var activeTargetPosition by remember { mutableStateOf<Int?>(null) }

    val accountIds = remember(accounts) { accounts.map { it.id } }
    val currentAccounts by rememberUpdatedState(accounts)
    val currentActiveAccountId by rememberUpdatedState(activeAccountId)

    LaunchedEffect(accountIds) {
        activeTargetPosition = null
        val preferredIndex = currentAccounts.indexOfFirst { it.id == currentActiveAccountId }
            .takeIf { it >= 0 } ?: 0
        deckPosition.snapTo(preferredIndex.toFloat())
    }

    val currentPos = deckPosition.value
    val (baseIndex, phase) = decomposeDeckPosition(currentPos, accounts.size)
    val safeFrontIndex = wrapCardIndex(currentPos.roundToInt(), accounts.size)
    val frontAccount = accounts[safeFrontIndex]

    // Keep AssetsViewModel observing the currently visible front card's recent transactions
    LaunchedEffect(frontAccount.id) {
        if (activeAccountId != frontAccount.id) {
            onActiveAccountChange(frontAccount.id)
        }
    }

    val cardHeightDp = 186f
    val layerStepDp = 22f
    val rearLayers = visibleRearLayers(accounts.size)
    val deckBoxHeightDp = cardHeightDp + rearLayers * layerStepDp + 8f
    val dragPixelsPerFlip = with(density) { 148.dp.toPx() }

    fun animateToPosition(targetInt: Int) {
        activeTargetPosition = targetInt
        scope.launch {
            try {
                deckPosition.animateTo(
                    targetValue = targetInt.toFloat(),
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                )
            } finally {
                if (activeTargetPosition == targetInt) {
                    activeTargetPosition = null
                }
            }
        }
    }

    fun animateFlipBy(stepDirection: Int) {
        if (currentAccounts.size <= 1) return
        val baseTarget = activeTargetPosition ?: deckPosition.value.roundToInt()
        animateToPosition(baseTarget + stepDirection)
    }

    val currentAnimateToPosition by rememberUpdatedState(::animateToPosition)

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Dedicated circular flip-deck stage (owns vertical drag gestures exclusively!)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(deckBoxHeightDp.dp)
                .then(deckStageModifier)
                .pointerInput(dragPixelsPerFlip) {
                    val velocityTracker = VelocityTracker()
                    var dragAnchor = 0f
                    var accumulatedDragPx = 0f
                    var currentDelta = 0f
                    var apexTickEmitted = false
                    detectVerticalDragGestures(
                        onDragStart = {
                            if (currentAccounts.size <= 1) return@detectVerticalDragGestures
                            velocityTracker.resetTracking()
                            apexTickEmitted = false
                            activeTargetPosition = null
                            val currentVal = deckPosition.value
                            dragAnchor = currentVal.roundToInt().toFloat()
                            currentDelta = (currentVal - dragAnchor).coerceIn(-0.99f, 0.99f)
                            accumulatedDragPx = -currentDelta * dragPixelsPerFlip
                            scope.launch { deckPosition.stop() }
                        },
                        onVerticalDrag = { change, dragAmount ->
                            if (currentAccounts.size <= 1) return@detectVerticalDragGestures
                            change.consume()
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            accumulatedDragPx += dragAmount
                            val rawDelta = -accumulatedDragPx / dragPixelsPerFlip
                            currentDelta = dampDeckDragDelta(rawDelta)
                            if (!apexTickEmitted && abs(currentDelta) >= 0.50f) {
                                apexTickEmitted = true
                                currentHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            val nextPos = dragAnchor + currentDelta
                            scope.launch { deckPosition.snapTo(nextPos) }
                        },
                        onDragEnd = {
                            if (currentAccounts.size <= 1) return@detectVerticalDragGestures
                            val velPx = velocityTracker.calculateVelocity().y
                            val velCards = -velPx / dragPixelsPerFlip
                            val commitDir = shouldCommitDeckFlip(currentDelta, velCards)
                            if (commitDir != 0 && !apexTickEmitted) {
                                currentHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            currentAnimateToPosition(dragAnchor.roundToInt() + commitDir)
                        },
                        onDragCancel = {
                            if (currentAccounts.size <= 1) return@detectVerticalDragGestures
                            currentAnimateToPosition(dragAnchor.roundToInt())
                        }
                    )
                }
        ) {
            accounts.forEachIndexed { rawIndex, account ->
                val circularDepth = wrapCardIndex(rawIndex - baseIndex, accounts.size)
                val keepComposed = circularDepth <= rearLayers + 1 || circularDepth == accounts.size - 1
                if (keepComposed) {
                    val pose = computeCircularDeckCardPose(
                        circularDepth = circularDepth,
                        totalCards = accounts.size,
                        phase = phase,
                        layerStepDp = layerStepDp
                    )
                    key(account.id) {
                        PhysicalWalletCard(
                            account = account,
                            totalPositiveAssetsCents = totalPositiveAssetsCents,
                            currencySymbol = currencySymbol,
                            privacyMaskEnabled = privacyMaskEnabled,
                            dimAlpha = pose.dimAlpha,
                            clickEnabled = pose.alpha > 0.25f,
                            onClick = {
                                currentHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (rawIndex == safeFrontIndex) {
                                    onEditAccount(account)
                                } else {
                                    // Tapping any peeking rear card smoothly flips directly to it
                                    val forwardSteps = wrapCardIndex(rawIndex - safeFrontIndex, accounts.size)
                                    val shortestStep = if (forwardSteps <= accounts.size / 2) {
                                        forwardSteps
                                    } else {
                                        forwardSteps - accounts.size
                                    }
                                    if (abs(shortestStep) == 1) {
                                        animateFlipBy(shortestStep)
                                    } else {
                                        activeTargetPosition = null
                                        scope.launch { deckPosition.snapTo(rawIndex.toFloat()) }
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(cardHeightDp.dp)
                                .zIndex(pose.zIndex)
                                .graphicsLayer {
                                    translationY = with(density) { pose.offsetYDp.dp.toPx() }
                                    scaleX = pose.scale
                                    scaleY = pose.scale
                                    rotationX = pose.rotationXDeg
                                    cameraDistance = 14f * density.density
                                    alpha = pose.alpha
                                }
                        )
                    }
                }
            }
        }

        // Compact indicator row showing card index & gesture hint
        if (accounts.size > 1) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "上下滑动循环翻卡 · 点卡面校准余额",
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
                Box(
                    modifier = Modifier
                        .clip(Capsule())
                        .background(MiuixTheme.colorScheme.surfaceContainer)
                        .clickable {
                            currentHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            animateFlipBy(1)
                        }
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "${safeFrontIndex + 1} / ${accounts.size} 下一张",
                        color = dreamColors.accentBlue,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Always-visible live quick actions & recent 3 transactions for the front card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Crossfade(
                targetState = frontAccount,
                animationSpec = tween(180),
                label = "active_card_detail"
            ) { activeAcc ->
                ActiveAccountDetailPanel(
                    account = activeAcc,
                    recentTransactions = if (activeAcc.id == activeAccountId) recentTransactions else emptyList(),
                    currencySymbol = currencySymbol,
                    privacyMaskEnabled = privacyMaskEnabled,
                    onEditAccount = { onEditAccount(activeAcc) },
                    onTransfer = { onQuickTransfer(activeAcc.id) },
                    onQuickExpense = { onQuickExpense(activeAcc.id) },
                    onEditTransaction = onEditTransaction
                )
            }
        }
    }
}

/**
 * Physical metallic-tonal bank/e-wallet card face with G2 squircle corners,
 * specular top edge rim highlight, radial metallic sheen, and large watermark icon.
 */
@Composable
fun PhysicalWalletCard(
    account: AccountModel,
    totalPositiveAssetsCents: Long,
    currencySymbol: String,
    privacyMaskEnabled: Boolean,
    dimAlpha: Float = 0f,
    clickEnabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val baseAccent = Color(account.accentColorArgb)
    val cardStart = lerp(baseAccent, Color(0xFF0E1726), 0.34f)
    val cardEnd = lerp(baseAccent, Color(0xFF0A0F1A), 0.62f)
    val shape = RoundedRectangle(22.dp)

    val rimHighlight = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.42f),
            Color.White.copy(alpha = 0.08f)
        )
    )

    val balanceText = if (privacyMaskEnabled) {
        "${currencySymbol}••••"
    } else {
        MoneyFormatter.formatCents(account.balanceCents, currencySymbol)
    }

    val shareSubtitle = when {
        account.type == AccountType.CREDIT && account.creditLimitCents > 0L -> {
            val used = abs(account.balanceCents.coerceAtMost(0L))
            val ratio = (used.toDouble() / account.creditLimitCents.toDouble()).toFloat().coerceIn(0f, 1f)
            "额度已用 ${(ratio * 100).roundToInt()}%"
        }
        !account.includeInNetWorth -> "不计入净资产"
        account.balanceCents > 0L && totalPositiveAssetsCents > 0L -> {
            val pct = ((account.balanceCents.toDouble() / totalPositiveAssetsCents.toDouble()) * 100.0)
                .roundToInt()
                .coerceIn(0, 100)
            "占总资产 $pct%"
        }
        account.balanceCents < 0L -> "当前待还负债"
        else -> account.type.label
    }

    Box(
        modifier = modifier
            .shadow(
                elevation = 10.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = 0.24f),
                spotColor = cardStart.copy(alpha = 0.35f)
            )
            .clip(shape)
            .background(Brush.linearGradient(colors = listOf(cardStart, cardEnd)))
            .border(0.9.dp, rimHighlight, shape)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.16f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.84f, size.height * 0.14f),
                        radius = size.maxDimension * 0.68f
                    )
                )
            }
            .clickable(enabled = clickEnabled, onClick = onClick)
    ) {
        Icon(
            painter = painterResource(CategoryIconRegistry.resolve(account.iconKey)),
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.10f),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset(x = 10.dp, y = 12.dp)
                .size(106.dp)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedRectangle(10.dp))
                            .background(Color.White.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(CategoryIconRegistry.resolve(account.iconKey)),
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        text = account.name,
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Box(
                        modifier = Modifier
                            .clip(Capsule())
                            .background(Color.White.copy(alpha = 0.15f))
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = account.type.label,
                            color = Color.White.copy(alpha = 0.88f),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                Icon(
                    painter = painterResource(LucideR.drawable.lucide_ic_nfc),
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.58f),
                    modifier = Modifier.size(16.dp)
                )
            }

            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = if (account.type == AccountType.CREDIT) "当前账单余额" else "可用余额",
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 12.sp
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = balanceText,
                    color = Color.White,
                    style = TextStyle(
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.5).sp,
                        fontFeatureSettings = "tnum"
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = shareSubtitle,
                        color = Color.White.copy(alpha = 0.80f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                    if (account.type == AccountType.CREDIT && account.creditLimitCents > 0L) {
                        val used = abs(account.balanceCents.coerceAtMost(0L))
                        val ratio = (used.toDouble() / account.creditLimitCents.toDouble()).toFloat().coerceIn(0f, 1f)
                        LinearProgressIndicator(
                            progress = ratio,
                            colors = ProgressIndicatorDefaults.progressIndicatorColors(
                                foregroundColor = Color.White,
                                backgroundColor = Color.White.copy(alpha = 0.24f)
                            ),
                            height = 4.dp,
                            modifier = Modifier.width(88.dp)
                        )
                    }
                }
            }
        }

        if (dimAlpha > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = dimAlpha))
            )
        }
    }
}

@Composable
private fun ActiveAccountDetailPanel(
    account: AccountModel,
    recentTransactions: List<TransactionRecord>,
    currencySymbol: String,
    privacyMaskEnabled: Boolean,
    onEditAccount: () -> Unit,
    onTransfer: () -> Unit,
    onQuickExpense: () -> Unit,
    onEditTransaction: (Long) -> Unit
) {
    val dreamColors = LocalDreamColors.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DeckQuickActionChip(
                label = "校准 / 编辑",
                iconRes = LucideR.drawable.lucide_ic_sliders_horizontal,
                accent = dreamColors.accentBlue,
                onClick = onEditAccount,
                modifier = Modifier.weight(1f)
            )
            DeckQuickActionChip(
                label = "从此卡转账",
                iconRes = LucideR.drawable.lucide_ic_arrow_left_right,
                accent = dreamColors.transfer,
                onClick = onTransfer,
                modifier = Modifier.weight(1f)
            )
            DeckQuickActionChip(
                label = "记一笔",
                iconRes = LucideR.drawable.lucide_ic_plus,
                accent = dreamColors.income,
                onClick = onQuickExpense,
                modifier = Modifier.weight(1f)
            )
        }

        DreamSectionCard(cornerRadius = 18.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "「${account.name}」最近流水",
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            if (recentTransactions.isEmpty()) {
                Text(
                    text = "该账户暂无历史流水记录",
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp)
                )
            } else {
                recentTransactions.forEachIndexed { idx, tx ->
                    val label = when (tx.type) {
                        TransactionType.TRANSFER -> "${tx.account.name} → ${tx.targetAccount?.name ?: "目标"}"
                        else -> tx.category?.name ?: "未分类"
                    }
                    val dateText = Instant.ofEpochMilli(tx.occurredAt)
                        .atZone(ZoneId.systemDefault())
                        .toLocalDateTime()
                        .format(walletTxDateFormatter)
                    val amtText = when {
                        privacyMaskEnabled -> "${currencySymbol}••"
                        tx.type == TransactionType.EXPENSE -> "-${MoneyFormatter.formatCents(tx.amountCents, currencySymbol)}"
                        tx.type == TransactionType.INCOME -> "+${MoneyFormatter.formatCents(tx.amountCents, currencySymbol)}"
                        else -> MoneyFormatter.formatCents(tx.amountCents, currencySymbol)
                    }
                    val amtColor = when (tx.type) {
                        TransactionType.INCOME -> dreamColors.income
                        TransactionType.TRANSFER -> dreamColors.transfer
                        TransactionType.EXPENSE -> MiuixTheme.colorScheme.onSurface
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onEditTransaction(tx.id) }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = label,
                                color = MiuixTheme.colorScheme.onSurface,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (tx.note.isNotBlank()) "$dateText · ${tx.note}" else dateText,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = amtText,
                            color = amtColor,
                            style = TextStyle(
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum"
                            )
                        )
                    }
                    if (idx < recentTransactions.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            thickness = 0.5.dp,
                            color = MiuixTheme.colorScheme.dividerLine
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DeckQuickActionChip(
    label: String,
    iconRes: Int,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedRectangle(14.dp))
            .background(MiuixTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(14.dp)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            color = MiuixTheme.colorScheme.onSurface,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
