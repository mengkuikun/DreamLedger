package com.dreamledger.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.CubicBezierEasing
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastRoundToInt
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dreamledger.app.core.logging.DreamLogger
import com.dreamledger.app.domain.model.StatsPeriod
import com.dreamledger.app.domain.model.SubPageTransitionStyle
import com.dreamledger.app.domain.model.TransactionType
import com.dreamledger.app.domain.model.UserPreferences
import com.dreamledger.app.domain.util.DreamDeepLinkParser
import com.dreamledger.app.domain.util.DreamShortcutAction
import com.dreamledger.app.ui.components.debug.FpsOverlayHud
import com.dreamledger.app.ui.components.glass.DreamTab
import com.dreamledger.app.ui.components.glass.SplitLiquidGlassDock
import com.dreamledger.app.ui.components.onboarding.LocalOnboardingRegistry
import com.dreamledger.app.ui.components.onboarding.OnboardingAnchorRegistry
import com.dreamledger.app.ui.components.onboarding.OnboardingTarget
import com.dreamledger.app.ui.components.onboarding.SpotlightOnboardingOverlay
import com.dreamledger.app.ui.screens.assets.AssetsScreen
import com.dreamledger.app.ui.screens.assets.AssetsViewModel
import com.dreamledger.app.ui.screens.assets.VouchersSubScreen
import com.dreamledger.app.ui.screens.editor.QuickNaturalBillSheet
import com.dreamledger.app.ui.screens.editor.RecordEditorSheet
import com.dreamledger.app.ui.screens.editor.RecordEditorViewModel
import com.dreamledger.app.ui.screens.ledger.LedgerScreen
import com.dreamledger.app.ui.screens.ledger.LedgerViewModel
import com.dreamledger.app.ui.screens.settings.AboutSubScreen
import com.dreamledger.app.ui.screens.settings.AppUpdateDialog
import com.dreamledger.app.ui.screens.settings.ChangelogSubScreen
import com.dreamledger.app.ui.screens.settings.OpenSourceSubScreen
import com.dreamledger.app.ui.screens.settings.SettingsScreen
import com.dreamledger.app.ui.screens.settings.SettingsSubPage
import com.dreamledger.app.ui.screens.settings.SettingsViewModel
import com.dreamledger.app.ui.screens.settings.ThemeSubScreen
import com.dreamledger.app.ui.screens.stats.StatsCategoryDetailSubScreen
import com.dreamledger.app.ui.screens.stats.StatsScreen
import com.dreamledger.app.ui.screens.stats.StatsViewModel
import com.dreamledger.app.ui.util.LocalPrivacyMaskEnabled
import com.dreamledger.app.ui.util.LocalScrollEndHapticsEnabled
import com.dreamledger.app.ui.util.LocalSystemHapticFeedback
import com.dreamledger.app.ui.util.NoOpHapticFeedback
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.nav.core.NavDisplay
import top.yukonga.miuix.kmp.nav.core.NavDisplayEffects
import top.yukonga.miuix.kmp.nav.core.NavKey
import top.yukonga.miuix.kmp.nav.core.navBackStackOf
import top.yukonga.miuix.kmp.nav.core.rememberNavSystemCornerRadius
import top.yukonga.miuix.kmp.nav.transition.NavSwipeDirection
import top.yukonga.miuix.kmp.nav.transition.NavTransition
import top.yukonga.miuix.kmp.nav.transition.NavTransitions
import top.yukonga.miuix.kmp.nav.transition.navDirectionalTransition
import top.yukonga.miuix.kmp.nav.transition.navGraphicsTransition
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val TabCrossfadeEasing = CubicBezierEasing(0.20f, 0.0f, 0.0f, 1.0f)

private sealed interface DreamRoute : NavKey {
    data object Main : DreamRoute
    data object Theme : DreamRoute
    data object About : DreamRoute
    data object Changelog : DreamRoute
    data object OpenSource : DreamRoute
    data object Vouchers : DreamRoute
    data class StatsCategoryDetail(
        val period: StatsPeriod,
        val year: Int,
        val month: Int,
        val type: TransactionType,
        val categoryId: Long,
        val categoryName: String,
        val categoryIconKey: String,
        val categoryColorArgb: Long,
        val currencySymbol: String
    ) : DreamRoute
}

