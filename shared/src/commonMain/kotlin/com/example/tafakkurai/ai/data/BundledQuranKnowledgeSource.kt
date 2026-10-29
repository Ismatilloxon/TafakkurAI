package com.example.tafakkurai.ai.data

import com.example.tafakkurai.ai.domain.QuranEvidence
import com.example.tafakkurai.ai.domain.QuranKnowledgeSource
import com.example.tafakkurai.ai.domain.QuranReference
import com.example.tafakkurai.ai.domain.QuranRetrievalKind
import com.example.tafakkurai.ai.domain.QuranQueryRules
import com.example.tafakkurai.ai.domain.quranQueryTerms
import com.example.tafakkurai.ai.domain.quranSearchTokens
import com.example.tafakkurai.ai.domain.quranWesternDigit
import com.example.tafakkurai.quran.BundledAyahText
import com.example.tafakkurai.quran.BundledQuranSource
import com.example.tafakkurai.quran.SURAH_CATALOG
import com.example.tafakkurai.quran.ayahCountOf
import kotlin.math.ln

/**
 * Exact reference + lexical retrieval over packaged source text. No network,
 * generated embeddings, mutable user state, or guessed translations are involved.
 * Only search keys are normalized; the returned Quran text is always verbatim.
 */
class BundledQuranKnowledgeSource : QuranKnowledgeSource {
    private data class IndexedAyah(
        val reference: QuranReference,
        val arabic: Set<String>,
        val english: Set<String>,
    )

    private val index: List<IndexedAyah> by lazy {
        SURAH_CATALOG.flatMap { surah ->
            (1..surah.ayahCount).map { ayah ->
                IndexedAyah(
                    QuranReference(surah.number, ayah),
                    quranSearchTokens(BundledAyahText.arabicOf(surah.number, ayah).orEmpty()),
                    quranSearchTokens(BundledAyahText.englishOf(surah.number, ayah).orEmpty()),
                )
            }
        }
    }

    override fun find(reference: QuranReference, languageCode: String): QuranEvidence? {
        if (reference.ayahNumber !in 1..ayahCountOf(reference.surahNumber)) return null
        val arabic = BundledAyahText.arabicOf(reference.surahNumber, reference.ayahNumber) ?: return null
        val meaning = if (languageCode == "en") {
            BundledAyahText.englishOf(reference.surahNumber, reference.ayahNumber)
        } else null
        return QuranEvidence(
            reference = reference,
            arabicText = arabic,
            translation = meaning,
            translationLanguageCode = if (meaning == null) null else "en",
            translationEdition = if (meaning == null) null else "en.sahih",
            sourceName = SOURCE_NAME,
            sourceUrl = "$SOURCE_URL/#${reference.key}",
            sourceVersion = SOURCE_VERSION,
            retrievalKind = QuranRetrievalKind.EXACT_REFERENCE,
        )
    }

    override fun search(query: String, languageCode: String, limit: Int): List<QuranEvidence> {
        val cap = limit.coerceIn(0, MAX_RESULTS)
        if (cap == 0 || query.isBlank()) return emptyList()
        val boundedQuery = query.take(MAX_QUERY_LENGTH).map(::quranWesternDigit).joinToString("")

        // A stated coordinate is authoritative. Invalid coordinates must not fall
        // through into a vaguely related lexical match presented as that ayah.
        val explicit = QuranQueryRules.references.findAll(boundedQuery).toList()
        if (explicit.isNotEmpty()) {
            return explicit.flatMap { match ->
                val surah = match.groupValues[1].toIntOrNull() ?: return@flatMap emptyList()
                val first = match.groupValues[2].toIntOrNull() ?: return@flatMap emptyList()
                val last = if (match.groupValues[3].isEmpty()) first
                else match.groupValues[3].toIntOrNull() ?: return@flatMap emptyList()
                if (first !in 1..ayahCountOf(surah) || last !in first..ayahCountOf(surah)) {
                    return@flatMap emptyList()
                }
                (first..last).take(cap).mapNotNull { find(QuranReference(surah, it), languageCode) }
            }.distinctBy { it.reference }.take(cap)
        }

        val terms = quranQueryTerms(boundedQuery)
        if (terms.isEmpty()) return emptyList()
        val namedNumber = QuranQueryRules.findNamedSurah(boundedQuery, languageCode)
            ?: terms.singleOrNull()?.toIntOrNull()
        val namedSurah = SURAH_CATALOG.firstOrNull { it.number == namedNumber }
        if (namedSurah != null) {
            return (1..namedSurah.ayahCount).take(cap).mapNotNull {
                find(QuranReference(namedSurah.number, it), languageCode)
                    ?.copy(retrievalKind = QuranRetrievalKind.SURAH_NAME)
            }
        }

        // Inverse document frequency helps rare literal words outrank ubiquitous
        // words. This score is a retrieval rank, never a probability or AI confidence.
        val matching = index.map { item ->
            item to (terms intersect (item.arabic + if (languageCode == "en") item.english else emptySet()))
        }.filter { it.second.isNotEmpty() }
        val frequencies = terms.associateWith { term -> matching.count { term in it.second } }
        return matching.sortedWith(
            compareByDescending<Pair<IndexedAyah, Set<String>>> { (_, matches) ->
                matches.sumOf { term -> ln(1.0 + index.size.toDouble() / (frequencies[term]!! + 1)) }
            }.thenBy { it.first.reference.surahNumber }.thenBy { it.first.reference.ayahNumber },
        ).take(cap).mapNotNull { (item, _) ->
            find(item.reference, languageCode)?.copy(retrievalKind = QuranRetrievalKind.LEXICAL)
        }
    }

    companion object {
        const val SOURCE_NAME = BundledQuranSource.NAME
        const val SOURCE_URL = BundledQuranSource.URL
        const val SOURCE_VERSION = BundledQuranSource.VERSION
        private const val MAX_RESULTS = 20
        private const val MAX_QUERY_LENGTH = 1000
    }
}
