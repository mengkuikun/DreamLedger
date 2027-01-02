package com.dreamledger.app.ui.screens.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dreamledger.app.BuildConfig
import com.dreamledger.app.core.logging.DreamLogEntry
import com.dreamledger.app.core.logging.DreamLogger
import com.dreamledger.app.data.backup.BackupManager
import com.dreamledger.app.data.backup.BackupRestorePreview
import com.dreamledger.app.data.backup.SafetySnapshotMeta
import com.dreamledger.app.data.backup.WebDavBackupFile
import com.dreamledger.app.data.backup.WebDavBackupRepository
import com.dreamledger.app.data.backup.WebDavConfig
import com.dreamledger.app.data.importer.ExternalBillImportPreview
import com.dreamledger.app.data.importer.ExternalBillImporter
import com.dreamledger.app.data.importer.ExternalBillRowStatus
import com.dreamledger.app.data.local.entity.ImportBatchEntity
import com.dreamledger.app.data.preferences.UserPreferencesRepository
import com.dreamledger.app.data.repository.LedgerRepository
import com.dreamledger.app.data.update.ApkDownloadProgress
import com.dreamledger.app.data.update.AppUpdateRelease
import com.dreamledger.app.data.update.AppUpdateRepository
import com.dreamledger.app.data.update.UpdateCheckResult
import com.dreamledger.app.data.update.UpdateErrorKind
import com.dreamledger.app.domain.model.AccountModel
import com.dreamledger.app.domain.model.AutoUpdateCheckMode
import com.dreamledger.app.domain.model.CategoryModel
import com.dreamledger.app.domain.model.DreamColorSpec
import com.dreamledger.app.domain.model.DreamPaletteStyle
import com.dreamledger.app.domain.model.GlassMode
import com.dreamledger.app.domain.model.SubPageTransitionStyle
import com.dreamledger.app.domain.model.ThemeMode
import com.dreamledger.app.domain.model.TransactionType
import com.dreamledger.app.domain.model.UserPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

@Immutable
data class WebDavUiState(
    val config: WebDavConfig = WebDavConfig(),
    val remoteFiles: List<WebDavBackupFile> = emptyList(),
    val isBusy: Boolean = false,
    val message: String? = null,
    val isError: Boolean = false
)

@Immutable
data class ExternalImportUiState(
    val isParsing: Boolean = false,
    val isImporting: Boolean = false,
    val preview: ExternalBillImportPreview? = null,
    val updateAccountBalances: Boolean = false,
    val errorMessage: String? = null
)

@Immutable
data class BackupRestoreUiState(
    val isPreparing: Boolean = false,
    val isRestoring: Boolean = false,
    val preview: BackupRestorePreview? = null,
    val fromWebDav: Boolean = false,
    val errorMessage: String? = null,
    val safetySnapshot: SafetySnapshotMeta? = null
)

@Immutable
data class AppUpdateUiState(
    val isChecking: Boolean = false,
    val availableRelease: AppUpdateRelease? = null,
    val statusMessage: String? = null,
    val isError: Boolean = false,
    val errorKind: UpdateErrorKind? = null,
    val showDialog: Boolean = false,
    val isDownloading: Boolean = false,
    val downloadProgress: ApkDownloadProgress? = null,
    val downloadedApkPath: String? = null,
    val downloadedSha256: String? = null,
    val downloadedSha256Verified: Boolean = false,
    val needsInstallPermissionHint: Boolean = false,
    val downloadErrorMessage: String? = null
)

@Immutable
data class SettingsUiState(
    val preferences: UserPreferences = UserPreferences(),
    val accounts: List<AccountModel> = emptyList(),
    val categories: List<CategoryModel> = emptyList(),
    val importBatches: List<ImportBatchEntity> = emptyList(),
    val hasDemoData: Boolean = false,
    val webDav: WebDavUiState = WebDavUiState(),
    val externalImport: ExternalImportUiState = ExternalImportUiState(),
    val backupRestore: BackupRestoreUiState = BackupRestoreUiState(),
    val appUpdate: AppUpdateUiState = AppUpdateUiState(),
    val logEntries: List<DreamLogEntry> = emptyList(),
    val statusBanner: String? = null
) {
    val hasUpdateBadge: Boolean
        get() {
            val rel = appUpdate.availableRelease ?: return false
            return rel.versionName != preferences.ignoredUpdateVersion
        }
}

