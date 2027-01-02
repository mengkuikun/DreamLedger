package com.dreamledger.app.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import com.dreamledger.app.data.local.DreamDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideDreamDatabase(
        @ApplicationContext context: Context
    ): DreamDatabase = Room.databaseBuilder(
        context,
        DreamDatabase::class.java,
        "dream_ledger.db"
    )
        .addMigrations(
            DreamDatabase.MIGRATION_1_2,
            DreamDatabase.MIGRATION_2_3,
            DreamDatabase.MIGRATION_3_4
        )
        .build()

    @Provides
    @Singleton
    fun providePreferencesDataStore(
        @ApplicationContext context: Context
    ): DataStore<Preferences> = PreferenceDataStoreFactory.create(
        produceFile = { context.preferencesDataStoreFile("dream_ledger_prefs") }
    )
}
