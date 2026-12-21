package com.example.tafakkurai.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.quran.*
import com.example.tafakkurai.quran.presentation.MushafColors
import com.example.tafakkurai.quran.presentation.MushafVerseLine
import com.example.tafakkurai.ui.*

/** A ruled, scrollable reading surface. Every visible word belongs to the active surah. */
@Composable
fun MushafPageView(
    state: MushafUiState,
    surahNumber: Int,
    playingAyah: Int?,
    selectedAyah: Int?,
    mushaf: MushafEdition,
    onTapAyah: (surahNumber: Int, ayahNumber: Int) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onRetry: () -> Unit,
    onShowTranslation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val page = state.page
    val lines = remember(page, surahNumber) { page?.linesForSurah(surahNumber).orEmpty() }
    val listState = rememberLazyListState()
    LaunchedEffect(page?.number) { listState.scrollToItem(0) }
    LaunchedEffect(playingAyah, page?.number) {
        val ayah = playingAyah ?: return@LaunchedEffect
        val index = lines.indexOfFirst { line ->
            line is MushafLine.Verse && line.words.any { it.ayahNumber == ayah }
        }
        if (index >= 0) {
            val visible = listState.layoutInfo.visibleItemsInfo
            val item = visible.firstOrNull { it.index == index }
            if (item == null || item.offset < 0 || item.offset + item.size > listState.layoutInfo.viewportEndOffset) {
                listState.animateScrollToItem(index)
            }
        }
    }
    CompositionLocalProvider(LocalTf provides TfThemes.getValue("zumurrad")) {
    Column(modifier.fillMaxSize().background(MushafColors.paper)) {
        PageHeading(state, surahNumber)
        Box(
            Modifier.weight(1f).fillMaxWidth().pointerInput(state.index, state.pageNumbers) {
                var dx = 0f
                detectHorizontalDragGestures(
                    onDragStart = { dx = 0f },
                    onDragCancel = { dx = 0f },
                    onDragEnd = {
                        if (dx < -60.dp.toPx()) onNext() else if (dx > 60.dp.toPx()) onPrevious()
                        dx = 0f
                    },
                    onHorizontalDrag = { _, amount -> dx += amount },
                )
            },
            contentAlignment = Alignment.Center,
        ) {
            when {
                state.error != null -> Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.weight(1f).fillMaxWidth()) { ErrorState(tr(state.error), onRetry) }
                    val label = tr("quran.reader.show_translation_a11y")
                    Box(
                        Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onShowTranslation)
                            .padding(12.dp),
                    ) { TfText(label, color = MushafColors.ink, size = 13f) }
                }
                page == null || state.isLoading -> LoadingState(tr("quran.mushaf.opening"))
                lines.isEmpty() -> EmptyState(tr("quran.reader.text_unavailable"))
                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 4.dp, end = 4.dp, bottom = 12.dp),
                ) {
                    items(lines, key = { it.number }, contentType = { it::class.simpleName }) { line ->
                        Column {
                            when (line) {
                                is MushafLine.SurahBanner -> SurahBanner(line.surahNumber)
                                is MushafLine.Basmala -> TfText(
                                    mushaf.basmala, color = MushafColors.ink, size = 28f,
                                    family = Fonts.serif, lineHeight = 1.8f, align = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp, horizontal = 8.dp),
                                )
                                is MushafLine.Verse -> MushafVerseLine(line, selectedAyah, playingAyah, onTapAyah)
                            }
                            Box(Modifier.fillMaxWidth().height(0.7.dp).background(MushafColors.rule))
                        }
                    }
                }
            }
        }
        PageTurnBar(state, onPrevious, onNext)
    }
    }
}

@Composable
private fun PageHeading(state: MushafUiState, surahNumber: Int) {
    Row(
        Modifier.fillMaxWidth().background(MushafColors.header).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(MushafColors.paper.copy(alpha = 0.7f))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            TfText(state.page?.juzNumber?.let { tr("quran.mushaf.juz", it) } ?: "", color = MushafColors.ink, size = 16f)
        }
        val pageLabel = state.pageNumber?.let { tr("quran.mushaf.page_a11y", it) }.orEmpty()
        TfText(
            state.pageNumber?.toString().orEmpty(), color = MushafColors.ink, size = 20f,
            family = Fonts.serif, modifier = Modifier.semantics { contentDescription = pageLabel },
        )
        Box(
            Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(MushafColors.paper.copy(alpha = 0.7f))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            TfText(surahOf(surahNumber)?.nameEnglish.orEmpty(), color = MushafColors.ink, size = 16f, maxLines = 1)
        }
    }
}

@Composable
private fun SurahBanner(surahNumber: Int) {
    TfText(
        surahOf(surahNumber)?.nameArabic.orEmpty(),
        color = MushafColors.ink, size = 28f, family = Fonts.serif,
        align = TextAlign.Center, lineHeight = 1.6f,
        modifier = Modifier.fillMaxWidth().background(MushafColors.header.copy(alpha = 0.35f)).padding(12.dp),
    )
}

@Composable
private fun PageTurnBar(state: MushafUiState, onPrevious: () -> Unit, onNext: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PageTurnButton("chevronRight", tr("quran.mushaf.previous_page"), state.hasPrevious, onPrevious)
        TfText(
            state.pageNumber?.let { tr("quran.mushaf.page_position", it, state.index + 1, state.pageNumbers.size) }.orEmpty(),
            color = MushafColors.ink.copy(alpha = 0.7f), size = 11f,
            modifier = Modifier.weight(1f), align = TextAlign.Center,
        )
        PageTurnButton("chevronLeft", tr("quran.mushaf.next_page"), state.hasNext, onNext)
    }
}

@Composable
private fun PageTurnButton(icon: String, label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(RoundedCornerShape(18.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { TfIcon(icon, size = 20, color = MushafColors.ink.copy(alpha = if (enabled) 0.9f else 0.25f)) }
}
