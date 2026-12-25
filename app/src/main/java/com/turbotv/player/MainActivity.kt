package com.turbotv.player

import android.app.PictureInPictureParams
import android.app.UiModeManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.turbotv.player.data.model.MediaKind
import com.turbotv.player.data.model.VideoScaleMode
import com.turbotv.player.ui.TurboTvViewModel
import com.turbotv.player.ui.screens.AddSubscriptionScreen
import com.turbotv.player.ui.screens.CatalogScreen
import com.turbotv.player.ui.screens.FavoritesScreen
import com.turbotv.player.ui.screens.HomeScreen
import com.turbotv.player.ui.screens.LiveTvScreen
import com.turbotv.player.ui.screens.PlayerScreen
import com.turbotv.player.ui.screens.SavedSubscriptionsScreen
import com.turbotv.player.ui.screens.SearchScreen
import com.turbotv.player.ui.screens.SettingsScreen
import com.turbotv.player.ui.theme.LocalTurboPalette
import com.turbotv.player.ui.theme.TurboColors
import com.turbotv.player.ui.theme.TurboTvTheme
import com.turbotv.player.widget.LastChannelWidgetProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class AppRoute(val labelAr: String, val icon: ImageVector) {
    HOME("الرئيسية", Icons.Rounded.Home),
    LIVE("مباشر", Icons.Rounded.LiveTv),
    MOVIES("أفلام", Icons.Rounded.Movie),
    SERIES("مسلسلات", Icons.Rounded.VideoLibrary),
    FAVORITES("المفضلة", Icons.Rounded.Favorite),
    SEARCH("بحث", Icons.Rounded.Search),
    SAVED_SUBS("اشتراكاتي", Icons.Rounded.Subscriptions),
    ADD_SUB("إضافة", Icons.Rounded.Add),
    SETTINGS("إعدادات", Icons.Rounded.Settings),
    PLAYER("المشغل", Icons.Rounded.LiveTv)
}

class MainActivity : ComponentActivity() {

    private val viewModel: TurboTvViewModel by viewModels()
    private var currentRoute by mutableStateOf(AppRoute.HOME)
    private var previousRoute by mutableStateOf(AppRoute.HOME)
    private var isInPip by mutableStateOf(false)
    private var numericBuffer by mutableStateOf("")
    private var numericSubmitJob: Job? = null
    private var isTvDevice = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val uiMode = getSystemService(Context.UI_MODE_SERVICE) as UiModeManager
        isTvDevice = uiMode.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION

        handleWidgetIntent(intent)

