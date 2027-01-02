package com.dreamledger.app.ui.screens.assets

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.TargetedFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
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
import com.dreamledger.app.domain.model.WalletDeckOrientation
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
private val walletTxCrossYearDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

private val WalletDeckSnapSpringSpec = spring<Float>(
    dampingRatio = 0.86f,
    stiffness = 125f
)

/**
 * Caps incoming fling velocity strictly above Compose's 400.dp fling commit threshold so fast
 * flicks always advance reliably while still gliding through a full, visible ~360-420ms 3D arc.
 */
private class VelocityCappedTargetedFlingBehavior(
    private val delegate: TargetedFlingBehavior,
    private val maxVelocityPxPerSec: Float
) : TargetedFlingBehavior {
    override suspend fun ScrollScope.performFling(
        initialVelocity: Float,
        onRemainingDistanceUpdated: (Float) -> Unit
    ): Float {
        val capped = initialVelocity.coerceIn(-maxVelocityPxPerSec, maxVelocityPxPerSec)
        return with(delegate) {
            performFling(capped, onRemainingDistanceUpdated)
        }
    }
}

/**
 * Dual-mode Official-Pager 3D High-Arc Loop-Back Stacked Wallet Card Deck for Assets:
 * - **Vertical Stacked Deck (`VerticalPager`)**: Up to 3 peeking rear layers above the front card
 *   (4 cards visible), unclipped 3D top-arc loop-back physics (swipe UP = next, DOWN = previous),
 *   strict z-handoff at apex, and velocity-capped spring inertia for smooth 120Hz/144Hz arcs.
 * - **Horizontal Stacked Deck (`HorizontalPager`)**: Up to 3 scale-compensated peeking rear layers
 *   to the right, 3D side-arc loop-back physics (swipe LEFT = next, RIGHT = previous).
 * - One-tap persisted toggle (`上下` / `左右`) lets users switch seamlessly without losing the
 *   currently selected account card.
 */
