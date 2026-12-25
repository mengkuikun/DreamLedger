package com.dreamledger.app.domain.model

import androidx.compose.runtime.Immutable

enum class TransactionType {
    EXPENSE,
    INCOME,
    TRANSFER
}

enum class AccountType(val label: String, val isLiability: Boolean = false) {
    EWALLET("常用账户", isLiability = false),
    BANK("银行储蓄", isLiability = false),
    CASH("现金钱包", isLiability = false),
    CREDIT("信用账户", isLiability = true)
}

enum class ThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    LIGHT("浅色模式"),
    DARK("深色模式"),
    MONET_SYSTEM("Monet 动态取色")
}

enum class GlassMode(val label: String, val subtitle: String) {
    FULL_LIQUID("完整液态玻璃", "实时折射、模糊与高光（Android 13+）"),
    LIGHT_BLUR("轻度毛玻璃", "背景柔和模糊，更低 GPU 负载"),
    SOLID("纯净实色", "零着色器开销，极限省电高刷")
}

enum class StatsPeriod {
    MONTH,
    YEAR
}

@Immutable
data class AccountModel(
    val id: Long,
    val name: String,
    val type: AccountType,
    val balanceCents: Long,
    val creditLimitCents: Long = 0L,
    val iconKey: String,
    val accentColorArgb: Long,
    val sortOrder: Int = 0,
    val includeInNetWorth: Boolean = true,
    val createdAt: Long = 0L
)

@Immutable
data class CategoryModel(
    val id: Long,
    val name: String,
    val type: TransactionType,
    val iconKey: String,
    val colorArgb: Long,
    val sortOrder: Int = 0,
    val isSystem: Boolean = true
)

@Immutable
data class TransactionRecord(
    val id: Long,
    val type: TransactionType,
    val amountCents: Long,
    val category: CategoryModel?,
    val account: AccountModel,
    val targetAccount: AccountModel?,
    val note: String,
    val occurredAt: Long,
    val createdAt: Long
)

@Immutable
data class DailyTransactionGroup(
    val dayKey: String,
    val displayDate: String,
    val dayOfWeek: String,
    val expenseCents: Long,
    val incomeCents: Long,
    val records: List<TransactionRecord>
)

@Immutable
data class MonthlySummary(
    val year: Int,
    val month: Int,
    val expenseCents: Long,
    val incomeCents: Long,
    val netCents: Long,
    val transactionCount: Int
)

@Immutable
data class CategoryStat(
    val category: CategoryModel,
    val totalCents: Long,
    val percentage: Float,
    val count: Int
)

@Immutable
data class TrendPoint(
    val index: Int,
    val label: String,
    val amountCents: Long
)

@Immutable
data class StatsSnapshot(
    val period: StatsPeriod,
    val year: Int,
    val month: Int,
    val type: TransactionType,
    val totalCents: Long,
    val averageCents: Long,
    val transactionCount: Int,
    val trendPoints: List<TrendPoint>,
    val categoryStats: List<CategoryStat>
)

@Immutable
data class AccountGroup(
    val type: AccountType,
    val totalCents: Long,
    val accounts: List<AccountModel>
)

@Immutable
data class AssetsOverview(
    val netWorthCents: Long,
    val totalAssetsCents: Long,
    val totalLiabilitiesCents: Long,
    val accountCount: Int,
    val groups: List<AccountGroup>
)

@Immutable
data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val glassMode: GlassMode = GlassMode.FULL_LIQUID,
    val highRefreshRateEnabled: Boolean = true,
    val showFpsHud: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val scrollEndHapticsEnabled: Boolean = true,
    val verboseDebugLogEnabled: Boolean = false,
    val currencySymbol: String = "¥"
)
