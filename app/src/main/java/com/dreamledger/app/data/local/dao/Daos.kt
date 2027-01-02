package com.dreamledger.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.dreamledger.app.data.local.entity.AccountEntity
import com.dreamledger.app.data.local.entity.CategoryEntity
import com.dreamledger.app.data.local.entity.ImportBatchEntity
import com.dreamledger.app.data.local.entity.MerchantRuleEntity
import com.dreamledger.app.data.local.entity.TransactionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {
    @Query("SELECT * FROM accounts ORDER BY sortOrder ASC, id ASC")
    fun observeAll(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts ORDER BY sortOrder ASC, id ASC")
    suspend fun getAll(): List<AccountEntity>

    @Query("SELECT * FROM accounts WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): AccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: AccountEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<AccountEntity>): List<Long>

    @Update
    suspend fun update(entity: AccountEntity)

    @Query("UPDATE accounts SET balanceCents = balanceCents + :deltaCents WHERE id = :accountId")
    suspend fun adjustBalance(accountId: Long, deltaCents: Long)

    @Query("DELETE FROM accounts WHERE id = :accountId")
    suspend fun deleteById(accountId: Long)

    @Query("DELETE FROM accounts")
    suspend fun deleteAll()
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories ORDER BY sortOrder ASC, id ASC")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE type = :type ORDER BY sortOrder ASC, id ASC")
    fun observeByType(type: String): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY sortOrder ASC, id ASC")
    suspend fun getAll(): List<CategoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: CategoryEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<CategoryEntity>): List<Long>

    @Query("DELETE FROM categories WHERE id = :categoryId AND isSystem = 0")
    suspend fun deleteCustomById(categoryId: Long)

    @Query("DELETE FROM categories")
    suspend fun deleteAll()
}

@Dao
interface TransactionDao {
    @Query(
        "SELECT * FROM transactions WHERE occurredAt >= :startMillis AND occurredAt < :endMillis " +
            "ORDER BY occurredAt DESC, id DESC"
    )
    fun observeBetween(startMillis: Long, endMillis: Long): Flow<List<TransactionEntity>>

    @Query(
        "SELECT * FROM transactions WHERE accountId = :accountId OR targetAccountId = :accountId " +
            "ORDER BY occurredAt DESC, id DESC LIMIT :limit"
    )
    fun observeRecentForAccount(accountId: Long, limit: Int): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions ORDER BY occurredAt DESC, id DESC")
    fun observeAll(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions ORDER BY occurredAt DESC, id DESC")
    suspend fun getAll(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE importBatchId = :batchId")
    suspend fun getByBatchId(batchId: String): List<TransactionEntity>

    @Query("SELECT COUNT(*) FROM transactions WHERE importBatchId = :batchId")
    fun observeCountByBatchId(batchId: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM transactions WHERE importBatchId = :batchId")
    suspend fun countByBatchId(batchId: String): Int

    @Query("SELECT externalTxKey FROM transactions WHERE externalTxKey IS NOT NULL")
    suspend fun getAllExternalTxKeys(): List<String>

    @Query("SELECT COUNT(*) FROM transactions WHERE accountId = :accountId OR targetAccountId = :accountId")
    suspend fun countForAccount(accountId: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: TransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entity: TransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<TransactionEntity>)

    @Update
    suspend fun update(entity: TransactionEntity)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM transactions WHERE importBatchId = :batchId")
    suspend fun deleteByBatchId(batchId: String)

    @Query("DELETE FROM transactions")
    suspend fun deleteAll()
}

@Dao
interface ImportBatchDao {
    @Query("SELECT * FROM import_batches ORDER BY importedAt DESC")
    fun observeAll(): Flow<List<ImportBatchEntity>>

    @Query("SELECT * FROM import_batches ORDER BY importedAt DESC")
    suspend fun getAll(): List<ImportBatchEntity>

    @Query("SELECT * FROM import_batches WHERE batchId = :batchId LIMIT 1")
    suspend fun getById(batchId: String): ImportBatchEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: ImportBatchEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<ImportBatchEntity>)

    @Query("DELETE FROM import_batches WHERE batchId = :batchId")
    suspend fun deleteById(batchId: String)

    @Query("DELETE FROM import_batches")
    suspend fun deleteAll()
}

@Dao
interface MerchantRuleDao {
    @Query("SELECT * FROM merchant_rules ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<MerchantRuleEntity>>

    @Query("SELECT * FROM merchant_rules")
    suspend fun getAll(): List<MerchantRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(rules: List<MerchantRuleEntity>)

    @Query("DELETE FROM merchant_rules")
    suspend fun deleteAll()
}

@Dao
interface VoucherDao {
    @Query(
        "SELECT * FROM vouchers ORDER BY " +
            "CASE WHEN status = 'ACTIVE' THEN 0 ELSE 1 END ASC, " +
            "CASE WHEN expiresAt IS NULL THEN 1 ELSE 0 END ASC, " +
            "expiresAt ASC, purchasedAt DESC, id DESC"
    )
    fun observeAll(): Flow<List<com.dreamledger.app.data.local.entity.VoucherEntity>>

    @Query("SELECT * FROM vouchers ORDER BY id ASC")
    suspend fun getAll(): List<com.dreamledger.app.data.local.entity.VoucherEntity>

    @Query("SELECT * FROM vouchers WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): com.dreamledger.app.data.local.entity.VoucherEntity?

    @Query("SELECT COUNT(*) FROM vouchers WHERE voucherAccountId = :accountId OR sourceAccountId = :accountId")
    suspend fun countForAccount(accountId: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: com.dreamledger.app.data.local.entity.VoucherEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<com.dreamledger.app.data.local.entity.VoucherEntity>)

    @Update
    suspend fun update(entity: com.dreamledger.app.data.local.entity.VoucherEntity)

    @Query("DELETE FROM vouchers WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM vouchers")
    suspend fun deleteAll()
}

