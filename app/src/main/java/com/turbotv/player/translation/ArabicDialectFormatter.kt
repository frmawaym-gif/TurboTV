package com.turbotv.player.translation

import com.turbotv.player.data.model.ArabicDialect

/**
 * Cleans up recognized/translated Arabic captions and adapts phrasing between
 * Egyptian Colloquial (المصرية العامية) and Modern Standard Arabic (الفصحى).
 */
object ArabicDialectFormatter {

    private val msaToEgyptianReplacements = listOf(
        "لا أستطيع" to "مش قادر",
        "لا أعلم" to "مش عارف",
        "لا أعرف" to "مش عارف",
        "لا أريد" to "مش عايز",
        "أريد أن" to "عايز",
        "أريد" to "عايز",
        "ماذا تفعل" to "بتعمل إيه",
        "ماذا تريد" to "عايز إيه",
        "ماذا حدث" to "إيه اللي حصل",
        "ماذا" to "إيه",
        "لماذا" to "ليه",
        "كيف حالك" to "إزيك",
        "كيف" to "إزاي",
        "أين" to "فين",
        "متى" to "إمتى",
        "الآن" to "دلوقتي",
        "هنا" to "هنا",
        "هناك" to "هناك",
        "جداً" to "أوي",
        "جدًا" to "أوي",
        "كثيراً" to "كتير",
        "كثيرًا" to "كتير",
        "قليلاً" to "شوية",
        "قليلًا" to "شوية",
        "سوف نذهب" to "هنروح",
        "سأذهب" to "هاروح",
        "نحن" to "إحنا",
        "أنتم" to "إنتوا",
        "هذا" to "ده",
        "هذه" to "دي",
        "هؤلاء" to "دول",
        "الذي" to "اللي",
        "التي" to "اللي",
        "حسناً" to "ماشي",
        "حسنًا" to "ماشي",
        "نعم" to "أيوه",
        "بسرعة" to "بسرعة",
        "انتظر" to "استنى",
        "انظر" to "بص",
        "تحدث" to "اتكلم",
        "هل يمكنني" to "ممكن",
        "هل يمكنك" to "ممكن",
        "شكراً لك" to "شكراً ليك",
        "من فضلك" to "لو سمحت",
        "لا بأس" to "مش مشكلة",
        "يا إلهي" to "يا نهار أبيض",
        "مستحيل" to "مستحيل",
        "ليس" to "مش"
    )

    fun format(text: String, dialect: ArabicDialect): String {
        var cleaned = text.trim()
            .replace(Regex("""\s+"""), " ")
            .replace(Regex("""[،,]{2,}"""), "،")

        if (cleaned.isEmpty()) return ""

        if (dialect == ArabicDialect.EGYPTIAN) {
            for ((msa, eg) in msaToEgyptianReplacements) {
                cleaned = cleaned.replace(msa, eg)
            }
        }

        // Keep caption compact for the transparent thin bar at bottom of video
        if (cleaned.length > 95) {
            val words = cleaned.split(" ")
            val tail = words.takeLast(12).joinToString(" ")
            cleaned = tail
        }
        return cleaned
    }
}
