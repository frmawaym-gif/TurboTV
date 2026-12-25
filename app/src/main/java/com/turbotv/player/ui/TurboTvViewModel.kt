package com.turbotv.player.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.turbotv.player.TurboTvApp
import com.turbotv.player.data.db.CategoryEntity
import com.turbotv.player.data.db.ChannelEntity
import com.turbotv.player.data.db.EpgProgramEntity
import com.turbotv.player.data.db.FavoriteFolderEntity
import com.turbotv.player.data.db.FavoriteItemEntity
import com.turbotv.player.data.db.ProfileEntity
import com.turbotv.player.data.db.SearchHistoryEntity
import com.turbotv.player.data.db.SeriesEpisodeEntity
import com.turbotv.player.data.db.SubscriptionEntity
import com.turbotv.player.data.db.WatchHistoryEntity
import com.turbotv.player.data.model.AppThemeId
import com.turbotv.player.data.model.ArabicDialect
import com.turbotv.player.data.model.BufferProfile
import com.turbotv.player.data.model.LastChannelSnapshot
import com.turbotv.player.data.model.MediaKind
import com.turbotv.player.data.model.PlaybackRequest
import com.turbotv.player.data.model.SortMode
import com.turbotv.player.data.model.SubtitleMode
import com.turbotv.player.data.model.VideoScaleMode
import com.turbotv.player.data.network.CatalogSyncRepository
import com.turbotv.player.data.prefs.PlayerSettings
import com.turbotv.player.translation.SpeechModelSpec
import com.turbotv.player.widget.LastChannelWidgetProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class TurboTvViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as TurboTvApp
    private val container = app.container
    val dao = container.dao
    val settingsStore = container.settingsStore
    val syncRepo = container.syncRepository
    val backupManager = container.backupManager
    val modelManager = container.modelManager
    val playerManager = container.playerManager

    val settings: StateFlow<PlayerSettings> = settingsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, PlayerSettings())

    val subscriptions: StateFlow<List<SubscriptionEntity>> = dao.observeSubscriptions()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val activeSubscription: StateFlow<SubscriptionEntity?> = dao.observeActiveSubscription()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val profiles: StateFlow<List<ProfileEntity>> = dao.observeProfiles()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val syncProgress = syncRepo.syncProgress
    val playerState = playerManager.state
    val liveTranslationCaption = playerManager.translationEngine.liveCaption
    val modelDownloadState = modelManager.state

    private val _selectedLiveCategory = MutableStateFlow("")
    val selectedLiveCategory: StateFlow<String> = _selectedLiveCategory.asStateFlow()

    private val _selectedMovieCategory = MutableStateFlow("")
    val selectedMovieCategory: StateFlow<String> = _selectedMovieCategory.asStateFlow()

    private val _selectedSeriesCategory = MutableStateFlow("")
    val selectedSeriesCategory: StateFlow<String> = _selectedSeriesCategory.asStateFlow()

    private val _unlockedCategoryKeys = MutableStateFlow<Set<String>>(emptySet())
    val unlockedCategoryKeys: StateFlow<Set<String>> = _unlockedCategoryKeys.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _searchResults = MutableStateFlow<List<ChannelEntity>>(emptyList())
    val searchResults: StateFlow<List<ChannelEntity>> = _searchResults.asStateFlow()

    private val _epgNowNext = MutableStateFlow<Map<String, List<EpgProgramEntity>>>(emptyMap())
    val epgNowNext: StateFlow<Map<String, List<EpgProgramEntity>>> = _epgNowNext.asStateFlow()

    private val _currentChannelList = MutableStateFlow<List<ChannelEntity>>(emptyList())
    val currentChannelList: StateFlow<List<ChannelEntity>> = _currentChannelList.asStateFlow()

    private val _currentSeriesEpisodes = MutableStateFlow<List<SeriesEpisodeEntity>>(emptyList())
    val currentSeriesEpisodes: StateFlow<List<SeriesEpisodeEntity>> = _currentSeriesEpisodes.asStateFlow()

    val liveCategories: StateFlow<List<CategoryEntity>> = activeSubscription
        .flatMapLatest { sub ->
            if (sub == null) flowOf(emptyList()) else dao.observeVisibleCategories(sub.id, "LIVE")
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val movieCategories: StateFlow<List<CategoryEntity>> = activeSubscription
        .flatMapLatest { sub ->
            if (sub == null) flowOf(emptyList()) else dao.observeVisibleCategories(sub.id, "MOVIE")
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val seriesCategories: StateFlow<List<CategoryEntity>> = activeSubscription
        .flatMapLatest { sub ->
            if (sub == null) flowOf(emptyList()) else dao.observeVisibleCategories(sub.id, "SERIES")
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allCategoriesForSettings: StateFlow<List<CategoryEntity>> = activeSubscription
        .flatMapLatest { sub ->
            if (sub == null) flowOf(emptyList()) else dao.observeAllCategories(sub.id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val liveChannels: StateFlow<List<ChannelEntity>> = combine(
        activeSubscription,
        _selectedLiveCategory,
        settings
    ) { sub, cat, s -> Triple(sub, cat, s) }
        .flatMapLatest { (sub, cat, s) ->
            if (sub == null) flowOf(emptyList())
            else when (s.sortMode) {
                SortMode.NUMBER -> dao.observeChannelsByNumber(sub.id, "LIVE", cat)
                SortMode.NAME -> dao.observeChannelsByName(sub.id, "LIVE", cat)
                SortMode.LAST_WATCHED -> dao.observeChannelsByLastWatched(sub.id, "LIVE", cat, s.activeProfileId)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val movies: StateFlow<List<ChannelEntity>> = combine(
        activeSubscription,
        _selectedMovieCategory,
        settings
    ) { sub, cat, s -> Triple(sub, cat, s) }
        .flatMapLatest { (sub, cat, s) ->
            if (sub == null) flowOf(emptyList())
            else when (s.sortMode) {
                SortMode.NUMBER -> dao.observeChannelsByNumber(sub.id, "MOVIE", cat)
                SortMode.NAME -> dao.observeChannelsByName(sub.id, "MOVIE", cat)
                SortMode.LAST_WATCHED -> dao.observeChannelsByLastWatched(sub.id, "MOVIE", cat, s.activeProfileId)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val series: StateFlow<List<ChannelEntity>> = combine(
        activeSubscription,
        _selectedSeriesCategory,
        settings
    ) { sub, cat, s -> Triple(sub, cat, s) }
        .flatMapLatest { (sub, cat, s) ->
            if (sub == null) flowOf(emptyList())
            else when (s.sortMode) {
                SortMode.NUMBER -> dao.observeChannelsByNumber(sub.id, "SERIES", cat)
                SortMode.NAME -> dao.observeChannelsByName(sub.id, "SERIES", cat)
                SortMode.LAST_WATCHED -> dao.observeChannelsByLastWatched(sub.id, "SERIES", cat, s.activeProfileId)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favoriteFolders: StateFlow<List<FavoriteFolderEntity>> = settings
        .flatMapLatest { s -> dao.observeFavoriteFolders(s.activeProfileId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favoriteItems: StateFlow<List<FavoriteItemEntity>> = settings
        .flatMapLatest { s -> dao.observeFavoriteItems(s.activeProfileId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val continueWatching: StateFlow<List<WatchHistoryEntity>> = settings
        .flatMapLatest { s -> dao.observeContinueWatching(s.activeProfileId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentLive: StateFlow<List<WatchHistoryEntity>> = settings
        .flatMapLatest { s -> dao.observeRecentLive(s.activeProfileId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val searchHistory: StateFlow<List<SearchHistoryEntity>> = settings
        .flatMapLatest { s -> dao.observeSearchHistory(s.activeProfileId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            settings.collect { s ->
                playerManager.applySettings(s)
            }
        }
        playerManager.setProgressCallback { req, posMs, durMs ->
            viewModelScope.launch {
                val profileId = settings.value.activeProfileId
                dao.upsertWatchHistory(
                    WatchHistoryEntity(
                        profileId = profileId,
                        subscriptionId = req.subscriptionId,
                        kind = req.kind.name,
                        streamId = req.streamId,
                        streamNumber = req.streamNumber,
                        seriesId = req.seriesId,
                        seasonNumber = req.seasonNumber,
                        episodeNumber = req.episodeNumber,
                        name = req.title,
                        logoUrl = req.logoUrl,
                        streamUrl = req.streamUrl,
                        categoryId = req.categoryId,
                        epgChannelId = req.epgChannelId,
                        positionMs = posMs,
                        durationMs = durMs,
                        watchedAt = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    fun showMessage(msg: String) {
        _toastMessage.value = msg
    }

    fun clearMessage() {
        _toastMessage.value = null
    }

    // --- Subscriptions ---
    fun addXtreamSubscription(name: String, serverUrl: String, username: String, password: String, epgUrl: String, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val id = dao.insertSubscription(
                SubscriptionEntity(
                    name = name.ifBlank { serverUrl.substringAfter("://").substringBefore("/") },
                    type = "XTREAM",
                    serverUrl = serverUrl.trim(),
                    username = username.trim(),
                    password = password.trim(),
                    epgUrl = epgUrl.trim(),
                    isActive = true
                )
            )
            dao.setActiveSubscription(id)
            val result = syncRepo.syncSubscription(id)
            onDone(result.isSuccess)
        }
    }

    fun addM3uSubscription(name: String, m3uUrl: String, epgUrl: String, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val id = dao.insertSubscription(
                SubscriptionEntity(
                    name = name.ifBlank { "قائمة M3U" },
                    type = "M3U",
                    m3uUrl = m3uUrl.trim(),
                    epgUrl = epgUrl.trim(),
                    isActive = true
                )
            )
            dao.setActiveSubscription(id)
            val result = syncRepo.syncSubscription(id)
            onDone(result.isSuccess)
        }
    }

    fun activateSubscription(subId: Long) {
        viewModelScope.launch {
            dao.setActiveSubscription(subId)
            _selectedLiveCategory.value = ""
            _selectedMovieCategory.value = ""
            _selectedSeriesCategory.value = ""
            showMessage("تم تفعيل الاشتراك")
        }
    }

    fun refreshSubscription(subId: Long) {
        viewModelScope.launch {
            syncRepo.syncSubscription(subId)
        }
    }

    fun deleteSubscription(subId: Long) {
        viewModelScope.launch {
            dao.deleteAllChannelsForSub(subId)
            dao.deleteAllCategoriesForSub(subId)
            dao.deleteAllEpisodesForSub(subId)
            dao.deleteEpgForSub(subId)
            dao.deleteSubscriptionById(subId)
            val remaining = dao.getAllSubscriptions()
            if (remaining.isNotEmpty() && remaining.none { it.isActive }) {
                dao.setActiveSubscription(remaining.first().id)
            }
            showMessage("تم حذف الاشتراك")
        }
    }

    // --- Categories & Parental ---
    fun selectCategory(kind: MediaKind, categoryId: String) {
        when (kind) {
            MediaKind.LIVE -> _selectedLiveCategory.value = categoryId
            MediaKind.MOVIE -> _selectedMovieCategory.value = categoryId
            MediaKind.SERIES -> _selectedSeriesCategory.value = categoryId
        }
    }

    fun setCategoryHidden(categoryId: Long, hidden: Boolean) {
        viewModelScope.launch { dao.setCategoryHidden(categoryId, hidden) }
    }

    fun setCategoryLocked(categoryId: Long, locked: Boolean) {
        viewModelScope.launch { dao.setCategoryLocked(categoryId, locked) }
    }

    fun unlockCategoryForSession(kind: String, categoryId: String) {
        _unlockedCategoryKeys.value = _unlockedCategoryKeys.value + "$kind|$categoryId"
    }

    suspend fun verifyParentalPin(pin: String): Boolean = settingsStore.verifyPin(pin)

    fun setParentalPin(pin: String) {
        viewModelScope.launch {
            settingsStore.setParentalPin(pin)
            showMessage(if (pin.isBlank()) "تم إلغاء الرقم السري" else "تم حفظ الرقم السري")
        }
    }

    // --- Playback ---
    fun playChannel(channel: ChannelEntity, contextList: List<ChannelEntity> = emptyList(), resumeMs: Long = 0L) {
        if (contextList.isNotEmpty()) {
            _currentChannelList.value = contextList
        } else if (channel.kind == "LIVE") {
            _currentChannelList.value = liveChannels.value
        }
        val kind = runCatching { MediaKind.valueOf(channel.kind) }.getOrDefault(MediaKind.LIVE)
        val catName = liveCategories.value.firstOrNull { it.categoryId == channel.categoryId }?.name ?: ""
        val req = PlaybackRequest(
            subscriptionId = channel.subscriptionId,
            kind = kind,
            streamId = channel.streamId,
            streamNumber = channel.streamNumber,
            title = channel.name,
            streamUrl = channel.streamUrl,
            logoUrl = channel.logoUrl,
            categoryId = channel.categoryId,
            categoryName = catName,
            epgChannelId = channel.epgChannelId,
            resumePositionMs = resumeMs
        )
        startPlayback(req)
    }

    fun playHistoryItem(item: WatchHistoryEntity) {
        val kind = runCatching { MediaKind.valueOf(item.kind) }.getOrDefault(MediaKind.LIVE)
        val req = PlaybackRequest(
            subscriptionId = item.subscriptionId,
            kind = kind,
            streamId = item.streamId,
            streamNumber = item.streamNumber,
            title = item.name,
            streamUrl = item.streamUrl,
            logoUrl = item.logoUrl,
            categoryId = item.categoryId,
            epgChannelId = item.epgChannelId,
            seriesId = item.seriesId,
            seasonNumber = item.seasonNumber,
            episodeNumber = item.episodeNumber,
            resumePositionMs = if (kind == MediaKind.LIVE) 0L else item.positionMs
        )
        startPlayback(req)
    }

    fun playFavoriteItem(item: FavoriteItemEntity) {
        val kind = runCatching { MediaKind.valueOf(item.kind) }.getOrDefault(MediaKind.LIVE)
        val req = PlaybackRequest(
            subscriptionId = item.subscriptionId,
            kind = kind,
            streamId = item.streamId,
            streamNumber = item.streamNumber,
            title = item.name,
            streamUrl = item.streamUrl,
            logoUrl = item.logoUrl,
            categoryId = item.categoryId,
            epgChannelId = item.epgChannelId
        )
        startPlayback(req)
    }

    fun playLastChannelFromWidget(): Boolean {
        val last = settings.value.lastChannel ?: return false
        val kind = runCatching { MediaKind.valueOf(last.kind) }.getOrDefault(MediaKind.LIVE)
        startPlayback(
            PlaybackRequest(
                subscriptionId = last.subscriptionId,
                kind = kind,
                streamId = last.streamId,
                streamNumber = last.streamNumber,
                title = last.name,
                streamUrl = last.streamUrl,
                logoUrl = last.logoUrl,
                categoryName = last.categoryName,
                epgChannelId = last.epgChannelId
            )
        )
        return true
    }

    fun loadSeriesEpisodes(series: ChannelEntity) {
        viewModelScope.launch {
            val sub = activeSubscription.value ?: return@launch
            _currentSeriesEpisodes.value = syncRepo.loadSeriesEpisodes(sub, series.streamId)
        }
    }

    fun playEpisode(series: ChannelEntity, episode: SeriesEpisodeEntity, allEpisodes: List<SeriesEpisodeEntity>, resumeMs: Long = 0L) {
        _currentSeriesEpisodes.value = allEpisodes
        val req = PlaybackRequest(
            subscriptionId = series.subscriptionId,
            kind = MediaKind.SERIES,
            streamId = episode.episodeId,
            streamNumber = episode.episodeNumber,
            title = "${series.name} • م${episode.seasonNumber} ح${episode.episodeNumber}",
            streamUrl = episode.streamUrl,
            logoUrl = episode.stillUrl.ifBlank { series.logoUrl },
            categoryId = series.categoryId,
            seriesId = series.streamId,
            seasonNumber = episode.seasonNumber,
            episodeNumber = episode.episodeNumber,
            resumePositionMs = resumeMs
        )
        startPlayback(req)
    }

    fun getNextEpisode(): SeriesEpisodeEntity? {
        val cur = playerState.value.currentRequest ?: return null
        if (cur.kind != MediaKind.SERIES) return null
        val list = _currentSeriesEpisodes.value
        val idx = list.indexOfFirst { it.episodeId == cur.streamId }
        return if (idx >= 0 && idx + 1 < list.size) list[idx + 1] else null
    }

    fun playNextEpisodeIfAvailable() {
        val cur = playerState.value.currentRequest ?: return
        val next = getNextEpisode() ?: return
        playerManager.consumeSeriesEnded()
        val seriesTitle = cur.title.substringBefore(" • ").trim()
        startPlayback(
            cur.copy(
                streamId = next.episodeId,
                streamNumber = next.episodeNumber,
                title = "$seriesTitle • م${next.seasonNumber} ح${next.episodeNumber}",
                streamUrl = next.streamUrl,
                seasonNumber = next.seasonNumber,
                episodeNumber = next.episodeNumber,
                resumePositionMs = 0L
            )
        )
    }

    private fun startPlayback(req: PlaybackRequest) {
        playerManager.play(req)
        viewModelScope.launch {
            val profileId = settings.value.activeProfileId
            dao.upsertWatchHistory(
                WatchHistoryEntity(
                    profileId = profileId,
                    subscriptionId = req.subscriptionId,
                    kind = req.kind.name,
                    streamId = req.streamId,
                    streamNumber = req.streamNumber,
                    seriesId = req.seriesId,
                    seasonNumber = req.seasonNumber,
                    episodeNumber = req.episodeNumber,
                    name = req.title,
                    logoUrl = req.logoUrl,
                    streamUrl = req.streamUrl,
                    categoryId = req.categoryId,
                    epgChannelId = req.epgChannelId,
                    positionMs = req.resumePositionMs,
                    durationMs = 0L,
                    watchedAt = System.currentTimeMillis()
                )
            )
            if (req.kind == MediaKind.LIVE) {
                settingsStore.setLastChannel(
                    LastChannelSnapshot(
                        subscriptionId = req.subscriptionId,
                        kind = req.kind.name,
                        streamId = req.streamId,
                        streamNumber = req.streamNumber,
                        name = req.title,
                        categoryName = req.categoryName,
                        logoUrl = req.logoUrl,
                        streamUrl = req.streamUrl,
                        epgChannelId = req.epgChannelId
                    )
                )
                LastChannelWidgetProvider.requestRefresh(app)
                // Refresh short EPG quietly
                activeSubscription.value?.let { sub ->
                    val list = syncRepo.fetchShortEpgIfNeeded(sub, req.streamId, req.epgChannelId)
                    if (list.isNotEmpty()) {
                        val key = req.epgChannelId.ifBlank { req.streamId }
                        _epgNowNext.value = _epgNowNext.value + (key to list)
                    }
                }
            }
        }
    }

    fun switchRelativeChannel(delta: Int) {
        val list = _currentChannelList.value.ifEmpty { liveChannels.value }
        if (list.isEmpty()) return
        val curId = playerState.value.currentRequest?.streamId
        val idx = list.indexOfFirst { it.streamId == curId }
        val targetIdx = if (idx < 0) 0 else (idx + delta + list.size) % list.size
        playChannel(list[targetIdx], list)
    }

    fun switchToChannelNumber(number: Int) {
        viewModelScope.launch {
            val sub = activeSubscription.value ?: return@launch
            val ch = dao.getChannelByNumber(sub.id, "LIVE", number)
            if (ch != null) {
                playChannel(ch, liveChannels.value)
            } else {
                showMessage("لا توجد قناة برقم $number")
            }
        }
    }

    fun loadEpgForVisibleChannels(channels: List<ChannelEntity>) {
        val sub = activeSubscription.value ?: return
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val windowEnd = now + 4 * 3_600_000L
            val programs = dao.getEpgWindow(sub.id, now, windowEnd)
            val grouped = programs.groupBy { it.epgChannelId }.mapValues { it.value.take(2) }
            if (grouped.isNotEmpty()) {
                _epgNowNext.value = _epgNowNext.value + grouped
            }
        }
    }

    // --- Search ---
    fun runSearch(query: String, saveHistory: Boolean = false) {
        viewModelScope.launch {
            val q = query.trim()
            if (q.isEmpty()) {
                _searchResults.value = emptyList()
                return@launch
            }
            val sub = activeSubscription.value ?: return@launch
            _searchResults.value = dao.searchAll(sub.id, q)
            if (saveHistory) {
                val pid = settings.value.activeProfileId
                dao.deleteSearchQueryByText(pid, q)
                dao.insertSearchQuery(SearchHistoryEntity(profileId = pid, query = q))
            }
        }
    }

    fun deleteSearchQuery(id: Long) {
        viewModelScope.launch { dao.deleteSearchQuery(id) }
    }

    fun clearSearchHistory() {
        viewModelScope.launch { dao.clearSearchHistory(settings.value.activeProfileId) }
    }

    // --- Favorites & Folders ---
    fun createFavoriteFolder(name: String) {
        viewModelScope.launch {
            if (name.isBlank()) return@launch
            dao.insertFavoriteFolder(FavoriteFolderEntity(profileId = settings.value.activeProfileId, name = name.trim()))
            showMessage("تم إنشاء فولدر «${name.trim()}»")
        }
    }

    fun renameFavoriteFolder(id: Long, newName: String) {
        viewModelScope.launch {
            if (newName.isBlank()) return@launch
            dao.renameFavoriteFolder(id, newName.trim())
        }
    }

    fun deleteFavoriteFolder(id: Long) {
        viewModelScope.launch {
            dao.deleteItemsInFolder(id)
            dao.deleteFavoriteFolder(id)
        }
    }

    fun addToFavoriteFolder(folderId: Long, channel: ChannelEntity) {
        viewModelScope.launch {
            dao.insertFavoriteItem(
                FavoriteItemEntity(
                    profileId = settings.value.activeProfileId,
                    folderId = folderId,
                    subscriptionId = channel.subscriptionId,
                    kind = channel.kind,
                    streamId = channel.streamId,
                    streamNumber = channel.streamNumber,
                    name = channel.name,
                    logoUrl = channel.logoUrl,
                    streamUrl = channel.streamUrl,
                    categoryId = channel.categoryId,
                    epgChannelId = channel.epgChannelId
                )
            )
            showMessage("تمت الإضافة إلى المفضلة")
        }
    }

    fun ensureDefaultFolderAndToggleFavorite(channel: ChannelEntity) {
        viewModelScope.launch {
            val pid = settings.value.activeProfileId
            val exists = favoriteItems.value.any {
                it.subscriptionId == channel.subscriptionId && it.kind == channel.kind && it.streamId == channel.streamId
            }
            if (exists) {
                dao.removeFavoriteEverywhere(pid, channel.subscriptionId, channel.kind, channel.streamId)
                showMessage("تمت الإزالة من المفضلة")
            } else {
                var folders = dao.getFavoriteFolders(pid)
                val folderId = if (folders.isEmpty()) {
                    dao.insertFavoriteFolder(FavoriteFolderEntity(profileId = pid, name = "المفضلة العامة"))
                } else folders.first().id
                addToFavoriteFolder(folderId, channel)
            }
        }
    }

    fun removeFavoriteItem(item: FavoriteItemEntity) {
        viewModelScope.launch {
            dao.removeFavoriteFromFolder(item.profileId, item.folderId, item.subscriptionId, item.kind, item.streamId)
        }
    }

    // --- Profiles ---
    fun switchProfile(profileId: Long) {
        viewModelScope.launch {
            settingsStore.setActiveProfile(profileId)
            showMessage("تم تبديل الملف الشخصي")
        }
    }

    fun addProfile(name: String, colorHex: Long) {
        viewModelScope.launch {
            if (name.isBlank()) return@launch
            val id = dao.insertProfile(ProfileEntity(name = name.trim(), avatarColorHex = colorHex))
            settingsStore.setActiveProfile(id)
            showMessage("تم إنشاء الملف «${name.trim()}»")
        }
    }

    fun deleteProfile(profile: ProfileEntity) {
        viewModelScope.launch {
            if (profile.isDefault) return@launch
            dao.deleteProfile(profile.id)
            val fallback = dao.getAllProfiles().firstOrNull()?.id ?: 1L
            settingsStore.setActiveProfile(fallback)
        }
    }

    // --- Settings ---
    fun setTheme(id: AppThemeId) = viewModelScope.launch { settingsStore.setTheme(id) }
    fun setSortMode(mode: SortMode) = viewModelScope.launch { settingsStore.setSortMode(mode) }
    fun setAutoRefreshHours(hours: Int) = viewModelScope.launch {
        settingsStore.setAutoRefreshHours(hours)
        CatalogSyncRepository.scheduleAutoRefresh(app, hours)
    }
    fun setVideoScaleMode(mode: VideoScaleMode) = viewModelScope.launch { settingsStore.setVideoScaleMode(mode) }
    fun setBufferProfile(profile: BufferProfile) = viewModelScope.launch { settingsStore.setBufferProfile(profile) }
    fun setLowNetMode(enabled: Boolean) = viewModelScope.launch { settingsStore.setLowNetMode(enabled) }
    fun setHwDecoder(enabled: Boolean) = viewModelScope.launch { settingsStore.setHwDecoder(enabled) }
    fun setAutoReconnect(enabled: Boolean) = viewModelScope.launch { settingsStore.setAutoReconnect(enabled) }
    fun setAutoPlayNextEpisode(enabled: Boolean) = viewModelScope.launch { settingsStore.setAutoPlayNextEpisode(enabled) }
    fun setSleepTimer(minutes: Int) = viewModelScope.launch {
        settingsStore.setSleepTimerMinutes(minutes)
        playerManager.setSleepTimer(minutes)
    }
    fun setSubtitleMode(mode: SubtitleMode) = viewModelScope.launch { settingsStore.setSubtitleMode(mode) }
    fun setArabicDialect(dialect: ArabicDialect) = viewModelScope.launch { settingsStore.setArabicDialect(dialect) }
    fun setCaptionFontSize(sp: Float) = viewModelScope.launch { settingsStore.setCaptionFontSize(sp) }
    fun setLiveTranslationEnabled(enabled: Boolean) = viewModelScope.launch { settingsStore.setLiveTranslationEnabled(enabled) }
    fun selectSpeechModel(modelId: String) = viewModelScope.launch { settingsStore.setSelectedSpeechModel(modelId) }

    fun downloadSpeechModel(spec: SpeechModelSpec) {
        viewModelScope.launch {
            modelManager.downloadModel(spec)
        }
    }

    fun deleteSpeechModel(modelId: String) {
        modelManager.deleteModel(modelId)
    }

    fun downloadMlKitArabic() {
        viewModelScope.launch {
            val ok = modelManager.ensureMlKitArabicDownloaded()
            showMessage(if (ok) "تم تنزيل حزمة الترجمة العربية المحلية بنجاح" else "تعذر تنزيل حزمة الترجمة")
        }
    }

    // --- Backup ---
    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            val res = backupManager.exportToUri(uri)
            showMessage(res.getOrElse { it.message ?: "فشل التصدير" })
        }
    }

    fun importBackup(uri: Uri) {
        viewModelScope.launch {
            val res = backupManager.importFromUri(uri)
            showMessage(res.getOrElse { it.message ?: "فشل الاستيراد" })
        }
    }
}