private fun SettingsSubPage.toNavRoute(): DreamRoute = when (this) {
    SettingsSubPage.THEME -> DreamRoute.Theme
    SettingsSubPage.ABOUT -> DreamRoute.About
    SettingsSubPage.CHANGELOG -> DreamRoute.Changelog
    SettingsSubPage.OPEN_SOURCE -> DreamRoute.OpenSource
}

/**
 * Custom Miuix-nav predictive-back transition providing the optional floating scale-preview style
 * while reusing `NavDisplay`'s unified continuous depth driver (zero jump/flash on release!).
 */
private val ScalePredictivePopTransition: NavTransition = navGraphicsTransition(
    opaqueDepth = 1f
) { scope ->
    val width = scope.layoutSize.width.toFloat()
    val d = scope.relativeDepth
    val rtl = scope.layoutDirection == LayoutDirection.Rtl
    if (d <= 0f) {
        val progress = (-d).coerceIn(0f, 1f)
        val s = 1f - 0.10f * progress
        scaleX = s
        scaleY = s
        translationX = ((if (rtl) -1f else 1f) * progress * width * 0.22f).fastRoundToInt().toFloat()
        alpha = 1f - 0.15f * progress
    } else {
        val covered = d.coerceIn(0f, 1f)
        translationX = (if (rtl) 1f else -1f) * covered * width * 0.10f
        alpha = 1f - 0.10f * covered
    }
}

/**
 * Root application shell powered by official `miuix-nav` ([NavDisplay]):
 * - Unified critically-damped physical spring push/pop transitions + real device screen corner
 *   radius clipping ([rememberNavSystemCornerRadius]) + zero-flash 1:1 predictive back & edge swipe.
 * - Keeps Layer 1 (`layerBackdrop`) and Layer 2 (`SplitLiquidGlassDock`) as strict siblings inside
 *   the `DreamRoute.Main` entry so the entire main screen & dock move together as one cohesive surface.
 * - Independent dual haptic channels, zero-overhead spotlight onboarding, and global Miuix sheets.
 */
