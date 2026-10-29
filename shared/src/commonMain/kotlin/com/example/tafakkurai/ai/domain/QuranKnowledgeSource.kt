package com.example.tafakkurai.ai.domain

/** Stable source coordinates; validity is checked by the source, never guessed. */
data class QuranReference(val surahNumber: Int, val ayahNumber: Int) {
    val key: String get() = "$surahNumber:$ayahNumber"
}

enum class QuranRetrievalKind { EXACT_REFERENCE, SURAH_NAME, LEXICAL }

/** Source text, never model output. A missing meaning is distinct from Arabic. */
data class QuranEvidence(
    val reference: QuranReference,
    val arabicText: String,
    val translation: String? = null,
    val translationLanguageCode: String? = null,
    val translationEdition: String? = null,
    val sourceName: String,
    val sourceUrl: String,
    val sourceVersion: String,
    val retrievalKind: QuranRetrievalKind,
)

/** Read-only, local source boundary. Search does not imply semantic inference. */
interface QuranKnowledgeSource {
    fun find(reference: QuranReference, languageCode: String): QuranEvidence?
    fun search(query: String, languageCode: String, limit: Int = 3): List<QuranEvidence>
}
