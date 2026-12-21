package com.example.tafakkurai.scripture.domain

import com.example.tafakkurai.i18n.Strings
import com.example.tafakkurai.learning.domain.IslamicStudyCatalog
import com.example.tafakkurai.learning.domain.StudyKind

/**
 * The pool the hadith rotation draws from.
 *
 * It is derived from [IslamicStudyCatalog] rather than copied beside it: that catalog is the
 * reviewed source of truth for every hadith the product ships — Sahih al-Bukhari and Sahih
 * Muslim only, each with its collection, report number and publisher link checked directly
 * against the publisher (see docs/islamic-study-content.md). A second hand-maintained table
 * here would be a second place for an unverified report to appear.
 *
 * The displayed meaning is the app's own localized study summary, not a copied third-party
 * translation and not a ruling; [HadithLibrary.scopeNote] is the sentence that says so, and it
 * travels with every card, widget and share.
 */
object HadithLibrary {

    /**
     * One entry, still in key form. Resolving the keys needs a language, which the rotation
     * does not have — only the caller does.
     */
    data class Entry(
        val collection: String,
        val number: String,
        val arabic: String,
        val meaningKey: String,
        val sourceLabelKey: String,
        val sourceUrl: String,
        /**
         * Localization key for the Companion the report is attributed to, or null while that
         * attribution has not been checked against the publisher. Null renders nothing: a
         * narrator the app has not verified is worse than no narrator line at all.
         */
        val narratorKey: String? = null,
    ) {
        val reference: String get() = HadithReading.referenceOf(collection, number)
    }

    /**
     * Checked attributions, keyed by the catalog item id.
     *
     * Declared before [entries], which reads it. An object's property initializers run in
     * source order, so a map placed below its only reader is still uninitialized when that
     * reader runs — on Kotlin/Native that is a null dereference at first touch of the object,
     * not a compile error, and it takes the app down on launch rather than in a test.
     *
     * Deliberately empty. The chain of narration is part of the report, so the name shown must
     * come from the publisher that was cited, and sunnah.com refuses automated requests, which
     * is where every entry in this library was verified. Adding a name from memory would make
     * the most checkable line on the card the only unchecked one. Fill this in by reading the
     * cited pages and recording the check in docs/islamic-study-content.md.
     */
    private val NARRATORS: Map<String, String> = emptyMap()

    val entries: List<Entry> = IslamicStudyCatalog.categories
        .filter { it.kind == StudyKind.HADITH }
        .flatMap { category ->
            category.items.mapNotNull { item ->
                // "hadith:bukhari:6013" — the catalog's own stable item id.
                val parts = item.id.split(':')
                if (parts.size != 3 || parts[0] != "hadith") return@mapNotNull null
                if (parts[1] !in HadithReading.COLLECTIONS) return@mapNotNull null
                Entry(
                    collection = parts[1],
                    number = parts[2],
                    arabic = item.arabic,
                    meaningKey = item.meaningKey,
                    sourceLabelKey = item.sourceLabel,
                    sourceUrl = item.sourceUrl,
                    narratorKey = NARRATORS[item.id],
                )
            }
        }

    /** The rotation pool, in catalog order. */
    val references: List<String> = entries.map { it.reference }

    fun entry(reference: String): Entry? = entries.firstOrNull { it.reference == reference }

    /** Resolves one entry into display text. Returns null for a reference not in the library. */
    fun reading(reference: String, strings: Strings, bookmarked: Boolean = false): HadithReading? {
        val entry = entry(reference) ?: return null
        return HadithReading(
            collection = entry.collection,
            number = entry.number,
            arabic = entry.arabic,
            meaning = strings[entry.meaningKey],
            sourceLabel = strings[entry.sourceLabelKey],
            sourceUrl = entry.sourceUrl,
            narrator = entry.narratorKey?.let { strings[it] },
            bookmarked = bookmarked,
        )
    }

    /** The visible scope notice. Shown with the meaning, never hidden behind a disclosure. */
    fun scopeNote(strings: Strings): String = strings["scripture.hadith.scope"]

}
