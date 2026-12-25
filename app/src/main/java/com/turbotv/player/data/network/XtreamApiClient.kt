package com.turbotv.player.data.network

import android.util.Base64
import android.util.JsonReader
import android.util.JsonToken
import com.turbotv.player.data.db.CategoryEntity
import com.turbotv.player.data.db.ChannelEntity
import com.turbotv.player.data.db.EpgProgramEntity
import com.turbotv.player.data.db.SeriesEpisodeEntity
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.InputStream
import java.io.InputStreamReader
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

data class XtreamAccountInfo(
    val status: String,
    val expDateMillis: Long?,
    val maxConnections: Int,
    val serverProtocol: String = "http"
)

class XtreamApiClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
) {

    fun normalizeServerUrl(raw: String): String {
        var s = raw.trim()
        if (!s.startsWith("http://", ignoreCase = true) && !s.startsWith("https://", ignoreCase = true)) {
            s = "http://$s"
        }
        while (s.endsWith("/")) s = s.dropLast(1)
        return s
    }

    private fun apiUrl(server: String, user: String, pass: String, action: String? = null, extra: String = ""): String {
        val base = normalizeServerUrl(server)
        val u = URLEncoder.encode(user.trim(), "UTF-8")
        val p = URLEncoder.encode(pass.trim(), "UTF-8")
        val act = if (action != null) "&action=$action" else ""
        return "$base/player_api.php?username=$u&password=$p$act$extra"
    }

    private fun getStream(url: String): InputStream {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "TurboTV/1.0 (Android IPTV)")
            .build()
        val res = client.newCall(req).execute()
        if (!res.isSuccessful) {
            res.close()
            throw IllegalStateException("خطأ من السيرفر (${res.code})")
        }
        return res.body?.byteStream() ?: throw IllegalStateException("رد فارغ من السيرفر")
    }

    fun fetchAccountInfo(server: String, user: String, pass: String): XtreamAccountInfo {
        getStream(apiUrl(server, user, pass)).use { stream ->
            JsonReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
                reader.isLenient = true
                var auth = 1
                var status = "Unknown"
                var expSec: Long? = null
                var maxConn = 0
                var protocol = "http"

                if (reader.peek() != JsonToken.BEGIN_OBJECT) {
                    throw IllegalStateException("بيانات السيرفر غير صالحة")
                }
                reader.beginObject()
                while (reader.hasNext()) {
                    when (reader.nextName()) {
                        "user_info" -> if (reader.peek() == JsonToken.BEGIN_OBJECT) {
                            reader.beginObject()
                            while (reader.hasNext()) {
                                when (reader.nextName()) {
                                    "auth" -> auth = reader.readIntSafe(1)
                                    "status" -> status = reader.readStringSafe("Active")
                                    "exp_date" -> {
                                        val s = reader.readStringSafe("")
                                        expSec = s.toLongOrNull()
                                    }
                                    "max_connections" -> maxConn = reader.readIntSafe(0)
                                    else -> reader.skipValue()
                                }
                            }
                            reader.endObject()
                        } else reader.skipValue()

                        "server_info" -> if (reader.peek() == JsonToken.BEGIN_OBJECT) {
                            reader.beginObject()
                            while (reader.hasNext()) {
                                when (reader.nextName()) {
                                    "server_protocol" -> protocol = reader.readStringSafe("http")
                                    else -> reader.skipValue()
                                }
                            }
                            reader.endObject()
                        } else reader.skipValue()

                        else -> reader.skipValue()
                    }
                }
                reader.endObject()

                if (auth == 0) {
                    throw IllegalStateException("اسم المستخدم أو كلمة المرور غير صحيحة")
                }
                return XtreamAccountInfo(
                    status = status,
                    expDateMillis = expSec?.takeIf { it > 0 }?.times(1000L),
                    maxConnections = maxConn,
                    serverProtocol = protocol
                )
            }
        }
    }

    fun fetchCategories(
        subId: Long,
        server: String,
        user: String,
        pass: String,
        kind: String,
        action: String
    ): List<CategoryEntity> {
        val result = ArrayList<CategoryEntity>(64)
        getStream(apiUrl(server, user, pass, action)).use { stream ->
            JsonReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
                reader.isLenient = true
                if (reader.peek() != JsonToken.BEGIN_ARRAY) return emptyList()
                reader.beginArray()
                var order = 0
                while (reader.hasNext()) {
                    if (reader.peek() != JsonToken.BEGIN_OBJECT) {
                        reader.skipValue(); continue
                    }
                    var catId = ""
                    var catName = ""
                    reader.beginObject()
                    while (reader.hasNext()) {
                        when (reader.nextName()) {
                            "category_id" -> catId = reader.readStringSafe("")
                            "category_name" -> catName = reader.readStringSafe("")
                            else -> reader.skipValue()
                        }
                    }
                    reader.endObject()
                    if (catId.isNotBlank()) {
                        result.add(
                            CategoryEntity(
                                subscriptionId = subId,
                                kind = kind,
                                categoryId = catId,
                                name = catName.ifBlank { "بدون اسم" },
                                sortOrder = order++
                            )
                        )
                    }
                }
                reader.endArray()
            }
        }
        return result
    }

    /**
     * Streaming parser: emits batches directly to Room to avoid loading 50k+ objects in RAM at once.
     */
    suspend fun streamCatalog(
        subId: Long,
        server: String,
        user: String,
        pass: String,
        kind: String,
        action: String,
        batchSize: Int = 500,
        onBatch: suspend (List<ChannelEntity>, Int) -> Unit
    ): Int {
        val base = normalizeServerUrl(server)
        val encUser = URLEncoder.encode(user.trim(), "UTF-8")
        val encPass = URLEncoder.encode(pass.trim(), "UTF-8")
        val batch = ArrayList<ChannelEntity>(batchSize)
        var total = 0

        getStream(apiUrl(server, user, pass, action)).use { stream ->
            JsonReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
                reader.isLenient = true
                if (reader.peek() != JsonToken.BEGIN_ARRAY) return 0
                reader.beginArray()
                while (reader.hasNext()) {
                    if (reader.peek() != JsonToken.BEGIN_OBJECT) {
                        reader.skipValue(); continue
                    }
                    var streamId = ""
                    var num = total + 1
                    var name = ""
                    var logo = ""
                    var categoryId = "0"
                    var ext = ""
                    var epgId = ""
                    var rating = ""
                    var plot = ""
                    var year = ""
                    var isAdult = false
                    var addedAt = 0L

                    reader.beginObject()
                    while (reader.hasNext()) {
                        when (reader.nextName()) {
                            "stream_id", "series_id" -> streamId = reader.readStringSafe("")
                            "num" -> num = reader.readIntSafe(total + 1)
                            "name" -> name = reader.readStringSafe("")
                            "stream_icon", "cover" -> logo = reader.readStringSafe("")
                            "category_id" -> categoryId = reader.readStringSafe("0")
                            "container_extension" -> ext = reader.readStringSafe("")
                            "epg_channel_id" -> epgId = reader.readStringSafe("")
                            "rating" -> rating = reader.readStringSafe("")
                            "plot" -> plot = reader.readStringSafe("")
                            "releaseDate", "year" -> if (year.isBlank()) year = reader.readStringSafe("") else reader.skipValue()
                            "is_adult" -> isAdult = reader.readStringSafe("0") == "1"
                            "added", "last_modified" -> addedAt = reader.readStringSafe("0").toLongOrNull() ?: 0L
                            else -> reader.skipValue()
                        }
                    }
                    reader.endObject()

                    if (streamId.isNotBlank()) {
                        val streamUrl = when (kind) {
                            "LIVE" -> "$base/live/$encUser/$encPass/$streamId.ts"
                            "MOVIE" -> "$base/movie/$encUser/$encPass/$streamId.${ext.ifBlank { "mp4" }}"
                            else -> ""
                        }
                        batch.add(
                            ChannelEntity(
                                subscriptionId = subId,
                                kind = kind,
                                streamId = streamId,
                                streamNumber = if (num > 0) num else (total + 1),
                                name = name.ifBlank { "بدون عنوان" },
                                logoUrl = logo,
                                categoryId = categoryId.ifBlank { "0" },
                                streamUrl = streamUrl,
                                containerExt = ext,
                                epgChannelId = epgId,
                                rating = rating,
                                plot = plot,
                                year = year,
                                isAdult = isAdult,
                                addedAt = addedAt
                            )
                        )
                        total++
                        if (batch.size >= batchSize) {
                            onBatch(batch.toList(), total)
                            batch.clear()
                        }
                    }
                }
                reader.endArray()
            }
        }
        if (batch.isNotEmpty()) {
            onBatch(batch.toList(), total)
            batch.clear()
        }
        return total
    }

    fun fetchSeriesEpisodes(
        subId: Long,
        server: String,
        user: String,
        pass: String,
        seriesId: String
    ): List<SeriesEpisodeEntity> {
        val base = normalizeServerUrl(server)
        val encUser = URLEncoder.encode(user.trim(), "UTF-8")
        val encPass = URLEncoder.encode(pass.trim(), "UTF-8")
        val result = ArrayList<SeriesEpisodeEntity>()

        getStream(apiUrl(server, user, pass, "get_series_info", "&series_id=$seriesId")).use { stream ->
            JsonReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
                reader.isLenient = true
                if (reader.peek() != JsonToken.BEGIN_OBJECT) return emptyList()
                reader.beginObject()
                while (reader.hasNext()) {
                    when (reader.nextName()) {
                        "episodes" -> {
                            if (reader.peek() == JsonToken.BEGIN_OBJECT) {
                                reader.beginObject()
                                while (reader.hasNext()) {
                                    val seasonNum = reader.nextName().toIntOrNull() ?: 1
                                    if (reader.peek() == JsonToken.BEGIN_ARRAY) {
                                        reader.beginArray()
                                        while (reader.hasNext()) {
                                            parseEpisode(reader, subId, base, encUser, encPass, seriesId, seasonNum)?.let {
                                                result.add(it)
                                            }
                                        }
                                        reader.endArray()
                                    } else reader.skipValue()
                                }
                                reader.endObject()
                            } else reader.skipValue()
                        }
                        else -> reader.skipValue()
                    }
                }
                reader.endObject()
            }
        }
        return result.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
    }

    private fun parseEpisode(
        reader: JsonReader,
        subId: Long,
        base: String,
        encUser: String,
        encPass: String,
        seriesId: String,
        seasonFallback: Int
    ): SeriesEpisodeEntity? {
        if (reader.peek() != JsonToken.BEGIN_OBJECT) {
            reader.skipValue()
            return null
        }
        var epId = ""
        var epNum = 1
        var title = ""
        var ext = "mp4"
        var durSec = 0
        var overview = ""
        var stillUrl = ""

        reader.beginObject()
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "id" -> epId = reader.readStringSafe("")
                "episode_num" -> epNum = reader.readIntSafe(1)
                "title" -> title = reader.readStringSafe("")
                "container_extension" -> ext = reader.readStringSafe("mp4")
                "info" -> if (reader.peek() == JsonToken.BEGIN_OBJECT) {
                    reader.beginObject()
                    while (reader.hasNext()) {
                        when (reader.nextName()) {
                            "duration_secs" -> durSec = reader.readIntSafe(0)
                            "plot" -> overview = reader.readStringSafe("")
                            "movie_image" -> stillUrl = reader.readStringSafe("")
                            else -> reader.skipValue()
                        }
                    }
                    reader.endObject()
                } else reader.skipValue()
                else -> reader.skipValue()
            }
        }
        reader.endObject()

        if (epId.isBlank()) return null
        val safeExt = ext.ifBlank { "mp4" }
        return SeriesEpisodeEntity(
            subscriptionId = subId,
            seriesId = seriesId,
            seasonNumber = seasonFallback,
            episodeNumber = epNum,
            episodeId = epId,
            title = title.ifBlank { "حلقة $epNum" },
            containerExt = safeExt,
            streamUrl = "$base/series/$encUser/$encPass/$epId.$safeExt",
            durationSec = durSec,
            overview = overview,
            stillUrl = stillUrl
        )
    }

    fun fetchShortEpg(
        subId: Long,
        server: String,
        user: String,
        pass: String,
        streamId: String,
        epgChannelId: String
    ): List<EpgProgramEntity> {
        val result = ArrayList<EpgProgramEntity>(6)
        runCatching {
            getStream(apiUrl(server, user, pass, "get_short_epg", "&stream_id=$streamId&limit=4")).use { stream ->
                JsonReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
                    reader.isLenient = true
                    if (reader.peek() != JsonToken.BEGIN_OBJECT) return emptyList()
                    reader.beginObject()
                    while (reader.hasNext()) {
                        when (reader.nextName()) {
                            "epg_listings" -> if (reader.peek() == JsonToken.BEGIN_ARRAY) {
                                reader.beginArray()
                                while (reader.hasNext()) {
                                    if (reader.peek() != JsonToken.BEGIN_OBJECT) {
                                        reader.skipValue(); continue
                                    }
                                    var title = ""
                                    var desc = ""
                                    var startMs = 0L
                                    var endMs = 0L
                                    reader.beginObject()
                                    while (reader.hasNext()) {
                                        when (reader.nextName()) {
                                            "title" -> title = decodeBase64Safe(reader.readStringSafe(""))
                                            "description" -> desc = decodeBase64Safe(reader.readStringSafe(""))
                                            "start_timestamp" -> startMs = (reader.readStringSafe("0").toLongOrNull() ?: 0L) * 1000L
                                            "stop_timestamp" -> endMs = (reader.readStringSafe("0").toLongOrNull() ?: 0L) * 1000L
                                            else -> reader.skipValue()
                                        }
                                    }
                                    reader.endObject()
                                    if (title.isNotBlank() && endMs > startMs) {
                                        result.add(
                                            EpgProgramEntity(
                                                subscriptionId = subId,
                                                epgChannelId = epgChannelId.ifBlank { streamId },
                                                title = title,
                                                description = desc,
                                                startMillis = startMs,
                                                endMillis = endMs
                                            )
                                        )
                                    }
                                }
                                reader.endArray()
                            } else reader.skipValue()
                            else -> reader.skipValue()
                        }
                    }
                    reader.endObject()
                }
            }
        }
        return result
    }

    /** Streaming XMLTV EPG parser capped to current + next 24h to keep DB super lean and fast. */
    suspend fun streamXmlTvEpg(
        subId: Long,
        epgUrl: String,
        onBatch: suspend (List<EpgProgramEntity>) -> Unit
    ): Int {
        val now = System.currentTimeMillis()
        val maxFuture = now + 24 * 3_600_000L
        val fmt = SimpleDateFormat("yyyyMMddHHmmss Z", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val batch = ArrayList<EpgProgramEntity>(500)
        var count = 0

        getStream(epgUrl).use { stream ->
            val factory = XmlPullParserFactory.newInstance()
            val parser = factory.newPullParser()
            parser.setInput(stream, "UTF-8")

            var channel = ""
            var title = ""
            var desc = ""
            var startMs = 0L
            var endMs = 0L
            var inProg = false
            var currentTag = ""

            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        currentTag = parser.name
                        if (currentTag == "programme") {
                            inProg = true
                            channel = parser.getAttributeValue(null, "channel") ?: ""
                            startMs = parseXmlTvDate(parser.getAttributeValue(null, "start"), fmt)
                            endMs = parseXmlTvDate(parser.getAttributeValue(null, "stop"), fmt)
                            title = ""
                            desc = ""
                        }
                    }
                    XmlPullParser.TEXT -> if (inProg) {
                        val txt = parser.text?.trim().orEmpty()
                        if (txt.isNotEmpty()) {
                            when (currentTag) {
                                "title" -> if (title.isEmpty()) title = txt
                                "desc" -> if (desc.isEmpty()) desc = txt
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (parser.name == "programme" && inProg) {
                            inProg = false
                            if (channel.isNotBlank() && title.isNotBlank() && endMs >= now && startMs <= maxFuture) {
                                batch.add(
                                    EpgProgramEntity(
                                        subscriptionId = subId,
                                        epgChannelId = channel,
                                        title = title,
                                        description = desc,
                                        startMillis = startMs,
                                        endMillis = endMs
                                    )
                                )
                                count++
                                if (batch.size >= 500) {
                                    onBatch(batch.toList())
                                    batch.clear()
                                }
                            }
                        }
                        currentTag = ""
                    }
                }
                event = parser.next()
            }
        }
        if (batch.isNotEmpty()) onBatch(batch.toList())
        return count
    }

    private fun parseXmlTvDate(raw: String?, fmt: SimpleDateFormat): Long {
        if (raw.isNullOrBlank()) return 0L
        val normalized = if (raw.length >= 14 && !raw.contains(" ")) "$raw +0000" else raw
        return runCatching { fmt.parse(normalized)?.time ?: 0L }.getOrDefault(0L)
    }

    private fun decodeBase64Safe(raw: String): String {
        if (raw.isBlank()) return ""
        return runCatching {
            val decoded = Base64.decode(raw, Base64.DEFAULT)
            String(decoded, Charsets.UTF_8).takeIf { it.isNotBlank() && !it.contains('\uFFFD') } ?: raw
        }.getOrDefault(raw)
    }

    private fun JsonReader.readStringSafe(fallback: String): String = when (peek()) {
        JsonToken.NULL -> { nextNull(); fallback }
        JsonToken.STRING -> nextString()
        JsonToken.NUMBER -> nextString()
        JsonToken.BOOLEAN -> nextBoolean().toString()
        else -> { skipValue(); fallback }
    }

    private fun JsonReader.readIntSafe(fallback: Int): Int =
        readStringSafe(fallback.toString()).toDoubleOrNull()?.toInt() ?: fallback
}
