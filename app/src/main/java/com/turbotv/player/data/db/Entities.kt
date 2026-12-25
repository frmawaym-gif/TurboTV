package com.turbotv.player.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "subscriptions")
data class SubscriptionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: String, // "XTREAM" or "M3U"
    val serverUrl: String = "",
    val username: String = "",
    val password: String = "",
    val m3uUrl: String = "",
    val epgUrl: String = "",
    val expDateMillis: Long? = null,
    val maxConnections: Int = 0,
    val status: String = "",
    val lastSyncMillis: Long = 0L,
    val liveCount: Int = 0,
    val movieCount: Int = 0,
    val seriesCount: Int = 0,
    val categoryCount: Int = 0,
    val isActive: Boolean = false
) {
    fun remainingDays(): Int? {
        val exp = expDateMillis ?: return null
        val diff = exp - System.currentTimeMillis()
        return (diff / 86_400_000L).toInt()
    }
}

@Entity(
    tableName = "categories",
    indices = [
        Index(value = ["subscriptionId", "kind"]),
        Index(value = ["subscriptionId", "kind", "categoryId"], unique = true)
    ]
)
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val subscriptionId: Long,
    val kind: String, // LIVE, MOVIE, SERIES
    val categoryId: String,
    val name: String,
    val isHidden: Boolean = false,
    val isLocked: Boolean = false,
    val sortOrder: Int = 0
)

@Entity(
    tableName = "channels",
    indices = [
        Index(value = ["subscriptionId", "kind", "categoryId"]),
        Index(value = ["subscriptionId", "kind", "streamNumber"]),
        Index(value = ["subscriptionId", "kind", "name"]),
        Index(value = ["subscriptionId", "kind", "streamId"], unique = true)
    ]
)
data class ChannelEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val subscriptionId: Long,
    val kind: String, // LIVE, MOVIE, SERIES
    val streamId: String,
    val streamNumber: Int,
    val name: String,
    val logoUrl: String = "",
    val categoryId: String = "0",
    val streamUrl: String = "",
    val containerExt: String = "",
    val epgChannelId: String = "",
    val rating: String = "",
    val plot: String = "",
    val year: String = "",
    val isAdult: Boolean = false,
    val addedAt: Long = 0L
)

@Entity(
    tableName = "series_episodes",
    indices = [
        Index(value = ["subscriptionId", "seriesId"]),
        Index(value = ["subscriptionId", "seriesId", "episodeId"], unique = true)
    ]
)
data class SeriesEpisodeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val subscriptionId: Long,
    val seriesId: String,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val episodeId: String,
    val title: String,
    val containerExt: String = "mp4",
    val streamUrl: String,
    val durationSec: Int = 0,
    val overview: String = "",
    val stillUrl: String = ""
)

@Entity(
    tableName = "epg_programs",
    indices = [
        Index(value = ["subscriptionId", "epgChannelId", "startMillis"]),
        Index(value = ["endMillis"])
    ]
)
data class EpgProgramEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val subscriptionId: Long,
    val epgChannelId: String,
    val title: String,
    val description: String = "",
    val startMillis: Long,
    val endMillis: Long
)

@Entity(tableName = "profiles")
data class ProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val avatarColorHex: Long = 0xFF2563EB,
    val isDefault: Boolean = false
)

@Entity(
    tableName = "favorite_folders",
    indices = [Index(value = ["profileId"])]
)
data class FavoriteFolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val name: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "favorite_items",
    indices = [
        Index(value = ["profileId", "folderId"]),
        Index(value = ["profileId", "folderId", "subscriptionId", "kind", "streamId"], unique = true)
    ]
)
data class FavoriteItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val folderId: Long,
    val subscriptionId: Long,
    val kind: String,
    val streamId: String,
    val streamNumber: Int = 0,
    val name: String,
    val logoUrl: String = "",
    val streamUrl: String = "",
    val categoryId: String = "",
    val epgChannelId: String = "",
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "watch_history",
    indices = [
        Index(value = ["profileId", "watchedAt"]),
        Index(value = ["profileId", "subscriptionId", "kind", "streamId"], unique = true)
    ]
)
data class WatchHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val subscriptionId: Long,
    val kind: String,
    val streamId: String,
    val streamNumber: Int = 0,
    val seriesId: String = "",
    val seasonNumber: Int = 0,
    val episodeNumber: Int = 0,
    val name: String,
    val logoUrl: String = "",
    val streamUrl: String = "",
    val categoryId: String = "",
    val epgChannelId: String = "",
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val watchedAt: Long = System.currentTimeMillis()
) {
    fun progressFraction(): Float {
        if (durationMs <= 0L) return 0f
        return (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    }
}

@Entity(
    tableName = "search_history",
    indices = [Index(value = ["profileId", "searchedAt"])]
)
data class SearchHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val query: String,
    val searchedAt: Long = System.currentTimeMillis()
)
