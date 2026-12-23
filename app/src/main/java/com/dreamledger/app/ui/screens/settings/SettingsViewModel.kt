package com.dreamledger.app.ui.screens.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dreamledger.app.data.backup.BackupManager
import com.dreamledger.app.data.preferences.UserPreferencesRepository
import com.dreamledger.app.data.repository.LedgerRepository
import com.dreamledger.app.domain.model.CategoryModel
import com.dreamledger.app.domain.model.GlassMode
import com.dreamledger.app.domain.model.ThemeMode
import com.dreamledger.app.domain.model.TransactionType
import com.dreamledger.app.domain.model.UserPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class SettingsUiState(
    val preferences: UserPreferences = UserPreferences(),
    val categories: List<CategoryModel> = emptyList(),
    val statusBanner: String? = null
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val preferencesRepository: UserPreferencesRepository,
    private val ledgerRepository: LedgerRepository,
    private val backupManager: BackupManager
) : ViewModel() {

    private val bannerFlow = MutableStateFlow<String?>(null)

    val uiState: StateFlow<SettingsUiState> = combine(
        preferencesRepository.preferencesFlow,
        ledgerRepository.observeCategories(),
        bannerFlow
    ) { prefs, categories, banner ->
        SettingsUiState(
            preferences = prefs,
            categories = categories,
            statusBanner = banner
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = SettingsUiState()
    )

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferencesRepository.setThemeMode(mode) }
    }

    fun setGlassMode(mode: GlassMode) {
        viewModelScope.launch { preferencesRepository.setGlassMode(mode) }
    }

    fun setHighRefreshRate(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setHighRefreshRateEnabled(enabled) }
    }

    fun setShowFpsHud(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setShowFpsHud(enabled) }
    }

    fun setCurrencySymbol(symbol: String) {
        viewModelScope.launch { preferencesRepository.setCurrencySymbol(symbol) }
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

    fun clearDemoTransactions() {
        viewModelScope.launch {
            ledgerRepository.clearAllTransactionsAndResetBalances()
            bannerFlow.value = "已清空全部账单并归零账户余额"
        }
    }

    suspend fun exportBackupJson(): Result<String> = runCatching {
        backupManager.exportToJson()
    }.onSuccess {
        bannerFlow.value = "JSON 备份已生成并导出"
    }.onFailure { err ->
        bannerFlow.value = "导出失败：${err.message}"
    }

    fun importBackupJson(rawJson: String) {
        viewModelScope.launch {
            runCatching {
                backupManager.importFromJson(rawJson)
            }.onSuccess { count ->
                bannerFlow.value = "备份恢复成功，共还原 $count 笔账单"
            }.onFailure { err ->
                bannerFlow.value = "导入失败：${err.message ?: "JSON 格式无效"}"
            }
        }
    }

    fun consumeBanner() {
        bannerFlow.value = null
    }
}
