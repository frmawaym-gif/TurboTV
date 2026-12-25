package com.turbotv.player.data.model

enum class SubscriptionType(val labelAr: String) {
    XTREAM("Xtream Codes"),
    M3U("رابط / ملف M3U")
}

enum class MediaKind(val labelAr: String) {
    LIVE("بث مباشر"),
    MOVIE("أفلام"),
    SERIES("مسلسلات")
}

enum class SortMode(val labelAr: String) {
    NUMBER("رقم القناة"),
    NAME("الاسم"),
    LAST_WATCHED("آخر مشاهدة")
}

enum class VideoScaleMode(val labelAr: String) {
    FILL_LANDSCAPE("ملء الشاشة"),
    FIT("احتواء كامل"),
    STRETCH("تمديد")
}

enum class BufferProfile(
    val labelAr: String,
    val descAr: String,
    val minBufferMs: Int,
    val maxBufferMs: Int,
    val bufferForPlaybackMs: Int,
    val bufferForPlaybackAfterRebufferMs: Int
) {
    FAST("سريع", "تنقل فوري للنت القوي", 5_000, 20_000, 1_200, 2_500),
    BALANCED("متوازن", "الأفضل لمعظم السرعات", 15_000, 45_000, 2_500, 5_000),
    LOW_NET("نت ضعيف", "بفر أطول وجودة ثابتة أهدى", 30_000, 75_000, 5_000, 10_000)
}

enum class SubtitleMode(val labelAr: String, val descAr: String) {
    AUTO("تلقائي", "ترجمة مدمجة لو موجودة، وإلا ترجمة صوتية تلقائيًا"),
    ALWAYS_SPEECH("ترجمة صوتية دائمًا", "ترجمة صوت القناة محليًا على الجهاز دائمًا"),
    EMBEDDED_ONLY("ترجمة مدمجة فقط", "عرض الترجمة المدمجة في البث فقط")
}

enum class ArabicDialect(val labelAr: String) {
    EGYPTIAN("المصرية العامية"),
    MSA("العربية الفصحى")
}

enum class AppThemeId(
    val labelAr: String,
    val primaryHex: Long,
    val accentHex: Long,
    val bgHex: Long,
    val surfaceHex: Long,
    val cardHex: Long
) {
    ELECTRIC_BLUE("أزرق كهربائي", 0xFF2563EB, 0xFF38BDF8, 0xFF090D16, 0xFF101726, 0xFF162033),
    EMERALD("زمردي ليلي", 0xFF10B981, 0xFF34D399, 0xFF07110F, 0xFF0E1B18, 0xFF132521),
    ROYAL_PURPLE("بنفسجي ملكي", 0xFF7C3AED, 0xFFA78BFA, 0xFF0D0916, 0xFF161026, 0xFF1E1734),
    AMBER_GOLD("كهرماني ذهبي", 0xFFD97706, 0xFFFBBF24, 0xFF120E07, 0xFF1C160C, 0xFF261E11),
    CRIMSON("قرمزي رياضي", 0xFFE11D48, 0xFFFB7185, 0xFF14090D, 0xFF201016, 0xFF2B161E),
    ICE_CYAN("سماوي جليدي", 0xFF0891B2, 0xFF22D3EE, 0xFF071014, 0xFF0D1A21, 0xFF13242E)
}

data class LastChannelSnapshot(
    val subscriptionId: Long,
    val kind: String,
    val streamId: String,
    val streamNumber: Int,
    val name: String,
    val categoryName: String,
    val logoUrl: String,
    val streamUrl: String,
    val epgChannelId: String = ""
)

data class PlaybackRequest(
    val subscriptionId: Long,
    val kind: MediaKind,
    val streamId: String,
    val streamNumber: Int,
    val title: String,
    val streamUrl: String,
    val logoUrl: String = "",
    val categoryId: String = "",
    val categoryName: String = "",
    val epgChannelId: String = "",
    val seriesId: String = "",
    val seasonNumber: Int = 0,
    val episodeNumber: Int = 0,
    val resumePositionMs: Long = 0L
)

data class SyncProgress(
    val isRunning: Boolean = false,
    val stepLabel: String = "",
    val fraction: Float = 0f,
    val liveCount: Int = 0,
    val movieCount: Int = 0,
    val seriesCount: Int = 0,
    val categoryCount: Int = 0,
    val completedMessage: String? = null,
    val errorMessage: String? = null
)

data class TrackOption(
    val id: String,
    val groupIndex: Int,
    val trackIndex: Int,
    val label: String,
    val subLabel: String = "",
    val isSelected: Boolean = false,
    val isAuto: Boolean = false
)
