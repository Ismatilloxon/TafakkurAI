package com.example.tafakkurai.screens

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.tafakkurai.adhkar.AdhkarCategory
import com.example.tafakkurai.adhkar.AdhkarItem
import com.example.tafakkurai.adhkar.AdhkarStore
import com.example.tafakkurai.adhkar.adhkarFor
import com.example.tafakkurai.dhikr.DHIKR_CATALOG
import com.example.tafakkurai.dhikr.DhikrStore
import com.example.tafakkurai.dhikr.QUICK_TARGETS
import com.example.tafakkurai.surfaces.session.SurfaceSessionRepository
import com.example.tafakkurai.surfaces.session.SurfaceSessionControls
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.learning.domain.StudyKind
import com.example.tafakkurai.quran.hifz.HifzStore
import com.example.tafakkurai.quran.QuranUiEvent
import com.example.tafakkurai.quran.QuranUiState
import com.example.tafakkurai.quran.QuranViewModel
import com.example.tafakkurai.quran.SurahUiModel
import com.example.tafakkurai.quran.surahOf
import com.example.tafakkurai.ui.*
import com.example.tafakkurai.ui.components.TfSearchField
import com.example.tafakkurai.ui.components.TfErrorState
import com.example.tafakkurai.ui.components.TfLoadingState
import org.koin.mp.KoinPlatform.getKoin
import com.example.tafakkurai.ui.components.TfArabic
import com.example.tafakkurai.ui.components.TfArabicOrnament
import androidx.compose.ui.graphics.RectangleShape
import com.example.tafakkurai.ui.T
import com.example.tafakkurai.ui.TfLayout
import com.example.tafakkurai.ui.TfShapes
import com.example.tafakkurai.ui.TfSpace
import com.example.tafakkurai.ui.tfPressableSurface
import com.example.tafakkurai.ui.components.TfCustomRow
import com.example.tafakkurai.ui.components.TfPlainRow
import com.example.tafakkurai.ui.tfPressable
import com.example.tafakkurai.ui.components.TfIconButton
import com.example.tafakkurai.ui.components.TfSection

// ─────────────────────────────────────────────────────────────────────────────
// Qurʼan & dhikr. Three tabs: reading, tasbih, adhkar.
//
// Aggregate statistics deliberately do NOT live here — Today owns the dashboard
// ("how consistent have I been?"), these screens answer "what can I do now?".
// The only numbers shown are the ones you act on directly.
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun QuranDhikrScreen(
    onBack: () -> Unit,
    onOpenStudy: (StudyKind) -> Unit,
    initialTab: String = "quran",
    onOpenSurah: (Int) -> Unit = {},
    onOpenHifz: () -> Unit = {},
    quizCount: Int = 0,
    onOpenQuizzes: () -> Unit = {},
) {
    var tab by remember(initialTab) {
        mutableStateOf(initialTab.takeIf { it in setOf("quran", "dhikr", "adhkar") } ?: "quran")
    }
    val tabs = listOf(
        "quran" to tr("quran.tab.quran"),
        "dhikr" to tr("quran.tab.dhikr"),
        "adhkar" to tr("adhkar.tab"),
    )
    Column(Modifier.fillMaxSize()) {
        BackBar(tr("quran.title"), onBack)
        Box(Modifier.padding(horizontal = HPAD.dp, vertical = 8.dp)) {
            Segmented(tabs, tab, { tab = it })
        }
        Crossfade(
            targetState = tab,
            animationSpec = tween(200),
            label = "quran-dhikr-tab",
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) { active ->
            when (active) {
                "quran" -> QuranTab(onOpenSurah, onOpenHifz, quizCount, onOpenQuizzes, onOpenStudy)
                "dhikr" -> DhikrTab()
                else -> AdhkarTab()
            }
        }
    }
}

// ── Qurʼan tab ───────────────────────────────────────────────────────────────

