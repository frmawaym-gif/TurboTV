package com.turbotv.player.data.backup

import android.content.Context
import android.net.Uri
import com.google.gson.GsonBuilder
import com.turbotv.player.data.db.FavoriteFolderEntity
import com.turbotv.player.data.db.FavoriteItemEntity
import com.turbotv.player.data.db.ProfileEntity
import com.turbotv.player.data.db.SearchHistoryEntity
import com.turbotv.player.data.db.SubscriptionEntity
import com.turbotv.player.data.db.TurboTvDao
import com.turbotv.player.data.db.WatchHistoryEntity
import com.turbotv.player.data.prefs.PlayerSettings
import com.turbotv.player.data.prefs.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class TurboBackupPayload(
    val version: Int = 1,
    val exportedAt: Long = System.currentTimeMillis(),
    val settings: PlayerSettings,
    val subscriptions: List<SubscriptionEntity>,
    val profiles: List<ProfileEntity>,
    val favoriteFolders: List<FavoriteFolderEntity>,
    val favoriteItems: List<FavoriteItemEntity>,
    val watchHistory: List<WatchHistoryEntity>,
    val searchHistory: List<SearchHistoryEntity>
)

class BackupManager(
    private val context: Context,
    private val dao: TurboTvDao,
    private val settingsStore: SettingsStore
) {
    private val gson = GsonBuilder().setPrettyPrinting().create()

    suspend fun exportToUri(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = TurboBackupPayload(
                settings = settingsStore.getCurrent(),
                subscriptions = dao.getAllSubscriptions(),
                profiles = dao.getAllProfiles(),
                favoriteFolders = dao.getAllFavoriteFolders(),
                favoriteItems = dao.getAllFavoriteItems(),
                watchHistory = dao.getAllWatchHistory(),
                searchHistory = dao.getAllSearchHistory()
            )
            val json = gson.toJson(payload)
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(json.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: error("تعذر فتح الملف للكتابة")
            "تم تصدير النسخة الاحتياطية بنجاح (${payload.subscriptions.size} اشتراك)"
        }
    }

    suspend fun importFromUri(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val json = context.contentResolver.openInputStream(uri)?.use { input ->
                input.bufferedReader(Charsets.UTF_8).readText()
            } ?: error("تعذر قراءة ملف النسخة الاحتياطية")

            val payload = gson.fromJson(json, TurboBackupPayload::class.java)
                ?: error("تنسيق الملف غير صالح")

            dao.clearSubscriptions()
            dao.clearProfiles()
            dao.clearFavoriteFolders()
            dao.clearFavoriteItems()
            dao.clearAllWatchHistory()
            dao.clearAllSearchHistory()

            payload.subscriptions.forEach { dao.insertSubscription(it) }
            payload.profiles.forEach { dao.insertProfile(it) }
            payload.favoriteFolders.forEach { dao.insertFavoriteFolder(it) }
            payload.favoriteItems.forEach { dao.insertFavoriteItem(it) }
            payload.watchHistory.forEach { dao.upsertWatchHistory(it) }
            payload.searchHistory.forEach { dao.insertSearchQuery(it) }
            settingsStore.restoreAll(payload.settings)

            "تم استيراد النسخة الاحتياطية بنجاح (${payload.subscriptions.size} اشتراك)"
        }
    }
}