private data class SettingsLedgerMeta(
    val accounts: List<AccountModel>,
    val categories: List<CategoryModel>,
    val importBatches: List<ImportBatchEntity>,
    val hasDemoData: Boolean
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val preferencesRepository: UserPreferencesRepository,
    private val ledgerRepository: LedgerRepository,
    private val backupManager: BackupManager,
    private val webDavRepository: WebDavBackupRepository,
    private val appUpdateRepository: AppUpdateRepository
) : ViewModel() {

    private val bannerFlow = MutableStateFlow<String?>(null)
    private val webDavActionFlow = MutableStateFlow(WebDavUiState())
    private val externalImportFlow = MutableStateFlow(ExternalImportUiState())
    private val backupRestoreFlow = MutableStateFlow(BackupRestoreUiState())
    private val appUpdateFlow = MutableStateFlow(AppUpdateUiState())

    private var autoCheckAttemptedThisSession = false
    private var apkDownloadJob: Job? = null

    init {
        refreshSafetySnapshotMeta()
        viewModelScope.launch {
            appUpdateRepository.cleanupStaleCachedApks(BuildConfig.VERSION_NAME)
        }
    }

    private val combinedWebDavFlow = combine(
        webDavRepository.configFlow,
        webDavActionFlow
    ) { cfg, actionState ->
        actionState.copy(config = cfg)
    }

    private val ledgerMetaFlow = combine(
        ledgerRepository.observeAccounts(),
        ledgerRepository.observeCategories(),
        ledgerRepository.observeImportBatches(),
        ledgerRepository.observeHasDemoData()
    ) { accounts, categories, batches, hasDemoData ->
        SettingsLedgerMeta(
            accounts = accounts,
            categories = categories,
            importBatches = batches,
            hasDemoData = hasDemoData
        )
    }

    private val primarySettingsFlow = combine(
        preferencesRepository.preferencesFlow,
        ledgerMetaFlow,
        combinedWebDavFlow,
        backupRestoreFlow
    ) { prefs, meta, webDav, restoreState ->
        SettingsPrimaryBundle(prefs, meta, webDav, restoreState)
    }

    private data class SettingsPrimaryBundle(
        val prefs: UserPreferences,
        val meta: SettingsLedgerMeta,
        val webDav: WebDavUiState,
        val restore: BackupRestoreUiState
    )

    val uiState: StateFlow<SettingsUiState> = combine(
        primarySettingsFlow,
        externalImportFlow,
        appUpdateFlow,
        DreamLogger.entries,
        bannerFlow
    ) { primary, importState, updateState, logs, banner ->
        SettingsUiState(
            preferences = primary.prefs,
            accounts = primary.meta.accounts,
            categories = primary.meta.categories,
            importBatches = primary.meta.importBatches,
            hasDemoData = primary.meta.hasDemoData,
            webDav = primary.webDav,
            externalImport = importState,
            backupRestore = primary.restore,
            appUpdate = updateState,
            logEntries = logs,
            statusBanner = banner
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = SettingsUiState()
    )

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            preferencesRepository.setThemeMode(mode)
            DreamLogger.i("Settings", "Theme -> ${mode.name}")
        }
    }

    fun setMonetEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setMonetEnabled(enabled)
            DreamLogger.i("Settings", "MonetEnabled -> $enabled")
        }
    }

    fun setMonetKeyColorArgb(argb: Long) {
        viewModelScope.launch {
            preferencesRepository.setMonetKeyColorArgb(argb)
            DreamLogger.i("Settings", "MonetKeyColor -> 0x${argb.toString(16)}")
        }
    }

    fun setMonetPaletteStyle(style: DreamPaletteStyle) {
        viewModelScope.launch {
            preferencesRepository.setMonetPaletteStyle(style)
            DreamLogger.i("Settings", "MonetPalette -> ${style.name}")
        }
    }

    fun setMonetColorSpec(spec: DreamColorSpec) {
        viewModelScope.launch {
            preferencesRepository.setMonetColorSpec(spec)
            DreamLogger.i("Settings", "MonetSpec -> ${spec.name}")
        }
    }

    fun setGlassMode(mode: GlassMode) {
        viewModelScope.launch {
            preferencesRepository.setGlassMode(mode)
            DreamLogger.i("Settings", "GlassMode -> ${mode.name}")
        }
    }

    fun setHighRefreshRate(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setHighRefreshRateEnabled(enabled)
            DreamLogger.i("Settings", "HighRefreshRate -> $enabled")
        }
    }

    fun setShowFpsHud(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setShowFpsHud(enabled) }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setHapticsEnabled(enabled)
            DreamLogger.i("Settings", "ControlHaptics -> $enabled")
        }
    }

    fun setScrollEndHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setScrollEndHapticsEnabled(enabled)
            DreamLogger.i("Settings", "ScrollEndHaptics -> $enabled")
        }
    }

    fun setVerboseDebugLog(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setVerboseDebugLogEnabled(enabled)
            DreamLogger.setVerboseEnabled(enabled)
            DreamLogger.i("Diagnostics", "Verbose debug log -> $enabled", alwaysRecord = true)
        }
    }

    fun setCurrencySymbol(symbol: String) {
        viewModelScope.launch { preferencesRepository.setCurrencySymbol(symbol) }
    }

    fun setOnboardingCompleted(completed: Boolean) {
        viewModelScope.launch { preferencesRepository.setOnboardingCompleted(completed) }
    }

    fun setSubPageTransitionStyle(style: SubPageTransitionStyle) {
        viewModelScope.launch {
            preferencesRepository.setSubPageTransitionStyle(style)
            DreamLogger.i("Settings", "SubPageTransition -> ${style.name}")
        }
    }

    fun setMonthlyBudgetCents(cents: Long) {
        viewModelScope.launch {
            preferencesRepository.setMonthlyBudgetCents(cents.coerceAtLeast(0L))
            bannerFlow.value = if (cents > 0L) "已更新每月默认预算" else "已关闭月度预算提醒"
        }
    }

    fun addCustomCategory(
        name: String,
        type: TransactionType,
        iconKey: String,
        colorArgb: Long
    ) {
        viewModelScope.launch {
            runCatching {
                ledgerRepository.addCustomCategory(name, type, iconKey, colorArgb)
            }.onSuccess {
                bannerFlow.value = "已添加分类「$name」"
            }.onFailure {
                DreamLogger.w("Settings", "Add category failed", it)
                bannerFlow.value = it.message ?: "添加分类失败"
            }
        }
    }

    fun deleteCustomCategory(category: CategoryModel) {
        viewModelScope.launch {
            ledgerRepository.deleteCustomCategory(category.id)
            bannerFlow.value = "已删除自定义分类「${category.name}」"
        }
    }

    fun loadDemoData() {
        viewModelScope.launch {
            runCatching {
                ledgerRepository.loadDemoData()
            }.onSuccess { inserted ->
                if (inserted > 0) {
                    DreamLogger.i("Settings", "Loaded reversible demo batch ($inserted tx)", alwaysRecord = true)
                    bannerFlow.value = "已加载 $inserted 笔演示账单（可随时在设置中无损撤回）"
                } else {
                    bannerFlow.value = "演示账单已加载，无需重复添加"
                }
            }.onFailure { err ->
                DreamLogger.e("Settings", "Load demo batch failed", err)
                bannerFlow.value = "加载演示数据失败：${err.message}"
            }
        }
    }

    fun undoDemoData() {
        viewModelScope.launch {
            runCatching {
                ledgerRepository.undoDemoData()
            }.onSuccess { removed ->
                if (removed > 0) {
                    DreamLogger.i("Settings", "Undid demo batch ($removed tx)", alwaysRecord = true)
                    bannerFlow.value = "已无损撤回 $removed 笔演示账单并还原对应余额"
                } else {
                    bannerFlow.value = "当前没有可撤回的演示账单"
                }
            }.onFailure { err ->
                DreamLogger.e("Settings", "Undo demo batch failed", err)
                bannerFlow.value = "撤回演示数据失败：${err.message}"
            }
        }
    }

    private var isClearingLedger = false

    fun clearDemoTransactions() {
        if (isClearingLedger) return
        isClearingLedger = true
        viewModelScope.launch {
            try {
                val cleared = runCatching {
                    val summary = backupManager.getCurrentLedgerSummary()
                    if (!summary.hasDataToClear) {
                        return@runCatching false
                    }
                    backupManager.createSafetySnapshotOrThrow()
                    ledgerRepository.clearAllTransactionsAndResetBalances()
                    true
                }
                cleared.onSuccess { didClear ->
                    if (!didClear) {
                        DreamLogger.i(
                            "Settings",
                            "Skipped clearAllTransactionsAndResetBalances because ledger is already empty",
                            alwaysRecord = true
                        )
                        bannerFlow.value = "当前账本已是空的，无需重复清空"
                    } else {
                        val snapshotMeta = backupManager.getSafetySnapshotMeta()
                        backupRestoreFlow.update { it.copy(safetySnapshot = snapshotMeta) }
                        DreamLogger.i(
                            "Settings",
                            "Cleared all transactions and reset balances (preClearSnapshot=true)",
                            alwaysRecord = true
                        )
                        bannerFlow.value = "已清空全部账单并归零余额（清空前已自动留存安全快照，可随时回滚）"
                    }
                }.onFailure { err ->
                    DreamLogger.e("Settings", "Clear all transactions aborted", err)
                    bannerFlow.value = "清空已中止：${err.message ?: "无法创建安全快照，原账本未受影响"}"
                }
            } finally {
                isClearingLedger = false
            }
        }
    }

    fun deleteSafetySnapshot() {
        viewModelScope.launch {
            runCatching {
                backupManager.deleteSafetySnapshot()
            }.onSuccess {
                backupRestoreFlow.value = BackupRestoreUiState(safetySnapshot = null)
                bannerFlow.value = "已删除本地安全快照"
            }.onFailure { err ->
                DreamLogger.e("Backup", "Failed to delete safety snapshot", err)
                bannerFlow.value = "删除安全快照失败：${err.message ?: "磁盘异常"}"
            }
        }
    }

    fun refreshSafetySnapshotMeta() {
        viewModelScope.launch {
            val meta = backupManager.getSafetySnapshotMeta()
            backupRestoreFlow.update { it.copy(safetySnapshot = meta) }
        }
    }

    suspend fun exportBackupJson(): Result<String> = runCatching {
        backupManager.exportToJson()
    }.onFailure { err ->
        DreamLogger.e("Backup", "Local JSON serialization failed", err)
    }

    fun onLocalBackupExportWritten(byteCount: Int) {
        DreamLogger.i("Backup", "Exported local JSON backup ($byteCount bytes written)", alwaysRecord = true)
        bannerFlow.value = "JSON 备份已成功写入并导出"
    }

    fun onLocalBackupExportFailed(err: Throwable) {
        DreamLogger.e("Backup", "Local JSON file write failed", err)
        bannerFlow.value = "导出失败：${err.message ?: "无法写入目标文件"}"
    }

    fun prepareLocalBackupRestore(rawJson: String, fileName: String) {
        viewModelScope.launch {
            backupRestoreFlow.update {
                it.copy(
                    isPreparing = true,
                    preview = null,
                    fromWebDav = false,
                    errorMessage = null
                )
            }
            runCatching {
                backupManager.inspectBackup(
                    rawJson = rawJson,
                    sourceLabel = "本地文件：$fileName",
                    isSafetySnapshot = false
                )
            }.onSuccess { preview ->
                backupRestoreFlow.update {
                    it.copy(
                        isPreparing = false,
                        preview = preview,
                        fromWebDav = false,
                        errorMessage = null
                    )
                }
            }.onFailure { err ->
                DreamLogger.e("Backup", "Local backup inspection failed", err)
                backupRestoreFlow.update {
                    it.copy(
                        isPreparing = false,
                        preview = null,
                        fromWebDav = false,
                        errorMessage = "无法解析备份文件：${err.message ?: "JSON 格式无效或版本不受支持"}"
                    )
                }
            }
        }
    }

    fun prepareSafetySnapshotRollback() {
        viewModelScope.launch {
            backupRestoreFlow.update {
                it.copy(
                    isPreparing = true,
                    preview = null,
                    fromWebDav = false,
                    errorMessage = null
                )
            }
            runCatching {
                backupManager.inspectSafetySnapshot()
            }.onSuccess { preview ->
                backupRestoreFlow.update {
                    it.copy(
                        isPreparing = false,
                        preview = preview,
                        fromWebDav = false,
                        errorMessage = null
                    )
                }
            }.onFailure { err ->
                DreamLogger.e("Backup", "Safety snapshot inspection failed", err)
                backupRestoreFlow.update {
                    it.copy(
                        isPreparing = false,
                        preview = null,
                        fromWebDav = false,
                        errorMessage = err.message ?: "无法读取安全快照"
                    )
                }
            }
        }
    }

    fun dismissBackupRestoreDialog() {
        backupRestoreFlow.update {
            if (it.isRestoring) it
            else it.copy(
                isPreparing = false,
                preview = null,
                fromWebDav = false,
                errorMessage = null
            )
        }
    }

    fun confirmBackupRestore(allowEmptyTransactions: Boolean, onCompleted: () -> Unit = {}) {
        val current = backupRestoreFlow.value
        val preview = current.preview ?: return
        if (current.isRestoring || !preview.canProceed) return

        viewModelScope.launch {
            backupRestoreFlow.update { it.copy(isRestoring = true, errorMessage = null) }
            val hadCurrentData = preview.currentSummary.hasDataToClear
            runCatching {
                val count = backupManager.importFromJson(
                    rawJson = preview.rawJson,
                    allowEmptyTransactions = allowEmptyTransactions,
                    createSafetySnapshot = true
                )
                if (current.fromWebDav) {
                    webDavRepository.markSyncedNow()
                }
                count
            }.onSuccess { count ->
                val snapshotMeta = backupManager.getSafetySnapshotMeta()
                backupRestoreFlow.value = BackupRestoreUiState(safetySnapshot = snapshotMeta)
                if (current.fromWebDav) {
                    val snapNote = if (hadCurrentData) "（恢复前已本地留存安全快照）" else ""
                    webDavActionFlow.update {
                        it.copy(
                            isBusy = false,
                            message = "已成功恢复 $count 笔账单$snapNote",
                            isError = false
                        )
                    }
                    DreamLogger.i("WebDAV", "Restored cloud backup ($count tx)", alwaysRecord = true)
                    bannerFlow.value = "云端备份恢复成功，共还原 $count 笔账单$snapNote"
                } else if (preview.isSafetySnapshot) {
                    val swapNote = if (hadCurrentData) "（回滚前账本已反向存为新安全快照，可再次回滚撤回）" else ""
                    DreamLogger.i("Backup", "Rolled back safety snapshot ($count tx)", alwaysRecord = true)
                    bannerFlow.value = "已从安全快照回滚账本，共还原 $count 笔账单$swapNote"
                } else {
                    val snapNote = if (hadCurrentData) "（已自动留存恢复前安全快照）" else ""
                    DreamLogger.i("Backup", "Restored local JSON backup ($count tx)", alwaysRecord = true)
                    bannerFlow.value = "备份恢复成功，共还原 $count 笔账单$snapNote"
                }
                onCompleted()
            }.onFailure { err ->
                DreamLogger.e("Backup", "Backup restore aborted/failed", err)
                backupRestoreFlow.update {
                    it.copy(
                        isRestoring = false,
                        errorMessage = err.message ?: "恢复失败，原账本未受影响"
                    )
                }
            }
        }
    }

    // ---- WebDAV Cloud Backup & Restore ----

    fun saveAndTestWebDav(
        serverUrl: String,
        remoteDir: String,
        username: String,
        password: String
    ) {
        viewModelScope.launch {
            webDavActionFlow.update { it.copy(isBusy = true, message = "正在连接并校验目录...", isError = false) }
            runCatching {
                webDavRepository.saveConfig(serverUrl, remoteDir, username, password)
                val testCfg = WebDavConfig(
                    serverUrl = serverUrl.trim(),
                    remoteDir = remoteDir.trim().ifEmpty { "DreamLedger" },
                    username = username.trim(),
                    password = password
                )
                webDavRepository.testConnection(testCfg)
                webDavRepository.listRemoteBackups()
            }.onSuccess { files ->
                webDavActionFlow.update {
                    it.copy(
                        isBusy = false,
                        remoteFiles = files,
                        message = "连接成功！远端共有 ${files.size} 份备份",
                        isError = false
                    )
                }
            }.onFailure { err ->
                DreamLogger.e("WebDAV", "Connection test failed", err)
                webDavActionFlow.update {
                    it.copy(
                        isBusy = false,
                        message = err.message ?: "连接失败，请检查地址与账号密码",
                        isError = true
                    )
                }
            }
        }
    }

    fun uploadWebDavBackup(
        serverUrl: String,
        remoteDir: String,
        username: String,
        password: String
    ) {
        viewModelScope.launch {
            webDavActionFlow.update { it.copy(isBusy = true, message = "正在上传备份到 WebDAV...", isError = false) }
            runCatching {
                webDavRepository.saveConfig(serverUrl, remoteDir, username, password)
                val fileName = webDavRepository.uploadBackupNow()
                val files = webDavRepository.listRemoteBackups()
                fileName to files
            }.onSuccess { (fileName, files) ->
                webDavActionFlow.update {
                    it.copy(
                        isBusy = false,
                        remoteFiles = files,
                        message = "上传成功：$fileName",
                        isError = false
                    )
                }
                bannerFlow.value = "WebDAV 备份成功：$fileName"
            }.onFailure { err ->
                DreamLogger.e("WebDAV", "Upload failed", err)
                webDavActionFlow.update {
                    it.copy(
                        isBusy = false,
                        message = err.message ?: "上传失败",
                        isError = true
                    )
                }
            }
        }
    }

    fun refreshWebDavBackups() {
        viewModelScope.launch {
            webDavActionFlow.update { it.copy(isBusy = true, message = "正在获取云端备份列表...", isError = false) }
            runCatching {
                webDavRepository.listRemoteBackups()
            }.onSuccess { files ->
                webDavActionFlow.update {
                    it.copy(
                        isBusy = false,
                        remoteFiles = files,
                        message = if (files.isEmpty()) "云端目录暂无备份文件" else "共找到 ${files.size} 份云端备份",
                        isError = false
                    )
                }
            }.onFailure { err ->
                DreamLogger.e("WebDAV", "List backups failed", err)
                webDavActionFlow.update {
                    it.copy(
                        isBusy = false,
                        message = err.message ?: "拉取备份列表失败",
                        isError = true
                    )
                }
            }
        }
    }

    fun prepareWebDavBackupRestore(file: WebDavBackupFile, onPreviewReady: () -> Unit) {
        viewModelScope.launch {
            webDavActionFlow.update { it.copy(isBusy = true, message = "正在下载并校验 ${file.fileName}...", isError = false) }
            runCatching {
                webDavRepository.inspectRemoteBackup(file)
            }.onSuccess { preview ->
                webDavActionFlow.update {
                    it.copy(
                        isBusy = false,
                        message = "已获取 ${file.fileName} 预览，请确认后恢复",
                        isError = false
                    )
                }
                backupRestoreFlow.update {
                    it.copy(
                        isPreparing = false,
                        preview = preview,
                        fromWebDav = true,
                        errorMessage = null
                    )
                }
                onPreviewReady()
            }.onFailure { err ->
                DreamLogger.e("WebDAV", "Download/inspect failed for ${file.fileName}", err)
                webDavActionFlow.update {
                    it.copy(
                        isBusy = false,
                        message = err.message ?: "下载或校验云端备份失败",
                        isError = true
                    )
                }
            }
        }
    }

    // ---- External WeChat / Alipay Bill Import, Interactive Preview & Batch Undo ----

    fun parseExternalBillFile(bytes: ByteArray, fileName: String) {
        viewModelScope.launch {
            externalImportFlow.value = ExternalImportUiState(isParsing = true)
            runCatching {
                withContext(Dispatchers.Default) {
                    val accounts = ledgerRepository.getAccountsSnapshot()
                    val categories = ledgerRepository.getCategoriesSnapshot()
                    val existing = ledgerRepository.getExistingBillSignatures()
                    val merchantRules = ledgerRepository.getMerchantCategoryRules()
                    ExternalBillImporter.parseBytes(
                        bytes = bytes,
                        fileName = fileName,
                        accounts = accounts,
                        categories = categories,
                        existingSignatures = existing,
                        merchantRules = merchantRules
                    )
                }
            }.onSuccess { preview ->
                DreamLogger.i(
                    "BillImport",
                    "Parsed ${preview.platform.name}: new=${preview.importableItems.size}, dup=${preview.duplicateCount}, suspect=${preview.suspectedDuplicateCount}, neutral=${preview.neutralSkippedCount}, refundAdj=${preview.refundAdjustedCount}",
                    alwaysRecord = true
                )
                externalImportFlow.value = ExternalImportUiState(preview = preview)
            }.onFailure { err ->
                DreamLogger.e("BillImport", "Failed to parse external bill file", err)
                externalImportFlow.value = ExternalImportUiState(
                    errorMessage = err.message ?: "无法解析该账单文件"
                )
            }
        }
    }

    fun updatePreviewItemCategory(itemId: String, category: CategoryModel) {
        externalImportFlow.update { current ->
            val preview = current.preview ?: return@update current
            val target = preview.items.firstOrNull { it.id == itemId } ?: return@update current
            val updatedItems = preview.items.map { item ->
                val sameMerchant = target.merchantKey.isNotBlank() &&
                    item.merchantKey == target.merchantKey &&
                    item.type == category.type &&
                    item.status == ExternalBillRowStatus.IMPORTABLE
                if (item.id == itemId || sameMerchant) {
                    item.copy(
                        categoryId = category.id,
                        categoryName = category.name,
                        categoryIconKey = category.iconKey,
                        categoryColorArgb = category.colorArgb,
                        needsCategoryReview = false,
                        userEditedCategory = true
                    )
                } else {
                    item
                }
            }
            current.copy(preview = preview.copy(items = updatedItems))
        }
    }

    fun updatePreviewItemAccount(itemId: String, account: AccountModel) {
        externalImportFlow.update { current ->
            val preview = current.preview ?: return@update current
            val updatedItems = preview.items.map { item ->
                if (item.id == itemId) {
                    item.copy(
                        accountId = account.id,
                        accountName = account.name
                    )
                } else {
                    item
                }
            }
            current.copy(preview = preview.copy(items = updatedItems))
        }
    }

    fun toggleSuspectedDuplicate(itemId: String) {
        externalImportFlow.update { current ->
            val preview = current.preview ?: return@update current
            val updatedItems = preview.items.map { item ->
                if (item.id != itemId) item
                else when (item.status) {
                    ExternalBillRowStatus.SUSPECTED_DUPLICATE -> item.copy(
                        status = ExternalBillRowStatus.IMPORTABLE,
                        statusReason = "已手动确认导入"
                    )
                    ExternalBillRowStatus.IMPORTABLE -> item.copy(
                        status = ExternalBillRowStatus.SUSPECTED_DUPLICATE,
                        statusReason = "已手动跳过（不导入）"
                    )
                    else -> item
                }
            }
            current.copy(preview = preview.copy(items = updatedItems))
        }
    }

    fun setExternalImportUpdateBalances(enabled: Boolean) {
        externalImportFlow.update { it.copy(updateAccountBalances = enabled) }
    }

    fun confirmExternalBillImport(onCompleted: () -> Unit) {
        val currentState = externalImportFlow.value
        if (currentState.isImporting) return
        val preview = currentState.preview ?: return
        if (preview.importableItems.isEmpty()) return
        val updateBalances = currentState.updateAccountBalances
        viewModelScope.launch {
            externalImportFlow.update { it.copy(isImporting = true, errorMessage = null) }
            runCatching {
                ledgerRepository.importExternalBatch(
                    platform = preview.platform,
                    fileName = preview.fileName,
                    items = preview.items,
                    updateAccountBalances = updateBalances
                )
            }.onSuccess { insertedCount ->
                DreamLogger.i(
                    "BillImport",
                    "Committed batch from ${preview.platform.name} ($insertedCount inserted, updateBalances=$updateBalances)",
                    alwaysRecord = true
                )
                externalImportFlow.value = ExternalImportUiState()
                bannerFlow.value = if (insertedCount > 0) {
                    val balanceHint = if (updateBalances) "已同步更新账户余额" else "未改动现有资产余额"
                    "已导入 ${preview.platform.label} 共 $insertedCount 笔（$balanceHint）"
                } else {
                    "全部账单均已存在，未新增重复记录"
                }
                onCompleted()
            }.onFailure { err ->
                DreamLogger.e("BillImport", "Batch commit failed during bill import", err)
                externalImportFlow.update {
                    it.copy(isImporting = false, errorMessage = err.message ?: "写入账单失败")
                }
            }
        }
    }

    fun undoImportBatch(batch: ImportBatchEntity) {
        viewModelScope.launch {
            runCatching {
                ledgerRepository.undoImportBatch(batch.batchId)
            }.onSuccess { result ->
                DreamLogger.i(
                    "BillImport",
                    "Undid batch ${batch.batchId} (${result.removedCount} tx removed, rolledBackBalances=${result.rolledBackBalances})",
                    alwaysRecord = true
                )
                val suffix = if (result.rolledBackBalances) "并回滚账户余额" else "（原资产余额未受影响）"
                bannerFlow.value = "已整批撤销「${batch.fileName}」共 ${result.removedCount} 笔账单$suffix"
            }.onFailure { err ->
                DreamLogger.e("BillImport", "Batch undo failed for ${batch.batchId}", err)
                bannerFlow.value = "撤销失败：${err.message}"
            }
        }
    }

    fun clearExternalImportState() {
        externalImportFlow.value = ExternalImportUiState()
    }

    // ---- In-App Update Check & Verified APK Installation ----

    fun setAutoUpdateCheckMode(mode: AutoUpdateCheckMode) {
        viewModelScope.launch {
            preferencesRepository.setAutoUpdateCheckMode(mode)
            DreamLogger.i("Update", "AutoUpdateCheckMode -> ${mode.name}")
        }
    }

    fun setReceivePreReleaseUpdates(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setReceivePreReleaseUpdates(enabled)
            appUpdateFlow.update {
                if (it.isDownloading) it
                else it.copy(
                    availableRelease = null,
                    statusMessage = null,
                    isError = false,
                    errorKind = null,
                    downloadedApkPath = null,
                    downloadedSha256 = null,
                    downloadedSha256Verified = false
                )
            }
            DreamLogger.i("Update", "ReceivePreReleaseUpdates -> $enabled")
        }
    }

    /**
     * Background check invoked once per cold start after the initial frame settles.
     * Respects [UserPreferences.autoUpdateCheckMode]:
     * - [AutoUpdateCheckMode.OFF]: zero network requests
     * - [AutoUpdateCheckMode.BADGE_ONLY]: lights up Settings dock dot + Settings top card silently
     * - [AutoUpdateCheckMode.POPUP_DIALOG]: also opens the update dialog when a non-ignored update exists
     */
    fun maybeAutoCheckUpdates() {
        if (autoCheckAttemptedThisSession) return
        autoCheckAttemptedThisSession = true
        viewModelScope.launch {
            delay(1_500L)
            val prefs = preferencesRepository.preferencesFlow.first()
            val mode = prefs.autoUpdateCheckMode
            if (mode == AutoUpdateCheckMode.OFF) return@launch

            val cacheMeta = preferencesRepository.getUpdateCheckCacheMeta()
            val now = System.currentTimeMillis()
            if (cacheMeta.lastCheckedAtMs > 0L && now - cacheMeta.lastCheckedAtMs < AUTO_CHECK_COOLDOWN_MS) {
                return@launch
            }

            when (
                val result = appUpdateRepository.checkForUpdates(
                    includePreReleases = prefs.receivePreReleaseUpdates,
                    cachedEtag = cacheMeta.etag,
                    useConditionalEtag = !cacheMeta.etag.isNullOrBlank()
                )
            ) {
                is UpdateCheckResult.UpdateAvailable -> {
                    // Clear ETag while an update is pending so future cold starts still retrieve release details
                    preferencesRepository.saveUpdateCheckCacheMeta(now, null)
                    val isIgnored = prefs.ignoredUpdateVersion.equals(result.release.versionName, ignoreCase = true)
                    val shouldPopup = (mode == AutoUpdateCheckMode.POPUP_DIALOG) && !isIgnored
                    appUpdateFlow.update {
                        it.copy(
                            availableRelease = result.release,
                            statusMessage = "发现新版本 v${result.release.versionName}",
                            isError = false,
                            errorKind = null,
                            showDialog = if (shouldPopup) true else it.showDialog
                        )
                    }
                }
                is UpdateCheckResult.UpToDate -> {
                    preferencesRepository.saveUpdateCheckCacheMeta(now, result.etag)
                    appUpdateFlow.update {
                        it.copy(
                            availableRelease = null,
                            statusMessage = null,
                            isError = false,
                            errorKind = null
                        )
                    }
                }
                UpdateCheckResult.NotModified -> {
                    preferencesRepository.saveUpdateCheckCacheMeta(now, cacheMeta.etag)
                }
                is UpdateCheckResult.Error -> {
                    // Stay completely silent on background check failures
                }
            }
        }
    }

    fun checkForUpdatesManually() {
        val current = appUpdateFlow.value
        if (current.isChecking) return
        if (current.isDownloading && current.availableRelease != null) {
            appUpdateFlow.update { it.copy(showDialog = true) }
            return
        }

        viewModelScope.launch {
            val prefs = preferencesRepository.preferencesFlow.first()
            appUpdateFlow.update {
                it.copy(
                    isChecking = true,
                    statusMessage = "正在检查 GitHub 最新版本...",
                    isError = false,
                    errorKind = null,
                    downloadErrorMessage = null,
                    needsInstallPermissionHint = false
                )
            }

            val now = System.currentTimeMillis()
            when (
                val result = appUpdateRepository.checkForUpdates(
                    includePreReleases = prefs.receivePreReleaseUpdates,
                    cachedEtag = null,
                    useConditionalEtag = false
                )
            ) {
                is UpdateCheckResult.UpdateAvailable -> {
                    preferencesRepository.saveUpdateCheckCacheMeta(now, null)
                    val sameRelease = appUpdateFlow.value.availableRelease?.tagName == result.release.tagName
                    appUpdateFlow.update {
                        it.copy(
                            isChecking = false,
                            availableRelease = result.release,
                            statusMessage = "发现新版本 v${result.release.versionName}",
                            isError = false,
                            errorKind = null,
                            showDialog = true,
                            downloadedApkPath = if (sameRelease) it.downloadedApkPath else null,
                            downloadedSha256 = if (sameRelease) it.downloadedSha256 else null,
                            downloadedSha256Verified = if (sameRelease) it.downloadedSha256Verified else false,
                            downloadErrorMessage = null,
                            needsInstallPermissionHint = false
                        )
                    }
                }
                is UpdateCheckResult.UpToDate -> {
                    preferencesRepository.saveUpdateCheckCacheMeta(now, result.etag)
                    val msg = "当前已是最新版本（v${result.currentVersion}）"
                    appUpdateFlow.update {
                        it.copy(
                            isChecking = false,
                            availableRelease = null,
                            statusMessage = msg,
                            isError = false,
                            errorKind = null,
                            showDialog = false
                        )
                    }
                    bannerFlow.value = msg
                }
                UpdateCheckResult.NotModified -> {
                    preferencesRepository.saveUpdateCheckCacheMeta(now, null)
                    appUpdateFlow.update { it.copy(isChecking = false) }
                }
                is UpdateCheckResult.Error -> {
                    appUpdateFlow.update {
                        it.copy(
                            isChecking = false,
                            statusMessage = result.message,
                            isError = true,
                            errorKind = result.kind,
                            showDialog = true
                        )
                    }
                }
            }
        }
    }

    fun openUpdateDialog() {
        val state = appUpdateFlow.value
        if (state.availableRelease != null || state.isError) {
            appUpdateFlow.update { it.copy(showDialog = true) }
        } else {
            checkForUpdatesManually()
        }
    }

    fun dismissUpdateDialog() {
        appUpdateFlow.update { it.copy(showDialog = false) }
    }

    fun ignoreAvailableUpdate() {
        val release = appUpdateFlow.value.availableRelease ?: return
        viewModelScope.launch {
            preferencesRepository.setIgnoredUpdateVersion(release.versionName)
            appUpdateRepository.clearAllCachedApks()
            appUpdateFlow.update {
                it.copy(
                    showDialog = false,
                    downloadedApkPath = null,
                    downloadedSha256 = null,
                    downloadedSha256Verified = false,
                    needsInstallPermissionHint = false,
                    statusMessage = "已忽略 v${release.versionName}（下次可手动检查重新获取）"
                )
            }
            bannerFlow.value = "已忽略 v${release.versionName} 提醒"
        }
    }

    fun startApkDownloadAndVerify(onReadyToInstall: (File) -> Unit) {
        val release = appUpdateFlow.value.availableRelease ?: return
        if (appUpdateFlow.value.isDownloading) return

        // Reuse cached APK only when previously verified AND still matching this release's expected digest
        val currentUpdate = appUpdateFlow.value
        val existingPath = currentUpdate.downloadedApkPath
        val cachedVerified = currentUpdate.downloadedSha256Verified &&
            !currentUpdate.downloadedSha256.isNullOrBlank() &&
            !release.expectedSha256.isNullOrBlank() &&
            currentUpdate.downloadedSha256.equals(release.expectedSha256, ignoreCase = true)
        if (cachedVerified && !existingPath.isNullOrBlank()) {
            val file = File(existingPath)
            if (file.isFile && file.length() > 0L) {
                appUpdateFlow.update { it.copy(needsInstallPermissionHint = false, downloadErrorMessage = null) }
                onReadyToInstall(file)
                return
            }
        }

        apkDownloadJob?.cancel()
        apkDownloadJob = viewModelScope.launch {
            appUpdateFlow.update {
                it.copy(
                    isDownloading = true,
                    downloadProgress = null,
                    downloadErrorMessage = null,
                    needsInstallPermissionHint = false
                )
            }
            try {
                val result = appUpdateRepository.downloadAndVerifyApk(
                    release = release,
                    onProgress = { progress ->
                        appUpdateFlow.update { it.copy(downloadProgress = progress) }
                    }
                )
                result.onSuccess { outcome ->
                    if (!outcome.sha256Verified) {
                        appUpdateFlow.update {
                            it.copy(
                                isDownloading = false,
                                downloadedApkPath = null,
                                downloadedSha256 = null,
                                downloadedSha256Verified = false,
                                downloadErrorMessage = "安装包尚未通过官方 SHA-256 校验，已拦截自动安装，请重试或前往发布页下载。"
                            )
                        }
                        return@onSuccess
                    }
                    appUpdateFlow.update {
                        it.copy(
                            isDownloading = false,
                            downloadedApkPath = outcome.apkFile.absolutePath,
                            downloadedSha256 = outcome.actualSha256,
                            downloadedSha256Verified = true,
                            downloadErrorMessage = null
                        )
                    }
                    onReadyToInstall(outcome.apkFile)
                }.onFailure { err ->
                    appUpdateFlow.update {
                        it.copy(
                            isDownloading = false,
                            downloadProgress = null,
                            downloadedApkPath = null,
                            downloadedSha256 = null,
                            downloadedSha256Verified = false,
                            downloadErrorMessage = err.message ?: "下载或校验安装包失败，可尝试通过浏览器下载"
                        )
                    }
                }
            } catch (e: CancellationException) {
                appUpdateFlow.update {
                    it.copy(
                        isDownloading = false,
                        downloadProgress = null
                    )
                }
                throw e
            }
        }
    }

    fun cancelApkDownload() {
        apkDownloadJob?.cancel()
        apkDownloadJob = null
        appUpdateFlow.update {
            it.copy(
                isDownloading = false,
                downloadProgress = null,
                downloadErrorMessage = null
            )
        }
    }

    fun setNeedsInstallPermissionHint(needsPermission: Boolean) {
        appUpdateFlow.update { it.copy(needsInstallPermissionHint = needsPermission) }
    }

    fun setDownloadErrorMessage(message: String?) {
        appUpdateFlow.update { it.copy(downloadErrorMessage = message) }
    }

    override fun onCleared() {
        apkDownloadJob?.cancel()
    }

    // ---- Debug Log Diagnostics ----

    suspend fun exportDiagnosticLogs(): String = DreamLogger.exportLogsText()

    fun clearDiagnosticLogs() {
        viewModelScope.launch {
            DreamLogger.clearLogs()
            bannerFlow.value = "已清空诊断日志"
        }
    }

    fun showStatusMessage(message: String) {
        bannerFlow.value = message
    }

    fun consumeBanner() {
        bannerFlow.value = null
    }

    private companion object {
        const val AUTO_CHECK_COOLDOWN_MS = 10L * 60L * 1000L
    }
}
