package com.turbotv.player.data.network

import com.turbotv.player.data.db.CategoryEntity
import com.turbotv.player.data.db.ChannelEntity
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.security.MessageDigest

data class M3uParseSummary(
    val liveCount: Int,
    val movieCount: Int,
    val seriesCount: Int,
    val categoryCount: Int,
    val detectedEpgUrl: String
)

class M3uParser {

    private val attrRegex = Regex("""([a-zA-Z0-9_-]+)="([^"]*)"""")

    /**
     * Streaming line-by-line M3U/M3U8 parser. Classifies Live/Movie/Series without blocking any item.
     */
    suspend fun parseStream(
        subId: Long,
        inputStream: InputStream,
        batchSize: Int = 500,
        onBatch: suspend (List<ChannelEntity>, Int) -> Unit,
        onCategories: suspend (List<CategoryEntity>) -> Unit
    ): M3uParseSummary {
        val categories = LinkedHashMap<Pair<String, String>, CategoryEntity>() // (kind, catName)
        val batch = ArrayList<ChannelEntity>(batchSize)
        var detectedEpg = ""

        var liveCount = 0
        var movieCount = 0
        var seriesCount = 0
        var total = 0

        var pendingName = ""
        var pendingLogo = ""
        var pendingGroup = ""
        var pendingTvgId = ""
        var pendingChNo = 0
        var hasExtInf = false

        BufferedReader(InputStreamReader(inputStream, Charsets.UTF_8), 32 * 1024).use { reader ->
            var line: String?
            while (reader.readLine().also { line = it } != null) {
                val trimmed = line!!.trim()
                if (trimmed.isEmpty()) continue

                if (trimmed.startsWith("#EXTM3U", ignoreCase = true)) {
                    for (m in attrRegex.findAll(trimmed)) {
                        val key = m.groupValues[1].lowercase()
                        if (key == "x-tvg-url" || key == "url-tvg") {
                            detectedEpg = m.groupValues[2].trim().substringBefore(",")
                        }
                    }
                    continue
                }

                if (trimmed.startsWith("#EXTINF", ignoreCase = true)) {
                    hasExtInf = true
                    pendingLogo = ""
                    pendingGroup = ""
                    pendingTvgId = ""
                    pendingChNo = 0
                    for (m in attrRegex.findAll(trimmed)) {
                        when (m.groupValues[1].lowercase()) {
                            "tvg-logo" -> pendingLogo = m.groupValues[2].trim()
                            "group-title" -> pendingGroup = m.groupValues[2].trim()
                            "tvg-id" -> pendingTvgId = m.groupValues[2].trim()
                            "tvg-chno", "channel-number" -> pendingChNo = m.groupValues[2].trim().toIntOrNull() ?: 0
                        }
                    }
                    val commaIdx = trimmed.lastIndexOf(',')
                    pendingName = if (commaIdx >= 0 && commaIdx < trimmed.length - 1) {
                        trimmed.substring(commaIdx + 1).trim()
                    } else ""
                    continue
                }

                if (trimmed.startsWith("#")) continue

                // Stream URL line
                if (trimmed.startsWith("http", ignoreCase = true) || trimmed.startsWith("rtsp", ignoreCase = true) || trimmed.startsWith("rtmp", ignoreCase = true)) {
                    total++
                    val kind = detectKind(trimmed, pendingGroup)
                    when (kind) {
                        "LIVE" -> liveCount++
                        "MOVIE" -> movieCount++
                        else -> seriesCount++
                    }
                    val catName = pendingGroup.ifBlank {
                        when (kind) {
                            "LIVE" -> "عام"
                            "MOVIE" -> "أفلام"
                            else -> "مسلسلات"
                        }
                    }
                    val catId = stableId("$kind|$catName")
                    categories.getOrPut(kind to catName) {
                        CategoryEntity(
                            subscriptionId = subId,
                            kind = kind,
                            categoryId = catId,
                            name = catName,
                            sortOrder = categories.size
                        )
                    }
                    val streamNumber = when {
                        pendingChNo > 0 -> pendingChNo
                        kind == "LIVE" -> liveCount
                        kind == "MOVIE" -> movieCount
                        else -> seriesCount
                    }
                    val itemName = pendingName.ifBlank {
                        trimmed.substringAfterLast('/').substringBefore('?').ifBlank { "قناة $total" }
                    }
                    val ext = trimmed.substringBefore('?').substringAfterLast('.', "").take(6)

                    batch.add(
                        ChannelEntity(
                            subscriptionId = subId,
                            kind = kind,
                            streamId = stableId(trimmed + itemName),
                            streamNumber = streamNumber,
                            name = itemName,
                            logoUrl = pendingLogo,
                            categoryId = catId,
                            streamUrl = trimmed,
                            containerExt = ext,
                            epgChannelId = pendingTvgId
                        )
                    )
                    hasExtInf = false
                    pendingName = ""
                    pendingLogo = ""
                    pendingGroup = ""
                    pendingTvgId = ""
                    pendingChNo = 0

                    if (batch.size >= batchSize) {
                        onBatch(batch.toList(), total)
                        batch.clear()
                    }
                } else if (hasExtInf) {
                    hasExtInf = false
                }
            }
        }

        if (batch.isNotEmpty()) {
            onBatch(batch.toList(), total)
            batch.clear()
        }
        val catList = categories.values.toList()
        if (catList.isNotEmpty()) {
            onCategories(catList)
        }
        return M3uParseSummary(
            liveCount = liveCount,
            movieCount = movieCount,
            seriesCount = seriesCount,
            categoryCount = catList.size,
            detectedEpgUrl = detectedEpg
        )
    }

    private fun detectKind(url: String, group: String): String {
        val u = url.lowercase()
        val g = group.lowercase()
        return when {
            u.contains("/series/") || g.contains("series") || g.contains("مسلسل") -> "SERIES"
            u.contains("/movie/") || g.contains("movie") || g.contains("vod") || g.contains("أفلام") || g.contains("افلام") -> "MOVIE"
            u.endsWith(".mp4") || u.endsWith(".mkv") || u.endsWith(".avi") -> "MOVIE"
            else -> "LIVE"
        }
    }

    private fun stableId(seed: String): String {
        val bytes = MessageDigest.getInstance("MD5").digest(seed.toByteArray(Charsets.UTF_8))
        return bytes.take(8).joinToString("") { "%02x".format(it) }
    }
}
