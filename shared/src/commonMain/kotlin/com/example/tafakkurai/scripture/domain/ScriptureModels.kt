package com.example.tafakkurai.scripture.domain

/**
 * The two rotating scripture surfaces: one ayah of the mushaf, one report from the app's
 * verified hadith library. Both are read models — nothing here is ever written by the app,
 * and a text the sources do not carry is absent rather than approximated.
 */
enum class ScriptureKind(val id: String) {
    AYAH("ayah"),
    HADITH("hadith");

    companion object {
        fun fromId(id: String): ScriptureKind? = entries.firstOrNull { it.id == id }
    }
}

/**
 * One ayah as the rotation shows it.
 *
 * [arabic] is verbatim Tanzil Uthmani and is always present — the whole mushaf is bundled.
 * [translation] is the reader's selected edition, fetched from the mushaf API and cached;
 * it is null when that edition has never been cached for this ayah, which the card states
 * in words instead of filling in. [translationSourceLabel] names the translator whenever a
 * translation is shown, because an unattributed rendering is not a citation.
 */
data class AyahReading(
    val surahNumber: Int,
    val ayahNumber: Int,
    val surahNameArabic: String,
    val surahNameLatin: String,
    val arabic: String,
    val translation: String?,
    val translationSourceLabel: String?,
    val bookmarked: Boolean = false,
) {
    val reference: String get() = referenceOf(surahNumber, ayahNumber)

    /** "2:255" — the citation readers and both publishers use. */
    val citation: String get() = "$surahNumber:$ayahNumber"

    val sourceUrl: String get() = "https://quran.com/$surahNumber/$ayahNumber"

    companion object {
        fun referenceOf(surahNumber: Int, ayahNumber: Int): String = "ayah:$surahNumber:$ayahNumber"

        /** Parses "ayah:2:255"; null for anything else, including out-of-range numbers. */
        fun parse(reference: String): Pair<Int, Int>? {
            val parts = reference.split(':')
            if (parts.size != 3 || parts[0] != "ayah") return null
            val surah = parts[1].toIntOrNull()?.takeIf { it in 1..114 } ?: return null
            val ayah = parts[2].toIntOrNull()?.takeIf { it >= 1 } ?: return null
            return surah to ayah
        }
    }
}

/**
 * One report from the app's offline hadith library.
 *
 * [arabic] is the source wording, sometimes the indicated teaching rather than the whole
 * report. [meaning] is the app's own localized study summary — never a copied third-party
 * translation and never a ruling — and [scopeNote] is the sentence that says so on screen.
 * [narrator] is populated only where the attribution has been checked against the publisher;
 * where it has not, it is null and no name is shown.
 */
data class HadithReading(
    val collection: String,
    val number: String,
    val arabic: String,
    val meaning: String,
    val sourceLabel: String,
    val sourceUrl: String,
    val narrator: String? = null,
    val bookmarked: Boolean = false,
) {
    val reference: String get() = referenceOf(collection, number)

    companion object {
        fun referenceOf(collection: String, number: String): String = "hadith:$collection:$number"

        /** Parses "hadith:bukhari:6013"; null for anything that is not a known collection. */
        fun parse(reference: String): Pair<String, String>? {
            val parts = reference.split(':')
            if (parts.size != 3 || parts[0] != "hadith") return null
            val collection = parts[1].takeIf { it in COLLECTIONS } ?: return null
            val number = parts[2].takeIf { NUMBER.matches(it) } ?: return null
            return collection to number
        }

        /** Only collections the library actually cites. Adding one means adding its content. */
        val COLLECTIONS: Set<String> = setOf("bukhari", "muslim")

        private val NUMBER = Regex("[0-9]{1,6}[a-z]?")
    }
}

/** A verse or report the reader kept. [reference] is the stable id both widgets deep-link to. */
data class ScriptureBookmark(
    val reference: String,
    val kind: ScriptureKind,
    val createdAt: Long,
)
