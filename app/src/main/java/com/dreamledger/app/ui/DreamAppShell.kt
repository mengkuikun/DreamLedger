package com.dreamledger.app.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.dreamledger.app.core.logging.DreamLogger
import com.dreamledger.app.domain.model.TransactionType
import com.dreamledger.app.domain.model.UserPreferences
import com.dreamledger.app.ui.components.debug.FpsOverlayHud
import com.dreamledger.app.ui.components.glass.DreamTab
import com.dreamledger.app.ui.components.glass.SplitLiquidGlassDock
import com.dreamledger.app.ui.screens.assets.AssetsScreen
import com.dreamledger.app.ui.screens.assets.AssetsViewModel
import com.dreamledger.app.ui.screens.editor.QuickNaturalBillSheet
import com.dreamledger.app.ui.screens.editor.RecordEditorSheet
import com.dreamledger.app.ui.screens.editor.RecordEditorViewModel
import com.dreamledger.app.ui.screens.ledger.LedgerScreen
import com.dreamledger.app.ui.screens.ledger.LedgerViewModel
import com.dreamledger.app.ui.screens.settings.SettingsScreen
import com.dreamledger.app.ui.screens.settings.SettingsViewModel
import com.dreamledger.app.ui.screens.stats.StatsScreen
import com.dreamledger.app.ui.screens.stats.StatsViewModel
import com.dreamledger.app.ui.util.LocalScrollEndHapticsEnabled
import com.dreamledger.app.ui.util.LocalSystemHapticFeedback
import com.dreamledger.app.ui.util.NoOpHapticFeedback
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Root application shell hosting:
 * 1. Independent haptic channels: dock/control haptics (`LocalHapticFeedback`) & list scroll-end
 *    edge haptics (`LocalScrollEndHapticsEnabled` + `LocalSystemHapticFeedback`).
 * 2. Layer 1 (`layerBackdrop`): Edge-to-edge scrolling screens that flow under the dock.
 * 3. Layer 2 (`SplitLiquidGlassDock`): 2-instance Kyant0 Liquid Glass split floating dock.
 * 4. Layer 3 (`FpsOverlayHud`): Optional real-time 120/144Hz FPS verification overlay.
 * 5. Miuix Root Scaffold overlay host for `RecordEditorSheet`, `QuickNaturalBillSheet`, and dialogs.
 */
@Composable
fun DreamAppShell(
    preferences: UserPreferences,
    maxRefreshRateHz: Int,
    pendingDeepLinkUri: String? = null,
    onConsumeDeepLink: () -> Unit = {}
) {
    var selectedTab by rememberSaveable { mutableStateOf(DreamTab.LEDGER) }
    var showEditor by remember { mutableStateOf(false) }
    var showNaturalSheet by remember { mutableStateOf(false) }
    var returnToNaturalSheetAfterEditor by remember { mutableStateOf(false) }

    val ledgerViewModel: LedgerViewModel = hiltViewModel()
    val statsViewModel: StatsViewModel = hiltViewModel()
    val assetsViewModel: AssetsViewModel = hiltViewModel()
    val settingsViewModel: SettingsViewModel = hiltViewModel()
    val editorViewModel: RecordEditorViewModel = hiltViewModel()

    LaunchedEffect(pendingDeepLinkUri) {
        if (!pendingDeepLinkUri.isNullOrBlank()) {
            editorViewModel.startFromDeepLink(pendingDeepLinkUri) {
                showEditor = true
            }
            onConsumeDeepLink()
        }
    }

    val backdrop = rememberLayerBackdrop()
    val bottomDockClearance = 112.dp
    val systemHaptic = LocalHapticFeedback.current
    val controlHaptic = if (preferences.hapticsEnabled) systemHaptic else NoOpHapticFeedback

    CompositionLocalProvider(
        LocalSystemHapticFeedback provides systemHaptic,
        LocalHapticFeedback provides controlHaptic,
        LocalScrollEndHapticsEnabled provides preferences.scrollEndHapticsEnabled
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MiuixTheme.colorScheme.surface,
            contentWindowInsets = WindowInsets(0, 0, 0, 0)
        ) { _ ->
            Box(modifier = Modifier.fillMaxSize()) {
                // Layer 1: Scrollable content captured into Kyant0 LayerBackdrop for real-time refraction
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .layerBackdrop(backdrop)
                ) {
                    Crossfade(
                        targetState = selectedTab,
                        animationSpec = tween(durationMillis = 160),
                        label = "tab_crossfade"
                    ) { tab ->
                        when (tab) {
                            DreamTab.LEDGER -> LedgerScreen(
                                viewModel = ledgerViewModel,
                                bottomContentPadding = bottomDockClearance,
                                onEditTransaction = { txId ->
                                    editorViewModel.startEdit(txId)
                                    showEditor = true
                                }
                            )
                            DreamTab.STATS -> StatsScreen(
                                viewModel = statsViewModel,
                                bottomContentPadding = bottomDockClearance
                            )
                            DreamTab.ASSETS -> AssetsScreen(
                                viewModel = assetsViewModel,
                                bottomContentPadding = bottomDockClearance,
                                onQuickTransfer = { fromAccountId ->
                                    editorViewModel.startNew(
                                        initialType = TransactionType.TRANSFER,
                                        initialAccountId = fromAccountId
                                    )
                                    showEditor = true
                                }
                            )
                            DreamTab.SETTINGS -> SettingsScreen(
                                viewModel = settingsViewModel,
                                maxRefreshRateHz = maxRefreshRateHz,
                                bottomContentPadding = bottomDockClearance
                            )
                        }
                    }
                }

                // Layer 2: Floating Split Liquid Glass Dock (strictly sibling to layerBackdrop!)
                SplitLiquidGlassDock(
                    backdrop = backdrop,
                    selectedTab = selectedTab,
                    glassMode = preferences.glassMode,
                    onTabSelected = { next ->
                        DreamLogger.i("Nav", "Switch tab -> ${next.route}")
                        selectedTab = next
                    },
                    onQuickAddClick = {
                        DreamLogger.i("Nav", "Open Quick-Add editor")
                        editorViewModel.startNew(TransactionType.EXPENSE)
                        showEditor = true
                    },
                    onQuickAddLongClick = {
                        DreamLogger.i("Nav", "Open Natural-Language spoken bill sheet")
                        showNaturalSheet = true
                    },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )

                // Layer 3: Optional real-time FPS & P95 frame-time verification HUD
                if (preferences.showFpsHud) {
                    FpsOverlayHud(
                        maxRefreshRateHz = maxRefreshRateHz,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .statusBarsPadding()
                            .padding(top = 6.dp, end = 16.dp)
                    )
                }
            }

            // Global Miuix OverlayBottomSheet for creating/editing transactions
            RecordEditorSheet(
                show = showEditor,
                viewModel = editorViewModel,
                onDismiss = {
                    showEditor = false
                    editorViewModel.cancelEditingNaturalBatchItem()
                    if (returnToNaturalSheetAfterEditor) {
                        returnToNaturalSheetAfterEditor = false
                        showNaturalSheet = true
                    }
                }
            )

            // Long-press '+' Natural-Language Spoken Bookkeeping Sheet
            QuickNaturalBillSheet(
                show = showNaturalSheet,
                viewModel = editorViewModel,
                onDismiss = {
                    showNaturalSheet = false
                    editorViewModel.clearNaturalBatch()
                },
                onEditParsedItem = { parsed ->
                    returnToNaturalSheetAfterEditor = true
                    showNaturalSheet = false
                    editorViewModel.startEditingNaturalBatchItem(parsed)
                    showEditor = true
                }
            )
        }
    }
}
