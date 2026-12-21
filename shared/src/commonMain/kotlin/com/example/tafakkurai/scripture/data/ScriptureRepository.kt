package com.example.tafakkurai.scripture.data

import com.example.tafakkurai.db.TafakkurDb
import com.example.tafakkurai.flashcards.epochMillis
import com.example.tafakkurai.i18n.Strings
import com.example.tafakkurai.quran.BundledQuranSource
import com.example.tafakkurai.quran.SURAH_CATALOG
import com.example.tafakkurai.quran.TranslationEdition
import com.example.tafakkurai.quran.ayahCountOf
import com.example.tafakkurai.quran.surahOf
import com.example.tafakkurai.scripture.domain.AyahReading
import com.example.tafakkurai.scripture.domain.HadithLibrary
import com.example.tafakkurai.scripture.domain.HadithReading
import com.example.tafakkurai.scripture.domain.ScriptureKind
import com.example.tafakkurai.scripture.domain.ScriptureRotation
import kotlin.random.Random

/**
 * What the verse and hadith surfaces show, and when it changes.
 *
 * The rotation's position lives in SQL, not in memory, because the same position has to be
 * read by three processes that never share one: the app, the iOS widget extension (through the
 * shared snapshot) and the Android launcher. "A different verse every time the app is opened"
 * therefore means *advanced once per app start*, recorded, and then stable — not re-rolled on
 * every recomposition, which would make the card flicker through scripture while scrolling.
 *
 * Nothing here writes scripture. The Arabic is the bundled Tanzil text; the translation comes
 * from [AyahTranslationStore]'s cache of the reader's selected published edition and is absent
 * when that edition has never been fetched for the chosen ayah. The hadith meaning is the app's
 * own reviewed study summary from [HadithLibrary], shown with its scope notice.
 */
class ScriptureRepository(
    private val db: TafakkurDb,
    private val translations: AyahTranslationStore,
    private val bookmarks: ScriptureBookmarkStore,
    private val edition: () -> TranslationEdition,
    private val random: Random = Random.Default,
    private val now: () -> Long = ::epochMillis,
) {
    // ── Pools ────────────────────────────────────────────────────────────────

    /**
     * Every ayah that can be shown complete right now: Arabic *and* a cached translation.
     *
     * Restricting the pool this way is what keeps the widget honest offline. Picking from all
     * 6,236 ayahs and then discovering no translation would show an Arabic-only card most of
     * the time on a device that has been online — the translation exists, this ayah just was
     * not the one that got cached.
     */
    fun translatedPool(): List<String> = translations.translatedReferences(edition())

    /** The fallback pool: the whole mushaf, Arabic only. Used when nothing is cached yet. */
    fun arabicPool(): List<String> = SURAH_CATALOG.flatMap { surah ->
        (1..surah.ayahCount).map { AyahReading.referenceOf(surah.number, it) }
    }

    // ── Current position ─────────────────────────────────────────────────────

    /** The reference on screen now, or null before this device has ever shown one. */
    fun currentReference(kind: ScriptureKind): String? =
        db.scriptureQueries.selectRecent(kind.id).executeAsList().firstOrNull()

    fun recent(kind: ScriptureKind): List<String> =
        db.scriptureQueries.selectRecent(kind.id).executeAsList()

    /**
     * Moves the rotation on and returns the new reference.
     *
     * Called once per app start and once per press of the refresh control. Recording happens
     * in the same transaction as the trim, so the recent window can never grow without bound
     * even if the process dies immediately afterwards.
     */
    fun advance(kind: ScriptureKind): String? {
        val pool = when (kind) {
            ScriptureKind.AYAH -> translatedPool().ifEmpty { arabicPool() }
            ScriptureKind.HADITH -> HadithLibrary.references
        }
        val picked = ScriptureRotation.pick(
            pool = pool,
            recent = recent(kind),
            window = ScriptureRotation.windowFor(kind),
            random = random,
        ) ?: return null
        record(kind, picked)
        return picked
    }

    /** The reference to show: the recorded one, or a freshly picked one on first use. */
    fun currentOrAdvance(kind: ScriptureKind): String? = currentReference(kind) ?: advance(kind)

    private fun record(kind: ScriptureKind, reference: String) {
        val keep = ScriptureRotation.windowFor(kind).toLong() + 1
        db.transaction {
            db.scriptureQueries.putRecent(kind.id, reference, now())
            db.scriptureQueries.trimRecent(kind.id, keep)
        }
    }

    // ── Readings ─────────────────────────────────────────────────────────────

    /** Resolves an ayah reference into display text; null when the reference is malformed. */
    fun ayah(reference: String, strings: Strings): AyahReading? {
        val (surahNumber, ayahNumber) = AyahReading.parse(reference) ?: return null
        if (ayahNumber > ayahCountOf(surahNumber)) return null
        val surah = surahOf(surahNumber) ?: return null
        val arabic = BundledArabic.of(surahNumber, ayahNumber) ?: return null
        val current = edition()
        val translation = translations.translationOf(current, surahNumber, ayahNumber)
        return AyahReading(
            surahNumber = surahNumber,
            ayahNumber = ayahNumber,
            surahNameArabic = surah.nameArabic,
            surahNameLatin = surah.nameEnglish,
            arabic = arabic,
            translation = translation,
            // Attribution only when there is something to attribute. An edition label beside
            // an absent translation would read as a translator who said nothing.
            translationSourceLabel = translation?.let { strings[current.translatorKey] },
            bookmarked = bookmarks.isBookmarked(reference),
        )
    }

    fun hadith(reference: String, strings: Strings): HadithReading? =
        HadithLibrary.reading(reference, strings, bookmarks.isBookmarked(reference))

    /** Attribution for the bundled Arabic, shown wherever an ayah's Arabic is shown. */
    val arabicSourceLabel: String get() = "${BundledQuranSource.NAME} · ${BundledQuranSource.VERSION}"

    /** How much of the reader's selected edition is available with no network. */
    fun cachedTranslationCount(): Int = translations.cachedCount(edition())

    /** Pulls the surah the given reference belongs to, so the card can fill in its translation. */
    suspend fun ensureTranslation(reference: String): Boolean {
        val (surahNumber, _) = AyahReading.parse(reference) ?: return false
        return translations.fetchSurah(edition(), surahNumber)
    }

    /** Fills the offline cache enough for the rotation to work without a network. */
    suspend fun seedTranslations(): Int = translations.seed(edition())
}

/**
 * The bundled Arabic, reached from outside the Qurʼan package.
 *
 * [com.example.tafakkurai.quran.TanzilQuranText] is internal to keep the 6,236-ayah table from
 * becoming a second public API; this is the one narrow door the scripture rotation needs, and it
 * returns exactly what Tanzil publishes with nothing added.
 */
internal object BundledArabic {
    fun of(surahNumber: Int, ayahNumber: Int): String? =
        com.example.tafakkurai.quran.TanzilQuranText.arabicOf(surahNumber, ayahNumber)
            ?.takeIf { it.isNotBlank() }
}