@Composable
fun WalletCardDeck(
    accounts: List<AccountModel>,
    totalPositiveAssetsCents: Long,
    currencySymbol: String,
    privacyMaskEnabled: Boolean,
    activeAccountId: Long?,
    recentTransactions: List<TransactionRecord>,
    deckOrientation: WalletDeckOrientation = WalletDeckOrientation.VERTICAL,
    onToggleDeckOrientation: () -> Unit = {},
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

    val accountIds = remember(accounts) { accounts.map { it.id } }
    val cardHeightDp = 186f
    val verticalLayerStepDp = 22f
    val horizontalLayerStepDp = 14f

    key(accountIds, deckOrientation) {
        val initialCardIndex = remember {
            accounts.indexOfFirst { it.id == activeAccountId }.takeIf { it >= 0 } ?: 0
        }
        val totalPages = if (accounts.size > 1) WALLET_VIRTUAL_PAGE_COUNT else 1
        val initialPage = computeInitialVirtualPage(initialCardIndex, accounts.size)
        val pagerState = rememberPagerState(initialPage = initialPage) { totalPages }

        var lastHapticPage by remember { mutableIntStateOf(initialPage) }
        LaunchedEffect(pagerState.settledPage) {
            if (pagerState.settledPage != lastHapticPage) {
                lastHapticPage = pagerState.settledPage
                currentHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }

        val safeFrontIndex = wrapCardIndex(pagerState.currentPage, accounts.size)
        val frontAccount = accounts[safeFrontIndex]

        // Keep AssetsViewModel observing the currently visible front card's recent transactions
        LaunchedEffect(frontAccount.id) {
            if (activeAccountId != frontAccount.id) {
                onActiveAccountChange(frontAccount.id)
            }
        }

        val toggleIconRotation by animateFloatAsState(
            targetValue = if (deckOrientation == WalletDeckOrientation.VERTICAL) 90f else 0f,
            animationSpec = spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMedium),
            label = "deck_orientation_icon_rot"
        )

        val baseFlingBehavior = PagerDefaults.flingBehavior(
            state = pagerState,
            pagerSnapDistance = PagerSnapDistance.atMost(1),
            decayAnimationSpec = remember { exponentialDecay(frictionMultiplier = 24f) },
            snapAnimationSpec = WalletDeckSnapSpringSpec,
            snapPositionalThreshold = 0.30f
        )
        val maxFlingVelocityPx = with(density) { 550.dp.toPx() }
        val deckFlingBehavior = remember(baseFlingBehavior, maxFlingVelocityPx) {
            VelocityCappedTargetedFlingBehavior(
                delegate = baseFlingBehavior,
                maxVelocityPxPerSec = maxFlingVelocityPx
            )
        }

        val rearLayers = visibleStackedRearLayers(accounts.size)
        val visibleSlotCount = minOf(accounts.size, rearLayers + 2)
        val advanceToNextCard: () -> Unit = {
            val nextPage = (pagerState.targetPage + 1).coerceAtMost(totalPages - 1)
            scope.launch {
                pagerState.animateScrollToPage(
                    page = nextPage,
                    animationSpec = WalletDeckSnapSpringSpec
                )
            }
        }

        Column(
            modifier = modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (deckOrientation == WalletDeckOrientation.VERTICAL) {
                val frontYDp = rearLayers * verticalLayerStepDp
                val deckBoxHeightDp = cardHeightDp + frontYDp + 8f

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(deckBoxHeightDp.dp)
                        .zIndex(10f)
                        .then(deckStageModifier)
                ) {
                    // Layer 1: Isolated 3D card stage so 120Hz/144Hz drag frames never recompose
                    // the Pager shell, indicator row, or lower account detail panel.
                    VerticalWalletCardStage(
                        pagerState = pagerState,
                        accounts = accounts,
                        visibleSlotCount = visibleSlotCount,
                        cardHeightDp = cardHeightDp,
                        layerStepDp = verticalLayerStepDp,
                        totalPositiveAssetsCents = totalPositiveAssetsCents,
                        currencySymbol = currencySymbol,
                        privacyMaskEnabled = privacyMaskEnabled
                    )

                    // Layer 2: Official Compose VerticalPager on top (zIndex 50f) owns bidirectional drag, fling & taps
                    VerticalPager(
                        state = pagerState,
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(50f),
                        flingBehavior = deckFlingBehavior,
                        userScrollEnabled = accounts.size > 1,
                        key = { it }
                    ) { page ->
                        Column(modifier = Modifier.fillMaxSize()) {
                            if (frontYDp > 0f && accounts.size > 1) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(frontYDp.dp)
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            onClick = advanceToNextCard
                                        )
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) {
                                        currentHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onEditAccount(accounts[wrapCardIndex(page, accounts.size)])
                                    }
                            )
                        }
                    }
                }
            } else {
                // Horizontal Right-Stacked 3D Side-Arc Loop-Back Deck powered by official HorizontalPager
                val rightPeekTotalDp = rearLayers * horizontalLayerStepDp

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height((cardHeightDp + 18f).dp)
                        .zIndex(10f)
                        .then(deckStageModifier)
                ) {
                    val cardWidthDp = (maxWidth.value - rightPeekTotalDp).coerceAtLeast(220f)

                    // Layer 1: Isolated 3D right-stacked card stage
                    HorizontalWalletCardStage(
                        pagerState = pagerState,
                        accounts = accounts,
                        visibleSlotCount = visibleSlotCount,
                        cardWidthDp = cardWidthDp,
                        cardHeightDp = cardHeightDp,
                        layerStepDp = horizontalLayerStepDp,
                        totalPositiveAssetsCents = totalPositiveAssetsCents,
                        currencySymbol = currencySymbol,
                        privacyMaskEnabled = privacyMaskEnabled
                    )

                    // Layer 2: Official Compose HorizontalPager on top (zIndex 50f) owns bidirectional drag, fling & taps
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(50f),
                        flingBehavior = deckFlingBehavior,
                        userScrollEnabled = accounts.size > 1,
                        key = { it }
                    ) { page ->
                        Row(modifier = Modifier.fillMaxSize()) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) {
                                        currentHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onEditAccount(accounts[wrapCardIndex(page, accounts.size)])
                                    }
                            )
                            if (rightPeekTotalDp > 0f && accounts.size > 1) {
                                Box(
                                    modifier = Modifier
                                        .width(rightPeekTotalDp.dp)
                                        .fillMaxHeight()
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            onClick = advanceToNextCard
                                        )
                                )
                            }
                        }
                    }
                }
            }

            // Compact indicator row showing gesture hint, orientation switch pill, and next-card trigger
            if (accounts.size > 1) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (deckOrientation == WalletDeckOrientation.VERTICAL) {
                            "上下翻卡 · 点卡面校准"
                        } else {
                            "左右翻卡 · 点卡面校准"
                        },
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(Capsule())
                                .background(MiuixTheme.colorScheme.surfaceContainer)
                                .clickable {
                                    currentHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleDeckOrientation()
                                }
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                painter = painterResource(LucideR.drawable.lucide_ic_arrow_left_right),
                                contentDescription = "切换翻卡方向",
                                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier
                                    .size(12.dp)
                                    .graphicsLayer { rotationZ = toggleIconRotation }
                            )
                            Text(
                                text = deckOrientation.label,
                                color = MiuixTheme.colorScheme.onSurface,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(Capsule())
                                .background(MiuixTheme.colorScheme.surfaceContainer)
                                .clickable {
                                    currentHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    advanceToNextCard()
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
}

@Composable
private fun VerticalWalletCardStage(
    pagerState: PagerState,
    accounts: List<AccountModel>,
    visibleSlotCount: Int,
    cardHeightDp: Float,
    layerStepDp: Float,
    totalPositiveAssetsCents: Long,
    currencySymbol: String,
    privacyMaskEnabled: Boolean
) {
    val density = LocalDensity.current
    val continuousPage = pagerState.currentPage + pagerState.currentPageOffsetFraction
    val (floorPage, localPhase) = decomposeContinuousPagerPosition(continuousPage)

    Box(modifier = Modifier.fillMaxSize()) {
        for (slotK in 0 until visibleSlotCount) {
            val vPage = floorPage + slotK
            val pageOffset = slotK.toFloat() - localPhase
            val pose = computeVerticalArcDeckPose(
                pageOffset = pageOffset,
                totalCards = accounts.size,
                layerStepDp = layerStepDp
            )
            if (pose.alpha > 0.01f) {
                val cardAccount = accounts[wrapCardIndex(vPage, accounts.size)]
                key(cardAccount.id) {
                    PhysicalWalletCard(
                        account = cardAccount,
                        totalPositiveAssetsCents = totalPositiveAssetsCents,
                        currencySymbol = currencySymbol,
                        privacyMaskEnabled = privacyMaskEnabled,
                        dimAlpha = pose.dimAlpha,
                        clickEnabled = false,
                        onClick = {},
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
}

@Composable
private fun HorizontalWalletCardStage(
    pagerState: PagerState,
    accounts: List<AccountModel>,
    visibleSlotCount: Int,
    cardWidthDp: Float,
    cardHeightDp: Float,
    layerStepDp: Float,
    totalPositiveAssetsCents: Long,
    currencySymbol: String,
    privacyMaskEnabled: Boolean
) {
    val density = LocalDensity.current
    val continuousPage = pagerState.currentPage + pagerState.currentPageOffsetFraction
    val (floorPage, localPhase) = decomposeContinuousPagerPosition(continuousPage)

    Box(modifier = Modifier.fillMaxSize()) {
        for (slotK in 0 until visibleSlotCount) {
            val hPage = floorPage + slotK
            val pageOffset = slotK.toFloat() - localPhase
            val pose = computeHorizontalArcDeckPose(
                pageOffset = pageOffset,
                totalCards = accounts.size,
                cardWidthDp = cardWidthDp,
                layerStepDp = layerStepDp
            )
            if (pose.alpha > 0.01f) {
                val cardAccount = accounts[wrapCardIndex(hPage, accounts.size)]
                key(cardAccount.id) {
                    PhysicalWalletCard(
                        account = cardAccount,
                        totalPositiveAssetsCents = totalPositiveAssetsCents,
                        currencySymbol = currencySymbol,
                        privacyMaskEnabled = privacyMaskEnabled,
                        dimAlpha = pose.dimAlpha,
                        clickEnabled = false,
                        onClick = {},
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .width(cardWidthDp.dp)
                            .height(cardHeightDp.dp)
                            .zIndex(pose.zIndex)
                            .graphicsLayer {
                                translationX = with(density) { pose.offsetXDp.dp.toPx() }
                                translationY = with(density) { pose.offsetYDp.dp.toPx() }
                                scaleX = pose.scale
                                scaleY = pose.scale
                                rotationY = pose.rotationYDeg
                                rotationZ = pose.rotationZDeg
                                cameraDistance = 14f * density.density
                                alpha = pose.alpha
                            }
                    )
                }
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
            .let { base -> if (clickEnabled) base.clickable(onClick = onClick) else base }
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
                    val currentYear = java.time.LocalDate.now().year
                    val txDateTime = Instant.ofEpochMilli(tx.occurredAt)
                        .atZone(ZoneId.systemDefault())
                        .toLocalDateTime()
                    val dateText = txDateTime.format(
                        if (txDateTime.year != currentYear) walletTxCrossYearDateFormatter
                        else walletTxDateFormatter
                    )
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
