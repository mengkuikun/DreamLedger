package com.dreamledger.app.data.local

import androidx.room.withTransaction
import com.dreamledger.app.data.local.entity.AccountEntity
import com.dreamledger.app.data.local.entity.CategoryEntity
import com.dreamledger.app.data.local.entity.TransactionEntity
import com.dreamledger.app.domain.model.AccountType
import com.dreamledger.app.domain.model.TransactionType
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Computes exact per-account balance deltas (in cents) for a list of transactions.
 * When `reverse = true`, returns the exact inverse deltas so undoing a batch leaves
 * user accounts with zero drift down to the single cent.
 */
fun computeBatchBalanceDeltas(
    transactions: List<TransactionEntity>,
    reverse: Boolean = false
): Map<Long, Long> {
    val factor = if (reverse) -1L else 1L
    val deltas = LinkedHashMap<Long, Long>()
    for (tx in transactions) {
        val txType = runCatching { TransactionType.valueOf(tx.type) }
            .getOrDefault(TransactionType.EXPENSE)
        when (txType) {
            TransactionType.EXPENSE -> {
                deltas[tx.accountId] = (deltas[tx.accountId] ?: 0L) - tx.amountCents * factor
            }
            TransactionType.INCOME -> {
                deltas[tx.accountId] = (deltas[tx.accountId] ?: 0L) + tx.amountCents * factor
            }
            TransactionType.TRANSFER -> {
                deltas[tx.accountId] = (deltas[tx.accountId] ?: 0L) - tx.amountCents * factor
                val targetId = tx.targetAccountId
                if (targetId != null) {
                    deltas[targetId] = (deltas[targetId] ?: 0L) + tx.amountCents * factor
                }
            }
        }
    }
    return deltas
}

/**
 * Manages clean first-launch initialization (5 zero-balance default accounts + 16 curated
 * Lucide categories) and an optional, fully reversible demo transaction batch (`DEMO_BATCH_ID`).
 *
 * All demo balance changes come strictly from the reversible demo transactions themselves,
 * so invoking [undoDemoData] restores every real user account balance with 0-cent drift and
 * leaves all user-created transactions untouched.
 */
