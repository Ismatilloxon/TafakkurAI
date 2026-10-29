package com.example.tafakkurai.learning.domain

/** Stable IDs are persisted with learning progress and activity events. */
enum class StudyKind(val id: String, val titleKey: String) {
    QURAN_MEANING("quran_meaning", "study.quran_meaning.title"),
    HADITH("hadith", "study.hadith.title"),
    ARABIC("arabic", "study.arabic.title");

    companion object {
        fun fromId(id: String): StudyKind? = entries.firstOrNull { it.id == id }
    }
}

data class StudyCategory(
    val id: String,
    val kind: StudyKind,
    val titleKey: String,
    val icon: String,
    val items: List<StudyItem>,
)

/** Arabic is source text; meanings and pronunciation aids resolve through the app locale. */
data class StudyItem(
    val id: String,
    val arabic: String,
    val meaningKey: String,
    val transliterationKey: String?,
    /** Localization key for the bibliographic citation. */
    val sourceLabel: String,
    val sourceUrl: String,
)