@Composable
private fun QuranTab(
    onOpenSurah: (Int) -> Unit,
    onOpenHifz: () -> Unit,
    quizCount: Int,
    onOpenQuizzes: () -> Unit,
    onOpenStudy: (StudyKind) -> Unit,
) {
    val c = LocalTf.current
    val vm: QuranViewModel = viewModel { QuranViewModel(getKoin().get(), getKoin().get()) }
    val state by vm.state.collectAsState()

    // Persisted progress can change from the reader; re-read it when the tab appears.
    LaunchedEffect(Unit) { vm.refresh() }

    when {
        state.isLoading && state.surahs.isEmpty() -> LoadingState(tr("quran.loading"))
        state.error != null -> ErrorState(tr(state.error!!)) { vm.onEvent(QuranUiEvent.Retry) }
        else -> LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 4.dp, bottom = 116.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "continue") { ContinueReadingCard(state, onOpenSurah) }
            item(key = "overall") { OverallProgressCard(state) }
            item(key = "hifz") { HifzEntryCard(onOpenHifz) }
            item(key = "quizzes") { QuranQuizEntryCard(quizCount, onOpenQuizzes) }
            items(StudyKind.entries, key = { "study:${it.id}" }, contentType = { "study-entry" }) { kind ->
                QuranStudyEntryCard(kind) { onOpenStudy(kind) }
            }
            item(key = "search") { SurahSearchField(state.query) { vm.onEvent(QuranUiEvent.Search(it)) } }
            item(key = "heading") {
                SectionTitle(
                    if (state.query.isBlank()) tr("quran.surahs_count", 114)
                    else tr("quran.matches_count", state.surahs.size),
                )
            }
            if (state.surahs.isEmpty()) {
                item(key = "no-match") {
                    EmptyState(tr("quran.no_matches", state.query))
                }
            }
            itemsIndexed(state.surahs, key = { _, row -> row.surah.number }) { index, row ->
                // 114 surahs read as one list, not 114 cards. The surface is continuous and the
                // hairlines carry the rhythm, which is how the platform presents a long index.
                TfPlainRow(
                    modifier = Modifier
                        .padding(horizontal = HPAD.dp)
                        .clip(
                            when {
                                state.surahs.size == 1 -> TfShapes.group
                                index == 0 -> TfShapes.groupTop
                                index == state.surahs.lastIndex -> TfShapes.groupBottom
                                else -> RectangleShape
                            },
                        ),
                    last = index == state.surahs.lastIndex,
                    separatorInset = TfLayout.separatorInsetWithIcon,
                ) {
                    SurahRow(row) { onOpenSurah(row.surah.number) }
                }
            }
        }
    }
}

/** The three study destinations share the same accessible row and the established card controls. */
@Composable
private fun QuranStudyEntryCard(kind: StudyKind, onOpen: () -> Unit) {
    val c = LocalTf.current
    val title = tr("more.module.${kind.id}")
    val icon = when (kind) {
        StudyKind.QURAN_MEANING -> "bookOpen"
        StudyKind.HADITH -> "quote"
        StudyKind.ARABIC -> "languages"
    }
    val color = when (kind) {
        StudyKind.QURAN_MEANING -> c.green
        StudyKind.HADITH -> c.gold
        StudyKind.ARABIC -> c.cyan
    }
    Card(
        Modifier.fillMaxWidth().padding(horizontal = HPAD.dp).heightIn(min = 78.dp).semantics {
            role = Role.Button
            contentDescription = title
        },
        onClick = onOpen,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconBadge(icon, color, size = 46, iconSize = 22)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TfText(title, color = c.fg, size = 16f, weight = FontWeight.SemiBold)
                TfText(tr("more.module.${kind.id}_detail"), color = c.fg2, size = 12f, lineHeight = 1.4f)
            }
            TfIcon("chevronRight", size = 18, color = c.fg3)
        }
    }
}

