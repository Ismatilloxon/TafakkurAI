package com.example.tafakkurai.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.tafakkurai.LocalOnlyMode
import com.example.tafakkurai.i18n.LocalStrings
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.quran.AyahReaderViewModel
import com.example.tafakkurai.quran.MushafEdition
import com.example.tafakkurai.quran.ReaderUiEvent
import com.example.tafakkurai.quran.Reciter
import com.example.tafakkurai.quran.TranslationEdition
import com.example.tafakkurai.ui.*
import org.koin.mp.KoinPlatform.getKoin

import com.example.tafakkurai.quran.presentation.QuranPlayerBar
import com.example.tafakkurai.quran.presentation.ReaderSurahHeader
import com.example.tafakkurai.quran.presentation.ReaderAyahCard
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import com.example.tafakkurai.ui.components.TfArabic

// ── Ayah reader ──────────────────────────────────────────────────────────────

@Composable
fun AyahReaderScreen(surahNumber: Int, sessionKey: Int, onBack: () -> Unit) {
    val c = LocalTf.current
    // A locale-derived translation is intentionally not persisted until the user chooses
    // one. Re-keying the reader after an interface-language change reloads the ayah meanings
    // in that new derived edition; an explicit Qurʼan edition still resolves unchanged.
    val appLanguageCode = LocalStrings.current.language.code
    val vm: AyahReaderViewModel = viewModel(key = "reader-$sessionKey-$surahNumber-$appLanguageCode") {
        val languages = getKoin().get<com.example.tafakkurai.i18n.LanguageStore>()
        AyahReaderViewModel(
            surahNumber, getKoin().get(), getKoin().get(), getKoin().get(), getKoin().get(),
            language = { languages.current },
        )
    }
    val state by vm.state.collectAsState()
    val listState = rememberLazyListState()
    var restoredPosition by remember(vm) { mutableStateOf(false) }
    var reciterSheet by remember { mutableStateOf(false) }
    DisposableEffect(vm) {
        vm.activateAudio()
        onDispose { }
    }

    // A continuation link must reveal the saved ayah even when audio is paused.
    // Restore once after loading; subsequent manual scrolling stays under user control.
    LaunchedEffect(vm, state.isLoading, state.ayahs) {
        if (restoredPosition || state.isLoading || state.ayahs.isEmpty()) return@LaunchedEffect
        restoredPosition = true
        val index = state.ayahs.indexOfFirst { it.isSelected }
        if (index > 0) listState.scrollToItem(index + 1 + if (state.isTextUnavailable) 1 else 0)
    }

    // Keep the ayah being recited pinned to the top of the list as playback advances.
    val playingAyah = state.audio.track
        ?.takeIf { it.surahNumber == surahNumber && !it.isBasmala }
        ?.ayahNumber
    LaunchedEffect(playingAyah, state.ayahs.size, state.audio.isPlaying) {
        if (!state.audio.isPlaying) return@LaunchedEffect
        val ayah = playingAyah ?: return@LaunchedEffect
        val index = state.ayahs.indexOfFirst { it.ayah.number == ayah }
        val headerCount = 1 + if (state.isTextUnavailable) 1 else 0
        if (index >= 0) listState.animateScrollToItem(index + headerCount)
    }

    val surah = state.surah
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().background(c.bg1)) {
            BackBar(
                surah?.let { tr("quran.reader.nav_title", it.nameEnglish, it.nameArabic) }
                    ?: tr("quran.reader.surah_title", surahNumber),
                onBack,
            ) {
                TranslationToggle(state.showTranslation) {
                    vm.onEvent(ReaderUiEvent.SetShowTranslation(!state.showTranslation))
                }
            }
            when {
                state.isLoading && state.ayahs.isEmpty() -> Box(Modifier.weight(1f).fillMaxWidth()) {
                    LoadingState(tr("quran.reader.loading", surah?.nameEnglish ?: tr("quran.reader.surah_generic")))
                }
                state.error != null -> Box(Modifier.weight(1f).fillMaxWidth()) {
                    ErrorState(tr(state.error!!)) { vm.onEvent(ReaderUiEvent.Retry) }
                }
                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth().testTag("quran_ayah_list"),
                    contentPadding = PaddingValues(
                        top = 8.dp,
                        // Leave room for the pinned player so the last ayah stays reachable.
                        bottom = 20.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    item(key = "surah-header", contentType = "header") {
                        ReaderSurahHeader(surahNumber, state.showTranslation, state.mushaf)
                    }
                    if (state.isTextUnavailable) {
                        item(key = "no-text", contentType = "empty") {
                            EmptyState(tr("quran.reader.text_unavailable"))
                        }
                    }
                    items(state.ayahs, key = { it.ayah.number }, contentType = { "ayah" }) { row ->
                        Box(Modifier.padding(horizontal = 4.dp)) {
                            ReaderAyahCard(
                                row = row,
                                showTranslation = state.showTranslation,
                                mushaf = state.mushaf,
                                audioEnabled = state.audio.isSupported && !state.isLoading,
                                onPlayPause = {
                                    if (row.isPlaying) vm.onEvent(ReaderUiEvent.PlayPause)
                                    else vm.onEvent(ReaderUiEvent.TapAyah(row.ayah.number))
                                },
                                onTap = { vm.onEvent(ReaderUiEvent.TapAyah(row.ayah.number)) },
                                onToggleRead = { vm.onEvent(ReaderUiEvent.ToggleRead(row.ayah.number)) },
                            )
                        }
                    }
                }
            }
            if (state.ayahs.isNotEmpty()) {
                val track = state.audio.track
                QuranPlayerBar(
                    state = state.audio,
                    downloads = state.downloads,
                    reciter = state.reciter,
                    reciterCount = state.reciters.size,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp).navigationBarsPadding(),
                    canPlay = !state.isLoading && state.error == null,
                    canPrevious = track != null && !track.isBasmala && track.ayahNumber > 1,
                    canNext = track != null && (track.isBasmala || track.ayahNumber < (surah?.ayahCount ?: 0)),
                    onPlayPause = {
                        if (track == null) vm.onEvent(ReaderUiEvent.TapAyah(
                            state.ayahs.firstOrNull { it.isSelected }?.ayah?.number ?: 1,
                        )) else vm.onEvent(ReaderUiEvent.PlayPause)
                    },
                    onPrevious = { vm.onEvent(ReaderUiEvent.Previous) },
                    onNext = { vm.onEvent(ReaderUiEvent.Next) },
                    onSeek = { vm.onEvent(ReaderUiEvent.Seek(it)) },
                    onOpenSettings = { reciterSheet = true },
                )
            }
        }

        ReaderSettingsSheet(
            open = reciterSheet,
            selectedId = state.reciter.id,
            reciters = state.reciters,
            translations = state.translations,
            selectedTranslationId = state.translation.id,
            mushafs = state.mushafs,
            selectedMushafId = state.mushaf.id,
            onPick = { vm.onEvent(ReaderUiEvent.SelectReciter(it)); reciterSheet = false },
            onPickTranslation = { vm.onEvent(ReaderUiEvent.SelectTranslation(it)) },
            onPickMushaf = { vm.onEvent(ReaderUiEvent.SelectMushaf(it)) },
            onClose = { reciterSheet = false },
        )
    }
}

