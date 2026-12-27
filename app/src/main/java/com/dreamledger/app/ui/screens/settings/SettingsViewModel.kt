package com.dreamledger.app.ui.screens.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dreamledger.app.core.logging.DreamLogEntry
import com.dreamledger.app.core.logging.DreamLogger
import com.dreamledger.app.data.backup.BackupManager
import com.dreamledger.app.data.backup.WebDavBackupFile
import com.dreamledger.app.data.backup.WebDavBackupRepository
import com.dreamledger.app.data.backup.WebDavConfig
import com.dreamledger.app.data.importer.ExternalBillImportPreview
import com.dreamledger.app.data.importer.ExternalBillImporter
import com.dreamledger.app.data.importer.ExternalBillRowStatus
import com.dreamledger.app.data.local.entity.ImportBatchEntity
import com.dreamledger.app.data.preferences.UserPreferencesRepository
import com.dreamledger.app.data.repository.LedgerRepository
import com.dreamledger.app.domain.model.AccountModel
import com.dreamledger.app.domain.model.CategoryModel
import com.dreamledger.app.domain.model.DreamColorSpec
import com.dreamledger.app.domain.model.DreamPaletteStyle
import com.dreamledger.app.domain.model.GlassMode
import com.dreamledger.app.domain.model.SubPageTransitionStyle
import com.dreamledger.app.domain.model.ThemeMode
import com.dreamledger.app.domain.model.TransactionType
import com.dreamledger.app.domain.model.UserPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
data class SettingsUiState(
    val preferences: UserPreferences = UserPreferences(),
    val accounts: List<AccountModel> = emptyList(),
    val categories: List<CategoryModel> = emptyList(),
    val importBatches: List<ImportBatchEntity> = emptyList(),
    val hasDemoData: Boolean = false,
    val webDav: WebDavUiState = WebDavUiState(),
    val externalImport: ExternalImportUiState = ExternalImportUiState(),
    val logEntries: List<DreamLogEntry> = emptyList(),
    val statusBanner: String? = null
)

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
    private val webDavRepository: WebDavBackupRepository
) : ViewModel() {

    private val bannerFlow = MutableStateFlow<String?>(null)
    private val webDavActionFlow = MutableStateFlow(WebDavUiState())
    private val externalImportFlow = MutableStateFlow(ExternalImportUiState())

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
        combinedWebDavFlow
    ) { prefs, meta, webDav ->
        Triple(prefs, meta, webDav)
    }

    val uiState: StateFlow<SettingsUiState> = combine(
        primarySettingsFlow,
        externalImportFlow,
        DreamLogger.entries,
        bannerFlow
    ) { (prefs, meta, webDav), importState, logs, banner ->
        SettingsUiState(
            preferences = prefs,
            accounts = meta.accounts,
            categories = meta.categories,
            importBatches = meta.importBatches,
            hasDemoData = meta.hasDemoData,
            webDav = webDav,
            externalImport = importState,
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
            bannerFlow.value = if (cents > 0L) "已更新月度预算" else "已关闭月度预算提醒"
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

    fun clearDemoTransactions() {
        viewModelScope.launch {
            ledgerRepository.clearAllTransactionsAndResetBalances()
            DreamLogger.i("Settings", "Cleared all transactions and reset balances", alwaysRecord = true)
            bannerFlow.value = "已清空全部账单并归零账户余额"
        }
    }

    suspend fun exportBackupJson(): Result<String> = runCatching {
        backupManager.exportToJson()
    }.onSuccess {
        DreamLogger.i("Backup", "Exported local JSON backup (${it.length} chars)", alwaysRecord = true)
        bannerFlow.value = "JSON 备份已生成并导出"
    }.onFailure { err ->
        DreamLogger.e("Backup", "Local JSON export failed", err)
        bannerFlow.value = "导出失败：${err.message}"
    }

    fun importBackupJson(rawJson: String) {
        viewModelScope.launch {
            runCatching {
                backupManager.importFromJson(rawJson)
            }.onSuccess { count ->
                DreamLogger.i("Backup", "Restored local JSON backup ($count tx)", alwaysRecord = true)
                bannerFlow.value = "备份恢复成功，共还原 $count 笔账单"
            }.onFailure { err ->
                DreamLogger.e("Backup", "Local JSON restore failed", err)
                bannerFlow.value = "导入失败：${err.message ?: "JSON 格式无效"}"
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

    fun restoreWebDavBackup(file: WebDavBackupFile, onRestored: () -> Unit) {
        viewModelScope.launch {
            webDavActionFlow.update { it.copy(isBusy = true, message = "正在下载并还原 ${file.fileName}...", isError = false) }
            runCatching {
                webDavRepository.restoreFromRemote(file)
            }.onSuccess { count ->
                webDavActionFlow.update {
                    it.copy(
                        isBusy = false,
                        message = "已成功恢复 $count 笔账单（恢复前已本地留存安全快照）",
                        isError = false
                    )
                }
                bannerFlow.value = "WebDAV 恢复成功，共还原 $count 笔账单"
                onRestored()
            }.onFailure { err ->
                DreamLogger.e("WebDAV", "Restore failed for ${file.fileName}", err)
                webDavActionFlow.update {
                    it.copy(
                        isBusy = false,
                        message = err.message ?: "恢复失败",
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
                        userEditedRule = true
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
                        accountName = account.name,
                        userEditedRule = true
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
                        statusReason = "已手动确认导入（原疑似重复）"
                    )
                    ExternalBillRowStatus.IMPORTABLE -> if (item.externalTxKey == null) {
                        item.copy(
                            status = ExternalBillRowStatus.SUSPECTED_DUPLICATE,
                            statusReason = "已手动排除（疑似重复）"
                        )
                    } else {
                        item
                    }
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
}
