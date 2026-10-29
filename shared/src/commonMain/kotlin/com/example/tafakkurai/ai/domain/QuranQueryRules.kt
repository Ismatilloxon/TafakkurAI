package com.example.tafakkurai.ai.domain

import com.example.tafakkurai.quran.SURAH_CATALOG
import com.example.tafakkurai.quran.UzbekLatin

/**
 * Explicit source intent is required before searching scripture in a general chat.
 * Incidental English words ("you", "sleep") and clock times are not source requests.
 */
object QuranQueryRules {
    fun requestsSource(query: String, languageCode: String): Boolean {
        val bounded = query.take(MAX_QUERY_LENGTH)
        if (SOURCE_WORDS.containsMatchIn(bounded)) return true
        val digits = bounded.map(::quranWesternDigit).joinToString("")
        if (references.containsMatchIn(digits)) {
            val remaining = quranSearchTokens(references.replace(digits, " "))
            if (remaining.all { it in QUERY_FILLER }) return true
        }
        return findNamedSurah(bounded, languageCode) != null
    }

    /** An unsupported interpretation/ruling must never fall through to invented prose. */
    fun requestsReligiousGuidance(query: String): Boolean =
        SOURCE_WORDS.containsMatchIn(query.take(MAX_QUERY_LENGTH)) ||
            GUIDANCE_WORDS.containsMatchIn(query.take(MAX_QUERY_LENGTH))

    /** Study planning can use a model; rulings still require a reviewed source. */
    fun requestsRuling(query: String): Boolean = GUIDANCE_WORDS.containsMatchIn(query.take(MAX_QUERY_LENGTH))

    internal fun findNamedSurah(query: String, languageCode: String): Int? {
        val queryTerms = quranQueryTerms(query)
        if (queryTerms.isEmpty()) return null
        val queryKey = nameKey(queryTerms.joinToString(" "))
        return SURAH_CATALOG.firstOrNull { surah ->
            val names = listOf(surah.nameArabic, surah.nameEnglish) +
                LOCAL_NAME_ALIASES[surah.number].orEmpty() +
                if (languageCode == "en") listOf(surah.nameTranslation) else emptyList()
            names.any { name ->
                val key = nameKey(name)
                key == queryKey || key.removePrefix("al") == queryKey.removePrefix("al")
            }
        }?.number
    }

    // Unbounded numeric groups let the source reject overflow/out-of-range values
    // instead of truncating an invalid coordinate into a valid-looking citation.
    internal val references = Regex("(?<![0-9])([0-9]+)\\s*[:：]\\s*([0-9]+)(?:\\s*[-–]\\s*([0-9]+))?(?![0-9])")
    private const val MAX_QUERY_LENGTH = 4000
    private val SOURCE_WORDS = wholeWords(
        "qur[ʼʻ’‘']?[ao]n|surah|surahs|sura|surasi|oyat|oyati|oyatlar|ayah|ayahs|" +
            "коран|корана|сура|суры|суру|сураси|аят|аяты|аята|оят|ояти|оятлар|қуръон|қурон|قرآن|القرآن|سورة|آية",
    )
    private val GUIDANCE_WORDS = wholeWords(
        "fatwa|fatwas|fatvo|halal|halol(?:mi)?|haram|harom(?:mi)?|hadith|hadis|tafsir|tafsiri|" +
            "фатва|фетва|фатво|харам|ҳаром(?:ми)?|ҳалол(?:ми)?|халяль|хадис|ҳадис|тафсир|тафсири|فتوى|حلال|حرام|حديث|تفسير",
    )

    /** App names and common transliterations; these aliases never change scripture. */
    private val LOCAL_NAME_ALIASES = mapOf(
        1 to listOf("Fotiha", "Fatiha", "Fatixa"),
        2 to listOf("Baqara"),
        36 to listOf("Yosin"),
        55 to listOf("Rahmon"),
        67 to listOf("Mulk"),
        112 to listOf("Ixlos", "Ixlas"),
        113 to listOf("Falaq"),
        114 to listOf("Nos"),
    )

    private fun nameKey(text: String): String =
        quranQueryTerms(UzbekLatin.transliterate(text)).joinToString("")

    private fun wholeWords(alternatives: String): Regex =
        Regex("(?<![\\p{L}\\p{N}])(?:$alternatives)(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE)
}

internal fun quranQueryTerms(text: String): Set<String> = quranSearchTokens(text) - QUERY_FILLER

private val QUERY_FILLER = setOf(
    "quran", "qur", "an", "on", "surah", "surahs", "sura", "ayah", "ayahs", "verse", "verses",
    "explain", "show", "me", "the", "about", "please", "what", "does", "is", "mean", "means", "meaning",
    "of", "read", "and", "tell", "translate", "translation", "quron", "surasi", "oyat", "oyati", "haqida", "oqi", "izohla",
    "tarjima", "tarjimasi", "manosi", "маъноси", "таржима", "таржимаси", "переведи", "перевод", "смысл", "значение",
    "коран", "корана", "сура", "суры", "суру", "аят", "аяты", "аята", "покажи", "объясни", "прочитай",
    "что", "значит", "қурон", "қуръон", "сураси", "оят", "ояти", "ҳақида", "قرآن", "القرآن", "سورة", "آية",
)

internal fun quranWesternDigit(char: Char): Char = when (char) {
    in '٠'..'٩' -> '0' + (char - '٠')
    in '۰'..'۹' -> '0' + (char - '۰')
    else -> char
}

/** Quran source strings are never normalized; these tokens are for search only. */
internal fun quranSearchTokens(text: String): Set<String> = buildString {
    text.lowercase().forEach { char ->
        when {
            char in '\u064B'..'\u065F' || char == '\u0670' ||
                char in '\u06D6'..'\u06ED' || char == '\u0640' -> Unit
            char == '\'' || char == 'ʻ' || char == 'ʼ' || char == '’' || char == '‘' -> Unit
            char == 'ٱ' || char == 'أ' || char == 'إ' || char == 'آ' -> append('ا')
            char.isLetterOrDigit() -> append(char)
            else -> append(' ')
        }
    }
}.split(' ').filter { it.isNotBlank() }.toSet()
