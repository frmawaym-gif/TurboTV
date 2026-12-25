package com.turbotv.player.data.network

import android.content.Context
import android.net.Uri
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.turbotv.player.TurboTvApp
import com.turbotv.player.data.db.CategoryEntity
import com.turbotv.player.data.db.SubscriptionEntity
import com.turbotv.player.data.db.TurboTvDao
import com.turbotv.player.data.model.SyncProgress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

class CatalogSyncRepository(
    private val context: Context,
    private val dao: TurboTvDao,
    private val xtream: XtreamApiClient = XtreamApiClient(),
    private val m3uParser: M3uParser = M3uParser()
) {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val _syncProgress = MutableStateFlow(SyncProgress())
    val syncProgress: StateFlow<SyncProgress> = _syncProgress.asStateFlow()

    fun clearStatusMessage() {
        _syncProgress.value = _syncProgress.value.copy(completedMessage = null, errorMessage = null)
    }

    suspend fun syncSubscription(subscriptionId: Long): Result<SubscriptionEntity> = withContext(Dispatchers.IO) {
        val sub = dao.getSubscriptionById(subscriptionId)
            ?: return@withContext Result.failure(IllegalArgumentException("الاشتراك غير موجود"))

        // Preserve hidden & locked flags across refreshes!
        val prevHiddenKeys = dao.getHiddenCategories(subscriptionId)
            .map { "${it.kind}|${it.categoryId}" }.toHashSet()
        val prevLockedKeys = dao.getLockedCategories(subscriptionId)
            .map { "${it.kind}|${it.categoryId}" }.toHashSet()

        _syncProgress.value = SyncProgress(
            isRunning = true,
            stepLabel = "جاري الاتصال بالسيرفر...",
            fraction = 0.05f
        )

        try {
            val updated = if (sub.type == "XTREAM") {
                syncXtream(sub, prevHiddenKeys, prevLockedKeys)
            } else {
                syncM3u(sub, prevHiddenKeys, prevLockedKeys)
            }

            dao.updateSubscription(updated)
            dao.pruneExpiredEpg(System.currentTimeMillis() - 6 * 3_600_000L)

            val summaryMsg = buildString {
                append("تم تحميل الاشتراك بالكامل:\n")
                append("• ${updated.liveCount} قناة مباشرة\n")
                append("• ${updated.movieCount} فيلم\n")
                append("• ${updated.seriesCount} مسلسل\n")
                append("• ${updated.categoryCount} تصنيف")
            }
            _syncProgress.value = SyncProgress(
                isRunning = false,
                stepLabel = "اكتمل التحديث",
                fraction = 1f,
                liveCount = updated.liveCount,
                movieCount = updated.movieCount,
                seriesCount = updated.seriesCount,
                categoryCount = updated.categoryCount,
                completedMessage = summaryMsg
            )
            Result.success(updated)
        } catch (e: Exception) {
            val msg = e.message ?: "تعذر تحديث الاشتراك"
            _syncProgress.value = SyncProgress(
                isRunning = false,
                errorMessage = msg
            )
            Result.failure(e)
        }
    }

    private suspend fun syncXtream(
        sub: SubscriptionEntity,
        prevHidden: Set<String>,
        prevLocked: Set<String>
    ): SubscriptionEntity {
        val info = xtream.fetchAccountInfo(sub.serverUrl, sub.username, sub.password)

        // Categories
        _syncProgress.value = _syncProgress.value.copy(stepLabel = "جاري تحميل التصنيفات...", fraction = 0.12f)
        val liveCats = runCatching { xtream.fetchCategories(sub.id, sub.serverUrl, sub.username, sub.password, "LIVE", "get_live_categories") }.getOrDefault(emptyList())
        val movieCats = runCatching { xtream.fetchCategories(sub.id, sub.serverUrl, sub.username, sub.password, "MOVIE", "get_vod_categories") }.getOrDefault(emptyList())
        val seriesCats = runCatching { xtream.fetchCategories(sub.id, sub.serverUrl, sub.username, sub.password, "SERIES", "get_series_categories") }.getOrDefault(emptyList())
        val allCats = (liveCats + movieCats + seriesCats).map { cat ->
            val key = "${cat.kind}|${cat.categoryId}"
            cat.copy(isHidden = prevHidden.contains(key), isLocked = prevLocked.contains(key))
        }
        dao.deleteAllCategoriesForSub(sub.id)
        if (allCats.isNotEmpty()) dao.insertCategories(allCats)

        // Live channels
        dao.deleteChannelsForKind(sub.id, "LIVE")
        _syncProgress.value = _syncProgress.value.copy(stepLabel = "جاري تحميل القنوات المباشرة...", fraction = 0.25f)
        val liveCount = xtream.streamCatalog(
            sub.id, sub.serverUrl, sub.username, sub.password,
            kind = "LIVE", action = "get_live_streams"
        ) { batch, total ->
            dao.insertChannels(batch)
            _syncProgress.value = _syncProgress.value.copy(
                stepLabel = "تم تحميل $total قناة مباشرة...",
                liveCount = total,
                fraction = 0.35f
            )
        }

        // Movies
        dao.deleteChannelsForKind(sub.id, "MOVIE")
        _syncProgress.value = _syncProgress.value.copy(stepLabel = "جاري تحميل الأفلام...", fraction = 0.55f)
        val movieCount = runCatching {
            xtream.streamCatalog(
                sub.id, sub.serverUrl, sub.username, sub.password,
                kind = "MOVIE", action = "get_vod_streams"
            ) { batch, total ->
                dao.insertChannels(batch)
                _syncProgress.value = _syncProgress.value.copy(
                    stepLabel = "تم تحميل $total فيلم...",
                    movieCount = total,
                    fraction = 0.65f
                )
            }
        }.getOrDefault(0)

        // Series
        dao.deleteChannelsForKind(sub.id, "SERIES")
        _syncProgress.value = _syncProgress.value.copy(stepLabel = "جاري تحميل المسلسلات...", fraction = 0.78f)
        val seriesCount = runCatching {
            xtream.streamCatalog(
                sub.id, sub.serverUrl, sub.username, sub.password,
                kind = "SERIES", action = "get_series"
            ) { batch, total ->
                dao.insertChannels(batch)
                _syncProgress.value = _syncProgress.value.copy(
                    stepLabel = "تم تحميل $total مسلسل...",
                    seriesCount = total,
                    fraction = 0.88f
                )
            }
        }.getOrDefault(0)

        // Optional XMLTV EPG
        val epgUrl = sub.epgUrl.ifBlank {
            "${xtream.normalizeServerUrl(sub.serverUrl)}/xmltv.php?username=${sub.username}&password=${sub.password}"
        }
        if (epgUrl.isNotBlank()) {
            _syncProgress.value = _syncProgress.value.copy(stepLabel = "جاري تحديث دليل البرامج EPG...", fraction = 0.94f)
            runCatching {
                dao.deleteEpgForSub(sub.id)
                xtream.streamXmlTvEpg(sub.id, epgUrl) { batch ->
                    dao.insertEpgPrograms(batch)
                }
            }
        }

        return sub.copy(
            serverUrl = xtream.normalizeServerUrl(sub.serverUrl),
            status = info.status,
            expDateMillis = info.expDateMillis,
            maxConnections = info.maxConnections,
            lastSyncMillis = System.currentTimeMillis(),
            liveCount = liveCount,
            movieCount = movieCount,
            seriesCount = seriesCount,
            categoryCount = allCats.size
        )
    }

    private suspend fun syncM3u(
        sub: SubscriptionEntity,
        prevHidden: Set<String>,
        prevLocked: Set<String>
    ): SubscriptionEntity {
        dao.deleteAllChannelsForSub(sub.id)
        dao.deleteAllCategoriesForSub(sub.id)

        _syncProgress.value = _syncProgress.value.copy(stepLabel = "جاري قراءة قائمة M3U...", fraction = 0.2f)
        val inputStream = if (sub.m3uUrl.startsWith("content://", ignoreCase = true)) {
            context.contentResolver.openInputStream(Uri.parse(sub.m3uUrl))
                ?: throw IllegalStateException("تعذر فتح ملف M3U المحلي")
        } else {
            val req = Request.Builder()
                .url(sub.m3uUrl.trim())
                .header("User-Agent", "TurboTV/1.0 (Android IPTV)")
                .build()
            val res = httpClient.newCall(req).execute()
            if (!res.isSuccessful) {
                res.close()
                throw IllegalStateException("تعذر تحميل رابط M3U (${res.code})")
            }
            res.body?.byteStream() ?: throw IllegalStateException("ملف M3U فارغ")
        }

        val summary = inputStream.use { stream ->
            m3uParser.parseStream(
                subId = sub.id,
                inputStream = stream,
                onBatch = { batch, total ->
                    dao.insertChannels(batch)
                    _syncProgress.value = _syncProgress.value.copy(
                        stepLabel = "تم تحميل $total عنصر...",
                        fraction = 0.6f
                    )
                },
                onCategories = { cats: List<CategoryEntity> ->
                    val preserved = cats.map { cat ->
                        val key = "${cat.kind}|${cat.categoryId}"
                        cat.copy(isHidden = prevHidden.contains(key), isLocked = prevLocked.contains(key))
                    }
                    dao.insertCategories(preserved)
                }
            )
        }

        val epgToFetch = sub.epgUrl.ifBlank { summary.detectedEpgUrl }
        if (epgToFetch.isNotBlank()) {
            _syncProgress.value = _syncProgress.value.copy(stepLabel = "جاري تحديث دليل البرامج EPG...", fraction = 0.92f)
            runCatching {
                dao.deleteEpgForSub(sub.id)
                xtream.streamXmlTvEpg(sub.id, epgToFetch) { batch ->
                    dao.insertEpgPrograms(batch)
                }
            }
        }

        return sub.copy(
            epgUrl = epgToFetch,
            status = "Active",
            lastSyncMillis = System.currentTimeMillis(),
            liveCount = summary.liveCount,
            movieCount = summary.movieCount,
            seriesCount = summary.seriesCount,
            categoryCount = summary.categoryCount
        )
    }

    suspend fun loadSeriesEpisodes(sub: SubscriptionEntity, seriesId: String) = withContext(Dispatchers.IO) {
        val cached = dao.getEpisodes(sub.id, seriesId)
        if (cached.isNotEmpty() || sub.type != "XTREAM") return@withContext cached
        val fetched = runCatching {
            xtream.fetchSeriesEpisodes(sub.id, sub.serverUrl, sub.username, sub.password, seriesId)
        }.getOrDefault(emptyList())
        if (fetched.isNotEmpty()) {
            dao.deleteEpisodesForSeries(sub.id, seriesId)
            dao.insertEpisodes(fetched)
        }
        fetched
    }

    suspend fun fetchShortEpgIfNeeded(sub: SubscriptionEntity, streamId: String, epgId: String) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val key = epgId.ifBlank { streamId }
        val existing = dao.getNowAndNextEpg(sub.id, key, now)
        if (existing.isNotEmpty() || sub.type != "XTREAM") return@withContext existing
        val fetched = xtream.fetchShortEpg(sub.id, sub.serverUrl, sub.username, sub.password, streamId, key)
        if (fetched.isNotEmpty()) {
            dao.deleteEpgForChannel(sub.id, key)
            dao.insertEpgPrograms(fetched)
        }
        fetched
    }

    companion object {
        private const val WORK_NAME = "turbotv_auto_refresh"

        fun scheduleAutoRefresh(context: Context, intervalHours: Int) {
            val wm = WorkManager.getInstance(context)
            if (intervalHours <= 0) {
                wm.cancelUniqueWork(WORK_NAME)
                return
            }
            val request = PeriodicWorkRequestBuilder<CatalogRefreshWorker>(
                intervalHours.toLong().coerceAtLeast(1L),
                TimeUnit.HOURS
            )
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .build()
            wm.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
        }
    }
}

class CatalogRefreshWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? TurboTvApp ?: return Result.success()
        val active = app.container.dao.getActiveSubscription() ?: return Result.success()
        val syncResult = app.container.syncRepository.syncSubscription(active.id)
        return if (syncResult.isSuccess) Result.success() else Result.retry()
    }
}
