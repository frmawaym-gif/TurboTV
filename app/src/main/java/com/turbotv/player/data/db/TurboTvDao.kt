package com.turbotv.player.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TurboTvDao {

    // --- Subscriptions ---
    @Query("SELECT * FROM subscriptions ORDER BY isActive DESC, id DESC")
    fun observeSubscriptions(): Flow<List<SubscriptionEntity>>

    @Query("SELECT * FROM subscriptions ORDER BY isActive DESC, id DESC")
    suspend fun getAllSubscriptions(): List<SubscriptionEntity>

    @Query("SELECT * FROM subscriptions WHERE id = :id LIMIT 1")
    suspend fun getSubscriptionById(id: Long): SubscriptionEntity?

    @Query("SELECT * FROM subscriptions WHERE isActive = 1 LIMIT 1")
    fun observeActiveSubscription(): Flow<SubscriptionEntity?>

    @Query("SELECT * FROM subscriptions WHERE isActive = 1 LIMIT 1")
    suspend fun getActiveSubscription(): SubscriptionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSubscription(sub: SubscriptionEntity): Long

    @Update
    suspend fun updateSubscription(sub: SubscriptionEntity)

    @Query("UPDATE subscriptions SET isActive = CASE WHEN id = :id THEN 1 ELSE 0 END")
    suspend fun setActiveSubscription(id: Long)

    @Query("DELETE FROM subscriptions WHERE id = :id")
    suspend fun deleteSubscriptionById(id: Long)

    // --- Categories ---
    @Query("SELECT * FROM categories WHERE subscriptionId = :subId AND kind = :kind ORDER BY sortOrder ASC, name ASC")
    fun observeCategories(subId: Long, kind: String): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE subscriptionId = :subId ORDER BY kind ASC, sortOrder ASC, name ASC")
    fun observeAllCategories(subId: Long): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE subscriptionId = :subId AND kind = :kind AND isHidden = 0 ORDER BY sortOrder ASC, name ASC")
    fun observeVisibleCategories(subId: Long, kind: String): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE subscriptionId = :subId AND isHidden = 1")
    suspend fun getHiddenCategories(subId: Long): List<CategoryEntity>

    @Query("SELECT * FROM categories WHERE subscriptionId = :subId AND isLocked = 1")
    suspend fun getLockedCategories(subId: Long): List<CategoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCategories(items: List<CategoryEntity>)

    @Query("UPDATE categories SET isHidden = :hidden WHERE id = :id")
    suspend fun setCategoryHidden(id: Long, hidden: Boolean)

    @Query("UPDATE categories SET isLocked = :locked WHERE id = :id")
    suspend fun setCategoryLocked(id: Long, locked: Boolean)

    @Query("DELETE FROM categories WHERE subscriptionId = :subId AND kind = :kind")
    suspend fun deleteCategoriesForKind(subId: Long, kind: String)

    @Query("DELETE FROM categories WHERE subscriptionId = :subId")
    suspend fun deleteAllCategoriesForSub(subId: Long)

    // --- Channels / Movies / Series ---
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChannels(items: List<ChannelEntity>)

    @Query("DELETE FROM channels WHERE subscriptionId = :subId AND kind = :kind")
    suspend fun deleteChannelsForKind(subId: Long, kind: String)

    @Query("DELETE FROM channels WHERE subscriptionId = :subId")
    suspend fun deleteAllChannelsForSub(subId: Long)

    @Query("SELECT COUNT(*) FROM channels WHERE subscriptionId = :subId AND kind = :kind")
    suspend fun countChannels(subId: Long, kind: String): Int

    @Query(
        """
        SELECT c.* FROM channels c
        WHERE c.subscriptionId = :subId
          AND c.kind = :kind
          AND (:categoryId = '' OR c.categoryId = :categoryId)
          AND c.categoryId NOT IN (
              SELECT cat.categoryId FROM categories cat
              WHERE cat.subscriptionId = :subId AND cat.kind = :kind AND cat.isHidden = 1
          )
        ORDER BY c.streamNumber ASC
        LIMIT :limit
        """
    )
    fun observeChannelsByNumber(subId: Long, kind: String, categoryId: String, limit: Int = 100_000): Flow<List<ChannelEntity>>

    @Query(
        """
        SELECT c.* FROM channels c
        WHERE c.subscriptionId = :subId
          AND c.kind = :kind
          AND (:categoryId = '' OR c.categoryId = :categoryId)
          AND c.categoryId NOT IN (
              SELECT cat.categoryId FROM categories cat
              WHERE cat.subscriptionId = :subId AND cat.kind = :kind AND cat.isHidden = 1
          )
        ORDER BY c.name COLLATE NOCASE ASC
        LIMIT :limit
        """
    )
    fun observeChannelsByName(subId: Long, kind: String, categoryId: String, limit: Int = 100_000): Flow<List<ChannelEntity>>

    @Query(
        """
        SELECT c.* FROM channels c
        LEFT JOIN watch_history wh
          ON wh.profileId = :profileId
          AND wh.subscriptionId = c.subscriptionId
          AND wh.kind = c.kind
          AND wh.streamId = c.streamId
        WHERE c.subscriptionId = :subId
          AND c.kind = :kind
          AND (:categoryId = '' OR c.categoryId = :categoryId)
          AND c.categoryId NOT IN (
              SELECT cat.categoryId FROM categories cat
              WHERE cat.subscriptionId = :subId AND cat.kind = :kind AND cat.isHidden = 1
          )
        ORDER BY COALESCE(wh.watchedAt, 0) DESC, c.streamNumber ASC
        LIMIT :limit
        """
    )
    fun observeChannelsByLastWatched(
        subId: Long,
        kind: String,
        categoryId: String,
        profileId: Long,
        limit: Int = 100_000
    ): Flow<List<ChannelEntity>>

    @Query(
        """
        SELECT * FROM channels
        WHERE subscriptionId = :subId AND kind = :kind AND streamNumber = :number
        LIMIT 1
        """
    )
    suspend fun getChannelByNumber(subId: Long, kind: String, number: Int): ChannelEntity?

    @Query(
        """
        SELECT * FROM channels
        WHERE subscriptionId = :subId AND kind = :kind AND streamId = :streamId
        LIMIT 1
        """
    )
    suspend fun getChannelByStreamId(subId: Long, kind: String, streamId: String): ChannelEntity?

    @Query(
        """
        SELECT * FROM channels
        WHERE subscriptionId = :subId
          AND name LIKE '%' || :query || '%'
        ORDER BY
          CASE kind WHEN 'LIVE' THEN 0 WHEN 'MOVIE' THEN 1 ELSE 2 END,
          streamNumber ASC
        LIMIT :limit
        """
    )
    suspend fun searchAll(subId: Long, query: String, limit: Int = 200): List<ChannelEntity>

    @Query(
        """
        SELECT * FROM channels
        WHERE subscriptionId = :subId AND kind = :kind
        ORDER BY streamNumber ASC
        """
    )
    suspend fun getAllChannelsForKind(subId: Long, kind: String): List<ChannelEntity>

    // --- Series Episodes ---
    @Query(
        """
        SELECT * FROM series_episodes
        WHERE subscriptionId = :subId AND seriesId = :seriesId
        ORDER BY seasonNumber ASC, episodeNumber ASC
        """
    )
    suspend fun getEpisodes(subId: Long, seriesId: String): List<SeriesEpisodeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEpisodes(items: List<SeriesEpisodeEntity>)

    @Query("DELETE FROM series_episodes WHERE subscriptionId = :subId AND seriesId = :seriesId")
    suspend fun deleteEpisodesForSeries(subId: Long, seriesId: String)

    @Query("DELETE FROM series_episodes WHERE subscriptionId = :subId")
    suspend fun deleteAllEpisodesForSub(subId: Long)

    // --- EPG ---
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEpgPrograms(items: List<EpgProgramEntity>)

    @Query("DELETE FROM epg_programs WHERE subscriptionId = :subId")
    suspend fun deleteEpgForSub(subId: Long)

    @Query("DELETE FROM epg_programs WHERE subscriptionId = :subId AND epgChannelId = :epgId")
    suspend fun deleteEpgForChannel(subId: Long, epgId: String)

    @Query("DELETE FROM epg_programs WHERE endMillis < :cutoffMillis")
    suspend fun pruneExpiredEpg(cutoffMillis: Long)

    @Query(
        """
        SELECT * FROM epg_programs
        WHERE subscriptionId = :subId
          AND epgChannelId = :epgId
          AND endMillis >= :nowMillis
        ORDER BY startMillis ASC
        LIMIT 2
        """
    )
    suspend fun getNowAndNextEpg(subId: Long, epgId: String, nowMillis: Long): List<EpgProgramEntity>

    @Query(
        """
        SELECT * FROM epg_programs
        WHERE subscriptionId = :subId
          AND endMillis >= :nowMillis
          AND startMillis <= :windowEndMillis
        ORDER BY startMillis ASC
        """
    )
    suspend fun getEpgWindow(subId: Long, nowMillis: Long, windowEndMillis: Long): List<EpgProgramEntity>

    // --- Profiles ---
    @Query("SELECT * FROM profiles ORDER BY isDefault DESC, id ASC")
    fun observeProfiles(): Flow<List<ProfileEntity>>

    @Query("SELECT * FROM profiles ORDER BY isDefault DESC, id ASC")
    suspend fun getAllProfiles(): List<ProfileEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProfile(profile: ProfileEntity): Long

    @Query("DELETE FROM profiles WHERE id = :id")
    suspend fun deleteProfile(id: Long)

    // --- Favorite Folders & Items ---
    @Query("SELECT * FROM favorite_folders WHERE profileId = :profileId ORDER BY createdAt ASC")
    fun observeFavoriteFolders(profileId: Long): Flow<List<FavoriteFolderEntity>>

    @Query("SELECT * FROM favorite_folders ORDER BY profileId ASC, id ASC")
    suspend fun getAllFavoriteFolders(): List<FavoriteFolderEntity>

    @Query("SELECT * FROM favorite_folders WHERE profileId = :profileId ORDER BY id ASC")
    suspend fun getFavoriteFolders(profileId: Long): List<FavoriteFolderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFavoriteFolder(folder: FavoriteFolderEntity): Long

    @Query("UPDATE favorite_folders SET name = :name WHERE id = :id")
    suspend fun renameFavoriteFolder(id: Long, name: String)

    @Query("DELETE FROM favorite_folders WHERE id = :id")
    suspend fun deleteFavoriteFolder(id: Long)

    @Query("DELETE FROM favorite_items WHERE folderId = :folderId")
    suspend fun deleteItemsInFolder(folderId: Long)

    @Query("SELECT * FROM favorite_items WHERE profileId = :profileId ORDER BY addedAt DESC")
    fun observeFavoriteItems(profileId: Long): Flow<List<FavoriteItemEntity>>

    @Query("SELECT * FROM favorite_items WHERE profileId = :profileId AND folderId = :folderId ORDER BY addedAt DESC")
    fun observeFavoriteItemsInFolder(profileId: Long, folderId: Long): Flow<List<FavoriteItemEntity>>

    @Query("SELECT * FROM favorite_items")
    suspend fun getAllFavoriteItems(): List<FavoriteItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFavoriteItem(item: FavoriteItemEntity): Long

    @Query(
        """
        DELETE FROM favorite_items
        WHERE profileId = :profileId AND subscriptionId = :subId AND kind = :kind AND streamId = :streamId
        """
    )
    suspend fun removeFavoriteEverywhere(profileId: Long, subId: Long, kind: String, streamId: String)

    @Query(
        """
        DELETE FROM favorite_items
        WHERE profileId = :profileId AND folderId = :folderId AND subscriptionId = :subId AND kind = :kind AND streamId = :streamId
        """
    )
    suspend fun removeFavoriteFromFolder(profileId: Long, folderId: Long, subId: Long, kind: String, streamId: String)

    // --- Watch History & Continue Watching ---
    @Query("SELECT * FROM watch_history WHERE profileId = :profileId ORDER BY watchedAt DESC LIMIT :limit")
    fun observeWatchHistory(profileId: Long, limit: Int = 60): Flow<List<WatchHistoryEntity>>

    @Query("SELECT * FROM watch_history WHERE profileId = :profileId AND kind = 'LIVE' ORDER BY watchedAt DESC LIMIT :limit")
    fun observeRecentLive(profileId: Long, limit: Int = 20): Flow<List<WatchHistoryEntity>>

    @Query(
        """
        SELECT * FROM watch_history
        WHERE profileId = :profileId
          AND kind IN ('MOVIE', 'SERIES')
          AND durationMs > 0
          AND positionMs > 10000
          AND positionMs < (durationMs * 0.96)
        ORDER BY watchedAt DESC
        LIMIT :limit
        """
    )
    fun observeContinueWatching(profileId: Long, limit: Int = 20): Flow<List<WatchHistoryEntity>>

    @Query("SELECT * FROM watch_history")
    suspend fun getAllWatchHistory(): List<WatchHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWatchHistory(entry: WatchHistoryEntity)

    @Query("DELETE FROM watch_history WHERE profileId = :profileId")
    suspend fun clearWatchHistory(profileId: Long)

    // --- Search History ---
    @Query("SELECT * FROM search_history WHERE profileId = :profileId ORDER BY searchedAt DESC LIMIT 20")
    fun observeSearchHistory(profileId: Long): Flow<List<SearchHistoryEntity>>

    @Query("SELECT * FROM search_history")
    suspend fun getAllSearchHistory(): List<SearchHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSearchQuery(entry: SearchHistoryEntity)

    @Query("DELETE FROM search_history WHERE profileId = :profileId AND query = :query")
    suspend fun deleteSearchQueryByText(profileId: Long, query: String)

    @Query("DELETE FROM search_history WHERE id = :id")
    suspend fun deleteSearchQuery(id: Long)

    @Query("DELETE FROM search_history WHERE profileId = :profileId")
    suspend fun clearSearchHistory(profileId: Long)

    // --- Full reset helpers for Backup restore ---
    @Query("DELETE FROM subscriptions")
    suspend fun clearSubscriptions()
    @Query("DELETE FROM profiles")
    suspend fun clearProfiles()
    @Query("DELETE FROM favorite_folders")
    suspend fun clearFavoriteFolders()
    @Query("DELETE FROM favorite_items")
    suspend fun clearFavoriteItems()
    @Query("DELETE FROM watch_history")
    suspend fun clearAllWatchHistory()
    @Query("DELETE FROM search_history")
    suspend fun clearAllSearchHistory()
}
