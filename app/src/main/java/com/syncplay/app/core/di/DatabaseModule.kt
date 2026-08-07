package com.syncplay.app.core.di

import android.content.Context
import androidx.room.Room
import com.syncplay.app.core.database.AppDatabase
import com.syncplay.app.core.database.ChatMessageDao
import com.syncplay.app.core.database.DeviceDao
import com.syncplay.app.core.database.SessionHistoryDao
import com.syncplay.app.core.database.TrackDao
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
    fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase {
        return Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            "syncplay_db"
        ).fallbackToDestructiveMigration().build()
    }

    @Provides
    fun provideTrackDao(database: AppDatabase): TrackDao = database.trackDao()

    @Provides
    fun provideDeviceDao(database: AppDatabase): DeviceDao = database.deviceDao()

    @Provides
    fun provideChatMessageDao(database: AppDatabase): ChatMessageDao = database.chatMessageDao()

    @Provides
    fun provideSessionHistoryDao(database: AppDatabase): SessionHistoryDao = database.sessionHistoryDao()
}
