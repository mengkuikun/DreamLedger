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
    PREPAID("卡券储值", isLiability = false),
    CREDIT("信用账户", isLiability = true)
}

enum class ThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    LIGHT("浅色"),
    DARK("深色")
}

enum class DreamPaletteStyle(val label: String, val displayName: String) {
    TONAL_SPOT("TonalSpot", "TonalSpot（柔和色调）"),
    VIBRANT("Vibrant", "Vibrant（鲜明活力）"),
    EXPRESSIVE("Expressive", "Expressive（表现主义）"),
    NEUTRAL("Neutral", "Neutral（克制中性）"),
    FIDELITY("Fidelity", "Fidelity（高保真）"),
    CONTENT("Content", "Content（内容贴合）"),
    MONOCHROME("Monochrome", "Monochrome（极简黑白）"),
    RAINBOW("Rainbow", "Rainbow（彩虹）"),
    FRUIT_SALAD("FruitSalad", "FruitSalad（果味撞色）")
}

enum class DreamColorSpec(val label: String, val displayName: String) {
    SPEC_2021("SPEC_2021", "SPEC_2021（经典标准）"),
    SPEC_2025("SPEC_2025", "SPEC_2025（新代增强）")
}

enum class SubPageTransitionStyle(val label: String, val summary: String) {
    KERNELSU_REVEAL("整页滑出揭开", "澎湃原生整页推拉，侧滑返回完整透出上一页"),
    SCALE_PREVIEW("缩放悬浮预览", "侧滑返回时当前页圆角缩放浮起，预览底层页面"),
    OFF("关闭预测性动画", "关闭跟手预览，采用简洁直接返回")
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

enum class BudgetAlertLevel {
    HEALTHY,
    WARNING,
    EXCEEDED
}

@Immutable
data class MonthlyBudgetProgress(
    val budgetCents: Long,
    val spentCents: Long,
    val remainingCents: Long,
    val dailyAllowanceCents: Long,
    val progressRatio: Float,
    val percentageInt: Int,
    val alertLevel: BudgetAlertLevel,
    val isPastMonth: Boolean = false
)

enum class AutoUpdateCheckMode(val title: String, val summary: String) {
    BADGE_ONLY(
        "仅角标轻提示",
        "冷启动静默检查，发现新版仅在底栏设置亮圆点并在设置页顶轻提示，不打断记账"
    ),
    POPUP_DIALOG(
        "启动弹窗提醒",
        "冷启动发现未忽略的新版本时，直接在首页弹出更新提示框"
    ),
    OFF(
        "关闭（零联网）",
        "启动时不发起任何网络请求，仅在你手动点击检查更新时联网"
    )
}

enum class WalletDeckOrientation(val label: String) {
    VERTICAL("上下"),
    HORIZONTAL("左右")
}

@Immutable
data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val monetEnabled: Boolean = false,
    val monetKeyColorArgb: Long = 0L, // 0L = follow Android wallpaper Monet color
    val monetPaletteStyle: DreamPaletteStyle = DreamPaletteStyle.TONAL_SPOT,
    val monetColorSpec: DreamColorSpec = DreamColorSpec.SPEC_2021,
    val glassMode: GlassMode = GlassMode.FULL_LIQUID,
    val highRefreshRateEnabled: Boolean = true,
    val showFpsHud: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val scrollEndHapticsEnabled: Boolean = true,
    val verboseDebugLogEnabled: Boolean = false,
    val currencySymbol: String = "¥",
    val onboardingCompleted: Boolean = false,
    val monthlyBudgetCents: Long = 0L,
    val privacyMaskEnabled: Boolean = false,
    val assetsWalletViewEnabled: Boolean = true,
    val walletDeckOrientation: WalletDeckOrientation = WalletDeckOrientation.VERTICAL,
    val subPageTransitionStyle: SubPageTransitionStyle = SubPageTransitionStyle.KERNELSU_REVEAL,
    val autoUpdateCheckMode: AutoUpdateCheckMode = AutoUpdateCheckMode.OFF,
    val receivePreReleaseUpdates: Boolean = false,
    val ignoredUpdateVersion: String = ""
) {
    val autoCheckUpdatesEnabled: Boolean
        get() = autoUpdateCheckMode != AutoUpdateCheckMode.OFF
}

enum class VoucherStatus(val label: String) {
    ACTIVE("待核销"),
    USED_UP("已用完"),
    REFUNDED("已退券"),
    EXPIRED_LOST("已作废")
}

@Immutable
data class VoucherModel(
    val id: Long,
    val title: String,
    val totalPaidCents: Long,
    val remainingCents: Long,
    val totalCount: Int,
    val usedCount: Int,
    val sourceAccountId: Long?,
    val sourceAccountName: String?,
    val voucherAccountId: Long,
    val voucherAccountName: String,
    val categoryId: Long?,
    val categoryName: String,
    val categoryIconKey: String,
    val categoryColorArgb: Long,
    val purchasedAt: Long,
    val expiresAt: Long?,
    val status: VoucherStatus,
    val purchaseTxId: Long?,
    val note: String
) {
    val remainingCount: Int
        get() = (totalCount - usedCount).coerceAtLeast(0)

    /**
     * Exact integer-cent default share for the next redemption:
     * returns all remaining cents on the final punch so multi-use cards never drift by 1 cent.
     */
    val nextRedeemCents: Long
        get() = when {
            remainingCents <= 0L -> 0L
            remainingCount <= 1 -> remainingCents
            else -> (remainingCents / remainingCount).coerceAtLeast(1L)
        }
}

@Immutable
data class VoucherSummary(
    val activeCount: Int = 0,
    val totalRemainingCents: Long = 0L,
    val expiringSoonCount: Int = 0
)