/** Exact-surah reviews appear only after reading or Hifz creates a real learning scope. */
@Composable
private fun QuranQuizEntryCard(count: Int, onOpen: () -> Unit) {
    val c = LocalTf.current
    val detail = when (count) {
        0 -> tr("quran.quiz.entry.empty")
        1 -> tr("quran.quiz.entry.one")
        else -> tr("quran.quiz.entry.many", count)
    }
    Card(Modifier.fillMaxWidth().padding(horizontal = HPAD.dp), onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconBadge("graduationCap", c.purple, size = 46, iconSize = 22)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TfText(tr("quran.quiz.entry.title"), color = c.fg, size = 16f, weight = FontWeight.SemiBold)
                TfText(detail, color = c.fg2, size = 12f, lineHeight = 1.4f)
            }
            if (count > 0) Pill(count.toString(), c.purple, c.purple.soft(0.16f))
            TfIcon("chevronRight", size = 18, color = c.fg3)
        }
    }
}

@Composable
private fun ContinueReadingCard(state: QuranUiState, onOpenSurah: (Int) -> Unit) {
    val c = LocalTf.current
    val last = state.lastRead
    if (last == null) {
        // Nothing read yet — offer a real starting point rather than an empty card.
        InsetCard(onClick = { onOpenSurah(1) }) {
            Overline(tr("quran.start.overline"))
            TfText(
                tr("quran.start.title"),
                color = c.fg, size = 17f, weight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 4.dp),
            )
            TfText(
                tr("quran.start.hint"),
                color = c.fg2, size = 12f, lineHeight = 1.5f, modifier = Modifier.padding(top = 2.dp),
            )
        }
        return
    }
    val surah = surahOf(last.surahNumber)
    val continueA11y = tr("quran.continue.a11y", last.surahName)
    InsetCard(onClick = { onOpenSurah(last.surahNumber) }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Overline(tr("quran.continue.overline"))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 4.dp),
                ) {
                    TfText(last.surahName, color = c.fg, size = 17f, weight = FontWeight.SemiBold)
                    if (surah != null) TfArabicOrnament(surah.nameArabic, sizeSp = 17f, color = c.labelSecondary)
                }
                TfText(
                    if (surah == null) tr("quran.continue.ayah_position", last.ayahNumber)
                    else tr("quran.continue.ayah_progress", last.ayahNumber, surah.ayahCount),
                    color = c.fg2, size = 12f, modifier = Modifier.padding(top = 2.dp),
                )
                if (surah != null) {
                    ProgressBar(
                        (last.ayahNumber.toFloat() / surah.ayahCount).coerceIn(0f, 1f),
                        c.gold,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                }
            }
            Box(
                Modifier.size(46.dp).clip(CircleShape).background(c.gold)
                    .semantics { contentDescription = continueA11y },
                contentAlignment = Alignment.Center,
            ) { TfIcon("play", size = 20, color = Color.White) }
        }
    }
}

@Composable
private fun OverallProgressCard(state: QuranUiState) {
    val c = LocalTf.current
    val animated by animateFloatAsState(state.overallProgress, tween(600), label = "quran-overall")
    InsetCard(pad = 18) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Overline(tr("quran.overall.overline"))
                TfText(
                    "${state.overallPercent}%",
                    color = c.fg, size = 34f, weight = FontWeight.Bold, family = Fonts.mono,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                TfText(
                    tr("quran.overall.ayahs", state.ayahsRead, state.totalAyahs),
                    color = c.fg2, size = 12f, family = Fonts.mono,
                )
                TfText(
                    tr("quran.overall.surahs_complete", state.completedSurahs, 114),
                    color = c.fg3, size = 11f,
                )
            }
        }
        ProgressBar(animated, c.green, height = 6, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
    }
}

/**
 * Way into memorization, sitting under the reading progress because that is the order people
 * arrive in: they read a surah, then decide to hold on to it.
 *
 * It reads the card table directly — the numbers are local, so there is nothing to load and
 * no state for this row to be wrong about.
 */