/** Reveals meanings in place, preserving the same Arabic rows and scroll position. */
@Composable
private fun TranslationToggle(on: Boolean, onToggle: () -> Unit) {
    val c = LocalTf.current
    val action = tr(if (on) "quran.reader.hide_translation_a11y" else "quran.reader.show_translation_a11y")
    val fg by animateColorAsState(if (on) c.accent else c.fg3, tween(200), label = "translation-toggle")
    Box(
        Modifier.size(48.dp).then(pressScale(onToggle, 0.9f))
            .testTag("quran_translation_toggle")
            .semantics { contentDescription = action; role = Role.Button; selected = on },
        contentAlignment = Alignment.Center,
    ) { TfIcon("languages", size = 19, color = fg) }
}

// ── Reader settings sheet ────────────────────────────────────────────────────

/**
 * Everything about *how* this surah is read: which mushaf it is printed in, whose voice
 * recites it, and which translation appears when the navigation-bar toggle is enabled.
 */
@Composable
private fun BoxScope.ReaderSettingsSheet(
    open: Boolean,
    selectedId: String,
    reciters: List<Reciter>,
    translations: List<TranslationEdition>,
    selectedTranslationId: String,
    mushafs: List<MushafEdition>,
    selectedMushafId: String,
    onPick: (String) -> Unit,
    onPickTranslation: (String) -> Unit,
    onPickMushaf: (String) -> Unit,
    onClose: () -> Unit,
) {
    val c = LocalTf.current
    val closeA11y = tr("common.close")
    val scrim by animateFloatAsState(if (open) 1f else 0f, tween(240), label = "reciter-scrim")
    val slide by animateFloatAsState(if (open) 0f else 1f, tween(300), label = "reciter-slide")
    if (!open && scrim <= 0f) return

    Box(
        Modifier.matchParentSize().background(Color(0xFF07090D).copy(alpha = 0.55f * scrim))
            .then(pressScale(onClose, 1f)),
    )
    BoxWithConstraints(Modifier.align(Alignment.BottomCenter)) {
        // Taller than the qari list alone needs: the mushaf and translation pickers sit
        // above and below it.
        val height = maxHeight * 0.82f
        Column(
            Modifier.fillMaxWidth().height(height).offset(y = height * slide)
                .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                .background(c.bg1).drawTopHairline(c.line)
                .padding(bottom = 24.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().drawBottomHairline(c.sep)
                    .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Overline(tr("quran.reader.settings.overline"))
                    TfText(
                        tr("quran.reader.settings.title"), color = c.fg, size = 17f,
                        weight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(c.card2)
                        .then(pressScale(onClose, 0.9f))
                        .semantics { contentDescription = closeA11y },
                    contentAlignment = Alignment.Center,
                ) { TfIcon("x", size = 16, color = c.fg2) }
            }
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(horizontal = HPAD.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Overline(tr("quran.reader.settings.mushaf_overline"))
                TfText(
                    tr(if (LocalOnlyMode.enabled) "quran.reader.local.mushaf_detail" else "quran.reader.settings.mushaf_detail"),
                    color = c.fg2, size = 13f, lineHeight = 1.45f,
                )
                mushafs.forEach { mushaf ->
                    val on = mushaf.id == selectedMushafId
                    Card(Modifier.fillMaxWidth(), pad = 13, onClick = { onPickMushaf(mushaf.id) }) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(Modifier.weight(1f)) {
                                TfText(
                                    tr("quran.mushaf.${mushaf.id}.label"),
                                    color = c.fg, size = 15f, weight = FontWeight.Medium,
                                )
                                TfText(
                                    tr("quran.mushaf.${mushaf.id}.note"), color = c.fg3, size = 12f,
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                            }
                            if (on) TfIcon("checkCircle", size = 19, color = c.green)
                        }
                        // The Basmala in that mushaf's own rasm: the picker shows the
                        // difference rather than asking anyone to take it on trust.
                        TfArabic(
                            text = mushaf.basmala,
                            sizeSp = 19f,
                            color = if (on) c.accent else c.labelSecondary,
                            lineHeightMultiplier = mushaf.lineHeight,
                            modifier = Modifier.fillMaxWidth().padding(top = TfSpace.sm),
                        )
                    }
                }
                Overline(tr("quran.reader.settings.reciter_overline"), modifier = Modifier.padding(top = 8.dp))
                reciters.forEach { reciter ->
                    val on = reciter.id == selectedId
                    Card(Modifier.fillMaxWidth(), pad = 13, onClick = { onPick(reciter.id) }) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                Modifier.size(40.dp).clip(CircleShape)
                                    .background(if (on) c.gold.soft(0.18f) else c.card3),
                                contentAlignment = Alignment.Center,
                            ) {
                                TfText(
                                    reciter.name.split(" ").mapNotNull { it.firstOrNull() }
                                        .joinToString("").take(2),
                                    color = if (on) c.gold else c.fg3, size = 13f, weight = FontWeight.SemiBold,
                                )
                            }
                            Column(Modifier.weight(1f)) {
                                TfText(reciter.name, color = c.fg, size = 15f, weight = FontWeight.Medium)
                                TfText(
                                    reciter.nameArabic, color = c.labelSecondary, size = 13f, family = Fonts.serif,
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                            }
                            if (on) TfIcon("checkCircle", size = 19, color = c.green)
                        }
                    }
                }
                Column(
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Overline(tr("quran.reader.settings.translation_overline"))
                    TfText(
                        // The edition list stays live while the meaning is hidden — picking one
                        // decides what appears the moment the toggle goes back on.
                        tr(if (LocalOnlyMode.enabled) "quran.reader.local.translation_detail" else "quran.reader.settings.translation_toggle_hint"),
                        color = c.fg2, size = 13f, lineHeight = 1.45f,
                    )
                    translations.forEach { edition ->
                        val on = edition.id == selectedTranslationId
                        Card(Modifier.fillMaxWidth(), pad = 12, onClick = { onPickTranslation(edition.id) }) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Column(Modifier.weight(1f)) {
                                    TfText(
                                        tr(edition.labelKey),
                                        color = c.fg, size = 15f, weight = FontWeight.Medium,
                                    )
                                    TfText(
                                        tr(edition.translatorKey),
                                        color = c.fg3, size = 12f,
                                        modifier = Modifier.padding(top = 2.dp),
                                    )
                                }
                                if (on) TfIcon("checkCircle", size = 19, color = c.green)
                            }
                        }
                    }
                }
                PrivacyFooter(
                    tr(if (LocalOnlyMode.enabled) "quran.reader.local.privacy" else "quran.reader.settings.privacy"),
                )
            }
        }
    }
}
