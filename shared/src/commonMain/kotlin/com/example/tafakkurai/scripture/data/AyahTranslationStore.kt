package com.example.tafakkurai.scripture.data

import com.example.tafakkurai.db.TafakkurDb
import com.example.tafakkurai.flashcards.epochMillis
import com.example.tafakkurai.quran.TranslationEdition
import com.example.tafakkurai.quran.UzbekLatin
import com.example.tafakkurai.quran.ayahCountOf
import com.example.tafakkurai.quran.withoutLeadingBasmala
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The offline translation cache behind the verse rotation.
 *
 * The app bundles the whole Arabic mushaf but no translation of it, and the four translations
 * it offers are other people's published work served by the mushaf API. So a verse the reader
 * has never been online for has no translation — and the card says exactly that rather than
 * showing an approximation, a transliteration of the Arabic, or anything this app wrote.
 *
 * Rows are keyed by [TranslationEdition.editionCode] rather than by edition id: the Uzbek Latin
 * option is the Cyrillic edition respelled, so both read one cached copy and the respelling
 * happens on the way out.
 *
 * The client is built from the shared engine and is deliberately *not* the app's authenticated
 * client — that one attaches the reader's Tafakkur bearer token to every request, which must
 * never reach a third-party host.
 */
class AyahTranslationStore(
    private val db: TafakkurDb,
    engine: HttpClientEngine,
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val now: () -> Long = ::epochMillis,
) {
    private val client = HttpClient(engine) {
        expectSuccess = true
        install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true; isLenient = true }) }
    }

    /** The cached translation of one ayah, already respelled for a Latin-script edition. */
    fun translationOf(edition: TranslationEdition, surahNumber: Int, ayahNumber: Int): String? {
        val text = db.scriptureQueries
            .selectTranslation(edition.editionCode, surahNumber.toLong(), ayahNumber.toLong())
            .executeAsOneOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: return null
        return if (edition.toUzbekLatin) UzbekLatin.transliterate(text) else text
    }

    /** Every ayah this edition can be shown with offline, as rotation references. */
    fun translatedReferences(edition: TranslationEdition): List<String> =
        db.scriptureQueries.selectTranslatedReferences(edition.editionCode).executeAsList()
            .map { "ayah:${it.surahNumber}:${it.ayahNumber}" }

    fun cachedCount(edition: TranslationEdition): Int =
        db.scriptureQueries.countTranslations(edition.editionCode).executeAsOne().toInt()

    fun hasSurah(edition: TranslationEdition, surahNumber: Int): Boolean {
        val expected = ayahCountOf(surahNumber)
        if (expected == 0) return false
        return db.scriptureQueries
            .countTranslationsForSurah(edition.editionCode, surahNumber.toLong())
            .executeAsOne().toInt() >= expected
    }

    /**
     * Fetches one surah of one edition and caches it.
     *
     * Returns true only when the whole surah was stored, so a partial response is retried
     * later instead of leaving gaps the rotation would read as "no translation exists".
     * Never throws: offline is an ordinary outcome here, not an error to surface.
     */
    suspend fun fetchSurah(edition: TranslationEdition, surahNumber: Int): Boolean {
        val expected = ayahCountOf(surahNumber)
        if (expected == 0) return false
        if (hasSurah(edition, surahNumber)) return true
        val fetched = runCatching {
            val url = "$baseUrl/surah/$surahNumber/${edition.editionCode}"
            client.get(url).body<CloudResponse>().data.ayahs
        }.getOrNull() ?: return false
        val rows = fetched
            .filter { it.numberInSurah in 1..expected && it.text.isNotBlank() }
            .associateBy({ it.numberInSurah }, { withoutLeadingBasmala(surahNumber, it.text).trim() })
        if (rows.size < expected) return false
        val stamp = now()
        db.transaction {
            rows.forEach { (number, text) ->
                db.scriptureQueries.putTranslation(
                    edition.editionCode, surahNumber.toLong(), number.toLong(), text, stamp,
                )
            }
        }
        return true
    }

    /**
     * Fills the cache far enough for the rotation to work with no network at all.
     *
     * [SEED_SURAHS] is short and deliberate: Al-Fatihah, Ya-Sin, Al-Mulk and the thirtieth
     * juzʼ are the passages this product's readers already open most, and they are short, so
     * the whole seed is a few hundred ayahs rather than a six-thousand-ayah download. Stops at
     * the first failure — one unreachable request means the rest will fail too, and the next
     * launch resumes where this one stopped because cached surahs are skipped.
     */
    suspend fun seed(edition: TranslationEdition, surahs: List<Int> = SEED_SURAHS): Int {
        var stored = 0
        for (surah in surahs) {
            if (hasSurah(edition, surah)) continue
            if (!fetchSurah(edition, surah)) break
            stored++
        }
        return stored
    }

    companion object {
        const val DEFAULT_BASE_URL: String = "https://api.alquran.cloud/v1"

        /** Al-Fatihah, Ya-Sin, Ar-Rahman, Al-Mulk, then surahs 78–114. */
        val SEED_SURAHS: List<Int> = listOf(1, 36, 55, 67) + (78..114).toList()
    }
}

// ── Wire format (alquran.cloud) ──────────────────────────────────────────────

@Serializable
private data class CloudResponse(val code: Int, val data: CloudSurah)

@Serializable
private data class CloudSurah(val number: Int, val ayahs: List<CloudAyah>)

@Serializable
private data class CloudAyah(
    @SerialName("numberInSurah") val numberInSurah: Int,
    val text: String,
)
