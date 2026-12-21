package com.example.tafakkurai.scripture.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.example.tafakkurai.i18n.LocalStrings
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.rememberTextCopier
import com.example.tafakkurai.rememberTextSharer
import com.example.tafakkurai.rememberUrlOpener
import com.example.tafakkurai.screens.InsetCard
import com.example.tafakkurai.screens.ScrollBody
import com.example.tafakkurai.scripture.domain.AyahReading
import com.example.tafakkurai.scripture.domain.HadithReading
import com.example.tafakkurai.scripture.domain.ScriptureKind
import com.example.tafakkurai.ui.BackBar
import com.example.tafakkurai.ui.LocalTf
import com.example.tafakkurai.ui.Overline
import com.example.tafakkurai.ui.T
import com.example.tafakkurai.ui.TfIcon
import com.example.tafakkurai.ui.TfLayout
import com.example.tafakkurai.ui.TfSpace
import com.example.tafakkurai.ui.TfText
import com.example.tafakkurai.ui.components.TfEmptyState
import com.example.tafakkurai.ui.tfPressable
import org.koin.mp.KoinPlatform.getKoin

/**
 * Where a widget tap lands.
 *
 * A reader who taps a verse on their Home or Lock Screen expects the verse, not the Today
 * dashboard — so each widget deep-links to the exact reference it was showing, and these two
 * screens render that reference even when the rotation has since moved on. The reference comes
 * from the route, already validated by `validatedSurfaceRoute`, so nothing here parses a URL.
 */

@Composable
fun AyahDetailScreen(
    reference: String,
    viewModel: ScriptureViewModel,
    onBack: () -> Unit,
    onOpenSurah: (Int) -> Unit,
) {
    val copy = rememberTextCopier()
    val share = rememberTextSharer()
    val openUrl = rememberUrlOpener()
    // Showing a specific reference is a one-shot effect of arriving here, not of recomposing.
    LaunchedEffect(reference) { viewModel.show(ScriptureKind.AYAH, reference) }
    val reading = viewModel.ayah
    Column(Modifier.fillMaxWidth()) {
        BackBar(tr("scripture.ayah.title"), onBack)
        ScrollBody {
            if (reading == null) {
                TfEmptyState(
                    title = tr("scripture.ayah.unavailable"),
                    detail = tr("scripture.ayah.unavailable.detail"),
                    icon = "book",
                    actionLabel = tr("common.retry"),
                    onAction = { viewModel.refresh(ScriptureKind.AYAH) },
                )
            } else {
                AyahCard(
                    reading = reading,
                    arabicSourceLabel = remember { getKoin().get<com.example.tafakkurai.scripture.data.ScriptureRepository>().arabicSourceLabel },
                    fetchingTranslation = viewModel.fetchingTranslation,
                    translationUnavailableOffline = viewModel.translationUnavailableOffline,
                    onRefresh = { viewModel.refresh(ScriptureKind.AYAH) },
                    onBookmark = { viewModel.toggleBookmark(ScriptureKind.AYAH) },
                    onCopy = { viewModel.shareText(ScriptureKind.AYAH)?.let(copy) },
                    onShare = { viewModel.shareText(ScriptureKind.AYAH)?.let(share) },
                    onOpen = { onOpenSurah(reading.surahNumber) },
                    modifier = Modifier.padding(horizontal = TfLayout.screenMargin),
                )
                SourceRow(
                    label = tr("scripture.open_publisher"),
                    onClick = { openUrl(reading.sourceUrl) },
                )
                KeptList(ScriptureKind.AYAH, viewModel) { kept ->
                    viewModel.show(ScriptureKind.AYAH, kept)
                }
            }
        }
    }
}

