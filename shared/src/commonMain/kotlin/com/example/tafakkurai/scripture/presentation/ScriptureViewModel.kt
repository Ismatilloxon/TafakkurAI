package com.example.tafakkurai.scripture.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.tafakkurai.i18n.LanguageStore
import com.example.tafakkurai.i18n.Strings
import com.example.tafakkurai.scripture.data.ScriptureBookmarkStore
import com.example.tafakkurai.scripture.data.ScriptureRepository
import com.example.tafakkurai.scripture.domain.AyahReading
import com.example.tafakkurai.scripture.domain.HadithReading
import com.example.tafakkurai.scripture.domain.ScriptureKind
import com.example.tafakkurai.surfaces.NativeSurfaceBridge
import com.example.tafakkurai.sync.Connectivity
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/**
 * What the verse and hadith cards are showing, and the three things a reader can do to them:
 * refresh, keep, and open.
 *
 * One view model for both surfaces because they share every state that is not their content —
 * loading, offline, the empty library — and a reader who sees "offline" on one card and a
 * translation on the other would be looking at a bug.
 */
class ScriptureViewModel(
    private val repository: ScriptureRepository,
    private val bookmarks: ScriptureBookmarkStore,
    private val languages: LanguageStore,
    private val connectivity: Connectivity,
) : ViewModel() {

    /** The reader's ayah, or null while no ayah can be resolved at all. */
    var ayah by mutableStateOf<AyahReading?>(null)
        private set

    var hadith by mutableStateOf<HadithReading?>(null)
        private set

    /** True while a translation is being pulled for the ayah already on screen. */
    var fetchingTranslation by mutableStateOf(false)
        private set

    /**
     * True when the ayah on screen has no cached translation and the device cannot fetch one.
     * The card states this in words; it never fills the gap.
     */
    var translationUnavailableOffline by mutableStateOf(false)
        private set

    /** Set when a refresh could not produce anything — an empty pool, a storage failure. */
    var errorKey by mutableStateOf<String?>(null)
        private set

    private val strings: Strings get() = Strings.of(languages.current)

    init {
        start()
        // A language switch changes the hadith meaning and the ayah's edition. Without this
        // the cards keep the language they were first drawn in until the app restarts.
        viewModelScope.launch {
            snapshotFlow { languages.current }.drop(1).collect { onLanguageChanged() }
        }
    }

    private fun onLanguageChanged() {
        reload()
        repository.currentReference(ScriptureKind.AYAH)?.let(::fillTranslation)
    }

    /**
     * Advances both rotations once, which is what "a different verse every time the app is
     * opened" means, then tops the offline cache up in the background.
     */
    private fun start() {
        advance(ScriptureKind.AYAH)
        advance(ScriptureKind.HADITH)
        viewModelScope.launch {
            // Nothing visible depends on this finishing: the card already shows whatever was
            // cached, and the seed only widens the pool the *next* refresh draws from.
            if (connectivity.isOnline()) {
                repository.seedTranslations()
                reload()
            }
        }
    }

    /** The refresh control. One press, one new verse or report. */
    fun refresh(kind: ScriptureKind) {
        advance(kind)
        NativeSurfaceBridge.refresh()
    }

    private fun advance(kind: ScriptureKind) {
        errorKey = null
        val reference = runCatching { repository.advance(kind) }.getOrNull()
        if (reference == null) {
            errorKey = when (kind) {
                ScriptureKind.AYAH -> "scripture.ayah.unavailable"
                ScriptureKind.HADITH -> "scripture.hadith.unavailable"
            }
            return
        }
        apply(kind, reference)
        if (kind == ScriptureKind.AYAH) fillTranslation(reference)
    }

    /** Re-resolves both surfaces from storage — after a language change or a sync pull. */
    fun reload() {
        repository.currentReference(ScriptureKind.AYAH)?.let { apply(ScriptureKind.AYAH, it) }
        repository.currentReference(ScriptureKind.HADITH)?.let { apply(ScriptureKind.HADITH, it) }
    }

    private fun apply(kind: ScriptureKind, reference: String) {
        when (kind) {
            ScriptureKind.AYAH -> {
                val reading = repository.ayah(reference, strings)
                ayah = reading
                translationUnavailableOffline = reading != null && reading.translation == null &&
                    !connectivity.isOnline()
            }
            ScriptureKind.HADITH -> hadith = repository.hadith(reference, strings)
        }
    }

    /**
     * Pulls the surah this ayah belongs to when its translation is not cached.
     *
     * The Arabic is already on screen while this runs, so the card never blocks on the network;
     * the translation slides in when it arrives, or the offline line stays if it does not.
     */
    private fun fillTranslation(reference: String) {
        if (ayah?.translation != null) return
        if (!connectivity.isOnline()) { translationUnavailableOffline = true; return }
        viewModelScope.launch {
            fetchingTranslation = true
            val fetched = runCatching { repository.ensureTranslation(reference) }.getOrDefault(false)
            fetchingTranslation = false
            if (fetched) apply(ScriptureKind.AYAH, reference) else translationUnavailableOffline = true
        }
    }

    /** Keeps or releases what is on screen. Both widgets read the same rows immediately. */
    fun toggleBookmark(kind: ScriptureKind) {
        val reference = when (kind) {
            ScriptureKind.AYAH -> ayah?.reference
            ScriptureKind.HADITH -> hadith?.reference
        } ?: return
        bookmarks.toggle(reference, kind)
        repository.currentReference(kind)?.let { apply(kind, it) }
        NativeSurfaceBridge.refresh()
    }

    /** Opens a specific reference — a deep link from a widget, or a bookmark row. */
    fun show(kind: ScriptureKind, reference: String) {
        apply(kind, reference)
        if (kind == ScriptureKind.AYAH) fillTranslation(reference)
    }

    /** The plain text a copy or a share carries: content, meaning, and where it came from. */
    fun shareText(kind: ScriptureKind): String? = when (kind) {
        ScriptureKind.AYAH -> ayah?.let { shareTextFor(it, strings) }
        ScriptureKind.HADITH -> hadith?.let { shareTextFor(it, strings) }
    }
}

/**
 * Share and clipboard text for an ayah.
 *
 * Free functions, not methods, so the exact wording a reader pastes into a message is covered by
 * a unit test. Every share carries its citation and its source: a verse forwarded without
 * "Qurʼan 2:255" is a quotation nobody can check.
 */
fun shareTextFor(reading: AyahReading, strings: Strings): String = buildList {
    add(reading.arabic)
    reading.translation?.let { add(it) }
    add(strings.format("scripture.ayah.citation", reading.surahNameLatin, reading.surahNumber, reading.ayahNumber))
    reading.translationSourceLabel?.let { add(strings.format("scripture.share.translation", it)) }
    add(reading.sourceUrl)
}.joinToString("\n\n")

fun shareTextFor(reading: HadithReading, strings: Strings): String = buildList {
    add(reading.arabic)
    add(reading.meaning)
    reading.narrator?.let { add(strings.format("scripture.hadith.narrator", it)) }
    add(reading.sourceLabel)
    add(strings["scripture.hadith.scope"])
    add(reading.sourceUrl)
}.joinToString("\n\n")