@Composable
fun DreamAppShell(
    preferences: UserPreferences,
    maxRefreshRateHz: Int,
    preferencesLoaded: Boolean = true,
    pendingDeepLinkUri: String? = null,
    onConsumeDeepLink: () -> Unit = {}
) {
    var selectedTab by rememberSaveable { mutableStateOf(DreamTab.LEDGER) }
    var tabReturnSource by rememberSaveable { mutableStateOf<DreamTab?>(null) }
    val backStack = remember { navBackStackOf(DreamRoute.Main) }

    var showEditor by remember { mutableStateOf(false) }
    var showNaturalSheet by remember { mutableStateOf(false) }
    var returnToNaturalSheetAfterEditor by remember { mutableStateOf(false) }
    var manualOnboardingReplay by remember { mutableStateOf(false) }
    var onboardingDismissedThisSession by remember { mutableStateOf(false) }
    var scrollSettingsToDataSignal by remember { mutableIntStateOf(0) }
    var onboardingForceWalletPreview by remember { mutableStateOf(false) }

    val ledgerViewModel: LedgerViewModel = hiltViewModel()
    val statsViewModel: StatsViewModel = hiltViewModel()
    val assetsViewModel: AssetsViewModel = hiltViewModel()
    val settingsViewModel: SettingsViewModel = hiltViewModel()
    val editorViewModel: RecordEditorViewModel = hiltViewModel()
    val settingsUiState by settingsViewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        settingsViewModel.maybeAutoCheckUpdates()
    }

    LaunchedEffect(pendingDeepLinkUri) {
        if (!pendingDeepLinkUri.isNullOrBlank()) {
            when (DreamDeepLinkParser.parseShortcutAction(pendingDeepLinkUri)) {
                DreamShortcutAction.EXPENSE -> {
                    DreamLogger.i("Shortcut", "Launch quick expense editor")
                    while (backStack.size > 1) {
                        backStack.removeAt(backStack.lastIndex)
                    }
                    showNaturalSheet = false
                    editorViewModel.startNew(TransactionType.EXPENSE)
                    showEditor = true
                }
                DreamShortcutAction.SPOKEN -> {
                    DreamLogger.i("Shortcut", "Launch spoken bookkeeping sheet")
                    while (backStack.size > 1) {
                        backStack.removeAt(backStack.lastIndex)
                    }
                    showEditor = false
                    showNaturalSheet = true
                }
                DreamShortcutAction.TRANSFER -> {
                    DreamLogger.i("Shortcut", "Launch quick transfer editor")
                    while (backStack.size > 1) {
                        backStack.removeAt(backStack.lastIndex)
                    }
                    showNaturalSheet = false
                    editorViewModel.startNew(TransactionType.TRANSFER)
                    showEditor = true
                }
                null -> {
                    editorViewModel.startFromDeepLink(pendingDeepLinkUri) {
                        showEditor = true
                    }
                }
            }
            onConsumeDeepLink()
        }
    }

    val isOnMainRoute = backStack.size <= 1
    val onboardingRegistry = remember { OnboardingAnchorRegistry() }
    val showOnboarding = (
        manualOnboardingReplay ||
            (preferencesLoaded && !preferences.onboardingCompleted && !onboardingDismissedThisSession)
        ) &&
        isOnMainRoute &&
        !showEditor &&
        !showNaturalSheet

    onboardingRegistry.isCapturing = showOnboarding

    val pushRoute: (DreamRoute) -> Unit = { route ->
        if (backStack.lastOrNull() != route) {
            backStack.add(route)
        }
    }
    val popRoute: () -> Unit = {
        if (backStack.size > 1) {
            backStack.removeAt(backStack.lastIndex)
        }
    }
    val popToMain: () -> Unit = {
        while (backStack.size > 1) {
            backStack.removeAt(backStack.lastIndex)
        }
    }

    // Standard Android top-level back when on Main route: return to source tab / Ledger before exiting
    BackHandler(
        enabled = isOnMainRoute &&
            !showOnboarding &&
            !showEditor &&
            !showNaturalSheet &&
            selectedTab != DreamTab.LEDGER
    ) {
        val destination = tabReturnSource ?: DreamTab.LEDGER
        tabReturnSource = null
        selectedTab = destination
    }

    val navTransition = remember(preferences.subPageTransitionStyle) {
        when (preferences.subPageTransitionStyle) {
            SubPageTransitionStyle.KERNELSU_REVEAL -> NavTransitions.MiuixDefault
            SubPageTransitionStyle.SCALE_PREVIEW -> navDirectionalTransition(
                push = NavTransitions.MiuixDefault,
                pop = NavTransitions.MiuixDefault,
                predictivePop = ScalePredictivePopTransition
            )
            SubPageTransitionStyle.OFF -> NavTransitions.None
        }
    }

    val swipeDismissDirection = if (preferences.subPageTransitionStyle == SubPageTransitionStyle.OFF) {
        NavSwipeDirection.None
    } else {
        NavSwipeDirection.LeftToRight
    }

    val systemCornerRadius = rememberNavSystemCornerRadius()
    val navEffects = remember(systemCornerRadius, preferences.subPageTransitionStyle) {
        if (preferences.subPageTransitionStyle == SubPageTransitionStyle.OFF) {
            NavDisplayEffects(
                enableCornerClip = false,
                dimAmount = 0f
            )
        } else {
            NavDisplayEffects(
                cornerClipRadius = systemCornerRadius
            )
        }
    }

    val backdrop = rememberLayerBackdrop()
    val bottomDockClearance = 112.dp
    val systemHaptic = LocalHapticFeedback.current
    val controlHaptic = if (preferences.hapticsEnabled) systemHaptic else NoOpHapticFeedback

    CompositionLocalProvider(
        LocalSystemHapticFeedback provides systemHaptic,
        LocalHapticFeedback provides controlHaptic,
        LocalScrollEndHapticsEnabled provides preferences.scrollEndHapticsEnabled,
        LocalPrivacyMaskEnabled provides preferences.privacyMaskEnabled,
        LocalOnboardingRegistry provides onboardingRegistry
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MiuixTheme.colorScheme.surface,
            contentWindowInsets = WindowInsets(0, 0, 0, 0)
        ) { _ ->
            Box(modifier = Modifier.fillMaxSize()) {
                // Native Miuix NavDisplay owns push/pop spring animations & zero-flash predictive back
                NavDisplay(
                    backStack = backStack,
                    modifier = Modifier.fillMaxSize(),
                    onBack = popRoute,
                    transition = navTransition,
                    effects = navEffects
                ) {
                    entry<DreamRoute.Main>(swipeDismiss = NavSwipeDirection.None) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            // Layer 1: Scrollable content captured into Kyant0 LayerBackdrop (sibling to dock)
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .layerBackdrop(backdrop)
                            ) {
                                Crossfade(
                                    targetState = selectedTab,
                                    animationSpec = tween(durationMillis = 180, easing = TabCrossfadeEasing),
                                    label = "tab_crossfade"
                                ) { tab ->
                                    when (tab) {
                                        DreamTab.LEDGER -> LedgerScreen(
                                            viewModel = ledgerViewModel,
                                            bottomContentPadding = bottomDockClearance,
                                            onEditTransaction = { txId ->
                                                editorViewModel.startEdit(txId)
                                                showEditor = true
                                            },
                                            onOpenStats = { type ->
                                                tabReturnSource = DreamTab.LEDGER
                                                statsViewModel.setType(type)
                                                selectedTab = DreamTab.STATS
                                            }
                                        )
                                        DreamTab.STATS -> StatsScreen(
                                            viewModel = statsViewModel,
                                            bottomContentPadding = bottomDockClearance,
                                            onCategoryClick = { period, year, month, type, stat, currencySymbol ->
                                                pushRoute(
                                                    DreamRoute.StatsCategoryDetail(
                                                        period = period,
                                                        year = year,
                                                        month = month,
                                                        type = type,
                                                        categoryId = stat.category.id,
                                                        categoryName = stat.category.name,
                                                        categoryIconKey = stat.category.iconKey,
                                                        categoryColorArgb = stat.category.colorArgb,
                                                        currencySymbol = currencySymbol
                                                    )
                                                )
                                            }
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
                                            },
                                            onQuickExpenseFromAccount = { accountId ->
                                                editorViewModel.startNew(
                                                    initialType = TransactionType.EXPENSE,
                                                    initialAccountId = accountId
                                                )
                                                showEditor = true
                                            },
                                            onEditTransaction = { txId ->
                                                editorViewModel.startEdit(txId)
                                                showEditor = true
                                            },
                                            onOpenVouchers = { pushRoute(DreamRoute.Vouchers) },
                                            forceWalletPreviewForOnboarding = showOnboarding && onboardingForceWalletPreview
                                        )
                                        DreamTab.SETTINGS -> SettingsScreen(
                                            viewModel = settingsViewModel,
                                            maxRefreshRateHz = maxRefreshRateHz,
                                            bottomContentPadding = bottomDockClearance,
                                            scrollToDataSectionSignal = scrollSettingsToDataSignal,
                                            onConsumeScrollToDataSignal = { scrollSettingsToDataSignal = 0 },
                                            onOpenSubPage = { page -> pushRoute(page.toNavRoute()) }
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
                                    tabReturnSource = null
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
                                hasSettingsUpdateBadge = settingsUiState.hasUpdateBadge,
                                modifier = Modifier.align(Alignment.BottomCenter)
                            )
                        }
                    }

                    entry<DreamRoute.Theme>(swipeDismiss = swipeDismissDirection) {
                        ThemeSubScreen(
                            preferences = preferences,
                            onBack = popRoute,
                            onSetThemeMode = settingsViewModel::setThemeMode,
                            onSetMonetEnabled = settingsViewModel::setMonetEnabled,
                            onSetMonetKeyColor = settingsViewModel::setMonetKeyColorArgb,
                            onSetMonetPaletteStyle = settingsViewModel::setMonetPaletteStyle,
                            onSetMonetColorSpec = settingsViewModel::setMonetColorSpec,
                            onSetGlassMode = settingsViewModel::setGlassMode,
                            onSetSubPageTransitionStyle = settingsViewModel::setSubPageTransitionStyle
                        )
                    }

                    entry<DreamRoute.About>(swipeDismiss = swipeDismissDirection) {
                        AboutSubScreen(
                            maxRefreshRateHz = maxRefreshRateHz,
                            preferences = settingsUiState.preferences,
                            updateState = settingsUiState.appUpdate,
                            hasUpdateBadge = settingsUiState.hasUpdateBadge,
                            statusBanner = settingsUiState.statusBanner,
                            onConsumeBanner = settingsViewModel::consumeBanner,
                            onSetAutoUpdateCheckMode = settingsViewModel::setAutoUpdateCheckMode,
                            onSetReceivePreReleases = settingsViewModel::setReceivePreReleaseUpdates,
                            onCheckUpdatesManually = settingsViewModel::checkForUpdatesManually,
                            onOpenUpdateDialog = settingsViewModel::openUpdateDialog,
                            onBack = popRoute,
                            onOpenChangelog = { pushRoute(DreamRoute.Changelog) },
                            onOpenOpenSource = { pushRoute(DreamRoute.OpenSource) },
                            onReplayOnboarding = {
                                scrollSettingsToDataSignal = 0
                                onboardingRegistry.remove(OnboardingTarget.ASSETS_WALLET_DECK)
                                onboardingRegistry.remove(OnboardingTarget.SETTINGS_DATA_CARD)
                                popToMain()
                                selectedTab = DreamTab.LEDGER
                                manualOnboardingReplay = true
                            },
                            onCopyMessage = settingsViewModel::showStatusMessage
                        )
                    }

                    entry<DreamRoute.Changelog>(swipeDismiss = swipeDismissDirection) {
                        ChangelogSubScreen(onBack = popRoute)
                    }

                    entry<DreamRoute.OpenSource>(swipeDismiss = swipeDismissDirection) {
                        OpenSourceSubScreen(onBack = popRoute)
                    }

                    entry<DreamRoute.Vouchers>(swipeDismiss = swipeDismissDirection) {
                        VouchersSubScreen(onBack = popRoute)
                    }

                    entry<DreamRoute.StatsCategoryDetail>(swipeDismiss = swipeDismissDirection) { route ->
                        StatsCategoryDetailSubScreen(
                            period = route.period,
                            year = route.year,
                            month = route.month,
                            type = route.type,
                            categoryId = route.categoryId,
                            categoryName = route.categoryName,
                            categoryIconKey = route.categoryIconKey,
                            categoryColorArgb = route.categoryColorArgb,
                            currencySymbol = route.currencySymbol,
                            viewModel = statsViewModel,
                            onBack = popRoute,
                            onEditTransaction = { txId ->
                                editorViewModel.startEdit(txId)
                                showEditor = true
                            }
                        )
                    }
                }

                // Optional real-time FPS & P95 frame-time verification HUD
                if (preferences.showFpsHud) {
                    FpsOverlayHud(
                        maxRefreshRateHz = maxRefreshRateHz,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .statusBarsPadding()
                            .padding(top = 6.dp, end = 16.dp)
                    )
                }

                // TiYu-inspired zero-dependency Spotlight Onboarding overlay
                SpotlightOnboardingOverlay(
                    visible = showOnboarding,
                    registry = onboardingRegistry,
                    onRequestTab = { tab -> selectedTab = tab },
                    onPrepareStep = { step ->
                        onboardingForceWalletPreview = (step.target == OnboardingTarget.ASSETS_WALLET_DECK)
                        if (step.target == OnboardingTarget.SETTINGS_DATA_CARD) {
                            scrollSettingsToDataSignal++
                        } else {
                            scrollSettingsToDataSignal = 0
                        }
                    },
                    onFinish = {
                        scrollSettingsToDataSignal = 0
                        onboardingForceWalletPreview = false
                        manualOnboardingReplay = false
                        onboardingDismissedThisSession = true
                        settingsViewModel.setOnboardingCompleted(true)
                        selectedTab = DreamTab.LEDGER
                    }
                )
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

            // Global in-app update dialog (triggered from startup popup mode, Settings banner, or About screen)
            AppUpdateDialog(
                state = settingsUiState.appUpdate,
                onDismiss = settingsViewModel::dismissUpdateDialog,
                onRetryCheck = settingsViewModel::checkForUpdatesManually,
                onIgnoreVersion = settingsViewModel::ignoreAvailableUpdate,
                onStartDownloadAndVerify = settingsViewModel::startApkDownloadAndVerify,
                onCancelDownload = settingsViewModel::cancelApkDownload,
                onNeedsInstallPermission = settingsViewModel::setNeedsInstallPermissionHint,
                onInstallError = { msg -> settingsViewModel.setDownloadErrorMessage(msg) },
                onCopyMessage = settingsViewModel::showStatusMessage
            )
        }
    }
}