@Composable
private fun HifzEntryCard(onOpen: () -> Unit) {
    val c = LocalTf.current
    val store = remember { getKoin().get<HifzStore>() }
    // Recomputed on each composition of the tab, which is when a finished session returns.
    val stats = remember(store) { store.stats() }

    Card(Modifier.fillMaxWidth().padding(horizontal = HPAD.dp), onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconBadge("brain", c.gold, size = 46, iconSize = 22)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TfText(tr("quran.hifz.title"), color = c.fg, size = 16f, weight = FontWeight.SemiBold)
                TfText(
                    when {
                        !stats.hasCards -> tr("quran.hifz.empty")
                        stats.due == 1 -> tr("quran.hifz.due_one")
                        stats.due > 1 -> tr("quran.hifz.due_many", stats.due)
                        else -> tr("quran.hifz.resting", stats.memorized, stats.total)
                    },
                    color = c.fg2, size = 12f,
                )
            }
            if (stats.due > 0) Pill("${stats.due}", c.gold, c.gold.soft(0.16f))
            TfIcon("chevronRight", size = 18, color = c.fg3)
        }
    }
}

@Composable
private fun SurahSearchField(query: String, onQuery: (String) -> Unit) {
    TfSearchField(
        query = query,
        onQuery = onQuery,
        placeholder = tr("quran.search.hint"),
        searchContentDescription = tr("quran.search.a11y"),
        clearContentDescription = tr("quran.search.clear_a11y"),
        modifier = Modifier.fillMaxWidth().padding(horizontal = HPAD.dp),
    )
}

@Composable
private fun SurahRow(row: SurahUiModel, onClick: () -> Unit) {
    val c = LocalTf.current
    val s = row.surah
    val meta = tr(
        "quran.surah.meta",
        s.ayahCount,
        tr(if (s.revelationType.name == "MECCAN") "quran.surah.meccan" else "quran.surah.medinan"),
    )
    TfCustomRow(
        modifier = Modifier.tfPressableSurface(
            onClick = onClick,
            resting = c.surface,
            contentDescription = listOf(s.nameEnglish, meta).joinToString(". "),
        ),
        minHeight = TfLayout.rowHeightSubtitle,
    ) {
        Box(
            Modifier.size(29.dp).clip(TfShapes.control)
                .background(if (row.isComplete) c.success else c.accent),
            contentAlignment = Alignment.Center,
        ) {
            TfText(s.number.toString(), T.caption1, c.onAccent, maxLines = 1)
        }
        Spacer(Modifier.width(TfSpace.md))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(TfSpace.xxs)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(TfSpace.sm),
            ) {
                TfText(s.nameEnglish, T.body, c.label, maxLines = 1)
                TfArabicOrnament(s.nameArabic, sizeSp = 15f, color = c.labelTertiary)
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(TfSpace.xs),
            ) {
                TfText(meta, T.footnote, c.labelSecondary, maxLines = 1)
                if (row.isLastRead) {
                    TfText("·", T.footnote, c.labelQuaternary)
                    TfText(tr("quran.surah.last_read"), T.footnote, c.accent, maxLines = 1)
                }
            }
            if (row.percent in 1..99) {
                ProgressBar(row.percent / 100f, c.accent, height = 3, modifier = Modifier.fillMaxWidth())
            }
        }
        Spacer(Modifier.width(TfSpace.sm))
        // The trailing slot says where this surah stands: finished, part-read, or untouched.
        when {
            row.isComplete -> TfIcon("checkCircle", size = 16, color = c.success)
            row.percent > 0 -> TfText("${row.percent}%", T.footnote, c.labelSecondary, maxLines = 1)
            else -> TfIcon("chevronRight", size = 14, color = c.labelTertiary)
        }
        if (row.isAvailableOffline) {
            Spacer(Modifier.width(TfSpace.xs))
            TfIcon("download", size = 12, color = c.labelQuaternary)
        }
    }
}

// ── Dhikr tab ────────────────────────────────────────────────────────────────

