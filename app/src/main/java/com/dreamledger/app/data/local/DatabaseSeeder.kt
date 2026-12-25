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
 * Populates default accounts, curated Lucide-mapped categories, and lightweight sample
 * transactions on first launch off the main thread so users immediately see realistic
 * KernelSU hero cards, Vico charts, and live liquid glass refraction while scrolling.
 */
@Singleton
class DatabaseSeeder @Inject constructor(
    private val database: DreamDatabase
) {
    suspend fun ensureSeeded() {
        val accountDao = database.accountDao()
        if (accountDao.getAll().isNotEmpty()) return

        database.withTransaction {
            if (accountDao.getAll().isNotEmpty()) return@withTransaction

            val accountIds = accountDao.insertAll(defaultAccounts())
            val categoryIds = database.categoryDao().insertAll(defaultCategories())

            val wechatId = accountIds[0]
            val alipayId = accountIds[1]
            val bankId = accountIds[2]
            val cashId = accountIds[3]
            val creditId = accountIds[4]

            // Expense categories: 0..9, Income categories: 10..15
            val catFood = categoryIds[0]
            val catTransport = categoryIds[1]
            val catShopping = categoryIds[2]
            val catDaily = categoryIds[3]
            val catFun = categoryIds[4]
            val catHome = categoryIds[5]
            val catHealth = categoryIds[6]
            val catStudy = categoryIds[7]
            val catCoffee = categoryIds[8]
            val catSalary = categoryIds[10]
            val catBonus = categoryIds[11]
            val catInvest = categoryIds[12]

            val sampleRecords = listOf(
                tx(TransactionType.EXPENSE, 3650L, catFood, wechatId, null, "精品手冲与贝果早餐", 0, 9, 15),
                tx(TransactionType.EXPENSE, 1800L, catTransport, alipayId, null, "地铁通勤往返", 0, 8, 20),
                tx(TransactionType.EXPENSE, 12800L, catFood, wechatId, null, "朋友聚餐·潮汕牛肉火锅", 1, 19, 30),
                tx(TransactionType.EXPENSE, 29900L, catShopping, creditId, null, "秋季极简纯棉卫衣", 2, 15, 10),
                tx(TransactionType.EXPENSE, 4200L, catCoffee, alipayId, null, "下午茶燕麦拿铁", 2, 14, 25),
                tx(TransactionType.INCOME, 1280000L, catSalary, bankId, null, "本月薪资入账", 3, 10, 0),
                tx(TransactionType.TRANSFER, 200000L, null, bankId, wechatId, "充入微信零钱备用", 3, 10, 15),
                tx(TransactionType.EXPENSE, 260000L, catHome, bankId, null, "本月房租与物业", 4, 11, 5),
                tx(TransactionType.EXPENSE, 6800L, catFun, wechatId, null, "IMAX 电影票", 5, 20, 40),
                tx(TransactionType.EXPENSE, 8950L, catDaily, alipayId, null, "超市日用品补货", 6, 18, 12),
                tx(TransactionType.EXPENSE, 15600L, catStudy, creditId, null, "技术书籍与云服务续费", 8, 21, 0),
                tx(TransactionType.INCOME, 68500L, catInvest, alipayId, null, "稳健理财收益结算", 9, 9, 30),
                tx(TransactionType.EXPENSE, 11200L, catHealth, wechatId, null, "牙科洁牙护理", 10, 14, 0),
                tx(TransactionType.INCOME, 150000L, catBonus, bankId, null, "季度项目绩效奖金", 12, 17, 45),
                tx(TransactionType.EXPENSE, 5400L, catFood, cashId, null, "巷口牛肉面与鲜榨果汁", 13, 12, 30)
            )
            database.transactionDao().insertAll(sampleRecords)
        }
    }

    suspend fun clearAllTransactionsAndResetBalances() {
        database.withTransaction {
            database.transactionDao().deleteAll()
            database.importBatchDao().deleteAll()
            val accounts = database.accountDao().getAll()
            accounts.forEach { acc ->
                database.accountDao().update(acc.copy(balanceCents = 0L))
            }
        }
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
            createdAt = occurredAt
        )
    }

    companion object {
        fun defaultAccounts(): List<AccountEntity> = listOf(
            AccountEntity(
                name = "微信钱包",
                type = AccountType.EWALLET.name,
                balanceCents = 3864_50L,
                iconKey = "wallet",
                accentColorArgb = 0xFF18A058L,
                sortOrder = 0
            ),
            AccountEntity(
                name = "支付宝",
                type = AccountType.EWALLET.name,
                balanceCents = 6420_00L,
                iconKey = "smartphone",
                accentColorArgb = 0xFF0D84FFL,
                sortOrder = 1
            ),
            AccountEntity(
                name = "招商储蓄卡",
                type = AccountType.BANK.name,
                balanceCents = 42800_00L,
                iconKey = "landmark",
                accentColorArgb = 0xFF5B6CF9L,
                sortOrder = 2
            ),
            AccountEntity(
                name = "现金",
                type = AccountType.CASH.name,
                balanceCents = 860_00L,
                iconKey = "banknote",
                accentColorArgb = 0xFFF59E0BL,
                sortOrder = 3
            ),
            AccountEntity(
                name = "信用账户",
                type = AccountType.CREDIT.name,
                balanceCents = -1245_00L,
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
