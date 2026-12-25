package com.turbotv.player.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        SubscriptionEntity::class,
        CategoryEntity::class,
        ChannelEntity::class,
        SeriesEpisodeEntity::class,
        EpgProgramEntity::class,
        ProfileEntity::class,
        FavoriteFolderEntity::class,
        FavoriteItemEntity::class,
        WatchHistoryEntity::class,
        SearchHistoryEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class TurboTvDatabase : RoomDatabase() {
    abstract fun dao(): TurboTvDao

    companion object {
        @Volatile
        private var INSTANCE: TurboTvDatabase? = null

        fun getInstance(context: Context): TurboTvDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    TurboTvDatabase::class.java,
                    "turbotv.db"
                )
                    .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
