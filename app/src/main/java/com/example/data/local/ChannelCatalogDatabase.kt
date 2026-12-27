package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [ChannelEntity::class, CatalogBackupEntity::class],
    version = 1,
    exportSchema = false
)
abstract class ChannelCatalogDatabase : RoomDatabase() {
    abstract fun channelDao(): ChannelDao

    companion object {
        private const val DB_NAME = "iptv_channel_catalog.db"

        @Volatile
        private var INSTANCE: ChannelCatalogDatabase? = null

        fun getInstance(context: Context): ChannelCatalogDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ChannelCatalogDatabase::class.java,
                    DB_NAME
                )
                    .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                    .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }

        fun createInMemory(context: Context): ChannelCatalogDatabase =
            Room.inMemoryDatabaseBuilder(context.applicationContext, ChannelCatalogDatabase::class.java)
                .allowMainThreadQueries()
                .build()
    }
}