@Singleton
class DatabaseSeeder @Inject constructor(
    private val database: DreamDatabase
) {
    suspend fun ensureSeeded() {
        val accountDao = database.accountDao()
        val categoryDao = database.categoryDao()
        if (accountDao.getAll().isNotEmpty() && categoryDao.getAll().isNotEmpty()) return

        database.withTransaction {
            if (accountDao.getAll().isEmpty()) {
                accountDao.insertAll(defaultAccounts())
            }
            if (categoryDao.getAll().isEmpty()) {
                categoryDao.insertAll(defaultCategories())
            }
        }
    }

    /**
     * Inserts the tagged demo transaction batch and applies exact cent deltas to accounts.
     * Returns the number of inserted demo transactions, or 0 if demo data is already loaded.
     */
    suspend fun loadDemoData(): Int {
        ensureSeeded()
        return database.withTransaction {
            val transactionDao = database.transactionDao()
            if (transactionDao.countByBatchId(DEMO_BATCH_ID) > 0) {
                return@withTransaction 0
            }

            val accountDao = database.accountDao()
            val accounts = accountDao.getAll()
            if (accounts.isEmpty()) return@withTransaction 0
            val categories = database.categoryDao().getAll()

            fun resolveAccountId(preferredName: String, preferredType: AccountType, fallbackIdx: Int): Long {
                return accounts.firstOrNull { it.name == preferredName }?.id
                    ?: accounts.firstOrNull { it.type == preferredType.name }?.id
                    ?: accounts[fallbackIdx % accounts.size].id
            }

            fun resolveCategoryId(name: String, type: TransactionType): Long? {
                return categories.firstOrNull { it.type == type.name && it.name == name }?.id
                    ?: categories.firstOrNull { it.type == type.name }?.id
            }

            val wechatId = resolveAccountId("微信钱包", AccountType.EWALLET, 0)
            val alipayId = resolveAccountId("支付宝", AccountType.EWALLET, 1)
            val bankId = resolveAccountId("招商储蓄卡", AccountType.BANK, 2)
            val cashId = resolveAccountId("现金", AccountType.CASH, 3)
            val creditId = resolveAccountId("信用账户", AccountType.CREDIT, 4)

            val catFood = resolveCategoryId("餐饮", TransactionType.EXPENSE)
            val catTransport = resolveCategoryId("交通", TransactionType.EXPENSE)
            val catShopping = resolveCategoryId("购物", TransactionType.EXPENSE)
            val catDaily = resolveCategoryId("日用", TransactionType.EXPENSE)
            val catFun = resolveCategoryId("娱乐", TransactionType.EXPENSE)
            val catHome = resolveCategoryId("住房", TransactionType.EXPENSE)
            val catHealth = resolveCategoryId("医疗", TransactionType.EXPENSE)
            val catStudy = resolveCategoryId("学习", TransactionType.EXPENSE)
            val catCoffee = resolveCategoryId("饮品", TransactionType.EXPENSE)
            val catSalary = resolveCategoryId("工资", TransactionType.INCOME)
            val catBonus = resolveCategoryId("奖金", TransactionType.INCOME)
            val catInvest = resolveCategoryId("理财", TransactionType.INCOME)

            val demoRecords = buildDemoTransactions(
                wechatId = wechatId,
                alipayId = alipayId,
                bankId = bankId,
                cashId = cashId,
                creditId = creditId,
                catFood = catFood,
                catTransport = catTransport,
                catShopping = catShopping,
                catDaily = catDaily,
                catFun = catFun,
                catHome = catHome,
                catHealth = catHealth,
                catStudy = catStudy,
                catCoffee = catCoffee,
                catSalary = catSalary,
                catBonus = catBonus,
                catInvest = catInvest
            )

            transactionDao.insertAll(demoRecords)
            val deltas = computeBatchBalanceDeltas(demoRecords, reverse = false)
            deltas.forEach { (accountId, deltaCents) ->
                if (deltaCents != 0L) {
                    accountDao.adjustBalance(accountId, deltaCents)
                }
            }
            demoRecords.size
        }
    }

    /**
     * Atomically removes only the tagged demo transactions (`DEMO_BATCH_ID`) and rolls back
     * their exact balance impact. Never touches any real user bills or balances.
     */
    suspend fun undoDemoData(): Int {
        return database.withTransaction {
            val transactionDao = database.transactionDao()
            val demoRows = transactionDao.getByBatchId(DEMO_BATCH_ID)
            if (demoRows.isEmpty()) return@withTransaction 0

            val accountDao = database.accountDao()
            val reverseDeltas = computeBatchBalanceDeltas(demoRows, reverse = true)
            reverseDeltas.forEach { (accountId, deltaCents) ->
                if (deltaCents != 0L) {
                    accountDao.adjustBalance(accountId, deltaCents)
                }
            }
            transactionDao.deleteByBatchId(DEMO_BATCH_ID)
            demoRows.size
        }
    }

    suspend fun clearAllTransactionsAndResetBalances() {
        database.withTransaction {
            database.transactionDao().deleteAll()
            database.importBatchDao().deleteAll()
            database.voucherDao().deleteAll()
            val accounts = database.accountDao().getAll()
            accounts.forEach { acc ->
                database.accountDao().update(acc.copy(balanceCents = 0L))
            }
        }
    }

    private fun buildDemoTransactions(
        wechatId: Long,
        alipayId: Long,
        bankId: Long,
        cashId: Long,
        creditId: Long,
        catFood: Long?,
        catTransport: Long?,
        catShopping: Long?,
        catDaily: Long?,
        catFun: Long?,
        catHome: Long?,
        catHealth: Long?,
        catStudy: Long?,
        catCoffee: Long?,
        catSalary: Long?,
        catBonus: Long?,
        catInvest: Long?
    ): List<TransactionEntity> {
        val list = mutableListOf(
            tx(TransactionType.EXPENSE, 3650L, catFood, wechatId, null, "精品手冲与贝果早餐", 0, 9, 15),
            tx(TransactionType.EXPENSE, 1800L, catTransport, alipayId, null, "地铁通勤往返", 0, 8, 20),
            tx(TransactionType.EXPENSE, 12800L, catFood, wechatId, null, "朋友聚餐·潮汕牛肉火锅", 1, 19, 30),
            tx(TransactionType.EXPENSE, 29900L, catShopping, creditId, null, "秋季极简纯棉卫衣", 2, 15, 10),
            tx(TransactionType.EXPENSE, 4200L, catCoffee, alipayId, null, "下午茶燕麦拿铁", 2, 14, 25),
            tx(TransactionType.INCOME, 1280000L, catSalary, bankId, null, "本月薪资入账", 3, 10, 0),
            tx(TransactionType.EXPENSE, 260000L, catHome, bankId, null, "本月房租与物业", 4, 11, 5),
            tx(TransactionType.EXPENSE, 6800L, catFun, wechatId, null, "IMAX 电影票", 5, 20, 40),
            tx(TransactionType.EXPENSE, 8950L, catDaily, alipayId, null, "超市日用品补货", 6, 18, 12),
            tx(TransactionType.EXPENSE, 15600L, catStudy, creditId, null, "技术书籍与云服务续费", 8, 21, 0),
            tx(TransactionType.INCOME, 68500L, catInvest, alipayId, null, "稳健理财收益结算", 9, 9, 30),
            tx(TransactionType.EXPENSE, 11200L, catHealth, wechatId, null, "牙科洁牙护理", 10, 14, 0),
            tx(TransactionType.INCOME, 150000L, catBonus, bankId, null, "季度项目绩效奖金", 12, 17, 45),
            tx(TransactionType.EXPENSE, 5400L, catFood, cashId, null, "巷口牛肉面与鲜榨果汁", 13, 12, 30)
        )
        // Add transfers only when source and target accounts are distinct so asset balances stay positive
        if (bankId != wechatId) {
            list += tx(TransactionType.TRANSFER, 200000L, null, bankId, wechatId, "充入微信零钱备用", 3, 10, 15)
        }
        if (bankId != cashId) {
            list += tx(TransactionType.TRANSFER, 50000L, null, bankId, cashId, "ATM 取现备用零钱", 11, 15, 20)
        }
        return list
    }

    private fun tx(
        type: TransactionType,
        amountCents: Long,
        categoryId: Long?,
        accountId: Long,
        targetAccountId: Long?,
        note: String,
        daysAgo: Long,
        hour: Int,
        minute: Int
    ): TransactionEntity {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val rawDate = today.minusDays(daysAgo)
        // Clamp to first of current month so demo items are always visible in the default month view
        val clampedDate = if (rawDate.month == today.month && rawDate.year == today.year) {
            rawDate
        } else {
            today.withDayOfMonth(1)
        }
        val occurredAt = clampedDate.atTime(LocalTime.of(hour, minute)).atZone(zone).toInstant().toEpochMilli()
        return TransactionEntity(
            type = type.name,
            amountCents = amountCents,
            categoryId = categoryId,
            accountId = accountId,
            targetAccountId = targetAccountId,
            note = note,
            occurredAt = occurredAt,
            createdAt = occurredAt,
            importBatchId = DEMO_BATCH_ID
        )
    }

    companion object {
        const val DEMO_BATCH_ID = "dream_demo_seed_v1"

        fun defaultAccounts(): List<AccountEntity> = listOf(
            AccountEntity(
                name = "微信钱包",
                type = AccountType.EWALLET.name,
                balanceCents = 0L,
                iconKey = "wallet",
                accentColorArgb = 0xFF18A058L,
                sortOrder = 0
            ),
            AccountEntity(
                name = "支付宝",
                type = AccountType.EWALLET.name,
                balanceCents = 0L,
                iconKey = "smartphone",
                accentColorArgb = 0xFF0D84FFL,
                sortOrder = 1
            ),
            AccountEntity(
                name = "招商储蓄卡",
                type = AccountType.BANK.name,
                balanceCents = 0L,
                iconKey = "landmark",
                accentColorArgb = 0xFF5B6CF9L,
                sortOrder = 2
            ),
            AccountEntity(
                name = "现金",
                type = AccountType.CASH.name,
                balanceCents = 0L,
                iconKey = "banknote",
                accentColorArgb = 0xFFF59E0BL,
                sortOrder = 3
            ),
            AccountEntity(
                name = "信用账户",
                type = AccountType.CREDIT.name,
                balanceCents = 0L,
                creditLimitCents = 20000_00L,
                iconKey = "credit_card",
                accentColorArgb = 0xFFE5484DL,
                sortOrder = 4
            )
        )

        fun defaultCategories(): List<CategoryEntity> = listOf(
            // Expense
            CategoryEntity(name = "餐饮", type = TransactionType.EXPENSE.name, iconKey = "utensils", colorArgb = 0xFFFF6B4AL, sortOrder = 0),
            CategoryEntity(name = "交通", type = TransactionType.EXPENSE.name, iconKey = "car", colorArgb = 0xFF3482FFL, sortOrder = 1),
            CategoryEntity(name = "购物", type = TransactionType.EXPENSE.name, iconKey = "shopping_bag", colorArgb = 0xFFEC4899L, sortOrder = 2),
            CategoryEntity(name = "日用", type = TransactionType.EXPENSE.name, iconKey = "package", colorArgb = 0xFF14B8A6L, sortOrder = 3),
            CategoryEntity(name = "娱乐", type = TransactionType.EXPENSE.name, iconKey = "gamepad", colorArgb = 0xFF8B5CF6L, sortOrder = 4),
            CategoryEntity(name = "住房", type = TransactionType.EXPENSE.name, iconKey = "house", colorArgb = 0xFFF59E0BL, sortOrder = 5),
            CategoryEntity(name = "医疗", type = TransactionType.EXPENSE.name, iconKey = "heart_pulse", colorArgb = 0xFFEF4444L, sortOrder = 6),
            CategoryEntity(name = "学习", type = TransactionType.EXPENSE.name, iconKey = "book_open", colorArgb = 0xFF06B6D4L, sortOrder = 7),
            CategoryEntity(name = "饮品", type = TransactionType.EXPENSE.name, iconKey = "coffee", colorArgb = 0xFFB45309L, sortOrder = 8),
            CategoryEntity(name = "其他", type = TransactionType.EXPENSE.name, iconKey = "ellipsis", colorArgb = 0xFF64748BL, sortOrder = 9),
            // Income
            CategoryEntity(name = "工资", type = TransactionType.INCOME.name, iconKey = "briefcase", colorArgb = 0xFF18A058L, sortOrder = 0),
            CategoryEntity(name = "奖金", type = TransactionType.INCOME.name, iconKey = "award", colorArgb = 0xFFF59E0BL, sortOrder = 1),
            CategoryEntity(name = "理财", type = TransactionType.INCOME.name, iconKey = "trending_up", colorArgb = 0xFF3482FFL, sortOrder = 2),
            CategoryEntity(name = "兼职", type = TransactionType.INCOME.name, iconKey = "laptop", colorArgb = 0xFF8B5CF6L, sortOrder = 3),
            CategoryEntity(name = "红包", type = TransactionType.INCOME.name, iconKey = "gift", colorArgb = 0xFFE5484DL, sortOrder = 4),
            CategoryEntity(name = "其他", type = TransactionType.INCOME.name, iconKey = "coins", colorArgb = 0xFF64748BL, sortOrder = 5)
        )
    }
}