@Composable
fun HadithDetailScreen(
    reference: String,
    viewModel: ScriptureViewModel,
    onBack: () -> Unit,
    onOpenStudy: (String) -> Unit,
) {
    val copy = rememberTextCopier()
    val share = rememberTextSharer()
    val openUrl = rememberUrlOpener()
    LaunchedEffect(reference) { viewModel.show(ScriptureKind.HADITH, reference) }
    val reading = viewModel.hadith
    Column(Modifier.fillMaxWidth()) {
        BackBar(tr("scripture.hadith.title"), onBack)
        ScrollBody {
            if (reading == null) {
                TfEmptyState(
                    title = tr("scripture.hadith.unavailable"),
                    detail = tr("scripture.hadith.unavailable.detail"),
                    icon = "bookOpen",
                    actionLabel = tr("common.retry"),
                    onAction = { viewModel.refresh(ScriptureKind.HADITH) },
                )
            } else {
                HadithCard(
                    reading = reading,
                    onRefresh = { viewModel.refresh(ScriptureKind.HADITH) },
                    onBookmark = { viewModel.toggleBookmark(ScriptureKind.HADITH) },
                    onCopy = { viewModel.shareText(ScriptureKind.HADITH)?.let(copy) },
                    onShare = { viewModel.shareText(ScriptureKind.HADITH)?.let(share) },
                    onOpen = { onOpenStudy("study:hadith") },
                    modifier = Modifier.padding(horizontal = TfLayout.screenMargin),
                )
                SourceRow(
                    label = tr("scripture.open_publisher"),
                    onClick = { openUrl(reading.sourceUrl) },
                )
                KeptList(ScriptureKind.HADITH, viewModel) { kept ->
                    viewModel.show(ScriptureKind.HADITH, kept)
                }
            }
        }
    }
}

/**
 * The link out to the publisher that was cited.
 *
 * Present on both screens because the app shows an excerpt and a summary: the full context,
 * the chain and the publisher's own translation live at the source, and a reader must always
 * be one tap from checking what this app chose to show them.
 */
@Composable
private fun SourceRow(label: String, onClick: () -> Unit) {
    val c = LocalTf.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = TfLayout.screenMargin)
            .tfPressable(onClick, contentDescription = label)
            .padding(vertical = TfSpace.sm),
        horizontalArrangement = Arrangement.spacedBy(TfSpace.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TfIcon("arrowUpRight", size = 15, color = c.accent)
        TfText(label, T.footnote.copy(fontWeight = FontWeight.SemiBold), c.accent)
    }
}

/**
 * What the reader has kept, of this kind.
 *
 * On the detail screen rather than in a tab of its own: a bookmark's whole purpose is to be
 * returned to, and this is the screen a bookmarked verse opens into from a widget.
 */
@Composable
private fun KeptList(
    kind: ScriptureKind,
    viewModel: ScriptureViewModel,
    onOpen: (String) -> Unit,
) {
    val c = LocalTf.current
    val strings = LocalStrings.current
    val repository = remember { getKoin().get<com.example.tafakkurai.scripture.data.ScriptureRepository>() }
    val store = remember { getKoin().get<com.example.tafakkurai.scripture.data.ScriptureBookmarkStore>() }
    val kept = store.of(kind)
    if (kept.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(TfSpace.sm)) {
        Spacer(Modifier.padding(top = TfSpace.sm))
        Overline(
            text = tr("scripture.kept.title"),
            modifier = Modifier.padding(horizontal = TfLayout.screenMargin + TfLayout.rowInset),
        )
        kept.forEach { bookmark ->
            val title = when (kind) {
                ScriptureKind.AYAH -> repository.ayah(bookmark.reference, strings)?.let {
                    strings.format(
                        "scripture.ayah.citation",
                        it.surahNameLatin, it.surahNumber, it.ayahNumber,
                    )
                }
                ScriptureKind.HADITH -> repository.hadith(bookmark.reference, strings)?.sourceLabel
            } ?: return@forEach
            InsetCard(pad = 12, onClick = { onOpen(bookmark.reference) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TfText(title, T.callout, c.label, Modifier.weight(1f), maxLines = 1)
                    TfIcon("chevronRight", size = 16, color = c.labelTertiary)
                }
            }
        }
    }
}
