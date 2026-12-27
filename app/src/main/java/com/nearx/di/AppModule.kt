package com.nearx.di

import android.content.Context
import androidx.room.Room
import com.nearx.data.local.ConversationDao
import com.nearx.data.local.GroupDao
import com.nearx.data.local.MessageDao
import com.nearx.data.local.NearXDatabase
import com.nearx.data.local.PeerDao
import com.nearx.data.local.TransferDao
import com.nearx.data.repository.GroupRepositoryImpl
import com.nearx.data.repository.MessageRepositoryImpl
import com.nearx.data.repository.PeerRepositoryImpl
import com.nearx.data.repository.SettingsRepositoryImpl
import com.nearx.data.repository.TransferRepositoryImpl
import com.nearx.domain.repository.GroupRepository
import com.nearx.domain.repository.MessageRepository
import com.nearx.domain.repository.PeerRepository
import com.nearx.domain.repository.SettingsRepository
import com.nearx.domain.repository.TransferRepository
import dagger.Binds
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
    fun provideDatabase(@ApplicationContext context: Context): NearXDatabase =
        Room.databaseBuilder(context, NearXDatabase::class.java, "nearx.db")
            .fallbackToDestructiveMigration()
            .build()

    @Provides fun providePeerDao(db: NearXDatabase): PeerDao = db.peerDao()
    @Provides fun provideConversationDao(db: NearXDatabase): ConversationDao = db.conversationDao()
    @Provides fun provideMessageDao(db: NearXDatabase): MessageDao = db.messageDao()
    @Provides fun provideGroupDao(db: NearXDatabase): GroupDao = db.groupDao()
    @Provides fun provideTransferDao(db: NearXDatabase): TransferDao = db.transferDao()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    @Binds @Singleton abstract fun bindPeerRepository(impl: PeerRepositoryImpl): PeerRepository
    @Binds @Singleton abstract fun bindMessageRepository(impl: MessageRepositoryImpl): MessageRepository
    @Binds @Singleton abstract fun bindGroupRepository(impl: GroupRepositoryImpl): GroupRepository
    @Binds @Singleton abstract fun bindTransferRepository(impl: TransferRepositoryImpl): TransferRepository
    @Binds @Singleton abstract fun bindSettingsRepository(impl: SettingsRepositoryImpl): SettingsRepository
}