@Composable
private fun DhikrTab() {
    val c = LocalTf.current
    val store = remember { getKoin().get<DhikrStore>() }
    val sessions = remember { getKoin().get<SurfaceSessionRepository>() }
    val activeSessions by store.activeSessions.collectAsState()
    val active = activeSessions.any { it.kind == "dhikr" && it.isActive }
    val haptics = LocalHapticFeedback.current

    LaunchedEffect(Unit) { store.reload() }

    val selected = store.selected
    val count = store.count
    val target = store.target
    val counterA11y = tr("dhikr.counter.a11y", selected.transliteration, count, target)
    val incrementA11y = tr("dhikr.counter.increment_a11y")
    val resetA11y = tr("dhikr.counter.reset_a11y")
    val ring by animateFloatAsState(store.progress, tween(320), label = "dhikr-ring")
    // A small kick on each tap, settling back — enough to feel, not enough to distract.
    val bump by animateFloatAsState(if (store.isTargetReached) 1.04f else 1f, tween(240), label = "dhikr-bump")

    fun tap() {
        val reached = store.increment()
        runCatching {
            haptics.performHapticFeedback(
                if (reached) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove,
            )
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(top = 4.dp, bottom = 116.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Counter — one-handed: the ring itself is the tap target.
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(contentAlignment = Alignment.Center) {
                RingGauge(
                    value = ring,
                    color = if (store.isTargetReached) c.green else c.gold,
                    track = c.card3,
                    strokeWidth = 9f,
                    size = 236,
                    modifier = Modifier.scale(bump)
                        .then(pressScale(::tap, 0.97f))
                        .semantics { contentDescription = counterA11y },
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        TfArabic(selected.arabic, sizeSp = 24f, color = c.label, align = TextAlign.Center, lineHeightMultiplier = 1.5f)
                        TfText("$count", color = c.fg, size = 34f, weight = FontWeight.Bold, family = Fonts.mono)
                        TfText(
                            tr("dhikr.counter.progress", count, target),
                            color = c.fg3, size = 12f, family = Fonts.mono,
                        )
                    }
                }
            }
        }

        TfText(
            tr("dhikr.item.${selected.id}.meaning"),
            color = c.fg2, size = 13f, align = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp),
        )

        // Big primary tap target, for when the ring isn't comfortable to reach.
        Row(Modifier.fillMaxWidth().padding(horizontal = HPAD.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(22.dp)).background(c.gold)
                    .then(pressScale(::tap, 0.97f))
                    .semantics { contentDescription = incrementA11y },
                contentAlignment = Alignment.Center,
            ) { TfIcon("plus", size = 26, color = Color.White) }
            Box(
                Modifier.size(56.dp).clip(RoundedCornerShape(22.dp)).background(c.card3)
                    .then(pressScale({ store.reset() }, 0.94f))
                    .semantics { contentDescription = resetA11y },
                contentAlignment = Alignment.Center,
            ) { TfIcon("repeat", size = 20, color = c.fg2) }
        }

        SurfaceSessionControls(active, { store.startSession() }, store::endSession, sessions)

        // Quick targets
        Row(
            Modifier.fillMaxWidth().padding(horizontal = HPAD.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            QUICK_TARGETS.forEach { value ->
                val on = target == value
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                        .background(if (on) c.gold.soft(0.18f) else c.card3)
                        .then(pressScale({ store.setTarget(value) }, 0.95f))
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    TfText(
                        "$value", color = if (on) c.gold else c.fg2, size = 13f,
                        family = Fonts.mono, weight = FontWeight.SemiBold,
                    )
                }
            }
        }

        SectionTitle(tr("dhikr.current"))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = HPAD.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DHIKR_CATALOG.forEach { dhikr ->
                val on = dhikr.id == selected.id
                Box(
                    Modifier.clip(TfShapes.full)
                        .background(if (on) c.accent else c.fill)
                        .tfPressable(
                            onClick = { store.select(dhikr.id) },
                            role = Role.Tab,
                            contentDescription = dhikr.transliteration,
                        )
                        .padding(horizontal = TfSpace.md, vertical = TfSpace.sm),
                ) {
                    TfText(
                        dhikr.transliteration,
                        if (on) T.footnoteEmphasized else T.footnote,
                        if (on) c.onAccent else c.labelSecondary,
                        maxLines = 1,
                    )
                }
            }
        }

        // The whole catalogue as one grouped list: the Arabic, its meaning, today's count and
        // the one control that is not "choose this dhikr".
        TfSection(header = tr("dhikr.favourites")) {
            items(DHIKR_CATALOG) { dhikr ->
                val counted = store.countOf(dhikr.id)
                val favourite = store.isFavourite(dhikr.id)
                val favouriteA11y = if (favourite) {
                    tr("dhikr.favourite.remove_a11y", dhikr.transliteration)
                } else {
                    tr("dhikr.favourite.add_a11y", dhikr.transliteration)
                }
                TfCustomRow(
                    modifier = Modifier.tfPressableSurface(
                        onClick = { store.select(dhikr.id) },
                        resting = c.surface,
                        contentDescription = listOf(
                            dhikr.transliteration,
                            tr("dhikr.item.${dhikr.id}.meaning"),
                        ).joinToString(". "),
                    ),
                    minHeight = TfLayout.rowHeightSubtitle,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(TfSpace.xxs)) {
                        TfArabic(
                            dhikr.arabic,
                            sizeSp = 18f,
                            color = c.label,
                            align = TextAlign.Start,
                            lineHeightMultiplier = 1.7f,
                        )
                        TfText(
                            "${dhikr.transliteration} · ${tr("dhikr.item.${dhikr.id}.meaning")}",
                            T.footnote,
                            c.labelSecondary,
                            maxLines = 2,
                        )
                    }
                    Spacer(Modifier.width(TfSpace.sm))
                    TfText(
                        "$counted",
                        T.numeric,
                        if (counted > 0) c.accent else c.labelTertiary,
                        maxLines = 1,
                    )
                    TfIconButton(
                        icon = "star",
                        contentDescription = favouriteA11y,
                        onClick = { store.toggleFavourite(dhikr.id) },
                        filled = favourite,
                    )
                }
            }
        }
    }
}

