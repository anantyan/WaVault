package com.anantyan.wavault.core.database.di

import android.content.Context
import androidx.room.Room
import com.anantyan.wavault.core.database.WaVaultDatabase
import com.anantyan.wavault.core.database.dao.ChatMessageDao
import com.anantyan.wavault.core.database.dao.ChatRoomDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideWaVaultDatabase(
        @ApplicationContext context: Context,
    ): WaVaultDatabase = Room.databaseBuilder(
        context,
        WaVaultDatabase::class.java,
        WaVaultDatabase.DATABASE_NAME,
    )
        .addMigrations(WaVaultDatabase.MIGRATION_1_2)
        .build()

    @Provides
    fun provideChatRoomDao(database: WaVaultDatabase): ChatRoomDao =
        database.chatRoomDao()

    @Provides
    fun provideChatMessageDao(database: WaVaultDatabase): ChatMessageDao =
        database.chatMessageDao()
}