        setContent {
            val settings by viewModel.settings.collectAsState()
            val subscriptions by viewModel.subscriptions.collectAsState()
            val activeSub by viewModel.activeSubscription.collectAsState()
            val profiles by viewModel.profiles.collectAsState()
            val syncProgress by viewModel.syncProgress.collectAsState()
            val playerState by viewModel.playerState.collectAsState()
            val liveCaption by viewModel.liveTranslationCaption.collectAsState()
            val modelState by viewModel.modelDownloadState.collectAsState()

            val liveCategories by viewModel.liveCategories.collectAsState()
            val movieCategories by viewModel.movieCategories.collectAsState()
            val seriesCategories by viewModel.seriesCategories.collectAsState()
            val allCategories by viewModel.allCategoriesForSettings.collectAsState()

            val liveChannels by viewModel.liveChannels.collectAsState()
            val movies by viewModel.movies.collectAsState()
            val series by viewModel.series.collectAsState()
            val currentChannelList by viewModel.currentChannelList.collectAsState()
            val episodes by viewModel.currentSeriesEpisodes.collectAsState()

            val selectedLiveCat by viewModel.selectedLiveCategory.collectAsState()
            val selectedMovieCat by viewModel.selectedMovieCategory.collectAsState()
            val selectedSeriesCat by viewModel.selectedSeriesCategory.collectAsState()
            val unlockedKeys by viewModel.unlockedCategoryKeys.collectAsState()

            val favFolders by viewModel.favoriteFolders.collectAsState()
            val favItems by viewModel.favoriteItems.collectAsState()
            val continueWatching by viewModel.continueWatching.collectAsState()
            val recentLive by viewModel.recentLive.collectAsState()
            val searchHistory by viewModel.searchHistory.collectAsState()
            val searchResults by viewModel.searchResults.collectAsState()
            val epgMap by viewModel.epgNowNext.collectAsState()
            val toastMsg by viewModel.toastMessage.collectAsState()

            LaunchedEffect(toastMsg) {
                if (toastMsg != null) {
                    Toast.makeText(this@MainActivity, toastMsg, Toast.LENGTH_SHORT).show()
                    viewModel.clearMessage()
                }
            }

            // Fullscreen system bars when playing in landscape or TV
            LaunchedEffect(currentRoute) {
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                if (currentRoute == AppRoute.PLAYER &&
                    (isTvDevice || resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE)
                ) {
                    controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    controller.hide(WindowInsetsCompat.Type.systemBars())
                } else {
                    controller.show(WindowInsetsCompat.Type.systemBars())
                }
            }

            TurboTvTheme(themeId = settings.themeId) {
                if (currentRoute == AppRoute.PLAYER) {
                    PlayerScreen(
                        exoPlayer = viewModel.playerManager.exoPlayer,
                        playerState = playerState,
                        settings = settings,
                        liveTranslationCaption = liveCaption,
                        channelList = currentChannelList.ifEmpty { liveChannels },
                        epgMap = epgMap,
                        isInPipMode = isInPip,
                        isTvDevice = isTvDevice,
                        numericOsd = numericBuffer,
                        nextEpisode = viewModel.getNextEpisode(),
                        onBack = {
                            viewModel.playerManager.stop()
                            currentRoute = previousRoute
                        },
                        onTogglePlayPause = { viewModel.playerManager.togglePlayPause() },
                        onPrevChannel = { viewModel.switchRelativeChannel(-1) },
                        onNextChannel = { viewModel.switchRelativeChannel(1) },
                        onSelectChannel = { ch -> viewModel.playChannel(ch, currentChannelList.ifEmpty { liveChannels }) },
                        onSeekTo = { ms -> viewModel.playerManager.seekTo(ms) },
                        onCycleScaleMode = {
                            val next = when (settings.videoScaleMode) {
                                VideoScaleMode.FILL_LANDSCAPE -> VideoScaleMode.FIT
                                VideoScaleMode.FIT -> VideoScaleMode.STRETCH
                                VideoScaleMode.STRETCH -> VideoScaleMode.FILL_LANDSCAPE
                            }
                            viewModel.setVideoScaleMode(next)
                        },
                        onSelectTrack = { type, opt -> viewModel.playerManager.selectTrack(type, opt) },
                        onToggleCaptions = { viewModel.setLiveTranslationEnabled(!settings.liveTranslationEnabled) },
                        onSetSleepTimer = { m -> viewModel.setSleepTimer(m) },
                        onEnterPip = { enterVideoPip() },
                        onPlayNextEpisode = { viewModel.playNextEpisodeIfAvailable() },
                        onDismissNextEpisode = { viewModel.playerManager.consumeSeriesEnded() }
                    )
                } else {
                    val palette = LocalTurboPalette.current
                    val content: @Composable () -> Unit = {
                        when (currentRoute) {
                            AppRoute.HOME -> HomeScreen(
                                activeSub = activeSub,
                                profiles = profiles,
                                activeProfileId = settings.activeProfileId,
                                continueWatching = continueWatching,
                                recentLive = recentLive,
                                favorites = favItems,
                                syncProgress = syncProgress,
                                onSwitchProfile = { viewModel.switchProfile(it) },
                                onOpenLive = { currentRoute = AppRoute.LIVE },
                                onOpenMovies = { currentRoute = AppRoute.MOVIES },
                                onOpenSeries = { currentRoute = AppRoute.SERIES },
                                onOpenSavedSubs = { currentRoute = AppRoute.SAVED_SUBS },
                                onOpenAddSub = { currentRoute = AppRoute.ADD_SUB },
                                onRefreshActive = { viewModel.refreshSubscription(it) },
                                onPlayHistory = { entry ->
                                    openPlayer()
                                    viewModel.playHistoryItem(entry)
                                },
                                onPlayFavorite = { fav ->
                                    openPlayer()
                                    viewModel.playFavoriteItem(fav)
                                },
                                onDismissSyncMessage = { viewModel.syncRepo.clearStatusMessage() }
                            )

                            AppRoute.LIVE -> LiveTvScreen(
                                categories = liveCategories,
                                channels = liveChannels,
                                selectedCategoryId = selectedLiveCat,
                                unlockedKeys = unlockedKeys,
                                sortMode = settings.sortMode,
                                favorites = favItems,
                                epgMap = epgMap,
                                onSelectCategory = { viewModel.selectCategory(MediaKind.LIVE, it) },
                                onUnlockCategory = { viewModel.unlockCategoryForSession("LIVE", it) },
                                onVerifyPin = { viewModel.verifyParentalPin(it) },
                                onChangeSort = { viewModel.setSortMode(it) },
                                onPlayChannel = { ch, list ->
                                    openPlayer()
                                    viewModel.playChannel(ch, list)
                                },
                                onToggleFavorite = { viewModel.ensureDefaultFolderAndToggleFavorite(it) },
                                onLoadEpg = { viewModel.loadEpgForVisibleChannels(it) },
                                onOpenAddSub = { currentRoute = AppRoute.ADD_SUB }
                            )

                            AppRoute.MOVIES -> CatalogScreen(
                                kind = MediaKind.MOVIE,
                                categories = movieCategories,
                                items = movies,
                                selectedCategoryId = selectedMovieCat,
                                unlockedKeys = unlockedKeys,
                                favorites = favItems,
                                episodes = emptyList(),
                                onSelectCategory = { viewModel.selectCategory(MediaKind.MOVIE, it) },
                                onUnlockCategory = { viewModel.unlockCategoryForSession("MOVIE", it) },
                                onVerifyPin = { viewModel.verifyParentalPin(it) },
                                onPlayMovie = { item ->
                                    openPlayer()
                                    viewModel.playChannel(item)
                                },
                                onLoadEpisodes = {},
                                onPlayEpisode = { _, _, _ -> },
                                onToggleFavorite = { viewModel.ensureDefaultFolderAndToggleFavorite(it) },
                                onOpenAddSub = { currentRoute = AppRoute.ADD_SUB }
                            )

                            AppRoute.SERIES -> CatalogScreen(
                                kind = MediaKind.SERIES,
                                categories = seriesCategories,
                                items = series,
                                selectedCategoryId = selectedSeriesCat,
                                unlockedKeys = unlockedKeys,
                                favorites = favItems,
                                episodes = episodes,
                                onSelectCategory = { viewModel.selectCategory(MediaKind.SERIES, it) },
                                onUnlockCategory = { viewModel.unlockCategoryForSession("SERIES", it) },
                                onVerifyPin = { viewModel.verifyParentalPin(it) },
                                onPlayMovie = {},
                                onLoadEpisodes = { viewModel.loadSeriesEpisodes(it) },
                                onPlayEpisode = { s, ep, all ->
                                    openPlayer()
                                    viewModel.playEpisode(s, ep, all)
                                },
                                onToggleFavorite = { viewModel.ensureDefaultFolderAndToggleFavorite(it) },
                                onOpenAddSub = { currentRoute = AppRoute.ADD_SUB }
                            )

                            AppRoute.FAVORITES -> FavoritesScreen(
                                folders = favFolders,
                                items = favItems,
                                onCreateFolder = { viewModel.createFavoriteFolder(it) },
                                onDeleteFolder = { viewModel.deleteFavoriteFolder(it) },
                                onPlayItem = { fav ->
                                    openPlayer()
                                    viewModel.playFavoriteItem(fav)
                                },
                                onRemoveItem = { viewModel.removeFavoriteItem(it) }
                            )

                            AppRoute.SEARCH -> SearchScreen(
                                results = searchResults,
                                history = searchHistory,
                                onSearch = { q, save -> viewModel.runSearch(q, save) },
                                onDeleteHistory = { viewModel.deleteSearchQuery(it) },
                                onClearHistory = { viewModel.clearSearchHistory() },
                                onSelectResult = { item ->
                                    if (item.kind == "SERIES") {
                                        currentRoute = AppRoute.SERIES
                                    } else {
                                        openPlayer()
                                        viewModel.playChannel(item)
                                    }
                                }
                            )

                            AppRoute.SAVED_SUBS -> SavedSubscriptionsScreen(
                                subscriptions = subscriptions,
                                syncProgress = syncProgress,
                                onActivate = { viewModel.activateSubscription(it) },
                                onRefresh = { viewModel.refreshSubscription(it) },
                                onDelete = { viewModel.deleteSubscription(it) },
                                onOpenAddNew = { currentRoute = AppRoute.ADD_SUB },
                                onDismissSyncMessage = { viewModel.syncRepo.clearStatusMessage() }
                            )

                            AppRoute.ADD_SUB -> AddSubscriptionScreen(
                                syncProgress = syncProgress,
                                onAddXtream = { name, srv, user, pass, epg, done ->
                                    viewModel.addXtreamSubscription(name, srv, user, pass, epg, done)
                                },
                                onAddM3u = { name, url, epg, done ->
                                    viewModel.addM3uSubscription(name, url, epg, done)
                                },
                                onOpenSavedSubs = { currentRoute = AppRoute.SAVED_SUBS },
                                onDoneNavigateHome = { currentRoute = AppRoute.HOME }
                            )

                            AppRoute.SETTINGS -> SettingsScreen(
                                settings = settings,
                                profiles = profiles,
                                allCategories = allCategories,
                                modelState = modelState,
                                onSetTheme = { viewModel.setTheme(it) },
                                onSetSortMode = { viewModel.setSortMode(it) },
                                onSetAutoRefreshHours = { viewModel.setAutoRefreshHours(it) },
                                onSetBufferProfile = { viewModel.setBufferProfile(it) },
                                onSetLowNetMode = { viewModel.setLowNetMode(it) },
                                onSetHwDecoder = { viewModel.setHwDecoder(it) },
                                onSetAutoReconnect = { viewModel.setAutoReconnect(it) },
                                onSetAutoPlayNext = { viewModel.setAutoPlayNextEpisode(it) },
                                onSetScaleMode = { viewModel.setVideoScaleMode(it) },
                                onSetSleepTimer = { viewModel.setSleepTimer(it) },
                                onSetSubtitleMode = { viewModel.setSubtitleMode(it) },
                                onSetDialect = { viewModel.setArabicDialect(it) },
                                onSetCaptionFontSize = { viewModel.setCaptionFontSize(it) },
                                onSetLiveTranslationEnabled = { viewModel.setLiveTranslationEnabled(it) },
                                onSelectSpeechModel = { viewModel.selectSpeechModel(it) },
                                onDownloadSpeechModel = { viewModel.downloadSpeechModel(it) },
                                onDeleteSpeechModel = { viewModel.deleteSpeechModel(it) },
                                onDownloadMlKitArabic = { viewModel.downloadMlKitArabic() },
                                onSwitchProfile = { viewModel.switchProfile(it) },
                                onAddProfile = { n, c -> viewModel.addProfile(n, c) },
                                onDeleteProfile = { viewModel.deleteProfile(it) },
                                onSetParentalPin = { viewModel.setParentalPin(it) },
                                onSetCategoryHidden = { id, h -> viewModel.setCategoryHidden(id, h) },
                                onSetCategoryLocked = { id, l -> viewModel.setCategoryLocked(id, l) },
                                onExportBackup = { viewModel.exportBackup(it) },
                                onImportBackup = { viewModel.importBackup(it) },
                                onOpenSavedSubs = { currentRoute = AppRoute.SAVED_SUBS },
                                onOpenAddSub = { currentRoute = AppRoute.ADD_SUB }
                            )

                            AppRoute.PLAYER -> Unit
                        }
                    }

                    if (isTvDevice) {
                        // Android TV side-rail layout optimized for D-Pad remotes
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(palette.background)
                        ) {
                            TvSideRail(
                                currentRoute = currentRoute,
                                onNavigate = { currentRoute = it }
                            )
                            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                content()
                            }
                        }
                    } else {
                        // Phone/Tablet bottom bar layout
                        Scaffold(
                            containerColor = palette.background,
                            bottomBar = {
                                val navItems = listOf(
                                    AppRoute.HOME,
                                    AppRoute.LIVE,
                                    AppRoute.MOVIES,
                                    AppRoute.SERIES,
                                    AppRoute.FAVORITES,
                                    AppRoute.SEARCH,
                                    AppRoute.SETTINGS
                                )
                                NavigationBar(containerColor = palette.surface) {
                                    navItems.forEach { route ->
                                        NavigationBarItem(
                                            selected = currentRoute == route,
                                            onClick = { currentRoute = route },
                                            icon = { Icon(route.icon, contentDescription = route.labelAr) },
                                            label = { Text(route.labelAr, fontSize = 10.sp, maxLines = 1) },
                                            colors = NavigationBarItemDefaults.colors(
                                                selectedIconColor = Color.White,
                                                selectedTextColor = palette.accent,
                                                indicatorColor = TurboColors.ActiveBlue,
                                                unselectedIconColor = TurboColors.TextSecondary,
                                                unselectedTextColor = TurboColors.TextSecondary
                                            )
                                        )
                                    }
                                }
                            }
                        ) { innerPadding ->
                            Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                                content()
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleWidgetIntent(intent)
    }

    private fun handleWidgetIntent(intent: Intent?) {
        if (intent?.action == LastChannelWidgetProvider.ACTION_PLAY_LAST) {
            if (viewModel.playLastChannelFromWidget()) {
                currentRoute = AppRoute.PLAYER
            }
        }
    }

    private fun openPlayer() {
        if (currentRoute != AppRoute.PLAYER) previousRoute = currentRoute
        currentRoute = AppRoute.PLAYER
    }

    private fun enterVideoPip() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
            enterPictureInPictureMode(params)
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (currentRoute == AppRoute.PLAYER && viewModel.playerState.value.isPlaying) {
            enterVideoPip()
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPip = isInPictureInPictureMode
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (currentRoute == AppRoute.PLAYER) {
            when (keyCode) {
                KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_DPAD_UP -> {
                    viewModel.switchRelativeChannel(1)
                    return true
                }
                KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_DPAD_DOWN -> {
                    viewModel.switchRelativeChannel(-1)
                    return true
                }
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                    viewModel.playerManager.togglePlayPause()
                    return true
                }
                KeyEvent.KEYCODE_0, KeyEvent.KEYCODE_1, KeyEvent.KEYCODE_2,
                KeyEvent.KEYCODE_3, KeyEvent.KEYCODE_4, KeyEvent.KEYCODE_5,
                KeyEvent.KEYCODE_6, KeyEvent.KEYCODE_7, KeyEvent.KEYCODE_8,
                KeyEvent.KEYCODE_9 -> {
                    val digit = (keyCode - KeyEvent.KEYCODE_0).toString()
                    numericBuffer = (numericBuffer + digit).take(5)
                    numericSubmitJob?.cancel()
                    numericSubmitJob = lifecycleScope.launch {
                        delay(1_400L)
                        numericBuffer.toIntOrNull()?.let { viewModel.switchToChannelNumber(it) }
                        numericBuffer = ""
                    }
                    return true
                }
                KeyEvent.KEYCODE_BACK -> {
                    viewModel.playerManager.stop()
                    currentRoute = previousRoute
                    return true
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onStop() {
        super.onStop()
        if (!isInPip && currentRoute == AppRoute.PLAYER) {
            // Keep playback stopped only if user left app without PiP
            viewModel.playerManager.stop()
        }
    }
}

@Composable
private fun TvSideRail(
    currentRoute: AppRoute,
    onNavigate: (AppRoute) -> Unit
) {
    val palette = LocalTurboPalette.current
    val routes = listOf(
        AppRoute.HOME,
        AppRoute.LIVE,
        AppRoute.MOVIES,
        AppRoute.SERIES,
        AppRoute.FAVORITES,
        AppRoute.SEARCH,
        AppRoute.SAVED_SUBS,
        AppRoute.ADD_SUB,
        AppRoute.SETTINGS
    )
    Column(
        modifier = Modifier
            .width(178.dp)
            .fillMaxHeight()
            .background(palette.surface)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "TurboTV",
            color = palette.accent,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
        )
        routes.forEach { route ->
            val active = currentRoute == route
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (active) TurboColors.ActiveBlue else Color.Transparent)
                    .clickable { onNavigate(route) }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(route.icon, null, tint = if (active) Color.White else TurboColors.TextSecondary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    route.labelAr,
                    color = if (active) Color.White else TurboColors.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                )
            }
        }
    }
}