// ── Adhkar tab ───────────────────────────────────────────────────────────────

@Composable
private fun AdhkarTab() {
    val c = LocalTf.current
    val store = remember { getKoin().get<AdhkarStore>() }
    val sessions = remember { getKoin().get<SurfaceSessionRepository>() }
    val activeSessions by store.activeSessions.collectAsState()
    val active = activeSessions.any { it.kind == "adhkar" && it.isActive }
    var category by remember {
        mutableStateOf(AdhkarCategory.from(activeSessions.firstOrNull { it.kind == "adhkar" && it.isActive }
            ?.checkpoint?.split('|')?.getOrNull(1)))
    }
    var expanded by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { store.reload() }

    val items = adhkarFor(category)
    val done = store.doneCount(category)
    val total = store.totalCount(category)
    val progress by animateFloatAsState(store.progressOf(category), tween(320), label = "adhkar-progress")

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 4.dp, bottom = 116.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "switch") {
            Box(Modifier.padding(horizontal = HPAD.dp)) {
                Segmented(
                    listOf(
                        AdhkarCategory.MORNING.id to tr("adhkar.category.morning"),
                        AdhkarCategory.EVENING.id to tr("adhkar.category.evening"),
                    ),
                    category.id,
                    {
                        category = AdhkarCategory.from(it)
                        expanded = null
                    },
                )
            }
        }
        item(key = "progress") {
            InsetCard(pad = 18) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Overline(tr("adhkar.progress.${category.id}"))
                        TfText(
                            "$done / $total",
                            color = c.fg, size = 28f, weight = FontWeight.Bold, family = Fonts.mono,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                    Box(contentAlignment = Alignment.Center) {
                        RingGauge(progress, c.green, c.card3, strokeWidth = 5f, size = 54) {
                            TfText(
                                "${store.percentOf(category)}%",
                                color = c.fg2, size = 12f, family = Fonts.mono, weight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
                ProgressBar(progress, c.green, height = 6, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
            }
        }
        if (active || done < total) item(key = "session") {
            SurfaceSessionControls(active, { store.startSession(category) }, store::endSession, sessions)
        }
        item(key = "hint") {
            TfText(
                tr("adhkar.hint.${category.id}"),
                color = c.fg3, size = 12f, modifier = Modifier.padding(horizontal = 20.dp),
            )
        }
        itemsIndexed(
            items = items,
            key = { _, it -> "${category.id}-${it.id}" },
            contentType = { _, _ -> "adhkar-item" },
        ) { index, item ->
            Box(Modifier.padding(horizontal = HPAD.dp)) {
                AdhkarRow(
                    item = item,
                    index = index + 1,
                    isDone = store.isDone(category, item.id),
                    isExpanded = expanded == item.id,
                    onToggleDone = { store.toggle(category, item.id) },
                    onToggleExpand = { expanded = if (expanded == item.id) null else item.id },
                )
            }
        }
        item(key = "footer") {
            PrivacyFooter(tr("adhkar.footer"))
        }
    }
}

@Composable
private fun AdhkarRow(
    item: AdhkarItem,
    index: Int,
    isDone: Boolean,
    isExpanded: Boolean,
    onToggleDone: () -> Unit,
    onToggleExpand: () -> Unit,
) {
    val c = LocalTf.current
    val title = tr("adhkar.item.${item.id}.title")
    val transliteration = tr("adhkar.item.${item.id}.transliteration")
    val meaning = tr("adhkar.item.${item.id}.meaning")
    val completionAction = tr(
        if (isDone) "adhkar.action.mark_not_done" else "adhkar.action.mark_done",
        title,
    )
    val completionState = tr(
        if (isDone) "adhkar.state.completed" else "adhkar.state.not_completed",
    )
    val expansionState = tr(
        if (isExpanded) "adhkar.state.expanded" else "adhkar.state.collapsed",
    )
    Card(
        Modifier.fillMaxWidth().semantics { stateDescription = expansionState },
        pad = 14,
        onClick = onToggleExpand,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.size(44.dp).clip(CircleShape)
                    .background(if (isDone) c.green.soft(0.18f) else c.card3)
                    .then(pressScale(onToggleDone, 0.88f))
                    .semantics {
                        contentDescription = completionAction
                        role = Role.Checkbox
                        stateDescription = completionState
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (isDone) TfIcon("check", size = 15, color = c.green)
                else TfText("$index", color = c.fg3, size = 11f, family = Fonts.mono)
            }
            Column(Modifier.weight(1f)) {
                TfText(
                    title,
                    color = if (isDone) c.fg3 else c.fg, size = 15f, weight = FontWeight.SemiBold,
                )
                TfText(item.reference, color = c.fg3, size = 11f, modifier = Modifier.padding(top = 2.dp))
            }
            if (item.repeat > 1) Pill("×${item.repeat}", c.gold, c.gold.soft(0.16f))
            TfIcon(if (isExpanded) "chevronUp" else "chevronDown", size = 16, color = c.fg3)
        }
        if (isExpanded) {
            Overline(
                tr("adhkar.label.arabic"),
                modifier = Modifier.padding(top = 12.dp),
            )
            TfArabic(
                text = item.arabic,
                sizeSp = 20f,
                color = c.label,
                lineHeightMultiplier = 1.95f,
                modifier = Modifier.fillMaxWidth().padding(top = TfSpace.xs),
            )
            Overline(
                tr("adhkar.label.transliteration"),
                modifier = Modifier.padding(top = 12.dp),
            )
            TfText(
                transliteration,
                color = c.gold, size = 12f, lineHeight = 1.5f, modifier = Modifier.padding(top = 4.dp),
            )
            Overline(
                tr("adhkar.label.meaning"),
                modifier = Modifier.padding(top = 12.dp),
            )
            TfText(
                meaning,
                color = c.fg2, size = 13f, lineHeight = 1.6f, modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

// ── Shared states ────────────────────────────────────────────────────────────

@Composable
internal fun LoadingState(message: String) {
    TfLoadingState(message)
}

@Composable
internal fun ErrorState(message: String, onRetry: () -> Unit) {
    TfErrorState(message = message, retryLabel = tr("common.retry"), onRetry = onRetry)
}

@Composable
internal fun EmptyState(message: String) {
    val c = LocalTf.current
    Box(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 20.dp), contentAlignment = Alignment.Center) {
        TfText(message, color = c.fg3, size = 13f, align = TextAlign.Center, lineHeight = 1.55f)
    }
}
