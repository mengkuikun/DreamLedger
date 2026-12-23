package com.dreamledger.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import com.dreamledger.app.data.local.dao.AccountDao
import com.dreamledger.app.data.local.dao.CategoryDao
import com.dreamledger.app.data.local.dao.TransactionDao
import com.dreamledger.app.data.local.entity.AccountEntity
import com.dreamledger.app.data.local.entity.CategoryEntity
import com.dreamledger.app.data.local.entity.TransactionEntity

@Database(
    entities = [
        AccountEntity::class,
        CategoryEntity::class,
        TransactionEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class DreamDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun categoryDao(): CategoryDao
    abstract fun transactionDao(): TransactionDao
}
